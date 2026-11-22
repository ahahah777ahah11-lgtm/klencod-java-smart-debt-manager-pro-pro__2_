package com.example.ai

import android.util.Log
import com.example.data.io.ColumnMappingSuggestion
import com.example.data.io.ImportTargetField
import com.example.data.local.entity.AppSettingsEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private const val TAG = "CloudAiService"

data class ParsedDebtDraft(
    val customerName: String = "",
    val amount: Double = 0.0,
    val currency: String = "",
    val dueDateMillis: Long? = null,
    val notes: String = ""
)

data class ParsedYemenRemittance(
    val providerName: String = "",
    val referenceNumber: String = "",
    val senderName: String = "",
    val senderPhone: String = "",
    val receiverName: String = "",
    val amount: Double = 0.0,
    val currency: String = "ر.ي",
    val fees: Double = 0.0,
    val notes: String = ""
)

sealed interface CloudAiResult {
    data object Idle : CloudAiResult
    data object Loading : CloudAiResult
    data class Streaming(val text: String) : CloudAiResult
    data class Success(val text: String) : CloudAiResult
    data class Error(val message: String) : CloudAiResult
}

class CloudAiService {

    private val generalModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "أنت مساعد محاسبي ومطور أنظمة Android خبير باللغة العربية، وعلى دراية كاملة بأنظمة البنوك وشركات الصرافة والمحافظ الإلكترونية في اليمن. " +
                        "التزم بالأرقام الحقيقية المرسلة إليك فقط ولا تخترع أي أرقام مالية مطلقاً. " +
                        "اجعل إجاباتك دقيقة، مختصرة، ومهنية باللغة العربية."
                )
            }
        )
    }

    private val importSchema = Schema.obj(
        properties = mapOf(
            "mappings" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "originalColumn" to Schema.string(description = "Original column header name"),
                        "detectedMeaningAr" to Schema.string(description = "Arabic meaning of column"),
                        "targetField" to Schema.enumeration(
                            values = ImportTargetField.entries.map { it.name },
                            description = "Target field enum name"
                        ),
                        "confidence" to Schema.integer(description = "Confidence score 0 to 100"),
                        "explanationAr" to Schema.string(description = "Brief Arabic explanation")
                    )
                ),
                description = "Suggested column mappings"
            )
        )
    )

    private val importSchemaModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = importSchema
            }
        )
    }

    private val debtParseSchema = Schema.obj(
        properties = mapOf(
            "customerName" to Schema.string(description = "Extracted customer or person name, or empty string if missing"),
            "amount" to Schema.double(description = "Extracted numeric debt amount, or 0 if not specified"),
            "currency" to Schema.string(description = "Currency mentioned (e.g., USD, ريال, ر.ي, ر.س), or empty string"),
            "dueDateIso" to Schema.string(description = "Resolved due date in YYYY-MM-DD format using the reference date, or empty string if no deadline"),
            "notes" to Schema.string(description = "Concise note or reason for the debt")
        ),
        optionalProperties = listOf("currency", "dueDateIso", "notes")
    )

    private val debtParseModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = debtParseSchema
            }
        )
    }

    private val yemenRemittanceSchema = Schema.obj(
        properties = mapOf(
            "providerName" to Schema.string(description = "Name of Yemeni bank, money exchanger, or wallet (e.g. الكريمي، النجم، كاك بنك، جوالي، الامتياز، العمقي، سويد، التضامن)"),
            "referenceNumber" to Schema.string(description = "Remittance or transaction reference code/number"),
            "senderName" to Schema.string(description = "Sender full name if mentioned"),
            "senderPhone" to Schema.string(description = "Sender Yemeni mobile number if mentioned"),
            "receiverName" to Schema.string(description = "Receiver name if mentioned"),
            "amount" to Schema.double(description = "Gross transfer amount as positive number"),
            "currency" to Schema.string(description = "Currency (ر.ي, ر.س, or $)"),
            "fees" to Schema.double(description = "Transfer fee/commission if mentioned, else 0"),
            "notes" to Schema.string(description = "Short Arabic summary of the remittance")
        ),
        optionalProperties = listOf("senderName", "senderPhone", "receiverName", "fees", "notes")
    )

    private val yemenRemittanceModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = yemenRemittanceSchema
            }
        )
    }

    fun isCloudAllowed(settings: AppSettingsEntity): Boolean =
        settings.cloudAiEnabled && settings.cloudAiConsentGranted

    suspend fun parseDebtDescription(
        description: String,
        referenceDateMillis: Long = System.currentTimeMillis()
    ): Result<ParsedDebtDraft> {
        val trimmed = description.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى كتابة وصف الدين ليتم تحليله."))
        }
        return try {
            val isoFormat = SimpleDateFormat("yyyy-MM-dd (EEEE)", Locale.US)
            val referenceLabel = isoFormat.format(referenceDateMillis)
            val prompt = buildString {
                appendLine("Extract structured debt details from this user note (Arabic or English).")
                appendLine("Reference today's date: $referenceLabel")
                appendLine("Rules:")
                appendLine("- Resolve relative deadlines such as 'tomorrow', 'next Friday', 'غداً', 'الجمعة القادمة', or 'in 5 days' to YYYY-MM-DD relative to today's date.")
                appendLine("- Preserve the customer name cleanly as written.")
                appendLine("- Return amount as a positive number (0 if not stated).")
                appendLine("Input text: $trimmed")
            }

            val response = withTimeout(60_000L) {
                debtParseModel.generateContent(prompt)
            }
            val rawJson = response.text ?: throw IllegalStateException("أعاد النموذج استجابة فارغة.")
            Result.success(parseDebtDraftJson(rawJson))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Debt parsing timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة تحليل النص بالذكاء الاصطناعي (60 ثانية)."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Debt parsing via Firebase AI failed", e)
            Result.failure(e)
        }
    }

    suspend fun parseYemenRemittanceSms(
        rawSmsText: String,
        settings: AppSettingsEntity
    ): Result<ParsedYemenRemittance> {
        if (!isCloudAllowed(settings)) {
            return Result.failure(IllegalStateException("الذكاء الاصطناعي السحابي معطل في إعدادات الخصوصية."))
        }
        val trimmed = rawSmsText.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى لصق نص رسالة الحوالة أو الإشعار أولاً."))
        }
        return try {
            val prompt = buildString {
                appendLine("Parse this Yemeni bank, money exchanger, or mobile wallet remittance SMS/notification.")
                appendLine("Known providers include: الكريمي (Al-Kuraimi), كاك بنك (CAC Bank), بنك التضامن, النجم (Al-Najm), الامتياز (Al-Imtiyaz), العمقي (Al-Amqi), سويد (Suwaid), الحوشبي, دادية, جوالي (Jawali), ون كاش (ONE Cash), فلوسك (Floosak), حسابي, موبايل موني.")
                appendLine("Convert any Arabic-Indic numerals to Western digits for numbers.")
                appendLine("Currency must be normalized to 'ر.ي', 'ر.س', or '$'.")
                appendLine("Notification text:")
                appendLine(trimmed)
            }
            val response = withTimeout(60_000L) {
                yemenRemittanceModel.generateContent(prompt)
            }
            val rawJson = response.text ?: throw IllegalStateException("أعاد النموذج استجابة فارغة.")
            Result.success(parseYemenRemittanceJson(rawJson))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Yemen SMS remittance parsing timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة تحليل رسالة الحوالة (60 ثانية)."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Yemen SMS remittance parsing failed", e)
            Result.failure(e)
        }
    }

    suspend fun composeSmartReminderMessage(
        customerName: String,
        balanceAmount: Double,
        currency: String,
        daysOverdue: Long,
        tone: String,
        storeName: String,
        settings: AppSettingsEntity
    ): Result<String> {
        if (!isCloudAllowed(settings)) {
            return Result.failure(IllegalStateException("الذكاء الاصطناعي السحابي معطل في إعدادات الخصوصية."))
        }
        return try {
            val prompt = buildString {
                appendLine("صِغ رسالة تذكير SMS عربية احترافية ومختصرة لتحصيل دين:")
                appendLine("- المتجر: $storeName")
                appendLine("- اسم العميل: ${if (settings.shareNamesWithCloudAi) customerName else "العميل الكريم"}")
                appendLine("- المبلغ المستحق: $balanceAmount $currency")
                appendLine("- حالة التأخير: ${if (daysOverdue > 0) "متأخر $daysOverdue يوم" else "تذكير دوري قبل/عند الاستحقاق"}")
                appendLine("- الأسلوب المطلوب: $tone")
                appendLine("اكتب نص الرسالة مباشرة جاهزاً للإرسال عبر SMS أو واتساب بدون مقدمات.")
            }
            val response = withTimeout(60_000L) {
                generalModel.generateContent(prompt)
            }
            val body = response.text?.trim().orEmpty()
            if (body.isBlank()) {
                Result.failure(IllegalStateException("لم يولّد النموذج نصاً صالحاً."))
            } else {
                Result.success(body)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Smart reminder composition timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة صياغة رسالة التذكير."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Smart reminder composition failed", e)
            Result.failure(e)
        }
    }

    fun streamAccountingInsight(
        prompt: String,
        settings: AppSettingsEntity
    ): Flow<CloudAiResult> = flow {
        if (!isCloudAllowed(settings)) {
            emit(CloudAiResult.Error("الذكاء الاصطناعي السحابي معطل أو لم يتم منح الموافقة في إعدادات الخصوصية."))
            return@flow
        }
        emit(CloudAiResult.Loading)
        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                generalModel.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    accumulated.append(piece)
                    emit(CloudAiResult.Streaming(accumulated.toString()))
                }
            }
            if (accumulated.isNotBlank()) {
                emit(CloudAiResult.Success(accumulated.toString()))
            } else {
                emit(CloudAiResult.Error("لم يرجع النموذج أي استجابة نصية."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Cloud AI streaming timed out", e)
            emit(CloudAiResult.Error("انتهت مهلة الاتصال بالذكاء الاصطناعي السحابي (60 ثانية)."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud AI streaming failed", e)
            emit(CloudAiResult.Error(e.localizedMessage ?: "تعذر الاتصال بخدمة Firebase AI Logic."))
        }
    }

    suspend fun refineImportMappings(
        headers: List<String>,
        sampleRows: List<Map<String, String>>,
        existingMappings: List<ColumnMappingSuggestion>,
        settings: AppSettingsEntity
    ): Result<List<ColumnMappingSuggestion>> {
        if (!isCloudAllowed(settings)) {
            return Result.failure(IllegalStateException("الذكاء الاصطناعي السحابي معطل في إعدادات الخصوصية"))
        }
        return try {
            val sanitizedSamples = if (settings.shareNamesWithCloudAi) {
                sampleRows.take(3)
            } else {
                sampleRows.take(3).map { row ->
                    row.mapValues { (_, v) ->
                        when {
                            v.all { it.isDigit() || it == '.' || it == '-' } -> v
                            v.contains('/') -> "مرجع/12345"
                            v.isBlank() -> ""
                            else -> "نص_مجهول_الهوية"
                        }
                    }
                }
            }

            val prompt = buildString {
                appendLine("حلل أعمدة قاعدة البيانات التالية واقترح الحقل المحاسبي الأنسب.")
                appendLine("قاعدة صارمة: عمود الرصيد (balance / الرصيد) يجب أن يذهب إلى OPENING_BALANCE وليس DEBT_AMOUNT.")
                appendLine("الأعمدة: ${headers.joinToString(", ")}")
                appendLine("عينات: $sanitizedSamples")
            }

            val response = withTimeout(60_000L) {
                importSchemaModel.generateContent(prompt)
            }
            val rawJson = response.text ?: throw IllegalStateException("استجابة فارغة من النموذج")
            val jsonObj = JSONObject(rawJson)
            val arr = jsonObj.getJSONArray("mappings")
            val refined = mutableListOf<ColumnMappingSuggestion>()

            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val orig = item.getString("originalColumn")
                val targetName = item.getString("targetField")
                val target = runCatching { ImportTargetField.valueOf(targetName) }.getOrDefault(ImportTargetField.IGNORE)
                val origSamples = existingMappings.firstOrNull { it.originalColumn == orig }?.sampleValues ?: emptyList()

                refined.add(
                    ColumnMappingSuggestion(
                        originalColumn = orig,
                        detectedMeaningAr = item.getString("detectedMeaningAr"),
                        suggestedField = target,
                        confidence = item.optInt("confidence", 75).coerceIn(0, 100),
                        explanationAr = item.getString("explanationAr"),
                        sampleValues = origSamples,
                        isApproved = target != ImportTargetField.IGNORE
                    )
                )
            }
            Result.success(if (refined.isNotEmpty()) refined else existingMappings)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Import analysis timed out", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Import analysis failed", e)
            Result.failure(e)
        }
    }

    companion object {
        fun parseDebtDraftJson(rawJson: String): ParsedDebtDraft {
            val json = JSONObject(rawJson)
            val customerName = json.optString("customerName", "").trim()
            val amount = json.optDouble("amount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
            val currency = json.optString("currency", "").trim()
            val dueDateIso = json.optString("dueDateIso", "").trim()
            val notes = json.optString("notes", "").trim()
            val dueMillis = parseIsoDateToNoonMillis(dueDateIso)
            return ParsedDebtDraft(
                customerName = customerName,
                amount = amount,
                currency = currency,
                dueDateMillis = dueMillis,
                notes = notes
            )
        }

        fun parseYemenRemittanceJson(rawJson: String): ParsedYemenRemittance {
            val json = JSONObject(rawJson)
            return ParsedYemenRemittance(
                providerName = json.optString("providerName", "").trim(),
                referenceNumber = json.optString("referenceNumber", "").trim(),
                senderName = json.optString("senderName", "").trim(),
                senderPhone = json.optString("senderPhone", "").trim(),
                receiverName = json.optString("receiverName", "").trim(),
                amount = json.optDouble("amount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0,
                currency = json.optString("currency", "ر.ي").trim().ifBlank { "ر.ي" },
                fees = json.optDouble("fees", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0,
                notes = json.optString("notes", "").trim()
            )
        }

        private fun parseIsoDateToNoonMillis(iso: String): Long? {
            if (iso.isBlank()) return null
            return runCatching {
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                val date = fmt.parse(iso.take(10)) ?: return null
                Calendar.getInstance().apply {
                    time = date
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }.getOrNull()
        }
    }
}
