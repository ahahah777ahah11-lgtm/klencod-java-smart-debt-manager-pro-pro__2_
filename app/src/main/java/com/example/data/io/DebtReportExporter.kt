package com.example.data.io

import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.Payment
import com.example.domain.Formatters

object DebtReportExporter {

    fun buildDebtReportDocument(
        debts: List<Debt>,
        currency: String,
        storeName: String,
        filterLabel: String = "الكل",
        customersFallback: List<CustomerWithBalance> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): TabularExportDocument {
        val cleanStore = storeName.ifBlank { "مدير الديون الذكي برو SMS" }
        val rows: List<List<String>>
        val pendingAmount: Double
        val paidAmount: Double
        val overdueCount: Int
        val recordCount: Int

        if (debts.isNotEmpty()) {
            rows = debts.map { debt ->
                val due = debt.dueDate
                val deadlineNote = when {
                    debt.status == DebtStatuses.PAID -> "مسدد"
                    due == null -> "بدون تاريخ محدد"
                    due < nowMillis -> "متأخر عن الموعد"
                    else -> "قيد الانتظار"
                }
                listOf(
                    debt.customerName,
                    Formatters.formatPlainNumber(debt.amount),
                    due?.let { Formatters.formatDate(it) } ?: "غير محدد",
                    debt.status,
                    deadlineNote
                )
            }
            pendingAmount = debts.filter { it.status != DebtStatuses.PAID }.sumOf { it.amount }
            paidAmount = debts.filter { it.status == DebtStatuses.PAID }.sumOf { it.amount }
            overdueCount = debts.count {
                it.status != DebtStatuses.PAID && ((it.dueDate != null && it.dueDate < nowMillis) || it.status == DebtStatuses.OVERDUE)
            }
            recordCount = debts.size
        } else {
            val activeDebtors = customersFallback.filter { it.netBalance > 0.01 }
            rows = activeDebtors.map { cwb ->
                listOf(
                    cwb.customer.fullName,
                    Formatters.formatPlainNumber(cwb.netBalance),
                    "رصيد مفتوح",
                    DebtStatuses.PENDING,
                    "رقم الحساب: ${cwb.customer.accountNumber}"
                )
            }
            pendingAmount = activeDebtors.sumOf { it.netBalance }
            paidAmount = customersFallback.sumOf { it.totalPayments + it.totalCreditAdjustments }
            overdueCount = 0
            recordCount = activeDebtors.size
        }

        return TabularExportDocument(
            title = "تقرير الديون - $cleanStore",
            subtitleLines = listOf(
                "التصنيف: $filterLabel | العملة: $currency",
                "تاريخ التصدير: ${Formatters.formatDateTime(nowMillis)}"
            ),
            headers = listOf("اسم العميل", "المبلغ ($currency)", "تاريخ الاستحقاق", "الحالة", "ملاحظة"),
            rows = rows,
            summaryLines = listOf(
                "عدد السجلات: $recordCount",
                "إجمالي الديون القائمة (غير المدفوعة): ${Formatters.formatAmount(pendingAmount, currency)}",
                "إجمالي الديون المدفوعة: ${Formatters.formatAmount(paidAmount, currency)}",
                "عدد الديون المتأخرة: $overdueCount"
            )
        )
    }

