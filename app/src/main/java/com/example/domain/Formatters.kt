package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val enSymbols = DecimalFormatSymbols(Locale.US)
    private val numberFormat = DecimalFormat("#,##0.##", enSymbols)
    private val plainDecimalFormat = DecimalFormat("0.##", enSymbols)

    private val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    private val dateTimeFormat = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
    private val monthFormat = SimpleDateFormat("yyyy/MM", Locale.US)

    fun formatAmount(amount: Double, currency: String = ""): String {
        val formatted = numberFormat.format(if (abs(amount) < 0.005) 0.0 else amount)
        return if (currency.isBlank()) formatted else "$formatted $currency"
    }

    fun formatPlainNumber(amount: Double): String =
        plainDecimalFormat.format(if (abs(amount) < 0.005) 0.0 else amount)

    fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

    fun formatDateTime(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun formatYearMonth(millis: Long): String = monthFormat.format(Date(millis))

    /**
     * Normalizes Arabic & Latin text for matching (preserves meaning while removing diacritics
     * and unifying alef/taa marbuta/yaa variants).
     */
    fun normalizeName(input: String): String {
        val cleaned = input.trim().lowercase(Locale.ROOT)
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "") // Arabic diacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(Regex("\\s+"), " ")
        return cleaned
    }

    /**
     * Normalizes phone numbers by stripping punctuation, spaces, and Arabic-Indic digits.
     */
    fun normalizePhone(input: String): String {
        val western = convertArabicDigitsToEnglish(input)
        return western.filter { it.isDigit() }
    }

    /**
     * Normalizes transfer reference identifiers as TEXT (never parsed as money!).
     * E.g. " ت/8000011 " -> "ت/8000011"
     */
    fun normalizeReference(input: String): String {
        return convertArabicDigitsToEnglish(input)
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), "")
    }

    fun normalizeCompanyKey(companyName: String): String {
        val lower = normalizeName(companyName)
        return when {
            lower.contains("نجم") || lower.contains("najm") -> "al_najm"
            lower.contains("امتياز") || lower.contains("imtiyaz") -> "al_imtiyaz_express"
            lower.contains("دادي") || lower.contains("dadiah") -> "dadiah"
            lower.contains("اقوى") || lower.contains("akoua") -> "al_akoua_money"
            lower == "hp" || lower.contains("اتش بي") -> "hp"
            lower.contains("كريمي") || lower.contains("حاسب") || lower.contains("kuraimi") -> "kuraimi"
            lower.contains("كاك") || lower.contains("cac") || lower.contains("التسليف") -> "cac_bank"
            lower.contains("تضامن") || lower.contains("tadhamon") -> "tadhamon_bank"
            lower.contains("كويت") || lower.contains("ykb") -> "ykb_bank"
            lower.contains("سبا") || lower.contains("saba") -> "saba_islamic_bank"
            lower.contains("شامل") || lower.contains("shamil") -> "shamil_bank"
            lower.contains("امل") || lower.contains("alamal") || lower.contains("بيس") -> "alamal_bank"
            lower.contains("قطيبي") || lower.contains("qutaibi") -> "qutaibi_bank"
            lower.contains("سويد") || lower.contains("suwaid") -> "suwaid_exchange"
            lower.contains("عمقي") || lower.contains("amqi") -> "al_amqi_exchange"
            lower.contains("حوشبي") || lower.contains("hawshabi") -> "al_hawshabi"
            lower.contains("صيفي") || lower.contains("saifi") -> "al_saifi"
            lower.contains("بن جابر") || lower.contains("jabir") -> "bin_jabir"
            lower.contains("جوالي") || lower.contains("jawali") -> "jawali"
            lower.contains("ون كاش") || lower.contains("onecash") || lower.contains("one cash") -> "one_cash"
            lower.contains("فلوسك") || lower.contains("floosak") -> "floosak"
            lower.contains("حسابي") || lower.contains("hesabi") -> "hesabi"
            lower.contains("موبايل موني") || lower.contains("mobile money") -> "mobile_money"
            lower.contains("ام فلوس") || lower.contains("mfloos") || lower.contains("m-floos") -> "m_floos"
            else -> lower.replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), "_").trim('_')
        }
    }

    fun convertArabicDigitsToEnglish(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun parseSafeAmount(input: String): Double? {
        val normalized = convertArabicDigitsToEnglish(input)
            .replace(",", "")
            .replace("،", "")
            .replace(Regex("[^0-9.\\-]"), "")
            .trim()
        return normalized.toDoubleOrNull()
    }
}
