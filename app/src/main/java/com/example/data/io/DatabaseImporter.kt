package com.example.data.io

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Xml
import androidx.room.withTransaction
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.ImportHistoryEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.Formatters
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

enum class ImportTargetField(val labelAr: String) {
    FULL_NAME("اسم العميل"),
    PHONE("رقم الهاتف"),
    ALT_PHONE("هاتف بديل"),
    ACCOUNT_NUMBER("رقم الحساب"),
    ADDRESS("العنوان"),
    TITLE("عنوان المهمة / القيد"),
    NOTES("ملاحظات"),
    DEBT_AMOUNT("مبلغ دين / مدين"),
    PAYMENT_AMOUNT("مبلغ سداد / دائن"),
    ENTRY_SIDE("جهة القيد (مدين/دائن)"),
    OPENING_BALANCE("رصيد افتتاحي (من عمود الرصيد)"),
    CURRENCY("العملة"),
    DATE("التاريخ"),
    DUE_DATE("تاريخ الاستحقاق"),
    STATUS("الحالة"),
    REFERENCE("مرجع / سند"),
    IGNORE("تجاهل العمود")
}

data class ColumnMappingSuggestion(
    val originalColumn: String,
    val detectedMeaningAr: String,
    val suggestedField: ImportTargetField,
    val confidence: Int,
    val explanationAr: String,
    val sampleValues: List<String>,
    val isApproved: Boolean = true
)

data class SqliteTableInspection(
    val tableName: String,
    val columns: List<String>,
    val foreignKeys: List<String>,
    val rowCount: Int,
    val suggestedRole: String
)

data class InspectedImportSource(
    val fileName: String,
    val fileFormat: String,
    val integrityStatus: String,
    val tables: List<SqliteTableInspection>,
    val selectedTable: String,
    val headers: List<String>,
    val rows: List<Map<String, String>>,
    val mappings: List<ColumnMappingSuggestion>,
    val warnings: List<String>,
    val detectedSourceProfile: ImportSourceProfile = ImportSourceProfile.GENERAL_LEDGER,
    val autoFixes: List<ImportAutoFix> = emptyList(),
    val columnInsights: List<ColumnDeepInsight> = emptyList()
)

data class ImportExecutionResult(
    val importedCustomers: Int,
    val importedTransactions: Int,
    val skippedDuplicates: Int,
    val summary: String,
    val fixedErrorsCount: Int = 0,
    val importedDebtsCount: Int = 0,
    val fixBreakdown: List<String> = emptyList(),
    val detectedSourceProfile: ImportSourceProfile = ImportSourceProfile.GENERAL_LEDGER
)

class DatabaseImporter(private val db: SmartDebtDatabase) {

    fun inspectUri(context: Context, uri: Uri, displayName: String): Result<InspectedImportSource> = runCatching {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val inputBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("تعذر فتح الملف المحدد")

        inspectBytes(context.cacheDir, inputBytes, displayName, ext)
    }

