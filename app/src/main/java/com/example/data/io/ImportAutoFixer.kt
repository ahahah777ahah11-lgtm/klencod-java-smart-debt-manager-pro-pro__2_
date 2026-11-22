package com.example.data.io

import com.example.domain.Formatters
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class ImportSourceProfile(val labelAr: String) {
    LEDGER_PRO("قاعدة بيانات Ledger Pro / مدير الحسابات الذكي"),
    REQUIREMENTS("قاعدة بيانات تطبيق المتطلبات (Requirements)"),
    SMART_TASK_MANAGER("قاعدة بيانات مدير المهام الذكي (Smart Task Manager)"),
    GENERAL_LEDGER("قاعدة بيانات / ملف محاسبي عام")
}

data class ImportAutoFix(
    val rowNumber: Int, // 0 = File/Schema/Column level, >=1 = Data row
    val columnName: String,
    val issueTypeAr: String,
    val beforeValue: String,
    val afterValue: String,
    val fixReasonAr: String
)

data class ColumnDeepInsight(
    val columnName: String,
    val inferredTypeAr: String,
    val nonEmptyCount: Int,
    val totalRowsCount: Int,
    val fixedIssuesCount: Int
) {
    val completenessPercent: Int
        get() = if (totalRowsCount <= 0) 0 else ((nonEmptyCount * 100) / totalRowsCount).coerceIn(0, 100)
}

data class NormalizedImportTableResult(
    val profile: ImportSourceProfile,
    val headers: List<String>,
    val rows: List<Map<String, String>>,
    val mappings: List<ColumnMappingSuggestion>,
    val insights: List<ColumnDeepInsight>,
    val autoFixes: List<ImportAutoFix>,
    val warnings: List<String>
)

object ImportAutoFixer {

