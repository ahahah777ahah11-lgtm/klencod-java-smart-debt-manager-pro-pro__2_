package com.example.ai

import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.TransferStatus
import com.example.domain.Formatters
import com.example.domain.TransferMatcher
import java.util.Calendar

data class FinancialSnapshot(
    val totalCustomers: Int,
    val activeCustomers: Int,
    val totalDebtsAndOpening: Double,
    val totalPaymentsAndCredits: Double,
    val outstandingBalance: Double,
    val customerCreditBalance: Double,
    val collectedToday: Double,
    val collectedThisMonth: Double,
    val collectedThisYear: Double,
    val pendingTransfersCount: Int,
    val pendingTransfersAmount: Double,
    val unpostedTransfersCount: Int,
    val duplicateGroupsCount: Int,
    val currency: String
)

class LocalAccountingAnalyst(private val db: SmartDebtDatabase) {

    suspend fun buildSnapshot(): FinancialSnapshot {
        val customers = db.customerDao().getCustomersWithBalanceOnce()
        val transactions = db.accountingDao().getAllTransactionsOnce()
        val transfers = db.transferDao().getAllTransfersOnce()
        val settings = db.operationsDao().getAppSettingsOnce()
        val currency = settings?.defaultCurrency ?: "ريال"

        val nowCal = Calendar.getInstance()
        val startOfDay = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfMonth = (nowCal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfYear = (nowCal.clone() as Calendar).apply {
            set(Calendar.MONTH, Calendar.JANUARY); set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val validTx = transactions.filter { !it.isReversed }
        val totalDebits = validTx.filter { it.type.isDebitSide }.sumOf { it.amount }
        val totalCredits = validTx.filter { it.type == TransactionType.PAYMENT || it.type == TransactionType.CREDIT_ADJUSTMENT }.sumOf { it.amount }

        val outstanding = customers.filter { it.netBalance > 0.0 }.sumOf { it.netBalance }
        val creditBal = customers.filter { it.netBalance < 0.0 }.sumOf { -it.netBalance }

        val paymentTx = validTx.filter { it.type == TransactionType.PAYMENT }
        val collectedToday = paymentTx.filter { it.transactionDate >= startOfDay }.sumOf { it.amount }
        val collectedMonth = paymentTx.filter { it.transactionDate >= startOfMonth }.sumOf { it.amount }
        val collectedYear = paymentTx.filter { it.transactionDate >= startOfYear }.sumOf { it.amount }

        val pendingStatuses = setOf(
            TransferStatus.NEW,
            TransferStatus.PENDING_MATCHING,
            TransferStatus.AWAITING_CONFIRMATION
        )
        val unpostedStatuses = pendingStatuses + TransferStatus.CONFIRMED
        val pendingTransfers = transfers.filter { it.status in pendingStatuses }
        val unpostedTransfers = transfers.filter { it.status in unpostedStatuses }
        val dupGroups = TransferMatcher.detectDuplicateCustomers(customers)

        return FinancialSnapshot(
            totalCustomers = customers.size,
            activeCustomers = customers.count { it.customer.status == CustomerStatus.ACTIVE },
            totalDebtsAndOpening = totalDebits,
            totalPaymentsAndCredits = totalCredits,
            outstandingBalance = outstanding,
            customerCreditBalance = creditBal,
            collectedToday = collectedToday,
            collectedThisMonth = collectedMonth,
            collectedThisYear = collectedYear,
            pendingTransfersCount = pendingTransfers.size,
            pendingTransfersAmount = pendingTransfers.sumOf { it.originalAmount },
            unpostedTransfersCount = unpostedTransfers.size,
            duplicateGroupsCount = dupGroups.size,
            currency = currency
        )
    }

    suspend fun answerQuestionLocally(question: String): String {
        val q = Formatters.normalizeName(question)
        val snap = buildSnapshot()
        val customers = db.customerDao().getCustomersWithBalanceOnce()
        val transfers = db.transferDao().getAllTransfersOnce()
        val currency = snap.currency

        // Check if asking about a specific customer's balance change
        val matchedCustomer = customers.firstOrNull { cwb ->
            val name = Formatters.normalizeName(cwb.customer.fullName)
            name.length >= 3 && q.contains(name)
        }
        if (matchedCustomer != null && (q.contains("تغير") || q.contains("رصيد") || q.contains("حساب") || q.contains("كشف") || q.contains("لماذا"))) {
            val txs = db.accountingDao().getCustomerTransactionsAscOnce(matchedCustomer.customer.id)
            return buildString {
                appendLine("تحليل رصيد العميل: ${matchedCustomer.customer.fullName} (${matchedCustomer.customer.accountNumber})")
                appendLine("• الرصيد الافتتاحي: ${Formatters.formatAmount(matchedCustomer.openingBalance, currency)}")
                appendLine("• إجمالي الديون: ${Formatters.formatAmount(matchedCustomer.totalDebts, currency)}")
                appendLine("• التسويات المدينة: ${Formatters.formatAmount(matchedCustomer.totalDebitAdjustments, currency)}")
                appendLine("• إجمالي المدفوعات: ${Formatters.formatAmount(matchedCustomer.totalPayments, currency)}")
                appendLine("• التسويات الدائنة: ${Formatters.formatAmount(matchedCustomer.totalCreditAdjustments, currency)}")
                appendLine("• الرصيد النهائي الحالي: ${Formatters.formatAmount(matchedCustomer.netBalance, currency)}")
                appendLine()
                appendLine("آخر الحركات المؤثرة على الرصيد:")
                txs.takeLast(6).reversed().forEach { item ->
                    val t = item.transaction
                    val sign = if (t.signedImpact >= 0) "+" else "-"
                    val revTag = if (t.isReversed) " [معكوسة]" else ""
                    appendLine("- ${Formatters.formatDate(t.transactionDate)}: ${t.title} ($sign${Formatters.formatAmount(t.amount, currency)})$revTag")
                }
            }
        }

        return when {
            q.contains("اجمالي") || q.contains("مستحق") || q.contains("ديون") || q.contains("outstanding") -> {
                buildString {
                    appendLine("ملخص الديون المستحقة (من قاعدة البيانات المحلية):")
                    appendLine("• صافي الديون المستحقة على العملاء: ${Formatters.formatAmount(snap.outstandingBalance, currency)}")
                    appendLine("• إجمالي الديون والأرصدة الافتتاحية: ${Formatters.formatAmount(snap.totalDebtsAndOpening, currency)}")
                    appendLine("• إجمالي المدفوعات والتسويات الدائنة: ${Formatters.formatAmount(snap.totalPaymentsAndCredits, currency)}")
                    if (snap.customerCreditBalance > 0) {
                        appendLine("• أرصدة دائنة فائضة للعملاء: ${Formatters.formatAmount(snap.customerCreditBalance, currency)}")
                    }
                }
            }

            q.contains("اعلى") || q.contains("اكبر") || q.contains("اكثر") || q.contains("مدين") || q.contains("most") -> {
                val top = customers.filter { it.netBalance > 0.0 }.sortedByDescending { it.netBalance }.take(5)
                if (top.isEmpty()) {
                    "لا يوجد عملاء عليهم ديون مستحقة حالياً."
                } else {
                    buildString {
                        appendLine("أعلى العملاء مديونية:")
                        top.forEachIndexed { i, c ->
                            appendLine("${i + 1}. ${c.customer.fullName} — الرصيد: ${Formatters.formatAmount(c.netBalance, currency)}")
                        }
                    }
                }
            }

            q.contains("تحصيل") || q.contains("الشهر") || q.contains("اليوم") || q.contains("السنه") || q.contains("collected") -> {
                buildString {
                    appendLine("تقرير التحصيلات الفعلي من دفتر المعاملات:")
                    appendLine("• تحصيلات اليوم: ${Formatters.formatAmount(snap.collectedToday, currency)}")
                    appendLine("• تحصيلات هذا الشهر: ${Formatters.formatAmount(snap.collectedThisMonth, currency)}")
                    appendLine("• تحصيلات هذا العام: ${Formatters.formatAmount(snap.collectedThisYear, currency)}")
                }
            }

            q.contains("حوال") || q.contains("معلق") || q.contains("ترحيل") || q.contains("تضاف") || q.contains("pending") -> {
                val unposted = transfers.filter {
                    it.status in setOf(
                        TransferStatus.NEW,
                        TransferStatus.PENDING_MATCHING,
                        TransferStatus.AWAITING_CONFIRMATION,
                        TransferStatus.CONFIRMED
                    )
                }
                if (unposted.isEmpty()) {
                    "جميع الحوالات الواردة تمت معالجتها أو ترحيلها؛ لا توجد حوالات معلقة حالياً."
                } else {
                    buildString {
                        appendLine("الحوالات التي لم تُرحّل بعد إلى حسابات العملاء (${unposted.size}):")
                        unposted.take(8).forEach { tr ->
                            appendLine("• ${tr.companyName} | مرجع: ${tr.referenceNumber} | ${Formatters.formatAmount(tr.originalAmount, tr.currency)} | الحالة: ${tr.status.labelAr}")
                        }
                    }
                }
            }

            q.contains("مكرر") || q.contains("تكرار") || q.contains("duplicate") -> {
                val groups = TransferMatcher.detectDuplicateCustomers(customers)
                if (groups.isEmpty()) {
                    "لم يتم اكتشاف عملاء مكررين في قاعدة البيانات."
                } else {
                    buildString {
                        appendLine("تم العثور على ${groups.size} مجموعات تكرار محتملة:")
                        groups.forEach { g ->
                            val names = listOf(g.primary.customer.fullName) + g.duplicates.map { it.customer.fullName }
                            appendLine("• ${names.joinToString(" / ")} (${g.reason})")
                        }
                    }
                }
            }

            else -> {
                buildString {
                    appendLine("ملخص الوضع المالي الحالي (محلياً 100%):")
                    appendLine("• العملاء النشطون: ${snap.activeCustomers} من أصل ${snap.totalCustomers}")
                    appendLine("• صافي الديون المستحقة: ${Formatters.formatAmount(snap.outstandingBalance, currency)}")
                    appendLine("• تحصيلات هذا الشهر: ${Formatters.formatAmount(snap.collectedThisMonth, currency)}")
                    appendLine("• حوالات بانتظار الاعتماد/الترحيل: ${snap.unpostedTransfersCount}")
                    appendLine("• حالات تكرار محتملة للعملاء: ${snap.duplicateGroupsCount}")
                    appendLine()
                    appendLine("يمكنك سؤالي عن: إجمالي الديون، أعلى المدينين، تحصيلات الشهر، الحوالات المعلقة، العملاء المكررين، أو سبب تغير رصيد عميل بذكر اسمه.")
                }
            }
        }
    }
}
