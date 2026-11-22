package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.entity.AppSettingsEntity

object SmsHelper {
    val TEMPLATE_VARIABLES = listOf(
        "{اسم_العميل}" to "اسم العميل الكامل",
        "{الرصيد}" to "الرصيد المستحق الحالي",
        "{إجمالي_الديون}" to "مجموع الديون والتسويات المدينة",
        "{إجمالي_المدفوعات}" to "مجموع المدفوعات والتسويات الدائنة",
        "{التاريخ}" to "تاريخ اليوم",
        "{اسم_المتجر}" to "اسم المتجر من الإعدادات",
        "{رقم_التواصل}" to "رقم التواصل من الإعدادات",
        "{رقم_الحساب}" to "رقم حساب العميل"
    )

    fun renderTemplate(
        templateBody: String,
        customer: CustomerWithBalance,
        settings: AppSettingsEntity
    ): String {
        val currency = settings.defaultCurrency
        val totalDebits = customer.openingBalance + customer.totalDebts + customer.totalDebitAdjustments
        val totalCredits = customer.totalPayments + customer.totalCreditAdjustments
        return templateBody
            .replace("{اسم_العميل}", customer.customer.fullName)
            .replace("{الرصيد}", Formatters.formatAmount(customer.netBalance, currency))
            .replace("{إجمالي_الديون}", Formatters.formatAmount(totalDebits, currency))
            .replace("{إجمالي_المدفوعات}", Formatters.formatAmount(totalCredits, currency))
            .replace("{التاريخ}", Formatters.formatDate(System.currentTimeMillis()))
            .replace("{اسم_المتجر}", settings.storeName.ifBlank { "متجري المحاسبي" })
            .replace("{رقم_التواصل}", settings.contactPhone.ifBlank { "-" })
            .replace("{رقم_الحساب}", customer.customer.accountNumber)
    }

    fun buildCustomerBalanceMessage(
        customerName: String,
        dueAmountOnCustomer: Double,
        fullTotalBalance: Double,
        currency: String,
        storeName: String,
        contactPhone: String
    ): String {
        val safeStore = storeName.ifBlank { "مدير الديون الذكي برو SMS" }
        val amountStr = Formatters.formatAmount(dueAmountOnCustomer, currency)
        val totalStr = Formatters.formatAmount(fullTotalBalance, currency)
        return buildString {
            append("عزيزي العميل $customerName، تحية طيبة من $safeStore. ")
            append("نحيطكم علماً بأن المبلغ المستحق عليكم حالياً هو: $amountStr، ")
            append("والرصيد الإجمالي الكامل المسجل هو: $totalStr.")
            if (contactPhone.isNotBlank()) {
                append(" للاستفسار والسداد تواصل معنا على: $contactPhone.")
            }
        }
    }

    fun buildLoginBalanceMessage(
        dueAmount: Double,
        fullTotalBalance: Double,
        debtorsCount: Int,
        currency: String,
        storeName: String
    ): String {
        val safeStore = storeName.ifBlank { "مدير الديون الذكي برو SMS" }
        val amountStr = Formatters.formatAmount(dueAmount, currency)
        val totalStr = Formatters.formatAmount(fullTotalBalance, currency)
        return "مرحباً بك في $safeStore! المبلغ القائم: $amountStr • الرصيد الإجمالي الكامل ($debtorsCount عميل مدين): $totalStr."
    }

    fun openSmsApp(context: Context, phoneNumber: String, message: String): Result<Unit> {
        val cleanPhone = phoneNumber.trim()
        if (cleanPhone.isBlank()) {
            return Result.failure(IllegalArgumentException("رقم هاتف العميل غير متوفر"))
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(cleanPhone)}")
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openWhatsApp(context: Context, phoneNumber: String, message: String): Result<Unit> {
        val digits = Formatters.normalizePhone(phoneNumber)
        if (digits.isBlank()) {
            return Result.failure(IllegalArgumentException("رقم هاتف العميل غير متوفر"))
        }
        return runCatching {
            val url = "https://wa.me/$digits?text=${Uri.encode(message)}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.recoverCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, "مشاركة الرسالة عبر واتساب").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    fun openDialer(context: Context, phoneNumber: String): Result<Unit> {
        val clean = phoneNumber.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("رقم الهاتف غير متوفر"))
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