    private val bidiAndZeroWidthRegex = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\uFEFF\\u0000]")

    private val ledgerProKeywords = setOf(
        "ledger", "ledger pro", "ledgerpro", "smart accounts", "smart_accounts", "smartaccounts",
        "accounts manager", "tbl accounts", "tbl_accounts", "tbl ledger", "tbl_ledger",
        "tbl parties", "tbl_parties", "party", "parties", "party_id", "cr_dr", "dr_cr",
        "debit_credit", "entry_type", "voucher", "vouchers", "cashbook", "journal",
        "مدير الحسابات", "دفتر الاستاذ", "الأستاذ برو", "الاستاذ برو", "الحسابات الذكية", "جهة القيد", "نوع القيد"
    )

    private val requirementsKeywords = setOf(
        "requirement", "requirements", "req", "reqs", "requester", "applicant",
        "needed_budget", "required_amount", "requirement_title", "request_status",
        "المتطلبات", "متطلب", "متطلبات", "الطلب", "الطلبات", "صاحب الطلب", "مقدم الطلب", "المطلوب"
    )

    private val smartTaskKeywords = setOf(
        "task", "tasks", "task_id", "task_title", "task_name", "subtask", "assignee",
        "assignee_name", "project", "projects", "priority", "completion", "is_done",
        "مدير المهام", "المهام", "مهمه", "مهمة", "عنوان المهمه", "المكلف", "المسؤول", "الأولوية", "الاولوية"
    )

    fun decodeBytesWithArabicAutoRepair(bytes: ByteArray): Pair<String, List<ImportAutoFix>> {
        val fixes = mutableListOf<ImportAutoFix>()
        if (bytes.isEmpty()) return "" to fixes

        // 1. Detect UTF-16 BOM
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            val decoded = bytes.drop(2).toByteArray().toString(Charsets.UTF_16LE)
                .replace(bidiAndZeroWidthRegex, "")
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "الملف",
                    issueTypeAr = "ترميز UTF-16LE",
                    beforeValue = "BOM 0xFF 0xFE",
                    afterValue = "UTF-8 قياسي",
                    fixReasonAr = "تم تحويل ترميز Excel UTF-16 تلقائياً لمنع ظهور رموز مشوهة"
                )
            )
            return decoded to fixes
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            val decoded = bytes.drop(2).toByteArray().toString(Charsets.UTF_16BE)
                .replace(bidiAndZeroWidthRegex, "")
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "الملف",
                    issueTypeAr = "ترميز UTF-16BE",
                    beforeValue = "BOM 0xFE 0xFF",
                    afterValue = "UTF-8 قياسي",
                    fixReasonAr = "تم تحويل ترميز UTF-16BE تلقائياً إلى نص عربي سليم"
                )
            )
            return decoded to fixes
        }

        val hadUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()

        var utf8Text = bytes.toString(Charsets.UTF_8)
        val hasReplacement = utf8Text.contains('\uFFFD')
        if (hasReplacement) {
            val win1256 = runCatching {
                String(bytes, Charset.forName("windows-1256"))
            }.getOrNull()
            if (win1256 != null && !win1256.contains('\uFFFD')) {
                fixes.add(
                    ImportAutoFix(
                        rowNumber = 0,
                        columnName = "الملف",
                        issueTypeAr = "ترميز عربي قديم (Windows-1256)",
                        beforeValue = "حروف غير مقروءة ()",
                        afterValue = "نص عربي مصحح",
                        fixReasonAr = "تم اكتشاف ترميز Windows-1256 وإصلاح الحروف العربية تلقائياً"
                    )
                )
                return win1256.replace(bidiAndZeroWidthRegex, "") to fixes
            }
        }

        if (hadUtf8Bom) {
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "الملف",
                    issueTypeAr = "علامة BOM مخفية",
                    beforeValue = "\\uFEFF",
                    afterValue = "نظيف",
                    fixReasonAr = "تمت إزالة علامة UTF-8 BOM من أول عمود تلقائياً"
                )
            )
        }
        val cleaned = utf8Text.replace(bidiAndZeroWidthRegex, "")
        return cleaned to fixes
    }

    fun repairMalformedJsonText(raw: String): Pair<String, List<ImportAutoFix>> {
        val fixes = mutableListOf<ImportAutoFix>()
        var text = raw.replace(bidiAndZeroWidthRegex, "").trim()

        if (text.startsWith("```")) {
            text = text
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "JSON",
                    issueTypeAr = "أقواس Markdown زائدة",
                    beforeValue = "```json ... ```",
                    afterValue = "JSON صافي",
                    fixReasonAr = "تمت إزالة علامات Markdown المحيطة ببيانات JSON تلقائياً"
                )
            )
        }

        val noTrailingComma = text.replace(Regex(",\\s*([}\\]])"), "$1")
        if (noTrailingComma != text) {
            text = noTrailingComma
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "JSON",
                    issueTypeAr = "فاصلة زائدة قبل القوس",
                    beforeValue = ", } / , ]",
                    afterValue = "} / ]",
                    fixReasonAr = "تم إصلاح الفواصل الزائدة في JSON تلقائياً لتفادي خطأ التحليل"
                )
            )
        }
        return text to fixes
    }

    fun detectSourceProfile(
        tableNames: List<String>,
        headers: List<String>,
        fileName: String
    ): ImportSourceProfile {
        val joined = (tableNames + headers + listOf(fileName))
            .joinToString(" ") { Formatters.normalizeName(it).replace("_", " ") }

        val ledgerScore = ledgerProKeywords.count { kw -> joined.contains(Formatters.normalizeName(kw).replace("_", " ")) }
        val reqScore = requirementsKeywords.count { kw -> joined.contains(Formatters.normalizeName(kw).replace("_", " ")) }
        val taskScore = smartTaskKeywords.count { kw -> joined.contains(Formatters.normalizeName(kw).replace("_", " ")) }

        return when {
            ledgerScore >= 1 && ledgerScore >= reqScore && ledgerScore >= taskScore -> ImportSourceProfile.LEDGER_PRO
            reqScore >= 1 && reqScore >= taskScore -> ImportSourceProfile.REQUIREMENTS
            taskScore >= 1 -> ImportSourceProfile.SMART_TASK_MANAGER
            else -> ImportSourceProfile.GENERAL_LEDGER
        }
    }

    fun analyzeAndAutoFixTable(
        rawHeaders: List<String>,
        rawRows: List<Map<String, String>>,
        tableNames: List<String> = emptyList(),
        fileName: String = "",
        initialFixes: List<ImportAutoFix> = emptyList()
    ): NormalizedImportTableResult {
        val fixes = initialFixes.toMutableList()
        val warnings = mutableListOf<String>()
        val profile = detectSourceProfile(tableNames, rawHeaders, fileName)

        // 1. Deduplicate and sanitize header names
        val usedHeaders = mutableSetOf<String>()
        val headerRenameMap = linkedMapOf<String, String>()
        val cleanHeaders = rawHeaders.mapIndexed { idx, original ->
            val stripped = original.replace(bidiAndZeroWidthRegex, "").trim()
            val base = stripped.ifBlank {
                fixes.add(
                    ImportAutoFix(
                        rowNumber = 0,
                        columnName = "العمود ${idx + 1}",
                        issueTypeAr = "عنوان عمود فارغ",
                        beforeValue = "(فارغ)",
                        afterValue = "col_${idx + 1}",
                        fixReasonAr = "تمت تسمية العمود الفارغ تلقائياً وتحليله حسب قيم الصفوف"
                    )
                )
                "col_${idx + 1}"
            }
            var unique = base
            var suffix = 2
            while (!usedHeaders.add(unique)) {
                unique = "${base}_$suffix"
                suffix++
            }
            if (unique != base) {
                fixes.add(
                    ImportAutoFix(
                        rowNumber = 0,
                        columnName = base,
                        issueTypeAr = "تكرار اسم العمود",
                        beforeValue = base,
                        afterValue = unique,
                        fixReasonAr = "تم تمييز العمود المكرر لمنع الكتابة فوق البيانات"
                    )
                )
            }
            headerRenameMap[original] = unique
            unique
        }

        // 2. Sanitize each row (drop totally blank rows and soft-deleted Ledger Pro records)
        val cleanedRows = mutableListOf<MutableMap<String, String>>()
        var droppedBlankRows = 0
        var droppedDeletedRows = 0
        val deletedFlagCol = cleanHeaders.firstOrNull {
            val l = it.lowercase()
            l == "is_deleted" || l == "deleted" || l == "isdeleted" || l == "is_archived"
        }
        rawRows.forEach { rawRow ->
            val cleanRow = linkedMapOf<String, String>()
            rawHeaders.forEachIndexed { idx, origHeader ->
                val targetHeader = cleanHeaders[idx]
                val rawVal = (rawRow[origHeader] ?: rawRow[targetHeader]).orEmpty()
                    .replace(bidiAndZeroWidthRegex, "")
                    .trim()
                cleanRow[targetHeader] = rawVal
            }
            val delVal = deletedFlagCol?.let { cleanRow[it]?.lowercase() }.orEmpty()
            val isSoftDeleted = delVal in setOf("1", "true", "yes", "deleted", "محذوف")
            if (cleanRow.values.all { it.isBlank() || it == "-" || it.equals("null", ignoreCase = true) }) {
                droppedBlankRows++
            } else if (isSoftDeleted) {
                droppedDeletedRows++
            } else {
                cleanedRows.add(cleanRow)
            }
        }
        if (droppedBlankRows > 0) {
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "الصفوف",
                    issueTypeAr = "صفوف فارغة أو تالفة",
                    beforeValue = "$droppedBlankRows صف فارغ",
                    afterValue = "تم التنظيف",
                    fixReasonAr = "تم استبعاد $droppedBlankRows صفوف فارغة أو تحتوي على null تلقائياً"
                )
            )
        }
        if (droppedDeletedRows > 0) {
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = deletedFlagCol ?: "is_deleted",
                    issueTypeAr = "سجلات محذوفة منطقياً (Ledger Pro)",
                    beforeValue = "$droppedDeletedRows سجل محذوف",
                    afterValue = "مستبعد",
                    fixReasonAr = "تم تجاهل $droppedDeletedRows سجل محذوف في قاعدة البيانات المصدرية لمنع تشويه الأرصدة"
                )
            )
        }

        // 3. Initial Column Analysis (name + up to 200 rows statistical profiling)
        var mappings = inferMappingsFromHeadersAndSamples(cleanHeaders, cleanedRows, profile, fixes)

        // 4. Detect & Auto-Fix Column Swaps (e.g., FULL_NAME holds phones while PHONE holds names)
        mappings = detectAndFixColumnSwaps(mappings, cleanedRows, fixes)

        // 5. Row-level value auto-correction based on approved column types
        val colFixCounts = mutableMapOf<String, Int>()
        val fieldByCol = mappings.associate { it.originalColumn to it.suggestedField }

        cleanedRows.forEachIndexed { rowIdx, row ->
            val rowNum = rowIdx + 1
            for ((col, field) in fieldByCol) {
                val origVal = row[col].orEmpty()
                if (origVal.isBlank()) continue

                if (origVal.equals("null", ignoreCase = true) || origVal.equals("N/A", ignoreCase = true) || origVal == "---") {
                    row[col] = ""
                    recordRowFix(fixes, colFixCounts, rowNum, col, "قيمة غير صالحة ($origVal)", origVal, "(فارغ)", "تم تنظيف القيمة النصية الفارغة لمنع خطأ التحويل")
                    continue
                }

                when (field) {
                    ImportTargetField.PHONE, ImportTargetField.ALT_PHONE -> {
                        val fixedPhone = autoFixPhoneValue(origVal)
                        if (fixedPhone != origVal) {
                            row[col] = fixedPhone
                            recordRowFix(
                                fixes, colFixCounts, rowNum, col,
                                if (fixedPhone.isBlank()) "نص غير رقمي في عمود الهاتف" else "تنسيق رقم هاتف غير قياسي",
                                origVal,
                                fixedPhone.ifBlank { "(نُقل للملاحظات)" },
                                if (fixedPhone.isBlank()) "تم تنظيف عمود الهاتف لأن القيمة لا تمثل رقماً صحيحاً"
                                else "تم تحويل الأرقام العربية وتوحيد البادئة الدولية (+967)"
                            )
                            if (fixedPhone.isBlank()) {
                                val notesCol = fieldByCol.entries.firstOrNull { it.value == ImportTargetField.NOTES }?.key
                                if (notesCol != null && row[notesCol].isNullOrBlank()) {
                                    row[notesCol] = origVal
                                }
                            }
                        }
                    }

                    ImportTargetField.DEBT_AMOUNT,
                    ImportTargetField.PAYMENT_AMOUNT,
                    ImportTargetField.OPENING_BALANCE -> {
                        val parsed = parseAutoCorrectedMoney(origVal)
                        if (parsed != null) {
                            val cleanNumStr = Formatters.formatPlainNumber(parsed.first)
                            val hadArabicOrCurrency = origVal != cleanNumStr && origVal != parsed.first.toString()
                            if (hadArabicOrCurrency) {
                                row[col] = cleanNumStr
                                recordRowFix(
                                    fixes, colFixCounts, rowNum, col,
                                    "رموز عملة أو أرقام عربية في حقل مالي",
                                    origVal,
                                    cleanNumStr,
                                    "تم استخراج الرقم المالي الصافي وتوحيد الأرقام الإنجليزية تلقائياً"
                                )
                            }
                            // Propagate currency hint if detected and currency col exists or is blank
                            parsed.second?.let { detectedCur ->
                                val curCol = fieldByCol.entries.firstOrNull { it.value == ImportTargetField.CURRENCY }?.key
                                if (curCol != null && row[curCol].isNullOrBlank()) {
                                    row[curCol] = detectedCur
                                }
                            }
                        } else {
                            row[col] = "0"
                            recordRowFix(
                                fixes, colFixCounts, rowNum, col,
                                "نص غير رقمي في عمود المبلغ",
                                origVal,
                                "0",
                                "تم استبدال النص غير القابل للتحويل بـ 0 لمنع فشل الاستيراد"
                            )
                        }
                    }

                    ImportTargetField.DATE, ImportTargetField.DUE_DATE -> {
                        val parsedMillis = parseFlexibleDateToMillis(origVal)
                        if (parsedMillis != null) {
                            val normalizedDate = Formatters.formatDate(parsedMillis)
                            if (normalizedDate != origVal) {
                                row[col] = normalizedDate
                                recordRowFix(
                                    fixes, colFixCounts, rowNum, col,
                                    "تنسيق تاريخ غير موحد",
                                    origVal,
                                    normalizedDate,
                                    "تم توحيد التاريخ تلقائياً إلى صيغة yyyy/MM/dd"
                                )
                            }
                        }
                    }

                    ImportTargetField.FULL_NAME -> {
                        val cleanedName = origVal.replace(Regex("\\s+"), " ").trim()
                        if (cleanedName != origVal) {
                            row[col] = cleanedName
                            recordRowFix(
                                fixes, colFixCounts, rowNum, col,
                                "مسافات زائدة في الاسم",
                                origVal,
                                cleanedName,
                                "تم تنظيف المسافات الزائدة لتفادي تكرار العملاء"
                            )
                        }
                    }

                    ImportTargetField.STATUS -> {
                        val normalizedStatus = normalizeStatusLabel(origVal)
                        if (normalizedStatus != origVal) {
                            row[col] = normalizedStatus
                        }
                    }

                    else -> Unit
                }
            }

            // Missing Customer Name auto-recovery from TITLE / PHONE / ACCOUNT_NUMBER
            val nameCol = fieldByCol.entries.firstOrNull { it.value == ImportTargetField.FULL_NAME }?.key
            if (nameCol != null && row[nameCol].isNullOrBlank()) {
                val titleVal = fieldByCol.entries.firstOrNull { it.value == ImportTargetField.TITLE }?.key?.let { row[it] }.orEmpty()
                val phoneVal = fieldByCol.entries.firstOrNull { it.value == ImportTargetField.PHONE }?.key?.let { row[it] }.orEmpty()
                val accVal = fieldByCol.entries.firstOrNull { it.value == ImportTargetField.ACCOUNT_NUMBER }?.key?.let { row[it] }.orEmpty()
                val recovered = when {
                    titleVal.isNotBlank() -> titleVal
                    phoneVal.isNotBlank() -> "عميل $phoneVal"
                    accVal.isNotBlank() -> "حساب $accVal"
                    else -> ""
                }
                if (recovered.isNotBlank()) {
                    row[nameCol] = recovered
                    recordRowFix(
                        fixes, colFixCounts, rowNum, nameCol,
                        "اسم عميل مفقود",
                        "(فارغ)",
                        recovered,
                        "تم تعويض الاسم المفقود تلقائياً من العنوان أو الهاتف/الحساب"
                    )
                }
            }
        }

        // 6. Build per-column deep insights
        val insights = cleanHeaders.map { col ->
            val values = cleanedRows.mapNotNull { it[col]?.takeIf { v -> v.isNotBlank() } }
            val mappedField = mappings.firstOrNull { it.originalColumn == col }?.suggestedField ?: ImportTargetField.IGNORE
            ColumnDeepInsight(
                columnName = col,
                inferredTypeAr = inferDominantValueTypeAr(values, mappedField),
                nonEmptyCount = values.size,
                totalRowsCount = cleanedRows.size,
                fixedIssuesCount = colFixCounts[col] ?: 0
            )
        }

        val enrichedMappings = mappings.map { m ->
            val ins = insights.firstOrNull { it.columnName == m.originalColumn }
            m.copy(
                detectedMeaningAr = if (ins != null && ins.fixedIssuesCount > 0) {
                    "${m.detectedMeaningAr} (تم إصلاح ${ins.fixedIssuesCount})"
                } else m.detectedMeaningAr
            )
        }

        if (fixes.isNotEmpty()) {
            warnings.add("تم اكتشاف وإصلاح ${fixes.size} خطأ تلقائياً في الأعمدة والبيانات.")
        }

        return NormalizedImportTableResult(
            profile = profile,
            headers = cleanHeaders,
            rows = cleanedRows,
            mappings = enrichedMappings,
            insights = insights,
            autoFixes = fixes,
            warnings = warnings
        )
    }

    private fun inferMappingsFromHeadersAndSamples(
        headers: List<String>,
        rows: List<Map<String, String>>,
        profile: ImportSourceProfile,
        fixes: MutableList<ImportAutoFix>
    ): List<ColumnMappingSuggestion> {
        val assignedUniquePerson = mutableSetOf<ImportTargetField>()

        return headers.map { col ->
            val allNonEmpty = rows.take(200).mapNotNull { it[col]?.takeIf { v -> v.isNotBlank() } }
            val samples = allNonEmpty.take(5)
            val norm = Formatters.normalizeName(col).replace("_", " ").replace("-", " ").trim()

            var suggestion = when {
                // Full Name / Party / Account / Assignee / Requester (Ledger Pro + Smart Accounts Manager + Requirements + Tasks)
                norm in listOf(
                    "customer name", "client name", "name", "fullname", "full name", "client", "customer",
                    "party", "party name", "account name", "acc name", "cust name", "ledger name",
                    "requester", "requester name", "applicant", "assignee", "assignee name", "owner", "beneficiary",
                    "اسم العميل", "الاسم", "الاسم الكامل", "العميل", "اسم الحساب", "اسم الطرف", "الطرف",
                    "صاحب الطلب", "مقدم الطلب", "المكلف", "المسؤول", "المستفيد"
                ) || (norm.contains("اسم") && !norm.contains("شرك") && !norm.contains("مهم")) ->
                    Quad(ImportTargetField.FULL_NAME, "اسم العميل / الحساب", 96, "تطابق مع حقل اسم العميل أو الطرف في Ledger Pro")

                // Phone
                norm in listOf(
                    "phone", "mobile", "phone number", "mobile number", "tel", "whatsapp", "contact", "phone no", "mobile no",
                    "الهاتف", "رقم الهاتف", "الجوال", "الموبايل", "التلفون", "واتساب", "رقم التواصل", "تلفون"
                ) ->
                    Quad(ImportTargetField.PHONE, "رقم الهاتف", 95, "تطابق مباشر مع حقل رقم الهاتف")

                norm.contains("alt") || norm.contains("بديل") || norm.contains("ثاني") || norm.contains("phone 2") || norm.contains("phone2") ->
                    Quad(ImportTargetField.ALT_PHONE, "هاتف بديل", 88, "تم اكتشاف حقل هاتف إضافي")

                norm in listOf("account", "account number", "acc no", "acc code", "party code", "client code", "رقم الحساب", "كود الحساب", "كود العميل") ->
                    Quad(ImportTargetField.ACCOUNT_NUMBER, "رقم الحساب", 93, "تطابق مع معرف رقم الحساب")

                norm in listOf("address", "location", "city", "area", "العنوان", "الموقع", "السكن", "المنطقه", "البلد") ->
                    Quad(ImportTargetField.ADDRESS, "العنوان", 90, "تطابق مع حقل العنوان")

                norm in listOf(
                    "title", "task title", "task name", "requirement", "requirement title", "subject", "task", "particulars", "narration",
                    "عنوان المهمه", "اسم المهمه", "المتطلب", "اسم الطلب", "الموضوع", "الخدمه", "التفصيل"
                ) ->
                    Quad(ImportTargetField.TITLE, "عنوان القيد / المهمة", 91, "حقل يصف القيد أو المهمة في النظام المصدر")

                norm in listOf("notes", "note", "description", "details", "desc", "comment", "remark", "remarks", "ملاحظات", "ملاحظة", "البيان", "الوصف", "التفاصيل") ->
                    Quad(ImportTargetField.NOTES, "ملاحظات / البيان", 88, "تطابق مع حقل الملاحظات والبيان")

                // Entry Side (DR/CR/مدين/دائن) used by Ledger Pro & Smart Accounts Manager single-amount ledgers
                norm in listOf(
                    "cr dr", "dr cr", "dc", "d c", "entry type", "tx type", "tr type", "transaction type",
                    "side", "direction", "nature", "kind", "type", "entry side",
                    "نوع القيد", "نوع الحركه", "جهة القيد", "الحركه", "مدين دائن", "دائن مدين", "له عليه"
                ) || looksLikeEntrySideColumn(allNonEmpty) ->
                    Quad(ImportTargetField.ENTRY_SIDE, "جهة القيد (مدين/دائن)", 94, "يميز بين القيود المدينة (عليه) والدائنة/السداد (له) في دفتر الأستاذ")

                norm in listOf(
                    "debt", "amount due", "debit", "debit amount", "dr", "dr amount", "dr amt",
                    "amount", "amt", "cost", "budget", "price", "fee", "total", "value", "required amount",
                    "الدين", "مدين", "المبلغ المستحق", "عليه", "المبلغ", "التكلفه", "السعر", "القيمه", "الميزانيه", "المطلوب", "مبلغ مدين"
                ) ->
                    Quad(ImportTargetField.DEBT_AMOUNT, "مبلغ دين / مدين", 92, "حقل يمثل مبلغ الدين أو القيد المدين")

                norm in listOf(
                    "payment", "paid", "paid amount", "paid amt", "received", "received amount", "rec amt",
                    "credit", "credit amount", "cr", "cr amount", "cr amt", "deposit",
                    "المدفوع", "سداد", "دائن", "له", "المدفوعات", "المستلم", "الدفعه", "واصل", "مبلغ دائن"
                ) ->
                    Quad(ImportTargetField.PAYMENT_AMOUNT, "مبلغ سداد / دائن", 92, "حقل يمثل دفعة سداد أو قيد دائن")

                // CRITICAL RULE preserved: Balance columns ALWAYS map to OPENING_BALANCE!
                norm in listOf(
                    "balance", "remaining", "remaining amount", "opening balance", "open balance", "net balance", "closing balance",
                    "الرصيد", "المتبقي", "الرصيد الافتتاحي", "صافي الرصيد", "الرصيد السابق"
                ) ->
                    Quad(
                        ImportTargetField.OPENING_BALANCE,
                        "رصيد افتتاحي (رصيد سابق)",
                        94,
                        "عمود الرصيد يُسجل كرصيد افتتاحي موثق وليس كحركة دين جديدة"
                    )

                norm in listOf(
                    "due date", "deadline", "target date", "expiry", "due at",
                    "تاريخ الاستحقاق", "الموعد النهائي", "تاريخ التسليم", "اخر موعد"
                ) ->
                    Quad(ImportTargetField.DUE_DATE, "تاريخ الاستحقاق", 92, "تطابق مع تاريخ الاستحقاق أو الموعد النهائي")

                norm in listOf(
                    "date", "tx date", "tr date", "entry date", "voucher date", "created", "created at", "updated at", "timestamp",
                    "التاريخ", "تاريخ", "تاريخ القيد", "تاريخ الحركه", "تاريخ الانشاء"
                ) ->
                    Quad(ImportTargetField.DATE, "التاريخ", 90, "تطابق مع حقل التاريخ")

                norm in listOf("status", "state", "priority", "is done", "completed", "الحاله", "حالة", "الاولويه") ->
                    Quad(ImportTargetField.STATUS, "الحالة", 89, "يحدد حالة الدين/المهمة (مكتمل، متأخر، قيد الانتظار)")

                norm in listOf("currency", "curr", "cur", "العمله", "العملة") ->
                    Quad(ImportTargetField.CURRENCY, "العملة", 90, "تطابق مع حقل العملة")

                norm in listOf("reference", "ref", "code", "voucher no", "receipt no", "المرجع", "رقم السند", "السند") ->
                    Quad(ImportTargetField.REFERENCE, "مرجع نصي", 89, "معرف نصي للمرجع (لا يُعامل كمبلغ مالي)")

                // Statistical value-based inference when header is unknown/custom/corrupt (e.g., col_1)
                looksLikePhoneColumn(allNonEmpty) -> {
                    fixes.add(
                        ImportAutoFix(
                            rowNumber = 0,
                            columnName = col,
                            issueTypeAr = "عنوان عمود غير معروف",
                            beforeValue = col,
                            afterValue = "رقم الهاتف",
                            fixReasonAr = "تم التعرف على عمود الهاتف آلياً من نمط الأرقام في الصفوف"
                        )
                    )
                    Quad(ImportTargetField.PHONE, "رقم هاتف (تحليل القيم)", 82, "تم الاستنتاج من تطابق أرقام الهواتف في العينات")
                }

                looksLikeDateColumn(allNonEmpty) ->
                    Quad(ImportTargetField.DATE, "تاريخ (تحليل القيم)", 79, "القيم تطابق صيغ التواريخ")

                looksLikeMoneyColumn(allNonEmpty) ->
                    Quad(ImportTargetField.DEBT_AMOUNT, "مبلغ مالي (تحليل القيم)", 75, "القيم تحتوي على مبالغ مالية")

                looksLikeStatusColumn(allNonEmpty) ->
                    Quad(ImportTargetField.STATUS, "حالة (تحليل القيم)", 76, "القيم تمثل حالات مثل مكتمل/معلق/متأخر")

                allNonEmpty.any { it.contains('/') || it.contains("ت/") } ->
                    Quad(ImportTargetField.REFERENCE, "مرجع نصي محتمل", 70, "القيم تحتوي على صيغ مراجع مثل ت/8000011")

                looksLikePersonNameColumn(allNonEmpty) && ImportTargetField.FULL_NAME !in assignedUniquePerson -> {
                    fixes.add(
                        ImportAutoFix(
                            rowNumber = 0,
                            columnName = col,
                            issueTypeAr = "تحديد اسم العميل تلقائياً",
                            beforeValue = col,
                            afterValue = "اسم العميل",
                            fixReasonAr = "تم تحديد العمود تلقائياً كاسم العميل من خلال تحليل النصوص"
                        )
                    )
                    Quad(ImportTargetField.FULL_NAME, "اسم العميل (تحليل تلقائي)", 78, "تم الاستنتاج من نصوص الأسماء في العمود")
                }

                else ->
                    Quad(ImportTargetField.IGNORE, "غير مصنف", 40, "عمود إضافي لا يحتاج استيراد")
            }

            // If Requirements or Smart Task Manager has TITLE and no FULL_NAME exists anywhere, TITLE may stay TITLE and act as fallback in execution
            if (suggestion.first == ImportTargetField.FULL_NAME) {
                if (ImportTargetField.FULL_NAME in assignedUniquePerson) {
                    suggestion = Quad(
                        ImportTargetField.NOTES,
                        "اسم ثانوي / ملاحظة",
                        65,
                        "تم تعيين اسم عميل أساسي مسبقاً، سيتم حفظ هذا العمود كملاحظة لمنع التعارض"
                    )
                } else {
                    assignedUniquePerson.add(ImportTargetField.FULL_NAME)
                }
            }

            if (profile != ImportSourceProfile.GENERAL_LEDGER && suggestion.first == ImportTargetField.TITLE) {
                suggestion = suggestion.copy(
                    fourth = "مستورد تلقائياً ضمن سجل ${profile.labelAr}"
                )
            }

            ColumnMappingSuggestion(
                originalColumn = col,
                detectedMeaningAr = suggestion.second,
                suggestedField = suggestion.first,
                confidence = suggestion.third,
                explanationAr = suggestion.fourth,
                sampleValues = samples,
                isApproved = suggestion.first != ImportTargetField.IGNORE
            )
        }
    }

    private fun detectAndFixColumnSwaps(
        mappings: List<ColumnMappingSuggestion>,
        rows: List<Map<String, String>>,
        fixes: MutableList<ImportAutoFix>
    ): List<ColumnMappingSuggestion> {
        if (rows.isEmpty()) return mappings
        val nameIdx = mappings.indexOfFirst { it.suggestedField == ImportTargetField.FULL_NAME }
        val phoneIdx = mappings.indexOfFirst { it.suggestedField == ImportTargetField.PHONE }
        if (nameIdx < 0 || phoneIdx < 0) return mappings

        val nameValues = rows.take(50).mapNotNull { it[mappings[nameIdx].originalColumn]?.takeIf { v -> v.isNotBlank() } }
        val phoneValues = rows.take(50).mapNotNull { it[mappings[phoneIdx].originalColumn]?.takeIf { v -> v.isNotBlank() } }

        val nameColLooksLikePhone = looksLikePhoneColumn(nameValues)
        val phoneColLooksLikeName = looksLikePersonNameColumn(phoneValues)

        if (nameColLooksLikePhone && phoneColLooksLikeName) {
            val mutable = mappings.toMutableList()
            val oldNameCol = mutable[nameIdx]
            val oldPhoneCol = mutable[phoneIdx]
            mutable[nameIdx] = oldNameCol.copy(
                suggestedField = ImportTargetField.PHONE,
                detectedMeaningAr = "رقم الهاتف (تم تصحيح تبديل العمود)",
                confidence = 91,
                explanationAr = "تم اكتشاف أرقام هواتف داخل عمود الاسم وإصلاح التبديل تلقائياً"
            )
            mutable[phoneIdx] = oldPhoneCol.copy(
                suggestedField = ImportTargetField.FULL_NAME,
                detectedMeaningAr = "اسم العميل (تم تصحيح تبديل العمود)",
                confidence = 91,
                explanationAr = "تم اكتشاف أسماء عملاء داخل عمود الهاتف وإصلاح التبديل تلقائياً"
            )
            fixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "${oldNameCol.originalColumn} ↔ ${oldPhoneCol.originalColumn}",
                    issueTypeAr = "تبديل بين عمودي الاسم والهاتف",
                    beforeValue = "${oldNameCol.originalColumn}=اسم",
                    afterValue = "تصحيح ذكي من محتوى القيم",
                    fixReasonAr = "تم اكتشاف تبديل القيم بين عمود الاسم والهاتف وعكسهما تلقائياً"
                )
            )
            return mutable
        }
        return mappings
    }

    fun autoFixPhoneValue(raw: String): String {
        val cleaned = Formatters.convertArabicDigitsToEnglish(raw)
            .replace(bidiAndZeroWidthRegex, "")
            .trim()
        // If there are Arabic/Latin letters (excluding phone prefixes/ext), it's not a valid phone
        if (cleaned.any { it in '\u0600'..'\u06FF' } || cleaned.count { it.isLetter() } >= 3) {
            return ""
        }
        var digits = cleaned.filter { it.isDigit() }
        if (digits.startsWith("00967") && digits.length > 9) {
            digits = digits.removePrefix("00967")
        } else if (digits.startsWith("967") && digits.length >= 12) {
            digits = digits.removePrefix("967")
        }
        return digits
    }

    /**
     * Parses amounts even if wrapped in Arabic-Indic digits, currency labels ("ر.ي", "SAR", "$"),
     * commas, or trailing dashes.
     */
    fun parseAutoCorrectedMoney(raw: String): Pair<Double, String?>? {
        val normalized = Formatters.convertArabicDigitsToEnglish(raw).trim()
        if (normalized.isBlank()) return null

        val detectedCurrency = when {
            normalized.contains("$") || normalized.contains("usd", ignoreCase = true) || normalized.contains("دولار") -> "دولار"
            normalized.contains("sar", ignoreCase = true) || normalized.contains("ر.س") || normalized.contains("سعودي") -> "ر.س"
            normalized.contains("ر.ي") || normalized.contains("yer", ignoreCase = true) || normalized.contains("ريال") -> "ريال"
            else -> null
        }

        // Convert accounting parenthesis format "(500)" -> "-500"
        val preSigned = if (normalized.startsWith("(") && normalized.endsWith(")")) {
            "-${normalized.substring(1, normalized.length - 1)}"
        } else normalized

        val numericOnly = preSigned
            .replace(",", "")
            .replace("،", "")
            .replace("٬", "")
            .replace(Regex("[^0-9.\\-]"), "")
            .trim()

        if (numericOnly.isBlank() || numericOnly == "-" || numericOnly == ".") return null
        val value = numericOnly.toDoubleOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return value to detectedCurrency
    }

    fun parseFlexibleDateToMillis(raw: String): Long? {
        val text = Formatters.convertArabicDigitsToEnglish(raw).trim()
        if (text.isBlank()) return null

        // Numeric unix epoch (seconds, millis, or microseconds) or Excel serial date
        val numeric = text.toDoubleOrNull()
        if (numeric != null) {
            return when {
                numeric in 25_000.0..65_000.0 -> {
                    // Excel serial date (days since 1899-12-30)
                    val baseCal = Calendar.getInstance().apply {
                        set(1899, Calendar.DECEMBER, 30, 12, 0, 0)
                        set(Calendar.MILLISECOND, 0)
                        add(Calendar.DAY_OF_YEAR, numeric.toInt())
                    }
                    baseCal.timeInMillis
                }
                numeric in 946_684_800.0..9_999_999_999.0 -> (numeric * 1000.0).toLong() // Unix seconds
                numeric in 1_000_000_000_000.0..99_999_999_999_999.0 -> numeric.toLong() // Unix millis
                numeric >= 100_000_000_000_000.0 -> (numeric / 1000.0).toLong() // Unix microseconds
                else -> null
            }
        }

        // Normalize ISO-8601 strings such as 2026-11-22T14:30:00.000Z or 2026-11-22T14:30:00+03:00
        val isoNormalized = if (text.contains('T')) {
            text.replace('T', ' ')
                .substringBefore('.')
                .substringBefore('Z')
                .substringBefore('+')
                .trim()
        } else {
            text
        }

        val patterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy/MM/dd HH:mm",
            "yyyy/MM/dd",
            "dd/MM/yyyy HH:mm",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "MM/dd/yyyy",
            "dd.MM.yyyy"
        )
        for (p in patterns) {
            val fmt = SimpleDateFormat(p, Locale.US).apply { isLenient = false }
            val parsed = runCatching { fmt.parse(isoNormalized)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun normalizeStatusLabel(raw: String): String {
        val norm = Formatters.normalizeName(raw)
        return when {
            norm in listOf("paid", "done", "completed", "complete", "settled", "true", "1", "مسدد", "مدفوع", "مكتمل", "منجز", "تم السداد", "تم") -> "PAID"
            norm in listOf("overdue", "late", "expired", "delayed", "متاخر", "منتهي") -> "OVERDUE"
            norm in listOf("partial", "part", "جزئي", "سداد جزئي") -> "PARTIAL"
            else -> "PENDING"
        }
    }

    private fun looksLikePhoneColumn(values: List<String>): Boolean {
        if (values.isEmpty()) return false
        val matches = values.count { v ->
            val digits = Formatters.normalizePhone(v)
            val noLetters = !v.any { it in '\u0600'..'\u06FF' }
            noLetters && digits.length in 8..14 && !v.contains('.')
        }
        return matches * 100 / values.size >= 60
    }

    private fun looksLikeDateColumn(values: List<String>): Boolean {
        if (values.isEmpty()) return false
        val matches = values.count { parseFlexibleDateToMillis(it) != null && (it.contains('-') || it.contains('/') || it.contains('.') || (it.toDoubleOrNull()?.let { d -> d > 1_000_000_000.0 } == true)) }
        return matches * 100 / values.size >= 60
    }

    private fun looksLikeMoneyColumn(values: List<String>): Boolean {
        if (values.isEmpty()) return false
        val matches = values.count { v ->
            val parsed = parseAutoCorrectedMoney(v)?.first
            parsed != null && abs(parsed) < 1_000_000_000.0 && Formatters.normalizePhone(v).length < 8
        }
        return matches * 100 / values.size >= 60
    }

    private fun looksLikeEntrySideColumn(values: List<String>): Boolean {
        if (values.isEmpty()) return false
        val knownSides = setOf(
            "dr", "cr", "d", "c", "debit", "credit", "madin", "daen",
            "مدين", "دائن", "عليه", "له", "دين", "سداد", "دفعه", "قبض", "صرف", "given", "got", "you gave", "you got"
        )
        val matches = values.count { Formatters.normalizeName(it) in knownSides }
        return matches * 100 / values.size >= 60
    }

    fun isCreditSideLabel(raw: String): Boolean {
        val norm = Formatters.normalizeName(raw)
        return norm in setOf(
            "cr", "c", "credit", "pay", "payment", "receipt", "deposit", "daen", "got", "you got",
            "دائن", "له", "سداد", "دفعه", "قبض", "استلام", "مقبوض", "واصل", "credit_adjustment"
        )
    }

    private fun looksLikeStatusColumn(values: List<String>): Boolean {
        if (values.isEmpty()) return false
        val known = setOf("paid", "pending", "overdue", "partial", "done", "completed", "open", "closed", "مسدد", "مكتمل", "معلق", "متاخر", "جزئي", "قيد التنفيذ")
        val matches = values.count { Formatters.normalizeName(it) in known }
        return matches * 100 / values.size >= 50
    }

    private fun looksLikePersonNameColumn(values: List<String>): Boolean {
        if (values.isEmpty()) return false
        val matches = values.count { v ->
            val trimmed = v.trim()
            trimmed.length >= 2 &&
                trimmed.any { it.isLetter() } &&
                trimmed.count { it.isDigit() } <= 2 &&
                parseFlexibleDateToMillis(trimmed) == null
        }
        return matches * 100 / values.size >= 60
    }

    private fun inferDominantValueTypeAr(values: List<String>, field: ImportTargetField): String {
        if (values.isEmpty()) return "عمود فارغ"
        return when {
            looksLikePhoneColumn(values) -> "أرقام هواتف"
            looksLikeDateColumn(values) -> "تواريخ / أوقات"
            looksLikeMoneyColumn(values) -> "قيم مالية"
            looksLikeStatusColumn(values) -> "حالات (${field.labelAr})"
            looksLikePersonNameColumn(values) -> "نصوص / أسماء"
            else -> field.labelAr
        }
    }

    private fun recordRowFix(
        fixes: MutableList<ImportAutoFix>,
        colFixCounts: MutableMap<String, Int>,
        rowNumber: Int,
        columnName: String,
        issueTypeAr: String,
        beforeValue: String,
        afterValue: String,
        fixReasonAr: String
    ) {
        colFixCounts[columnName] = (colFixCounts[columnName] ?: 0) + 1
        if (fixes.size < 120) {
            fixes.add(
                ImportAutoFix(
                    rowNumber = rowNumber,
                    columnName = columnName,
                    issueTypeAr = issueTypeAr,
                    beforeValue = beforeValue,
                    afterValue = afterValue,
                    fixReasonAr = fixReasonAr
                )
            )
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
