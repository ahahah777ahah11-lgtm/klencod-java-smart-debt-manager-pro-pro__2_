package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.io.DebtReportExporter
import com.example.data.io.StatementExporter
import com.example.data.io.TabularExportDocument
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.TransferStatus
import com.example.domain.Formatters
import com.example.ui.components.AppTopBar
import com.example.ui.components.BalanceBadge
import com.example.ui.components.CustomerMonthlyTrendsCard
import com.example.ui.components.CustomerSelectorDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.OfficialNavy
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.Calendar
import kotlin.math.max

private enum class ReportCategory(val label: String) {
    SUMMARY("ملخص الأرصدة"),
    MONTHLY_TRENDS("اتجاهات الديون والدفعات (شهري)"),
    DEBT_REPORT("تقارير الديون"),
    PAYMENT_TRENDS("اتجاهات السداد (30 يوماً)"),
    TOP_DEBTORS("أعلى المدينين"),
    FULLY_PAID("المسددون بالكامل"),
    OVERDUE("العملاء المتأخرون"),
    TRANSFERS_COMPANIES("الحوالات والشركات"),
    COLLECTIONS("التحصيلات اليومية/الشهرية/السنوية"),
    IMPORT_LOG("سجل الاستيراد")
}

@Composable
fun FinancialReportsScreen(
    viewModel: MainViewModel,
    onBack: (() -> Unit)? = null,
    onOpenCustomerDetails: (Long) -> Unit,
    onOpenCustomerStatements: (Long) -> Unit
) {
    val context = LocalContext.current
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    val debtsList by viewModel.debts.collectAsStateWithLifecycle()
    val paymentsList by viewModel.payments.collectAsStateWithLifecycle()
    val importHistory by viewModel.importHistory.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val snapshot = remember(customers, transactions, transfers, settings) {
        viewModel.computeFinancialSnapshot(customers, transactions, transfers, settings)
    }
    var selectedCategory by remember { mutableStateOf(ReportCategory.SUMMARY) }
    var selectedTrendCustomerId by remember { mutableStateOf<Long?>(null) }
    var selectedMonthlyCustomerKey by remember { mutableStateOf<String?>(null) }

    val topDebtors = remember(customers) {
        customers.filter { it.netBalance > 0.01 }.sortedByDescending { it.netBalance }
    }
    val fullyPaid = remember(customers) {
        customers.filter { it.transactionCount > 0 && kotlin.math.abs(it.netBalance) <= 0.01 }
    }
    val creditCustomers = remember(customers) {
        customers.filter { it.netBalance < -0.01 }
    }
    val overdueCustomers = remember(customers, transactions) {
        val now = System.currentTimeMillis()
        val overdueIds = transactions.map { it.transaction }
            .filter { !it.isReversed && it.dueDate != null && it.dueDate < now }
            .map { it.customerId }
            .toSet()
        customers.filter { it.netBalance > 0.01 && it.customer.id in overdueIds }
    }
    val companyStats = remember(transfers) {
        transfers.map { it.transfer }.groupBy { it.companyName }.map { (comp, list) ->
            Triple(comp, list.size, list.sumOf { it.originalAmount })
        }.sortedByDescending { it.third }
    }

    fun buildReportExport(): TabularExportDocument {
        val currency = settings.defaultCurrency
        if (selectedCategory == ReportCategory.MONTHLY_TRENDS && selectedMonthlyCustomerKey != null) {
            val matchedCust = customers.firstOrNull {
                Formatters.normalizeName(it.customer.fullName) == selectedMonthlyCustomerKey
            }
            val displayName = matchedCust?.customer?.fullName
                ?: debtsList.firstOrNull { Formatters.normalizeName(it.customerName) == selectedMonthlyCustomerKey }?.customerName
                ?: paymentsList.firstOrNull { Formatters.normalizeName(it.customerName) == selectedMonthlyCustomerKey }?.customerName
                ?: selectedMonthlyCustomerKey!!
            return DebtReportExporter.buildCustomerFinancialReportDocument(
                customerName = displayName,
                accountNumber = matchedCust?.customer?.accountNumber.orEmpty(),
                phone = matchedCust?.customer?.phoneNumber.orEmpty(),
                customerId = matchedCust?.customer?.id,
                debts = debtsList,
                payments = paymentsList,
                transactions = transactions,
                currency = currency,
                storeName = settings.storeName
            )
        }
        if (selectedCategory == ReportCategory.DEBT_REPORT) {
            return DebtReportExporter.buildDebtReportDocument(
                debts = debtsList,
                currency = currency,
                storeName = settings.storeName,
                filterLabel = "تقرير الديون الشامل",
                customersFallback = customers
            )
        }
        return TabularExportDocument(
            title = "التقرير المالي الشامل - ${settings.storeName}",
            subtitleLines = listOf("تاريخ التقرير: ${Formatters.formatDateTime(System.currentTimeMillis())}", "العملة: $currency"),
            headers = listOf("العميل", "رقم الحساب", "إجمالي الديون", "إجمالي السداد", "الرصيد الصافي"),
            rows = customers.map { c ->
                listOf(
                    c.customer.fullName,
                    c.customer.accountNumber,
                    Formatters.formatPlainNumber(c.openingBalance + c.totalDebts + c.totalDebitAdjustments),
                    Formatters.formatPlainNumber(c.totalPayments + c.totalCreditAdjustments),
                    Formatters.formatPlainNumber(c.netBalance)
                )
            },
            summaryLines = listOf(
                "إجمالي الديون: ${Formatters.formatAmount(snapshot.totalDebtsAndOpening, currency)}",
                "إجمالي المدفوعات: ${Formatters.formatAmount(snapshot.totalPaymentsAndCredits, currency)}",
                "الرصيد المستحق: ${Formatters.formatAmount(snapshot.outstandingBalance, currency)}",
                "تحصيل الشهر: ${Formatters.formatAmount(snapshot.collectedThisMonth, currency)}"
            )
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (onBack != null) {
                AppTopBar(title = "التقارير المالية", onBack = onBack)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("financial_reports_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("report_category_${cat.name}")
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            StatementExporter.shareExportedFile(context, "FinancialReport.pdf", "application/pdf") {
                                StatementExporter.exportPdf(it, buildReportExport())
                            }
                        },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            StatementExporter.shareExportedFile(context, "FinancialReport.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") {
                                StatementExporter.exportXlsx(it, buildReportExport())
                            }
                        },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Excel")
                    }
                    OutlinedButton(
                        onClick = {
                            StatementExporter.shareExportedFile(context, "FinancialReport.csv", "text/csv") {
                                StatementExporter.exportCsv(it, buildReportExport())
                            }
                        },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Text("CSV")
                    }
                }
            }

            when (selectedCategory) {
                ReportCategory.SUMMARY -> {
                    item(key = "summary_metrics_card") {
                        SectionCard {
                            Text("المؤشرات المحاسبية العامة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(10.dp))
                            ReportKeyValue("إجمالي الديون والأرصدة الافتتاحية", Formatters.formatAmount(snapshot.totalDebtsAndOpening, snapshot.currency), DebtRed)
                            ReportKeyValue("إجمالي المدفوعات والتسويات الدائنة", Formatters.formatAmount(snapshot.totalPaymentsAndCredits, snapshot.currency), PaidGreen)
                            ReportKeyValue("الأرصدة المستحقة على العملاء", Formatters.formatAmount(snapshot.outstandingBalance, snapshot.currency), OfficialNavy)
                            ReportKeyValue("الأرصدة الدائنة للعملاء (${creditCustomers.size} عميل)", Formatters.formatAmount(snapshot.customerCreditBalance, snapshot.currency), OfficialBlue)
                            Spacer(modifier = Modifier.height(12.dp))
                            // Compose Canvas Bar Chart comparing Debts vs Payments vs Outstanding
                            val maxVal = max(1.0, max(snapshot.totalDebtsAndOpening, snapshot.totalPaymentsAndCredits))
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                            ) {
                                val barW = size.width / 5f
                                val h1 = ((snapshot.totalDebtsAndOpening / maxVal) * (size.height - 20f)).toFloat()
                                val h2 = ((snapshot.totalPaymentsAndCredits / maxVal) * (size.height - 20f)).toFloat()
                                val h3 = ((snapshot.outstandingBalance / maxVal) * (size.height - 20f)).toFloat()

                                drawRect(color = DebtRed, topLeft = Offset(barW * 0.5f, size.height - h1), size = Size(barW, h1))
                                drawRect(color = PaidGreen, topLeft = Offset(barW * 2.0f, size.height - h2), size = Size(barW, h2))
                                drawRect(color = OfficialBlue, topLeft = Offset(barW * 3.5f, size.height - h3), size = Size(barW, h3))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                Text("الديون", style = MaterialTheme.typography.labelSmall, color = DebtRed)
                                Text("المدفوعات", style = MaterialTheme.typography.labelSmall, color = PaidGreen)
                                Text("المستحق", style = MaterialTheme.typography.labelSmall, color = OfficialBlue)
                            }
                        }
                    }

                    item(key = "summary_monthly_debt_payment_trends") {
                        CustomerMonthlyTrendsCard(
                            customers = customers,
                            debts = debtsList,
                            payments = paymentsList,
                            transactions = transactions,
                            currency = snapshot.currency,
                            selectedCustomerKey = selectedMonthlyCustomerKey,
                            onSelectCustomerKey = { selectedMonthlyCustomerKey = it }
                        )
                    }

                    item(key = "summary_30_day_payment_trends") {
                        CustomerPaymentTrends30DaysCard(
                            customers = customers,
                            transactions = transactions,
                            currency = snapshot.currency,
                            selectedCustomerId = selectedTrendCustomerId,
                            onSelectCustomer = { selectedTrendCustomerId = it },
                            onOpenCustomerDetails = onOpenCustomerDetails
                        )
                    }
                }

                ReportCategory.MONTHLY_TRENDS -> {
                    item(key = "monthly_trends_full_card") {
                        CustomerMonthlyTrendsCard(
                            customers = customers,
                            debts = debtsList,
                            payments = paymentsList,
                            transactions = transactions,
                            currency = snapshot.currency,
                            selectedCustomerKey = selectedMonthlyCustomerKey,
                            onSelectCustomerKey = { selectedMonthlyCustomerKey = it }
                        )
                    }
                    if (selectedMonthlyCustomerKey != null) {
                        item(key = "monthly_trends_export_customer_pdf") {
                            val matchedCust = customers.firstOrNull {
                                Formatters.normalizeName(it.customer.fullName) == selectedMonthlyCustomerKey
                            }
                            val displayName = matchedCust?.customer?.fullName
                                ?: debtsList.firstOrNull { Formatters.normalizeName(it.customerName) == selectedMonthlyCustomerKey }?.customerName
                                ?: paymentsList.firstOrNull { Formatters.normalizeName(it.customerName) == selectedMonthlyCustomerKey }?.customerName
                                ?: selectedMonthlyCustomerKey!!
                            Button(
                                onClick = {
                                    val doc = DebtReportExporter.buildCustomerFinancialReportDocument(
                                        customerName = displayName,
                                        accountNumber = matchedCust?.customer?.accountNumber.orEmpty(),
                                        phone = matchedCust?.customer?.phoneNumber.orEmpty(),
                                        customerId = matchedCust?.customer?.id,
                                        debts = debtsList,
                                        payments = paymentsList,
                                        transactions = transactions,
                                        currency = snapshot.currency,
                                        storeName = settings.storeName
                                    )
                                    StatementExporter.shareExportedFile(
                                        context = context,
                                        fileName = "CustomerReport.pdf",
                                        mimeType = "application/pdf"
                                    ) { out -> StatementExporter.exportPdf(out, doc) }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("reports_export_selected_customer_pdf_btn")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تصدير التقرير المالي للعميل ($displayName) PDF")
                            }
                        }
                    }
                }

                ReportCategory.DEBT_REPORT -> {
                    if (debtsList.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Default.Assessment,
                                title = "لا توجد ديون مسجلة في سجل الديون",
                                description = "يمكنك تصدير ملخص الأرصدة أو إضافة ديون جديدة من لوحة التحكم."
                            )
                        }
                    } else {
                        items(debtsList, key = { "rep_debt_${it.id}" }) { d ->
                            val isPaid = d.status == DebtStatuses.PAID
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(d.customerName, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = d.dueDate?.let { "الاستحقاق: ${Formatters.formatDate(it)}" } ?: "بدون تاريخ",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = Formatters.formatAmount(d.amount, snapshot.currency),
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPaid) PaidGreen else DebtRed
                                        )
                                        Text(d.status, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                ReportCategory.PAYMENT_TRENDS -> {
                    item(key = "full_30_day_payment_trends") {
                        CustomerPaymentTrends30DaysCard(
                            customers = customers,
                            transactions = transactions,
                            currency = snapshot.currency,
                            selectedCustomerId = selectedTrendCustomerId,
                            onSelectCustomer = { selectedTrendCustomerId = it },
                            onOpenCustomerDetails = onOpenCustomerDetails
                        )
                    }
                }

                ReportCategory.TOP_DEBTORS -> {
                    items(topDebtors, key = { it.customer.id }) { c ->
                        SectionCard(modifier = Modifier.clickable { onOpenCustomerDetails(c.customer.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(c.customer.fullName, fontWeight = FontWeight.Bold)
                                    Text(c.customer.accountNumber, style = MaterialTheme.typography.labelSmall)
                                }
                                BalanceBadge(c.netBalance, snapshot.currency)
                            }
                        }
                    }
                }

                ReportCategory.FULLY_PAID -> {
                    if (fullyPaid.isEmpty()) {
                        item {
                            EmptyStateView(Icons.Default.Assessment, "لا يوجد عملاء مسددون بالكامل", "عند سداد رصيد العميل ليصبح صفراً سيظهر هنا.")
                        }
                    } else {
                        items(fullyPaid, key = { it.customer.id }) { c ->
                            SectionCard(modifier = Modifier.clickable { onOpenCustomerStatements(c.customer.id) }) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(c.customer.fullName, fontWeight = FontWeight.Bold)
                                    BalanceBadge(c.netBalance, snapshot.currency)
                                }
                            }
                        }
                    }
                }

                ReportCategory.OVERDUE -> {
                    if (overdueCustomers.isEmpty()) {
                        item {
                            EmptyStateView(Icons.Default.Assessment, "لا توجد ديون متأخرة عن تاريخ الاستحقاق", "جميع العملاء المحددة مواعيدهم منتظمون.")
                        }
                    } else {
                        items(overdueCustomers, key = { it.customer.id }) { c ->
                            SectionCard(modifier = Modifier.clickable { onOpenCustomerDetails(c.customer.id) }) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(c.customer.fullName, fontWeight = FontWeight.Bold)
                                    BalanceBadge(c.netBalance, snapshot.currency)
                                }
                            }
                        }
                    }
                }

                ReportCategory.TRANSFERS_COMPANIES -> {
                    item {
                        SectionCard {
                            Text("ملخص الحوالات الواردة (${transfers.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            val posted = transfers.count { it.transfer.status == TransferStatus.POSTED_TO_ACCOUNT }
                            ReportKeyValue("الحوالات المرحلة لحسابات العملاء", "$posted حوالة", PaidGreen)
                            ReportKeyValue("الحوالات المعلقة / قيد المراجعة", "${snapshot.unpostedTransfersCount} حوالة", OfficialBlue)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text("توزيع شركات التحويل:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            companyStats.forEach { (comp, count, sum) ->
                                ReportKeyValue("$comp ($count حوالة)", Formatters.formatAmount(sum, snapshot.currency), OfficialNavy)
                            }
                        }
                    }
                }

                ReportCategory.COLLECTIONS -> {
                    item {
                        SectionCard {
                            Text("تقرير التحصيلات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            ReportKeyValue("تحصيلات اليوم", Formatters.formatAmount(snapshot.collectedToday, snapshot.currency), PaidGreen)
                            ReportKeyValue("تحصيلات هذا الشهر", Formatters.formatAmount(snapshot.collectedThisMonth, snapshot.currency), PaidGreen)
                            ReportKeyValue("تحصيلات هذا العام", Formatters.formatAmount(snapshot.collectedThisYear, snapshot.currency), OfficialBlue)
                        }
                    }
                }

                ReportCategory.IMPORT_LOG -> {
                    if (importHistory.isEmpty()) {
                        item {
                            EmptyStateView(Icons.Default.Description, "لا يوجد سجل استيراد بعد", "عند استيراد ملفات SQLite أو CSV أو Excel سيظهر سجلها هنا.")
                        }
                    } else {
                        items(importHistory, key = { it.id }) { imp ->
                            SectionCard {
                                Text("${imp.fileName} (${imp.fileFormat})", fontWeight = FontWeight.Bold)
                                Text(imp.summary, style = MaterialTheme.typography.bodySmall)
                                Text(Formatters.formatDateTime(imp.createdAt), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Customer30DayTrend(
    val customerId: Long,
    val customerName: String,
    val totalPaid: Double,
    val paymentCount: Int,
    val dailyAmounts: List<Double>
)

@Composable
private fun CustomerPaymentTrends30DaysCard(
    customers: List<CustomerWithBalance>,
    transactions: List<TransactionWithCustomer>,
    currency: String,
    selectedCustomerId: Long?,
    onSelectCustomer: (Long?) -> Unit,
    onOpenCustomerDetails: (Long) -> Unit
) {
    val trendModel = remember(customers, transactions) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStartMillis = cal.timeInMillis
        val dayMs = 86_400_000L
        val windowStartMillis = todayStartMillis - 29L * dayMs

        val recentPayments = transactions.filter { item ->
            val t = item.transaction
            !t.isReversed &&
                (t.type == TransactionType.PAYMENT || t.type == TransactionType.CREDIT_ADJUSTMENT) &&
                t.transactionDate >= windowStartMillis
        }

        val allDaily = DoubleArray(30)
        val byCustomer = mutableMapOf<Long, Pair<String, DoubleArray>>()
        val countsByCustomer = mutableMapOf<Long, Int>()

        customers.forEach { c ->
            byCustomer[c.customer.id] = c.customer.fullName to DoubleArray(30)
        }

        recentPayments.forEach { item ->
            val t = item.transaction
            val bucket = (((t.transactionDate - windowStartMillis) / dayMs).toInt()).coerceIn(0, 29)
            allDaily[bucket] += t.amount
            val existing = byCustomer.getOrPut(t.customerId) { item.customerName to DoubleArray(30) }
            existing.second[bucket] += t.amount
            countsByCustomer[t.customerId] = (countsByCustomer[t.customerId] ?: 0) + 1
        }

        val customerTrends = byCustomer.entries.map { (cid, pair) ->
            val arr = pair.second
            Customer30DayTrend(
                customerId = cid,
                customerName = pair.first,
                totalPaid = arr.sum(),
                paymentCount = countsByCustomer[cid] ?: 0,
                dailyAmounts = arr.toList()
            )
        }.sortedByDescending { it.totalPaid }

        Triple(windowStartMillis, allDaily.toList(), customerTrends)
    }

    val windowStartMillis = trendModel.first
    val allDaily = trendModel.second
    val customerTrends = trendModel.third
    val activeTrendCustomer = remember(customerTrends, selectedCustomerId) {
        selectedCustomerId?.let { cid -> customerTrends.firstOrNull { it.customerId == cid } }
    }
    val plottedSeries = activeTrendCustomer?.dailyAmounts ?: allDaily
    val plottedTotal = plottedSeries.sum()
    val plottedMax = plottedSeries.maxOrNull() ?: 0.0
    val plottedCount = if (activeTrendCustomer != null) {
        activeTrendCustomer.paymentCount
    } else {
        customerTrends.sumOf { it.paymentCount }
    }

    SectionCard(modifier = Modifier.testTag("reports_30day_payment_trend_card")) {
        Text(
            text = "اتجاهات السداد للعملاء (آخر 30 يوماً)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = activeTrendCustomer?.let { "منحنى السداد للعميل: ${it.customerName}" }
                ?: "منحنى التحصيل اليومي التراكمي لجميع العملاء خلال 30 يوماً",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        // Customer selection chips to inspect per-customer 30-day trend
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCustomerId == null,
                onClick = { onSelectCustomer(null) },
                label = { Text("كل العملاء") },
                modifier = Modifier.testTag("reports_trend_customer_chip_all")
            )
            customerTrends.forEach { cTrend ->
                FilterChip(
                    selected = selectedCustomerId == cTrend.customerId,
                    onClick = { onSelectCustomer(cTrend.customerId) },
                    label = { Text(cTrend.customerName) },
                    modifier = Modifier.testTag("reports_trend_customer_chip_${cTrend.customerId}")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("إجمالي السداد (30 يوماً)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = Formatters.formatAmount(plottedTotal, currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PaidGreen,
                    modifier = Modifier.testTag("reports_30day_total_text")
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("عدد الدفعات", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "$plottedCount",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OfficialBlue
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("أعلى تحصيل يومي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = Formatters.formatAmount(plottedMax, currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OfficialNavy
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        val chartLineColor = if (selectedCustomerId == null) PaidGreen else OfficialBlue
        val gridLineColor = MaterialTheme.colorScheme.outlineVariant
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .testTag("reports_30day_payment_trend_chart")
        ) {
            val topPad = 14f
            val bottomPad = 12f
            val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val stepX = if (plottedSeries.size > 1) size.width / (plottedSeries.size - 1) else size.width
            val maxVal = max(1.0, plottedMax)

            // 4 dashed horizontal grid lines
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            for (i in 0..3) {
                val y = topPad + usableHeight * (i / 3f)
                drawLine(
                    color = gridLineColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.5f,
                    pathEffect = dashEffect
                )
            }

            // Daily bars
            val barWidth = (size.width / 30f) * 0.52f
            val points = plottedSeries.mapIndexed { index, value ->
                val x = index * stepX
                val normalized = (value / maxVal).toFloat().coerceIn(0f, 1f)
                val y = topPad + usableHeight * (1f - normalized)
                if (value > 0.0) {
                    val barHeight = (usableHeight * normalized).coerceAtLeast(4f)
                    drawRoundRect(
                        color = chartLineColor.copy(alpha = 0.24f),
                        topLeft = Offset((x - barWidth / 2f).coerceIn(0f, size.width - barWidth), size.height - bottomPad - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                Offset(x, y)
            }

            if (points.isNotEmpty()) {
                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        val prev = points[i - 1]
                        val curr = points[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, size.height - bottomPad)
                    lineTo(points.first().x, size.height - bottomPad)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(chartLineColor.copy(alpha = 0.28f), Color.Transparent),
                        startY = topPad,
                        endY = size.height - bottomPad
                    )
                )
                drawPath(
                    path = linePath,
                    color = chartLineColor,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                points.forEachIndexed { idx, pt ->
                    if (plottedSeries[idx] > 0.0) {
                        drawCircle(color = Color.White, radius = 6.5f, center = pt)
                        drawCircle(color = chartLineColor, radius = 4.5f, center = pt)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(Formatters.formatDate(windowStartMillis), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Formatters.formatDate(windowStartMillis + 14L * 86_400_000L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("اليوم", style = MaterialTheme.typography.labelSmall, color = chartLineColor, fontWeight = FontWeight.Bold)
        }

        if (customerTrends.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "تفصيل مدفوعات كل عميل (آخر 30 يوماً)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            val topPayerMax = max(1.0, customerTrends.maxOfOrNull { it.totalPaid } ?: 1.0)
            Column(
                modifier = Modifier.testTag("reports_customer_trends_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                customerTrends.forEach { cTrend ->
                    val ratio = (cTrend.totalPaid / topPayerMax).toFloat().coerceIn(0f, 1f)
                    val isSelected = selectedCustomerId == cTrend.customerId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected) OfficialBlue.copy(alpha = 0.08f) else Color.Transparent
                            )
                            .clickable {
                                onSelectCustomer(if (isSelected) null else cTrend.customerId)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("reports_customer_trend_row_${cTrend.customerId}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${cTrend.customerName} (${cTrend.paymentCount} دفعة)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = Formatters.formatAmount(cTrend.totalPaid, currency),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = if (cTrend.totalPaid > 0.0) PaidGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isSelected) OfficialBlue else PaidGreen)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportKeyValue(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

private enum class StatementDateFilter(val label: String) {
    ALL("كل الفترات"),
    LAST_30("آخر 30 يوماً"),
    LAST_90("آخر 90 يوماً")
}

@Composable
fun CustomerStatementsScreen(
    preselectedCustomerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val allDebts by viewModel.debts.collectAsStateWithLifecycle()
    val allPayments by viewModel.payments.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var selectedCustomerId by remember(preselectedCustomerId, customers) {
        mutableStateOf(
            preselectedCustomerId.takeIf { it > 0 } ?: customers.firstOrNull()?.customer?.id
        )
    }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var dateFilter by remember { mutableStateOf(StatementDateFilter.ALL) }

    val selectedCustomer = remember(customers, selectedCustomerId) {
        customers.firstOrNull { it.customer.id == selectedCustomerId }
    }
    val customerTransactions by (selectedCustomerId?.let { viewModel.observeCustomerTransactions(it) }
        ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val customerPayments by (selectedCustomerId?.let { viewModel.observeCustomerPayments(it) }
        ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val cutoff = remember(dateFilter) {
        val now = System.currentTimeMillis()
        when (dateFilter) {
            StatementDateFilter.ALL -> 0L
            StatementDateFilter.LAST_30 -> now - 30L * 86_400_000L
            StatementDateFilter.LAST_90 -> now - 90L * 86_400_000L
        }
    }

    // Build running balance rows chronologically
    data class StatementRow(
        val date: Long,
        val title: String,
        val typeLabel: String,
        val debit: Double,
        val credit: Double,
        val runningBalance: Double,
        val isReversed: Boolean
    )

    val statementRows = remember(customerTransactions, cutoff) {
        var running = 0.0
        val out = mutableListOf<StatementRow>()
        for (item in customerTransactions) {
            val t = item.transaction
            running += t.signedImpact
            if (t.transactionDate >= cutoff) {
                out.add(
                    StatementRow(
                        date = t.transactionDate,
                        title = t.title + if (t.linkedTransferId != null) " (حوالة #${t.linkedTransferId})" else "",
                        typeLabel = t.type.labelAr,
                        debit = if (t.signedImpact > 0) t.signedImpact else 0.0,
                        credit = if (t.signedImpact < 0) -t.signedImpact else 0.0,
                        runningBalance = running,
                        isReversed = t.isReversed
                    )
                )
            }
        }
        out
    }

    fun buildStatementDocument(): TabularExportDocument? {
        val c = selectedCustomer ?: return null
        val cur = settings.defaultCurrency
        return TabularExportDocument(
            title = "كشف حساب العميل: ${c.customer.fullName}",
            subtitleLines = listOf(
                "رقم الحساب: ${c.customer.accountNumber} | الهاتف: ${c.customer.phoneNumber}",
                "المتجر: ${settings.storeName} | تاريخ الإصدار: ${Formatters.formatDateTime(System.currentTimeMillis())}"
            ),
            headers = listOf("التاريخ", "البيان", "النوع", "مدين", "دائن", "الرصيد التراكمي"),
            rows = statementRows.map { r ->
                listOf(
                    Formatters.formatDate(r.date),
                    r.title,
                    r.typeLabel,
                    Formatters.formatPlainNumber(r.debit),
                    Formatters.formatPlainNumber(r.credit),
                    Formatters.formatPlainNumber(r.runningBalance)
                )
            },
            summaryLines = listOf(
                "الرصيد الافتتاحي: ${Formatters.formatAmount(c.openingBalance, cur)}",
                "إجمالي الديون والتسويات المدينة: ${Formatters.formatAmount(c.totalDebts + c.totalDebitAdjustments, cur)}",
                "إجمالي المدفوعات والتسويات الدائنة: ${Formatters.formatAmount(c.totalPayments + c.totalCreditAdjustments, cur)}",
                "الرصيد النهائي: ${Formatters.formatAmount(c.netBalance, cur)}"
            )
        )
    }

    Scaffold(
        topBar = { AppTopBar(title = "كشوفات حساب العملاء", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(modifier = Modifier.clickable { showCustomerPicker = true }) {
                    Text("العميل المحدد (اضغط للتغيير)", style = MaterialTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedCustomer?.customer?.fullName ?: "لا يوجد عملاء",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        selectedCustomer?.let {
                            BalanceBadge(it.netBalance, settings.defaultCurrency)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatementDateFilter.entries.forEach { f ->
                        FilterChip(
                            selected = dateFilter == f,
                            onClick = { dateFilter = f },
                            label = { Text(f.label) }
                        )
                    }
                }
            }

            if (selectedCustomer != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                buildStatementDocument()?.let { doc ->
                                    StatementExporter.shareExportedFile(context, "Statement_${selectedCustomer.customer.accountNumber}.pdf", "application/pdf") {
                                        StatementExporter.exportPdf(it, doc)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_statement_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                buildStatementDocument()?.let { doc ->
                                    StatementExporter.shareExportedFile(context, "Statement_${selectedCustomer.customer.accountNumber}.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") {
                                        StatementExporter.exportXlsx(it, doc)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_statement_xlsx_btn")
                        ) {
                            Text("Excel")
                        }
                        OutlinedButton(
                            onClick = {
                                buildStatementDocument()?.let { doc ->
                                    StatementExporter.shareExportedFile(context, "Statement_${selectedCustomer.customer.accountNumber}.csv", "text/csv") {
                                        StatementExporter.exportCsv(it, doc)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_statement_csv_btn")
                        ) {
                            Text("CSV")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val mergedPayments = (customerPayments + allPayments.filter {
                                Formatters.normalizeName(it.customerName) == Formatters.normalizeName(selectedCustomer.customer.fullName)
                            }).distinctBy { it.id }
                            val reportDoc = DebtReportExporter.buildCustomerFinancialReportDocument(
                                customerName = selectedCustomer.customer.fullName,
                                accountNumber = selectedCustomer.customer.accountNumber,
                                phone = selectedCustomer.customer.phoneNumber,
                                customerId = selectedCustomer.customer.id,
                                debts = allDebts,
                                payments = mergedPayments,
                                transactions = customerTransactions,
                                currency = settings.defaultCurrency,
                                storeName = settings.storeName
                            )
                            StatementExporter.shareExportedFile(
                                context = context,
                                fileName = "CustomerFinancialReport_${selectedCustomer.customer.accountNumber}.pdf",
                                mimeType = "application/pdf"
                            ) { out -> StatementExporter.exportPdf(out, reportDoc) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("statement_customer_financial_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تقرير الديون والدفعات للعميل (PDF)")
                    }
                }

                item {
                    SectionCard {
                        Text("ملخص كشف الحساب", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        ReportKeyValue("الرصيد الافتتاحي", Formatters.formatAmount(selectedCustomer.openingBalance, settings.defaultCurrency), OfficialNavy)
                        ReportKeyValue("إجمالي الديون", Formatters.formatAmount(selectedCustomer.totalDebts + selectedCustomer.totalDebitAdjustments, settings.defaultCurrency), DebtRed)
                        ReportKeyValue("إجمالي المدفوعات", Formatters.formatAmount(selectedCustomer.totalPayments + selectedCustomer.totalCreditAdjustments, settings.defaultCurrency), PaidGreen)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ReportKeyValue("الرصيد النهائي", Formatters.formatAmount(selectedCustomer.netBalance, settings.defaultCurrency), OfficialBlue)
                    }
                }

                if (statementRows.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.Description,
                            title = "لا توجد حركات في هذه الفترة",
                            description = "اختر فترة أخرى أو سجّل معاملات مالية للعميل."
                        )
                    }
                } else {
                    items(statementRows.reversed()) { row ->
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.title, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${Formatters.formatDate(row.date)} • ${row.typeLabel}" +
                                            if (row.isReversed) " [معكوس]" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (row.debit > 0) {
                                        Text("+${Formatters.formatPlainNumber(row.debit)}", color = DebtRed, fontWeight = FontWeight.Bold)
                                    }
                                    if (row.credit > 0) {
                                        Text("-${Formatters.formatPlainNumber(row.credit)}", color = PaidGreen, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = "الرصيد: ${Formatters.formatAmount(row.runningBalance, settings.defaultCurrency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OfficialNavy
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomerPicker) {
        CustomerSelectorDialog(
            customers = customers,
            currency = settings.defaultCurrency,
            includeArchived = true,
            onSelect = {
                selectedCustomerId = it.customer.id
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }
}