    fun inspectBytes(
        cacheDir: File,
        bytes: ByteArray,
        fileName: String,
        ext: String,
        inheritedFixes: List<ImportAutoFix> = emptyList()
    ): InspectedImportSource {
        val headerStr = bytes.take(15).toByteArray().toString(Charsets.US_ASCII)
        val isSqliteMagic = headerStr.startsWith("SQLite format 3")
        val isZipMagic = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()

        // Handle Ledger Pro / Smart Accounts Manager compressed backup archives (.zip/.bak/.sam/.lpdb or .db containing PK zip)
        if (!isSqliteMagic && ext != "xlsx" && (isZipMagic || ext in listOf("zip", "bak", "sam", "lpdb"))) {
            val extracted = extractBestImportEntryFromZip(bytes)
            if (extracted != null) {
                val (innerName, innerBytes) = extracted
                val innerExt = innerName.substringAfterLast('.', "").lowercase()
                val zipFix = ImportAutoFix(
                    rowNumber = 0,
                    columnName = "الأرشيف المضغوط",
                    issueTypeAr = "نسخة مضغوطة (Ledger Pro / Smart Accounts)",
                    beforeValue = fileName,
                    afterValue = innerName,
                    fixReasonAr = "تم فك ضغط ملف النسخة واستخراج قاعدة البيانات الداخلية ($innerName) تلقائياً"
                )
                return inspectBytes(
                    cacheDir = cacheDir,
                    bytes = innerBytes,
                    fileName = innerName,
                    ext = innerExt,
                    inheritedFixes = inheritedFixes + zipFix
                )
            }
        }

        return when {
            ext in listOf("db", "sqlite", "sqlite3", "lpdb", "sam") || isSqliteMagic ->
                inspectSqliteBytes(
                    cacheDir = cacheDir,
                    bytes = bytes,
                    fileName = fileName,
                    format = if (ext.isBlank()) "SQLITE" else ext.uppercase(),
                    inheritedFixes = inheritedFixes
                )

            ext == "csv" || ext == "tsv" -> {
                val (decoded, encodingFixes) = ImportAutoFixer.decodeBytesWithArabicAutoRepair(bytes)
                inspectTabularRows(
                    fileName = fileName,
                    fileFormat = ext.uppercase(),
                    rowsTuple = parseCsv(decoded),
                    initialFixes = inheritedFixes + encodingFixes
                )
            }

            ext == "json" -> {
                val (decoded, encodingFixes) = ImportAutoFixer.decodeBytesWithArabicAutoRepair(bytes)
                inspectJson(fileName, decoded, inheritedFixes + encodingFixes)
            }

            ext == "xlsx" -> inspectTabularRows(
                fileName = fileName,
                fileFormat = "XLSX",
                rowsTuple = parseXlsx(ByteArrayInputStream(bytes)),
                initialFixes = inheritedFixes
            )

            ext == "xls" -> inspectXlsBytes(fileName, bytes, inheritedFixes)

            ext == "pdf" -> inspectPdfBytes(fileName, bytes, inheritedFixes)

            else -> {
                val (decoded, encodingFixes) = ImportAutoFixer.decodeBytesWithArabicAutoRepair(bytes)
                val trimmed = decoded.trimStart()
                if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("```json")) {
                    inspectJson(fileName, decoded, inheritedFixes + encodingFixes)
                } else {
                    inspectTabularRows(
                        fileName = fileName,
                        fileFormat = ext.uppercase().ifBlank { "CSV" },
                        rowsTuple = parseCsv(decoded),
                        initialFixes = inheritedFixes + encodingFixes
                    )
                }
            }
        }
    }

    private fun extractBestImportEntryFromZip(bytes: ByteArray): Pair<String, ByteArray>? {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && !entry.name.startsWith("__MACOSX")) {
                        val content = zip.readBytes()
                        if (content.isNotEmpty()) {
                            entries.add(entry.name.substringAfterLast('/') to content)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        if (entries.isEmpty()) return null
        val priorityOrder = listOf("db", "sqlite", "sqlite3", "lpdb", "sam", "json", "csv", "xlsx")
        return entries.firstOrNull { (name, _) ->
            name.substringAfterLast('.', "").lowercase() in priorityOrder.take(5)
        } ?: entries.firstOrNull { (_, b) ->
            b.take(15).toByteArray().toString(Charsets.US_ASCII).startsWith("SQLite format 3")
        } ?: entries.minByOrNull { (name, _) ->
            val idx = priorityOrder.indexOf(name.substringAfterLast('.', "").lowercase())
            if (idx >= 0) idx else 999
        }
    }

    private fun inspectSqliteBytes(
        cacheDir: File,
        bytes: ByteArray,
        fileName: String,
        format: String,
        inheritedFixes: List<ImportAutoFix> = emptyList()
    ): InspectedImportSource {
        val tempFile = File(cacheDir, "readonly_import_${System.currentTimeMillis()}.db")
        val sqliteFixes = inheritedFixes.toMutableList()
        val patchedBytes = bytes.copyOf()
        // If Ledger Pro / Smart Accounts Manager SQLite header declares WAL (bytes 18..19 == 2),
        // convert in-memory header to legacy journal mode (1) so standalone .db opens without missing -wal sidecar
        if (patchedBytes.size >= 20 && patchedBytes[18] == 2.toByte() && patchedBytes[19] == 2.toByte()) {
            patchedBytes[18] = 1.toByte()
            patchedBytes[19] = 1.toByte()
            sqliteFixes.add(
                ImportAutoFix(
                    rowNumber = 0,
                    columnName = "رأس SQLite",
                    issueTypeAr = "وضع WAL بدون ملف مرافق (-wal)",
                    beforeValue = "Journal Mode = WAL (2)",
                    afterValue = "Legacy Read-Safe (1)",
                    fixReasonAr = "تم إصلاح رأس قاعدة البيانات تلقائياً لفتح ملف Ledger Pro بدون أخطاء القفل"
                )
            )
        }

        try {
            tempFile.writeBytes(patchedBytes)
            val sqlite = try {
                SQLiteDatabase.openDatabase(
                    tempFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
            } catch (_: Exception) {
                SQLiteDatabase.openDatabase(
                    tempFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                )
            }
            try {
                var integrity = "غير معروف"
                runCatching {
                    sqlite.rawQuery("PRAGMA integrity_check", null).use { c ->
                        if (c.moveToFirst()) integrity = c.getString(0)
                    }
                }

                val tableNames = mutableListOf<String>()
                sqlite.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' AND name NOT LIKE 'room_%'",
                    null
                ).use { c ->
                    while (c.moveToNext()) tableNames.add(c.getString(0))
                }
                require(tableNames.isNotEmpty()) { "قاعدة البيانات لا تحتوي على جداول قابلة للاستيراد" }

                val tableInspections = tableNames.map { tbl ->
                    val cols = mutableListOf<String>()
                    sqlite.rawQuery("PRAGMA table_info(\"$tbl\")", null).use { c ->
                        val nameIdx = c.getColumnIndex("name")
                        while (c.moveToNext()) {
                            if (nameIdx >= 0) cols.add(c.getString(nameIdx))
                        }
                    }
                    val fks = mutableListOf<String>()
                    runCatching {
                        sqlite.rawQuery("PRAGMA foreign_key_list(\"$tbl\")", null).use { c ->
                            val tblIdx = c.getColumnIndex("table")
                            val fromIdx = c.getColumnIndex("from")
                            while (c.moveToNext()) {
                                if (tblIdx >= 0 && fromIdx >= 0) fks.add("${c.getString(fromIdx)} -> ${c.getString(tblIdx)}")
                            }
                        }
                    }
                    var count = 0
                    runCatching {
                        sqlite.rawQuery("SELECT COUNT(*) FROM \"$tbl\"", null).use { c ->
                            if (c.moveToFirst()) count = c.getInt(0)
                        }
                    }
                    SqliteTableInspection(
                        tableName = tbl,
                        columns = cols,
                        foreignKeys = fks,
                        rowCount = count,
                        suggestedRole = detectTableRole(tbl, cols)
                    )
                }

                // Prefer Ledger/Transactions, Requirements, Tasks, Debts, then Customers/Accounts
                val primaryTable = tableInspections.firstOrNull {
                    it.rowCount > 0 && (
                        it.suggestedRole.contains("دفتر") ||
                            it.suggestedRole.contains("قيود") ||
                            it.suggestedRole.contains("معاملات") ||
                            it.suggestedRole.contains("متطلبات") ||
                            it.suggestedRole.contains("مهام") ||
                            it.suggestedRole.contains("ديون")
                        )
                } ?: tableInspections.firstOrNull {
                    it.rowCount > 0 && it.suggestedRole.contains("عملاء")
                } ?: tableInspections.maxByOrNull { it.rowCount } ?: tableInspections.first()

                val rawRows = readSqliteTableRows(sqlite, primaryTable.tableName, primaryTable.columns)
                val (enrichedCols, enrichedRows, joinFixes) = enrichRelationalRowsFromParentTables(
                    sqlite = sqlite,
                    tableInspections = tableInspections,
                    primaryTable = primaryTable,
                    rawRows = rawRows
                )

                val analyzed = ImportAutoFixer.analyzeAndAutoFixTable(
                    rawHeaders = enrichedCols,
                    rawRows = enrichedRows,
                    tableNames = tableNames,
                    fileName = fileName,
                    initialFixes = sqliteFixes + joinFixes
                )

                val extraWarnings = buildList {
                    if (integrity != "ok") add("تحذير سلامة قاعدة البيانات: $integrity (تم التحويل التلقائي لوضع القراءة الآمن)")
                    if (tableInspections.size > 1) add("تحتوي قاعدة البيانات على ${tableInspections.size} جداول؛ تم ربط العلاقات والتحليل تلقائياً")
                    addAll(analyzed.warnings)
                }

                return InspectedImportSource(
                    fileName = fileName,
                    fileFormat = format,
                    integrityStatus = integrity,
                    tables = tableInspections,
                    selectedTable = primaryTable.tableName,
                    headers = analyzed.headers,
                    rows = analyzed.rows,
                    mappings = analyzed.mappings,
                    warnings = extraWarnings,
                    detectedSourceProfile = analyzed.profile,
                    autoFixes = analyzed.autoFixes,
                    columnInsights = analyzed.insights
                )
            } finally {
                sqlite.close()
            }
        } finally {
            tempFile.delete()
        }
    }

    private fun enrichRelationalRowsFromParentTables(
        sqlite: SQLiteDatabase,
        tableInspections: List<SqliteTableInspection>,
        primaryTable: SqliteTableInspection,
        rawRows: List<Map<String, String>>
    ): Triple<List<String>, List<Map<String, String>>, List<ImportAutoFix>> {
        if (rawRows.isEmpty() || tableInspections.size <= 1) {
            return Triple(primaryTable.columns, rawRows, emptyList())
        }
        val knownFkNames = setOf(
            "account_id", "acc_id", "party_id", "ledger_id", "cust_id", "customer_id", "client_id",
            "assignee_id", "requester_id", "user_id", "member_id", "person_id", "contact_id",
            "account_no", "party_code", "رقم_الحساب", "كود_الحساب"
        )
        val fkFromPragma = primaryTable.foreignKeys.firstOrNull()?.substringBefore(" -> ")?.trim()
        val fkCol = fkFromPragma ?: primaryTable.columns.firstOrNull { it.lowercase() in knownFkNames }
            ?: return Triple(primaryTable.columns, rawRows, emptyList())

        val referencedTableName = primaryTable.foreignKeys.firstOrNull()?.substringAfter(" -> ")?.trim()
        val parentTable = (referencedTableName?.let { rName ->
            tableInspections.firstOrNull { it.tableName.equals(rName, ignoreCase = true) }
        } ?: tableInspections.firstOrNull { tbl ->
            tbl.tableName != primaryTable.tableName &&
                tbl.rowCount > 0 &&
                tbl.columns.any {
                    val l = it.lowercase()
                    l in listOf("id", "_id", "account_id", "acc_id", "party_id", "cust_id", "uid", "code", "account_number")
                } &&
                tbl.columns.any {
                    val l = it.lowercase()
                    l.contains("name") || l.contains("party") || l.contains("title") || l.contains("الاسم") || l.contains("اسم")
                }
        }) ?: return Triple(primaryTable.columns, rawRows, emptyList())

        val parentRows = readSqliteTableRows(sqlite, parentTable.tableName, parentTable.columns)
        val idCol = parentTable.columns.firstOrNull {
            val l = it.lowercase()
            l in listOf("id", "_id", "account_id", "acc_id", "party_id", "cust_id", "uid", "code", "account_number")
        } ?: return Triple(primaryTable.columns, rawRows, emptyList())

        val parentNameCol = parentTable.columns.firstOrNull {
            val l = it.lowercase()
            l.contains("name") || l.contains("الاسم") || l.contains("اسم") || l == "party" || l == "account"
        }
        val parentPhoneCol = parentTable.columns.firstOrNull {
            val l = it.lowercase()
            l.contains("phone") || l.contains("mobile") || l.contains("tel") || l.contains("هاتف") || l.contains("جوال")
        }
        val parentOpeningCol = parentTable.columns.firstOrNull {
            val l = it.lowercase()
            l.contains("opening") || l == "open_balance" || l.contains("افتتاح")
        }
        val parentAddressCol = parentTable.columns.firstOrNull {
            val l = it.lowercase()
            l.contains("address") || l.contains("location") || l.contains("عنوان")
        }

        val parentById = parentRows.associateBy { it[idCol].orEmpty().trim() }

        val outHeaders = primaryTable.columns.toMutableList()
        val addNameHeader = parentNameCol != null && primaryTable.columns.none { it.lowercase().contains("name") || it.contains("الاسم") }
        val addPhoneHeader = parentPhoneCol != null && primaryTable.columns.none { it.lowercase().contains("phone") || it.contains("mobile") || it.contains("هاتف") }
        val addAddrHeader = parentAddressCol != null && primaryTable.columns.none { it.lowercase().contains("address") || it.contains("عنوان") }
        if (addNameHeader) outHeaders.add("customer_name")
        if (addPhoneHeader) outHeaders.add("phone")
        if (addAddrHeader) outHeaders.add("address")

        var joinedCount = 0
        val referencedIds = mutableSetOf<String>()
        val outRows = rawRows.map { row ->
            val m = row.toMutableMap()
            val refId = row[fkCol].orEmpty().trim()
            if (refId.isNotBlank()) referencedIds.add(refId)
            val parent = parentById[refId]
            if (parent != null) {
                if (addNameHeader && parentNameCol != null) {
                    m["customer_name"] = parent[parentNameCol].orEmpty()
                }
                if (addPhoneHeader && parentPhoneCol != null) {
                    m["phone"] = parent[parentPhoneCol].orEmpty()
                }
                if (addAddrHeader && parentAddressCol != null) {
                    m["address"] = parent[parentAddressCol].orEmpty()
                }
                joinedCount++
            }
            m
        }.toMutableList()

        // Preserve any Ledger Pro / Smart Accounts Manager accounts that have zero ledger entries yet or opening balance
        var addedStandaloneAccounts = 0
        val unreferencedParents = parentRows.filter { p ->
            val pid = p[idCol].orEmpty().trim()
            pid.isNotBlank() && pid !in referencedIds
        }
        if (unreferencedParents.isNotEmpty() || (parentOpeningCol != null && !outHeaders.contains("opening_balance"))) {
            if (parentOpeningCol != null && !outHeaders.contains("opening_balance")) {
                outHeaders.add("opening_balance")
            }
            parentRows.forEach { p ->
                val pid = p[idCol].orEmpty().trim()
                val openingVal = parentOpeningCol?.let { ImportAutoFixer.parseAutoCorrectedMoney(p[it].orEmpty())?.first } ?: 0.0
                if (pid !in referencedIds || (openingVal != 0.0)) {
                    val synthetic = linkedMapOf<String, String>()
                    outHeaders.forEach { synthetic[it] = "" }
                    if (parentNameCol != null) {
                        if (addNameHeader) synthetic["customer_name"] = p[parentNameCol].orEmpty()
                        else {
                            val targetNameKey = outHeaders.firstOrNull { it.lowercase().contains("name") || it.contains("الاسم") } ?: "customer_name"
                            synthetic[targetNameKey] = p[parentNameCol].orEmpty()
                        }
                    }
                    if (parentPhoneCol != null) {
                        if (addPhoneHeader) synthetic["phone"] = p[parentPhoneCol].orEmpty()
                        else {
                            val targetPhoneKey = outHeaders.firstOrNull { it.lowercase().contains("phone") || it.contains("هاتف") } ?: "phone"
                            synthetic[targetPhoneKey] = p[parentPhoneCol].orEmpty()
                        }
                    }
                    if (parentAddressCol != null && addAddrHeader) {
                        synthetic["address"] = p[parentAddressCol].orEmpty()
                    }
                    if (parentOpeningCol != null && openingVal != 0.0) {
                        synthetic["opening_balance"] = Formatters.formatPlainNumber(openingVal)
                    }
                    if (pid !in referencedIds || openingVal != 0.0) {
                        outRows.add(synthetic)
                        addedStandaloneAccounts++
                    }
                }
            }
        }

        val fixes = buildList {
            if (joinedCount > 0) {
                add(
                    ImportAutoFix(
                        rowNumber = 0,
                        columnName = "${primaryTable.tableName}.$fkCol",
                        issueTypeAr = "ربط جداول تلقائي ($fkCol)",
                        beforeValue = "معرّفات رقمية فقط",
                        afterValue = "دمج $joinedCount سجل من ${parentTable.tableName}",
                        fixReasonAr = "تم ربط جدول ${primaryTable.tableName} مع جدول ${parentTable.tableName} لاسترجاع الأسماء والهواتف تلقائياً"
                    )
                )
            }
            if (addedStandaloneAccounts > 0) {
                add(
                    ImportAutoFix(
                        rowNumber = 0,
                        columnName = parentTable.tableName,
                        issueTypeAr = "تضمين الحسابات والأرصدة الافتتاحية",
                        beforeValue = "حسابات منفصلة",
                        afterValue = "+$addedStandaloneAccounts سجل حساب",
                        fixReasonAr = "تم استيراد الحسابات غير المرتبطة بحركات والأرصدة الافتتاحية من جدول ${parentTable.tableName} بدون فقد"
                    )
                )
            }
        }

        return Triple(outHeaders, outRows, fixes)
    }

    fun readSpecificSqliteTable(
        context: Context,
        uri: Uri,
        existing: InspectedImportSource,
        tableName: String
    ): Result<InspectedImportSource> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("تعذر إعادة قراءة قاعدة البيانات")
        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val dbBytes = if (isZip) extractBestImportEntryFromZip(bytes)?.second ?: bytes else bytes
        val patchedBytes = dbBytes.copyOf()
        if (patchedBytes.size >= 20 && patchedBytes[18] == 2.toByte() && patchedBytes[19] == 2.toByte()) {
            patchedBytes[18] = 1.toByte()
            patchedBytes[19] = 1.toByte()
        }
        val tempFile = File(context.cacheDir, "readonly_import_tbl_${System.currentTimeMillis()}.db")
        try {
            tempFile.writeBytes(patchedBytes)
            val sqlite = SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            try {
                val tblInfo = existing.tables.first { it.tableName == tableName }
                val rows = readSqliteTableRows(sqlite, tableName, tblInfo.columns)
                val (enrichedCols, enrichedRows, joinFixes) = enrichRelationalRowsFromParentTables(
                    sqlite = sqlite,
                    tableInspections = existing.tables,
                    primaryTable = tblInfo,
                    rawRows = rows
                )
                val analyzed = ImportAutoFixer.analyzeAndAutoFixTable(
                    rawHeaders = enrichedCols,
                    rawRows = enrichedRows,
                    tableNames = existing.tables.map { it.tableName },
                    fileName = existing.fileName,
                    initialFixes = joinFixes
                )
                existing.copy(
                    selectedTable = tableName,
                    headers = analyzed.headers,
                    rows = analyzed.rows,
                    mappings = analyzed.mappings,
                    warnings = analyzed.warnings,
                    detectedSourceProfile = analyzed.profile,
                    autoFixes = analyzed.autoFixes,
                    columnInsights = analyzed.insights
                )
            } finally {
                sqlite.close()
            }
        } finally {
            tempFile.delete()
        }
    }

    private fun readSqliteTableRows(
        sqlite: SQLiteDatabase,
        tableName: String,
        columns: List<String>
    ): List<Map<String, String>> {
        val list = mutableListOf<Map<String, String>>()
        sqlite.rawQuery("SELECT * FROM \"$tableName\" LIMIT 2500", null).use { c ->
            while (c.moveToNext()) {
                val map = linkedMapOf<String, String>()
                columns.forEachIndexed { idx, col ->
                    val value = runCatching {
                        when (c.getType(idx)) {
                            android.database.Cursor.FIELD_TYPE_NULL -> ""
                            android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(idx).toString()
                            android.database.Cursor.FIELD_TYPE_FLOAT -> Formatters.formatPlainNumber(c.getDouble(idx))
                            android.database.Cursor.FIELD_TYPE_STRING -> c.getString(idx).orEmpty()
                            android.database.Cursor.FIELD_TYPE_BLOB -> {
                                val blob = c.getBlob(idx)
                                val decoded = blob?.toString(Charsets.UTF_8).orEmpty()
                                if (decoded.isNotBlank() && decoded.none { it.code in 0..31 && it != '\n' && it != '\r' }) decoded else ""
                            }
                            else -> ""
                        }
                    }.getOrDefault("")
                    map[col] = value
                }
                list.add(map)
            }
        }
        return list
    }

    private fun detectTableRole(tableName: String, columns: List<String>): String {
        val t = tableName.lowercase()
        val colsJoined = columns.joinToString(" ").lowercase()
        return when {
            t.contains("ledger") || t.contains("voucher") || t.contains("journal") || t.contains("cashbook") || t.contains("دفتر") || t.contains("قيود") ->
                "جدول دفتر الأستاذ والقيود (Ledger Pro)"
            t.contains("req") || t.contains("متطلب") -> "جدول المتطلبات والطلبات"
            t.contains("task") || t.contains("مهام") -> "جدول المهام الذكية"
            t.contains("account") || t.contains("party") || t.contains("parties") || t.contains("customer") || t.contains("client") || t.contains("assignee") || t.contains("عملا") || t.contains("حساب") || colsJoined.contains("phone") ->
                "جدول العملاء / الحسابات"
            t.contains("debt") || t.contains("loan") || t.contains("ديون") -> "جدول الديون"
            t.contains("pay") || t.contains("سداد") || t.contains("receipt") -> "جدول المدفوعات"
            t.contains("trans") || t.contains("حرك") -> "جدول المعاملات"
            else -> "جدول بيانات عام"
        }
    }

    private fun inspectJson(
        fileName: String,
        raw: String,
        initialFixes: List<ImportAutoFix> = emptyList()
    ): InspectedImportSource {
        val (repairedJson, jsonFixes) = ImportAutoFixer.repairMalformedJsonText(raw)
        val parsed = Json.parseToJsonElement(repairedJson)
        val tableNames = mutableListOf<String>()
        val jsonRows: List<JsonObject> = when (parsed) {
            is JsonArray -> parsed.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            is JsonObject -> {
                tableNames.addAll(parsed.keys)
                val preferredKeys = listOf(
                    "ledger", "ledger_entries", "vouchers", "accounts", "parties",
                    "requirements", "tasks", "debts", "customers", "clients", "records", "items", "data", "rows", "payments"
                )
                val arr = preferredKeys.firstNotNullOfOrNull { parsed[it] as? JsonArray }
                    ?: parsed.values.firstOrNull { it is JsonArray } as? JsonArray
                arr?.mapNotNull { runCatching { it.jsonObject }.getOrNull() } ?: listOf(parsed)
            }
            else -> emptyList()
        }
        val headers = jsonRows.flatMap { it.keys }.distinct()
        val rows = jsonRows.map { obj ->
            headers.associateWith { key ->
                val v = obj[key]
                if (v is JsonPrimitive) v.content else v?.toString().orEmpty()
            }
        }
        return inspectTabularRows(
            fileName = fileName,
            fileFormat = "JSON",
            rowsTuple = headers to rows,
            tableNames = tableNames,
            initialFixes = initialFixes + jsonFixes
        )
    }

    private fun inspectXlsBytes(
        fileName: String,
        bytes: ByteArray,
        initialFixes: List<ImportAutoFix> = emptyList()
    ): InspectedImportSource {
        val (decoded, encodingFixes) = ImportAutoFixer.decodeBytesWithArabicAutoRepair(bytes)
        val trimmed = decoded.trimStart()
        if (trimmed.startsWith("<html", ignoreCase = true) || trimmed.contains("<table", ignoreCase = true)) {
            val rows = parseHtmlTable(decoded)
            if (rows.second.isNotEmpty()) {
                return inspectTabularRows(fileName, "XLS", rows, initialFixes = initialFixes + encodingFixes)
            }
        }
        if (trimmed.contains("\t") || trimmed.contains(",") || trimmed.contains(";")) {
            return inspectTabularRows(fileName, "XLS", parseCsv(decoded), initialFixes = initialFixes + encodingFixes)
        }
        throw IllegalArgumentException(
            "ملف XLS الثنائي القديم غير مدعوم مباشرة؛ يرجى حفظه بصيغة XLSX أو CSV من Excel وإعادة الاستيراد."
        )
    }

    private fun inspectPdfBytes(
        fileName: String,
        bytes: ByteArray,
        initialFixes: List<ImportAutoFix> = emptyList()
    ): InspectedImportSource {
        val extractedText = extractTextFromPdf(bytes)
        val lines = extractedText.lines().map { it.trim() }.filter { it.isNotBlank() }
        require(lines.isNotEmpty()) {
            "لم يتم العثور على نص قابل للاستخراج داخل PDF (قد يكون ملفاً ممسوحاً ضوئياً كصورة)."
        }
        val delimiter = when {
            lines.any { it.contains('\t') } -> '\t'
            lines.any { it.contains(',') } -> ','
            lines.any { it.contains('|') } -> '|'
            else -> ' '
        }
        val table = lines.map { line ->
            if (delimiter == ' ') line.split(Regex("\\s{2,}")).map { it.trim() }
            else line.split(delimiter).map { it.trim() }
        }.filter { it.size >= 2 }

        val headers = if (table.isNotEmpty()) table.first() else listOf("العمود 1")
        val dataRows = if (table.size > 1) {
            table.drop(1).map { r ->
                headers.indices.associate { idx -> headers[idx] to r.getOrElse(idx) { "" } }
            }
        } else emptyList()

        return inspectTabularRows(fileName, "PDF", headers to dataRows, initialFixes = initialFixes)
    }

    private fun extractTextFromPdf(bytes: ByteArray): String {
        val sb = StringBuilder()
        val latin = bytes.toString(Charsets.ISO_8859_1)
        var idx = 0
        while (true) {
            val streamStart = latin.indexOf("stream", idx)
            if (streamStart < 0) break
            var contentStart = streamStart + 6
            if (contentStart < latin.length && latin[contentStart] == '\r') contentStart++
            if (contentStart < latin.length && latin[contentStart] == '\n') contentStart++
            val streamEnd = latin.indexOf("endstream", contentStart)
            if (streamEnd < 0) break
            val slice = bytes.copyOfRange(contentStart, streamEnd)
            val decoded = runCatching {
                InflaterInputStream(ByteArrayInputStream(slice)).readBytes().toString(Charsets.UTF_8)
            }.getOrElse { slice.toString(Charsets.UTF_8) }

            val parenMatches = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)").findAll(decoded)
            for (m in parenMatches) {
                val txt = m.groupValues[1]
                    .replace("\\n", "\n")
                    .replace("\\r", "")
                    .replace("\\(", "(")
                    .replace("\\)", ")")
                if (txt.isNotBlank()) sb.append(txt).append(" ")
            }
            if (decoded.contains("ET")) sb.append('\n')
            idx = streamEnd + 9
        }
        if (sb.isBlank()) {
            Regex("\\(([^()]{2,})\\)").findAll(latin).forEach { m -> sb.appendLine(m.groupValues[1]) }
        }
        return sb.toString()
    }

    private fun parseHtmlTable(html: String): Pair<List<String>, List<Map<String, String>>> {
        val rowMatches = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(html)
        val matrix = rowMatches.map { r ->
            Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .findAll(r.groupValues[1])
                .map { c -> c.groupValues[1].replace(Regex("<[^>]+>"), "").trim() }
                .toList()
        }.filter { it.isNotEmpty() }.toList()
        if (matrix.isEmpty()) return emptyList<String>() to emptyList()
        val headers = matrix.first()
        val rows = matrix.drop(1).map { r ->
            headers.indices.associate { idx -> headers[idx] to r.getOrElse(idx) { "" } }
        }
        return headers to rows
    }

    fun parseCsv(rawText: String): Pair<List<String>, List<Map<String, String>>> {
        val text = rawText.removePrefix("\uFEFF")
        val rawLines = text.lines().filter { it.isNotBlank() }
        if (rawLines.isEmpty()) return emptyList<String>() to emptyList()

        // Detect delimiter across sample lines
        val candidates = listOf(',', ';', '\t', '|')
        val sampleBlock = rawLines.take(8)
        val delimiter = candidates.maxByOrNull { delim ->
            val counts = sampleBlock.map { l -> l.count { it == delim } }
            val max = counts.maxOrNull() ?: 0
            if (max == 0) 0 else counts.sum()
        } ?: ','

        fun splitLine(line: String): List<String> {
            val out = mutableListOf<String>()
            val cur = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            cur.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == delimiter && !inQuotes -> {
                        out.add(cur.toString().trim())
                        cur.clear()
                    }
                    else -> cur.append(ch)
                }
                i++
            }
            out.add(cur.toString().trim())
            return out
        }

        // Skip leading report title rows that only have 1 non-empty cell when subsequent lines have >= 2 cells
        val headerIdx = rawLines.indexOfFirst { line ->
            val parts = splitLine(line)
            parts.count { it.isNotBlank() } >= 2
        }.let { if (it >= 0) it else 0 }

        val headers = splitLine(rawLines[headerIdx]).mapIndexed { idx, h -> h.ifBlank { "col_${idx + 1}" } }
        val rows = rawLines.drop(headerIdx + 1).map { line ->
            val values = splitLine(line)
            headers.indices.associate { idx ->
                val v = if (idx == headers.lastIndex && values.size > headers.size) {
                    values.drop(idx).joinToString(" ").trim()
                } else {
                    values.getOrElse(idx) { "" }
                }
                headers[idx] to v
            }
        }
        return headers to rows
    }

    private fun parseXlsx(stream: InputStream): Pair<List<String>, List<Map<String, String>>> {
        val sharedStrings = mutableListOf<String>()
        var sheetXmlBytes: ByteArray? = null

        ZipInputStream(stream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                if (name == "xl/sharedStrings.xml") {
                    sharedStrings.addAll(parseSharedStringsXml(ByteArrayInputStream(zip.readBytes())))
                } else if (name == "xl/worksheets/sheet1.xml" || (sheetXmlBytes == null && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))) {
                    sheetXmlBytes = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val sheetBytes = sheetXmlBytes ?: throw IllegalArgumentException("ملف XLSX لا يحتوي على ورقة عمل صالحة")
        val matrix = parseSheetXml(ByteArrayInputStream(sheetBytes), sharedStrings)
        if (matrix.isEmpty()) return emptyList<String>() to emptyList()
        val headers = matrix.first().mapIndexed { i, v -> v.ifBlank { "col_${i + 1}" } }
        val rows = matrix.drop(1).map { r ->
            headers.indices.associate { idx -> headers[idx] to r.getOrElse(idx) { "" } }
        }
        return headers to rows
    }

    private fun parseSharedStringsXml(stream: InputStream): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(stream, "UTF-8")
        var event = parser.eventType
        var inSi = false
        val sb = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        sb.clear()
                    } else if (inSi && parser.name == "t") {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(sb.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetXml(stream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(stream, "UTF-8")
        var event = parser.eventType
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var colIndex = 0

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            val ref = parser.getAttributeValue(null, "r").orEmpty()
                            colIndex = refLettersToIndex(ref.takeWhile { it.isLetter() })
                            while (currentRow.size <= colIndex) currentRow.add("")
                        }
                        "v", "t" -> {
                            val text = parser.nextText()
                            val cellVal = if (cellType == "s") {
                                text.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            } else {
                                text
                            }
                            if (colIndex in currentRow.indices) currentRow[colIndex] = cellVal
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "row" && currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun refLettersToIndex(letters: String): Int {
        if (letters.isBlank()) return 0
        var result = 0
        for (ch in letters.uppercase()) {
            result = result * 26 + (ch.code - 'A'.code + 1)
        }
        return (result - 1).coerceAtLeast(0)
    }

    private fun inspectTabularRows(
        fileName: String,
        fileFormat: String,
        rowsTuple: Pair<List<String>, List<Map<String, String>>>,
        tableNames: List<String> = emptyList(),
        initialFixes: List<ImportAutoFix> = emptyList()
    ): InspectedImportSource {
        val (headers, rows) = rowsTuple
        val analyzed = ImportAutoFixer.analyzeAndAutoFixTable(
            rawHeaders = headers,
            rawRows = rows,
            tableNames = tableNames,
            fileName = fileName,
            initialFixes = initialFixes
        )
        return InspectedImportSource(
            fileName = fileName,
            fileFormat = fileFormat,
            integrityStatus = "ok",
            tables = emptyList(),
            selectedTable = fileName,
            headers = analyzed.headers,
            rows = analyzed.rows,
            mappings = analyzed.mappings,
            warnings = buildList {
                if (analyzed.rows.isEmpty()) add("الملف لا يحتوي على صفوف بيانات صالحة")
                addAll(analyzed.warnings)
            },
            detectedSourceProfile = analyzed.profile,
            autoFixes = analyzed.autoFixes,
            columnInsights = analyzed.insights
        )
    }

    fun analyzeColumns(headers: List<String>, rows: List<Map<String, String>>): List<ColumnMappingSuggestion> {
        return ImportAutoFixer.analyzeAndAutoFixTable(
            rawHeaders = headers,
            rawRows = rows
        ).mappings
    }

    suspend fun executeImport(
        source: InspectedImportSource,
        approvedMappings: List<ColumnMappingSuggestion>
    ): Result<ImportExecutionResult> = runCatching {
        val activeMap = approvedMappings
            .filter { it.isApproved && it.suggestedField != ImportTargetField.IGNORE }
            .associate { it.originalColumn to it.suggestedField }

        fun findValue(row: Map<String, String>, field: ImportTargetField): String {
            val col = activeMap.entries.firstOrNull { it.value == field }?.key ?: return ""
            return row[col].orEmpty().trim()
        }

        val settings = db.operationsDao().getAppSettingsOnce() ?: com.example.data.local.entity.AppSettingsEntity()
        var importedCustomers = 0
        var importedTransactions = 0
        var importedDebts = 0
        var skippedDuplicates = 0
        var runtimeFixes = source.autoFixes.size
        val breakdown = source.autoFixes.map { it.issueTypeAr }.distinct().toMutableList()

        db.withTransaction {
            val existingCustomers = db.customerDao().getAllCustomersOnce().toMutableList()
            var nextSeq = db.customerDao().getMaxCustomerId() + 1001L
            val now = System.currentTimeMillis()

            for ((rowIdx, row) in source.rows.withIndex()) {
                val rawTitle = findValue(row, ImportTargetField.TITLE)
                val rawPhoneRaw = findValue(row, ImportTargetField.PHONE)
                val fixedPhone = ImportAutoFixer.autoFixPhoneValue(rawPhoneRaw)
                val rawAltPhone = ImportAutoFixer.autoFixPhoneValue(findValue(row, ImportTargetField.ALT_PHONE))
                val rawAcc = findValue(row, ImportTargetField.ACCOUNT_NUMBER)
                val rawAddress = findValue(row, ImportTargetField.ADDRESS)
                val rawNotes = findValue(row, ImportTargetField.NOTES)
                val rawRef = findValue(row, ImportTargetField.REFERENCE)
                val rawCurrency = findValue(row, ImportTargetField.CURRENCY).ifBlank { settings.defaultCurrency }
                val rawDate = findValue(row, ImportTargetField.DATE)
                val rawDueDate = findValue(row, ImportTargetField.DUE_DATE)
                val rawStatus = findValue(row, ImportTargetField.STATUS)

                // Recover customer name if missing (e.g., from task title or phone)
                var rawName = findValue(row, ImportTargetField.FULL_NAME)
                if (rawName.isBlank()) {
                    rawName = when {
                        rawTitle.isNotBlank() -> rawTitle
                        fixedPhone.isNotBlank() -> "عميل $fixedPhone"
                        rawAcc.isNotBlank() -> "حساب $rawAcc"
                        else -> ""
                    }
                    if (rawName.isNotBlank()) runtimeFixes++
                }

                if (rawName.isBlank() && fixedPhone.isBlank() && rawAcc.isBlank()) continue

                val normName = Formatters.normalizeName(rawName)
                var customer = existingCustomers.firstOrNull { c ->
                    (rawAcc.isNotBlank() && Formatters.normalizeReference(c.accountNumber) == Formatters.normalizeReference(rawAcc)) ||
                        (fixedPhone.length >= 7 && Formatters.normalizePhone(c.phoneNumber).takeLast(8) == fixedPhone.takeLast(8)) ||
                        (normName.isNotBlank() && Formatters.normalizeName(c.fullName) == normName)
                }

                if (customer == null) {
                    var accNum = rawAcc.ifBlank { "IMP-$nextSeq" }
                    while (existingCustomers.any { it.accountNumber == accNum }) {
                        nextSeq++
                        accNum = "IMP-$nextSeq"
                    }
                    nextSeq++

                    val newCustomer = CustomerEntity(
                        accountNumber = accNum,
                        fullName = rawName.ifBlank { "عميل مستورد $accNum" },
                        phoneNumber = fixedPhone,
                        alternativePhone = rawAltPhone,
                        address = rawAddress,
                        notes = rawNotes,
                        status = CustomerStatus.ACTIVE,
                        createdAt = now,
                        updatedAt = now
                    )
                    val insertedId = db.customerDao().insertCustomer(newCustomer)
                    customer = newCustomer.copy(id = insertedId)
                    existingCustomers.add(customer)
                    importedCustomers++
                } else {
                    // Auto-enrich missing fields on existing matched customer
                    val enriched = customer.copy(
                        phoneNumber = customer.phoneNumber.ifBlank { fixedPhone },
                        alternativePhone = customer.alternativePhone.ifBlank { rawAltPhone },
                        address = customer.address.ifBlank { rawAddress },
                        notes = if (customer.notes.isBlank()) rawNotes else customer.notes,
                        updatedAt = now
                    )
                    if (enriched != customer) {
                        db.customerDao().updateCustomer(enriched)
                        val idx = existingCustomers.indexOfFirst { it.id == customer.id }
                        if (idx >= 0) existingCustomers[idx] = enriched
                        customer = enriched
                    }
                    skippedDuplicates++
                }

                val parsedDebt = ImportAutoFixer.parseAutoCorrectedMoney(findValue(row, ImportTargetField.DEBT_AMOUNT))
                val parsedPay = ImportAutoFixer.parseAutoCorrectedMoney(findValue(row, ImportTargetField.PAYMENT_AMOUNT))
                val parsedBal = ImportAutoFixer.parseAutoCorrectedMoney(findValue(row, ImportTargetField.OPENING_BALANCE))
                val entrySideRaw = findValue(row, ImportTargetField.ENTRY_SIDE)

                var debtAmt = parsedDebt?.first ?: 0.0
                var payAmt = abs(parsedPay?.first ?: 0.0)
                val balAmt = parsedBal?.first ?: 0.0

                // Auto-fix single amount + ENTRY_SIDE (DR/CR, مدين/دائن) used in Ledger Pro & Smart Accounts Manager DBs
                if (entrySideRaw.isNotBlank() && ImportAutoFixer.isCreditSideLabel(entrySideRaw) && payAmt == 0.0 && debtAmt != 0.0) {
                    payAmt = abs(debtAmt)
                    debtAmt = 0.0
                    runtimeFixes++
                    if ("تصنيف قيود الدائن/السداد من جهة القيد" !in breakdown) {
                        breakdown.add("تصنيف قيود الدائن/السداد من جهة القيد")
                    }
                }

                // Auto-fix negative debt amount -> treat magnitude as payment credit
                if (debtAmt < 0.0) {
                    payAmt += abs(debtAmt)
                    debtAmt = 0.0
                    runtimeFixes++
                    if ("تحويل دين سالب إلى دفعة سداد" !in breakdown) {
                        breakdown.add("تحويل دين سالب إلى دفعة سداد")
                    }
                }

                val rowCurrency = parsedDebt?.second ?: parsedPay?.second ?: parsedBal?.second ?: rawCurrency
                val txDateMillis = ImportAutoFixer.parseFlexibleDateToMillis(rawDate) ?: now
                val dueDateMillis = ImportAutoFixer.parseFlexibleDateToMillis(rawDueDate)
                val normalizedStatus = if (rawStatus.isNotBlank()) {
                    ImportAutoFixer.normalizeStatusLabel(rawStatus)
                } else if (dueDateMillis != null && dueDateMillis < now) {
                    DebtStatuses.OVERDUE
                } else {
                    DebtStatuses.PENDING
                }

                val txTitleBase = rawTitle.ifBlank {
                    when (source.detectedSourceProfile) {
                        ImportSourceProfile.LEDGER_PRO -> "قيد Ledger Pro مستورد"
                        ImportSourceProfile.REQUIREMENTS -> "متطلب مستورد"
                        ImportSourceProfile.SMART_TASK_MANAGER -> "مهمة مستوردة"
                        else -> "قيد مستورد"
                    }
                }

                val txNoteSuffix = listOfNotNull(
                    "مستورد من ${source.fileName}",
                    rawRef.takeIf { it.isNotBlank() }?.let { "مرجع: $it" },
                    rawNotes.takeIf { it.isNotBlank() }
                ).joinToString(" | ")

                if (debtAmt > 0.0) {
                    val inserted = db.accountingDao().insertTransactionIgnore(
                        TransactionEntity(
                            customerId = customer.id,
                            type = TransactionType.DEBT,
                            amount = debtAmt,
                            signedImpact = debtAmt,
                            currency = rowCurrency,
                            title = if (rawTitle.isNotBlank()) rawTitle else "دين مستورد",
                            notes = txNoteSuffix,
                            transactionDate = txDateMillis,
                            dueDate = dueDateMillis,
                            idempotencyKey = "imp_${source.fileName}_${rowIdx}_debt_${customer.id}_$debtAmt",
                            createdAt = now
                        )
                    )
                    if (inserted > 0) importedTransactions++

                    // Sync into quick Debts table if active obligation or due date is present
                    db.debtDao().insertDebt(
                        Debt(
                            customerName = customer.fullName,
                            amount = debtAmt,
                            dueDate = dueDateMillis,
                            status = normalizedStatus
                        )
                    )
                    importedDebts++
                }

                if (payAmt > 0.0) {
                    val inserted = db.accountingDao().insertTransactionIgnore(
                        TransactionEntity(
                            customerId = customer.id,
                            type = TransactionType.PAYMENT,
                            amount = payAmt,
                            signedImpact = -payAmt,
                            currency = rowCurrency,
                            title = if (rawTitle.isNotBlank()) "سداد: $txTitleBase" else "سداد مستورد",
                            notes = txNoteSuffix,
                            transactionDate = txDateMillis,
                            idempotencyKey = "imp_${source.fileName}_${rowIdx}_pay_${customer.id}_$payAmt",
                            createdAt = now
                        )
                    )
                    if (inserted > 0) importedTransactions++
                }

                if (balAmt != 0.0 && debtAmt <= 0.0 && payAmt <= 0.0) {
                    val type = if (balAmt > 0) TransactionType.OPENING_BALANCE else TransactionType.CREDIT_ADJUSTMENT
                    val absAmt = abs(balAmt)
                    val impact = if (balAmt > 0) absAmt else -absAmt
                    val inserted = db.accountingDao().insertTransactionIgnore(
                        TransactionEntity(
                            customerId = customer.id,
                            type = type,
                            amount = absAmt,
                            signedImpact = impact,
                            currency = rowCurrency,
                            title = if (balAmt > 0) "رصيد افتتاحي مستورد" else "رصيد دائن افتتاحي مستورد",
                            notes = txNoteSuffix,
                            transactionDate = txDateMillis,
                            dueDate = dueDateMillis,
                            idempotencyKey = "imp_${source.fileName}_${rowIdx}_bal_${customer.id}_$balAmt",
                            createdAt = now
                        )
                    )
                    if (inserted > 0) importedTransactions++
                }
            }

            val summary = buildString {
                append("تم استيراد $importedCustomers عميل جديد و $importedTransactions قيد مالي")
                if (importedDebts > 0) append(" ($importedDebts سجل دين)")
                append(" • تخطي/دمج $skippedDuplicates مكرر")
                if (runtimeFixes > 0) append(" • إصلاح $runtimeFixes خطأ تلقائياً")
                append(" من ${source.fileName}")
            }

            db.operationsDao().insertImportHistory(
                ImportHistoryEntity(
                    fileName = source.fileName,
                    fileFormat = source.fileFormat,
                    importedCustomersCount = importedCustomers,
                    importedTransactionsCount = importedTransactions,
                    skippedDuplicatesCount = skippedDuplicates,
                    status = "SUCCESS",
                    summary = summary
                )
            )
            db.operationsDao().insertAuditLog(
                AuditLogEntity(
                    action = "DATABASE_IMPORT",
                    entityType = "IMPORT",
                    details = summary
                )
            )
            ImportExecutionResult(
                importedCustomers = importedCustomers,
                importedTransactions = importedTransactions,
                skippedDuplicates = skippedDuplicates,
                summary = summary,
                fixedErrorsCount = runtimeFixes,
                importedDebtsCount = importedDebts,
                fixBreakdown = breakdown,
                detectedSourceProfile = source.detectedSourceProfile
            )
        }
    }
}