    fun buildCustomerFinancialReportDocument(
        customerName: String,
        accountNumber: String = "",
        phone: String = "",
        customerId: Long? = null,
        debts: List<Debt>,
        payments: List<Payment>,
        transactions: List<TransactionWithCustomer> = emptyList(),
        currency: String,
        storeName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): TabularExportDocument {
        val cleanStore = storeName.ifBlank { "مدير الديون الذكي برو SMS" }
        val cleanCustomer = customerName.trim().ifBlank { "عميل" }
        val normTarget = Formatters.normalizeName(cleanCustomer)

        val customerDebts = debts.filter {
            Formatters.normalizeName(it.customerName) == normTarget
        }
        val customerPayments = payments.filter { p ->
            (customerId != null && p.customerId == customerId) ||
                Formatters.normalizeName(p.customerName) == normTarget
        }

        data class ReportEntry(
            val timestamp: Long,
            val row: List<String>
        )

        val entries = mutableListOf<ReportEntry>()
        customerDebts.forEach { d ->
            val dateVal = d.dueDate ?: nowMillis
            val statusNote = when {
                d.status == DebtStatuses.PAID -> "مسدد بالكامل"
                d.dueDate != null && d.dueDate < nowMillis -> "متأخر عن السداد"
                else -> d.status
            }
            entries += ReportEntry(
                timestamp = dateVal,
                row = listOf(
                    d.dueDate?.let { Formatters.formatDate(it) } ?: Formatters.formatDate(nowMillis),
                    "دين #${d.id} (${d.status})",
                    Formatters.formatPlainNumber(d.amount),
                    "0.00",
                    statusNote
                )
            )
        }

        customerPayments.forEach { p ->
            entries += ReportEntry(
                timestamp = p.paymentDate,
                row = listOf(
                    Formatters.formatDate(p.paymentDate),
                    "دفعة سداد (${p.paymentMethod})",
                    "0.00",
                    Formatters.formatPlainNumber(p.amount),
                    p.notes.ifBlank { "دفعة مسجلة" }
                )
            )
        }

        // Fallback to ledger transactions if no dedicated Debt/Payment records matched
        val customerTxs = transactions.filter { item ->
            val t = item.transaction
            !t.isReversed && (
                (customerId != null && t.customerId == customerId) ||
                    Formatters.normalizeName(item.customerName) == normTarget
                )
        }
        if (entries.isEmpty() && customerTxs.isNotEmpty()) {
            customerTxs.forEach { item ->
                val t = item.transaction
                val isDebit = t.signedImpact >= 0
                entries += ReportEntry(
                    timestamp = t.transactionDate,
                    row = listOf(
                        Formatters.formatDate(t.transactionDate),
                        "${t.title} (${t.type.labelAr})",
                        if (isDebit) Formatters.formatPlainNumber(t.amount) else "0.00",
                        if (!isDebit) Formatters.formatPlainNumber(t.amount) else "0.00",
                        t.notes.ifBlank { "-" }
                    )
                )
            }
        }

        val sortedRows = entries.sortedBy { it.timestamp }.map { it.row }

        val totalDebts: Double
        val totalPayments: Double
        if (customerDebts.isNotEmpty() || customerPayments.isNotEmpty()) {
            totalDebts = customerDebts.sumOf { it.amount }
            val paidViaPayments = customerPayments.sumOf { it.amount }
            val paidViaStatusNoRows = customerDebts
                .filter { it.status == DebtStatuses.PAID }
                .sumOf { debt ->
                    val linkedSum = customerPayments.filter { it.debtId == debt.id }.sumOf { it.amount }
                    if (linkedSum > 0.0) 0.0 else debt.amount
                }
            totalPayments = paidViaPayments + paidViaStatusNoRows
        } else {
            totalDebts = customerTxs.filter { it.transaction.signedImpact > 0 }.sumOf { it.transaction.signedImpact }
            totalPayments = customerTxs.filter { it.transaction.signedImpact < 0 }.sumOf { -it.transaction.signedImpact }
        }
        val netBalance = (totalDebts - totalPayments).coerceAtLeast(0.0)

        val subtitle = buildList {
            add("العميل: $cleanCustomer" + if (accountNumber.isNotBlank()) " | الحساب: $accountNumber" else "")
            if (phone.isNotBlank()) add("الهاتف: $phone")
            add("المتجر: $cleanStore | العملة: $currency | تاريخ التقرير: ${Formatters.formatDateTime(nowMillis)}")
        }

        return TabularExportDocument(
            title = "التقرير المالي للعميل - $cleanCustomer",
            subtitleLines = subtitle,
            headers = listOf("التاريخ", "البيان", "الديون ($currency)", "المدفوعات ($currency)", "الحالة / ملاحظات"),
            rows = sortedRows,
            summaryLines = listOf(
                "عدد سجلات الديون: ${customerDebts.size} | عدد الدفعات المسجلة: ${customerPayments.size}",
                "إجمالي الديون: ${Formatters.formatAmount(totalDebts, currency)}",
                "إجمالي المدفوعات (الجزئية والكلية): ${Formatters.formatAmount(totalPayments, currency)}",
                "صافي الرصيد المتبقي: ${Formatters.formatAmount(netBalance, currency)}"
            )
        )
    }
}
