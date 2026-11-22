package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.io.DebtReportExporter
import com.example.data.io.StatementExporter
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.TransactionType
import com.example.domain.Formatters
import com.example.domain.SmsHelper
import com.example.notifications.DeadlineUrgency
import com.example.notifications.DebtDeadlineAlert
import com.example.notifications.DebtDeadlineNotifier
import com.example.ui.components.AppTopBar
import com.example.ui.components.DebtDetailsBottomSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PhysicalQuickAccessPanel
import com.example.ui.components.SectionCard
import com.example.ui.components.TopCustomersDebtPieChartCard
import com.example.ui.components.openLocationInMaps
import com.example.ui.theme.DebtRed
import com.example.ui.theme.LocalAppIconTintPalette
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.OfficialNavy
import com.example.ui.theme.OfficialTurquoise
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.WarningOrange
import com.example.ui.viewmodel.CustomerBalanceMessageTarget
import com.example.ui.viewmodel.DebtViewModel
import com.example.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private data class DashboardCustomerBalanceRow(
    val key: String,
    val customerId: Long?,
    val fullName: String,
    val phoneNumber: String,
    val balanceDue: Double
)

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    debtViewModel: DebtViewModel,
    onNavigateAddDebt: () -> Unit,
    onNavigateAddPayment: () -> Unit,
    onNavigateAddCustomer: () -> Unit,
    onNavigateTransfers: () -> Unit,
    onNavigateSms: () -> Unit,
    onNavigateImport: () -> Unit,
    onNavigateCustomers: () -> Unit,
    onNavigateTransactions: () -> Unit,
    onNavigateReports: () -> Unit,
    onNavigateAiAssistant: () -> Unit,
    onNavigateCustomerDetails: (Long) -> Unit,
    onNavigateCloudSync: () -> Unit = {},
    onNavigateYemenFinance: () -> Unit = {},
    onNavigateIconChanger: () -> Unit = {},
    onNavigateReminders: () -> Unit = {}
) {
    val context = LocalContext.current
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val debtAiParseState by viewModel.debtAiParseState.collectAsStateWithLifecycle()
    val loginBalanceBanner by viewModel.loginBalanceBanner.collectAsStateWithLifecycle()
    val debtUiState by debtViewModel.uiState.collectAsStateWithLifecycle()
    var selectedDebtId by remember { mutableStateOf<Long?>(null) }
    var showQuickAddDebtModal by remember { mutableStateOf(false) }
    var physicalActionNotice by remember { mutableStateOf<String?>(null) }
    var isCustomerSelectionMode by remember { mutableStateOf(false) }
    val selectedCustomerKeys = remember { mutableStateListOf<String>() }
    var batchDispatchTargets by remember { mutableStateOf<List<DashboardCustomerBalanceRow>?>(null) }

    val snapshot = remember(customers, transactions, transfers, settings) {
        viewModel.computeFinancialSnapshot(customers, transactions, transfers, settings)
    }
    val selectedDebt = remember(selectedDebtId, debtUiState.debts) {
        selectedDebtId?.let { id -> debtUiState.debts.firstOrNull { it.id == id } }
    }

    val displayCustomers = remember(customers, debtUiState.customerSummaries) {
        val summaryByNormName = debtUiState.customerSummaries.associateBy {
            Formatters.normalizeName(it.customerName)
        }
        val matchedNormNames = mutableSetOf<String>()
        val primaryRows = customers.map { cwb ->
            val norm = Formatters.normalizeName(cwb.customer.fullName)
            matchedNormNames.add(norm)
            val summary = summaryByNormName[norm]
            val due = if (abs(cwb.netBalance) > 0.01) cwb.netBalance else (summary?.remainingDebt ?: 0.0)
            DashboardCustomerBalanceRow(
                key = "c_${cwb.customer.id}",
                customerId = cwb.customer.id,
                fullName = cwb.customer.fullName,
                phoneNumber = cwb.customer.phoneNumber,
                balanceDue = due
            )
        }
        val extraSummaryRows = debtUiState.customerSummaries
            .filter { Formatters.normalizeName(it.customerName) !in matchedNormNames }
            .mapIndexed { idx, summary ->
                DashboardCustomerBalanceRow(
                    key = "s_${idx}_${summary.customerName}",
                    customerId = null,
                    fullName = summary.customerName,
                    phoneNumber = "",
                    balanceDue = summary.remainingDebt
                )
            }
        (primaryRows + extraSummaryRows).sortedByDescending { it.balanceDue }
    }

    val filteredDisplayCustomers = remember(displayCustomers, debtUiState.searchQuery) {
        val q = debtUiState.searchQuery.trim()
        if (q.isBlank()) displayCustomers
        else displayCustomers.filter {
            it.fullName.contains(q, ignoreCase = true) ||
                it.phoneNumber.contains(q, ignoreCase = true)
        }
    }

    val fullTotalBalance = remember(snapshot.outstandingBalance, debtUiState.globalOutstandingDebt, displayCustomers) {
        val rowSum = displayCustomers.filter { it.balanceDue > 0.01 }.sumOf { it.balanceDue }
        max(snapshot.outstandingBalance, max(debtUiState.globalOutstandingDebt, rowSum))
    }
    val loginPrimaryDueAmount = remember(debtUiState.totalPendingAmount, displayCustomers, fullTotalBalance) {
        when {
            debtUiState.totalPendingAmount > 0.01 -> debtUiState.totalPendingAmount
            displayCustomers.any { it.balanceDue > 0.01 } -> displayCustomers.first { it.balanceDue > 0.01 }.balanceDue
            else -> fullTotalBalance
        }
    }
    val debtorsCount = remember(displayCustomers) {
        displayCustomers.count { it.balanceDue > 0.01 }
    }

    LaunchedEffect(
        loginPrimaryDueAmount,
        fullTotalBalance,
        debtorsCount,
        settings.defaultCurrency,
        settings.storeName
    ) {
        viewModel.syncLoginBalanceMessage(
            context = context,
            dueAmount = loginPrimaryDueAmount,
            fullTotalBalance = fullTotalBalance,
            debtorsCount = debtorsCount,
            currency = settings.defaultCurrency,
            storeName = settings.storeName
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNavigateAddDebt,
                icon = { Icon(Icons.Default.AddCard, contentDescription = "إضافة دين") },
                text = { Text("إضافة دين") },
                containerColor = DebtRed,
                contentColor = Color.White,
                modifier = Modifier.testTag("dashboard_add_debt_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        if (loginBalanceBanner.isVisible) {
            item(key = "login_balance_message_card") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_login_balance_message_card"),
                    colors = CardDefaults.cardColors(containerColor = OfficialNavy.copy(alpha = 0.08f)),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "رسالة الدخول بالرصيد",
                                    tint = OfficialBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "رسالة الدخول — المبلغ والرصيد الإجمالي الكامل",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OfficialNavy
                                )
                            }
                            IconButton(
                                onClick = { viewModel.dismissLoginBalanceMessage() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_login_message_dismiss_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إخفاء رسالة الدخول"
                                )
                            }
                        }
                        Text(
                            text = loginBalanceBanner.messageText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DebtRed.copy(alpha = 0.12f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = "المبلغ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatAmount(loginBalanceBanner.dueAmount, loginBalanceBanner.currency),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = DebtRed
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = OfficialBlue.copy(alpha = 0.12f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = "الرصيد الإجمالي الكامل",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatAmount(loginBalanceBanner.fullTotalBalance, loginBalanceBanner.currency),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = OfficialBlue
                                    )
                                }
                            }
                        }
                        if (displayCustomers.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = { batchDispatchTargets = displayCustomers },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_login_message_send_btn")
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إرسال رسالة بالمبلغ والرصيد الكامل للعملاء")
                            }
                        }
                    }
                }
            }
        }

        item(key = "top_search_and_filter") {
            val currentFilterLabel = when (debtUiState.selectedStatusFilter) {
                DebtStatuses.PENDING -> "تصفية: غير مدفوع"
                DebtStatuses.PAID -> "تصفية: مدفوع"
                else -> "تصفية: الكل"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = debtUiState.searchQuery,
                    onValueChange = { debtViewModel.setSearchQuery(it) },
                    placeholder = { Text("ابحث باسم العميل...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "بحث"
                        )
                    },
                    trailingIcon = {
                        if (debtUiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { debtViewModel.setSearchQuery("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "مسح البحث"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_debt_search_bar")
                )
                FilledTonalButton(
                    onClick = { debtViewModel.cycleStatusFilter() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("dashboard_debt_filter_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = "تبديل التصفية",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(currentFilterLabel, maxLines = 1)
                }
            }
        }

        item(key = "total_outstanding_debt_card") {
            // Top Summary Card: Total Outstanding Debt from Room Database
            val outstandingDebtDisplay = if (debtUiState.debts.isNotEmpty()) {
                debtUiState.totalPendingAmount
            } else {
                snapshot.outstandingBalance
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(OfficialNavy, OfficialBlue)
                        )
                    )
                    .testTag("dashboard_total_outstanding_card")
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_ledger_banner),
                    contentDescription = "خلفية لوحة المحاسبة",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.22f)
                )
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = settings.storeName.ifBlank { "مدير الديون الذكي برو SMS" },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            Text(
                                text = "إجمالي الديون القائمة (من قاعدة البيانات)",
                                style = MaterialTheme.typography.labelMedium,
                                color = OfficialTurquoise
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .clickable(onClick = onNavigateCloudSync)
                                .testTag("dashboard_cloud_sync_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = "المزامنة السحابية",
                                    tint = OfficialTurquoise,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "سحابة ومتزامن",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = Formatters.formatAmount(outstandingDebtDisplay, snapshot.currency),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("dashboard_total_outstanding_amount")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "ديون معلقة: ${debtUiState.pendingCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Text(
                            text = "رصيد الدفتر العام: ${Formatters.formatAmount(snapshot.outstandingBalance, snapshot.currency)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OfficialTurquoise
                        )
                    }

                    // Visual Summary Component: Debt Collection Ratio + Recent 7-Day Payment Activity
                    Spacer(modifier = Modifier.height(14.dp))
                    val totalGrossDebt = max(outstandingDebtDisplay + snapshot.totalPaymentsAndCredits, snapshot.totalDebtsAndOpening)
                    val collectionRatio = if (totalGrossDebt > 0.01) {
                        (snapshot.totalPaymentsAndCredits / totalGrossDebt).toFloat().coerceIn(0f, 1f)
                    } else 0f
                    val recentPayments = remember(transactions) {
                        transactions.filter {
                            !it.transaction.isReversed &&
                                (it.transaction.type == TransactionType.PAYMENT || it.transaction.type == TransactionType.CREDIT_ADJUSTMENT)
                        }
                    }
                    val last7DaysBuckets = remember(recentPayments) {
                        val cal = Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 0)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val dayMs = 86_400_000L
                        val start7 = cal.timeInMillis - 6L * dayMs
                        val arr = DoubleArray(7)
                        recentPayments.forEach { item ->
                            val t = item.transaction
                            if (t.transactionDate >= start7) {
                                val idx = (((t.transactionDate - start7) / dayMs).toInt()).coerceIn(0, 6)
                                arr[idx] += t.amount
                            }
                        }
                        arr.toList()
                    }
                    val recent7DaysTotal = remember(last7DaysBuckets) { last7DaysBuckets.sum() }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_visual_summary_component")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "نسبة التحصيل إلى إجمالي المديونية",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                                Text(
                                    text = "${(collectionRatio * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = OfficialTurquoise
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                            ) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    size = size,
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                if (collectionRatio > 0f) {
                                    drawRoundRect(
                                        color = OfficialTurquoise,
                                        size = Size(size.width * collectionRatio, size.height),
                                        cornerRadius = CornerRadius(12f, 12f)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "نشاط السداد (آخر 7 أيام)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = Formatters.formatAmount(recent7DaysTotal, snapshot.currency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.testTag("dashboard_recent_payments_total")
                                    )
                                }
                                // Mini 7-day payment activity spark bars
                                Canvas(
                                    modifier = Modifier
                                        .width(110.dp)
                                        .height(34.dp)
                                        .testTag("dashboard_recent_payment_spark_chart")
                                ) {
                                    val maxBucket = max(1.0, last7DaysBuckets.maxOrNull() ?: 1.0)
                                    val barGap = 4f
                                    val barW = ((size.width - barGap * 6) / 7f).coerceAtLeast(4f)
                                    last7DaysBuckets.forEachIndexed { idx, amt ->
                                        val h = if (amt > 0.0) {
                                            ((amt / maxBucket) * (size.height - 4f)).toFloat().coerceAtLeast(6f)
                                        } else 4f
                                        val x = idx * (barW + barGap)
                                        drawRoundRect(
                                            color = if (amt > 0.0) OfficialTurquoise else Color.White.copy(alpha = 0.28f),
                                            topLeft = Offset(x, size.height - h),
                                            size = Size(barW, h),
                                            cornerRadius = CornerRadius(4f, 4f)
                                        )
                                    }
                                }
                            }
                            val latestPayment = recentPayments.firstOrNull()
                            if (latestPayment != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "آخر دفعة: ${latestPayment.customerName} (${Formatters.formatAmount(latestPayment.transaction.amount, latestPayment.transaction.currency)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("dashboard_latest_payment_summary")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Main Screen Customers Directory: Name, Outstanding Balance, Phone Number + Select Customers + Send Messages
        item(key = "main_customers_balances_directory") {
            SectionCard(modifier = Modifier.testTag("dashboard_customers_balance_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.People,
                            contentDescription = null,
                            tint = OfficialBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "العملاء وأرصدتهم وأرقام هواتفهم (${filteredDisplayCustomers.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = Formatters.formatAmount(fullTotalBalance, settings.defaultCurrency),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = DebtRed
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            isCustomerSelectionMode = !isCustomerSelectionMode
                            if (!isCustomerSelectionMode) {
                                selectedCustomerKeys.clear()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_select_customers_btn")
                    ) {
                        Icon(
                            imageVector = if (isCustomerSelectionMode) Icons.Default.Close else Icons.Default.SelectAll,
                            contentDescription = "تحديد العملاء",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isCustomerSelectionMode) "إلغاء التحديد" else "تحديد العملاء",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isCustomerSelectionMode && filteredDisplayCustomers.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                if (selectedCustomerKeys.size == filteredDisplayCustomers.size) {
                                    selectedCustomerKeys.clear()
                                } else {
                                    selectedCustomerKeys.clear()
                                    selectedCustomerKeys.addAll(filteredDisplayCustomers.map { it.key })
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_select_all_customers_btn")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = "تحديد الكل", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (selectedCustomerKeys.size == filteredDisplayCustomers.size) "إلغاء الكل" else "تحديد الكل")
                        }
                    }
                }

                if (filteredDisplayCustomers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val chosen = if (isCustomerSelectionMode && selectedCustomerKeys.isNotEmpty()) {
                                filteredDisplayCustomers.filter { it.key in selectedCustomerKeys }
                            } else {
                                filteredDisplayCustomers
                            }
                            batchDispatchTargets = chosen
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_send_balance_messages_btn")
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        val btnText = if (isCustomerSelectionMode && selectedCustomerKeys.isNotEmpty()) {
                            "إرسال رسالة بالرصيد للمحددين (${selectedCustomerKeys.size})"
                        } else {
                            "إرسال رسالة لكل عميل برصيده"
                        }
                        Text(btnText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                if (filteredDisplayCustomers.isEmpty()) {
                    Text(
                        text = "لا يوجد عملاء مسجلون حتى الآن. أضف عميلاً جديداً أو استورد قاعدة بيانات.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredDisplayCustomers.take(12).forEachIndexed { idx, row ->
                        val isChecked = row.key in selectedCustomerKeys
                        val balanceColor = if (row.balanceDue > 0.01) DebtRed else PaidGreen
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isCustomerSelectionMode) {
                                        if (isChecked) selectedCustomerKeys.remove(row.key)
                                        else selectedCustomerKeys.add(row.key)
                                    } else if (row.customerId != null) {
                                        onNavigateCustomerDetails(row.customerId)
                                    }
                                }
                                .padding(vertical = 6.dp)
                                .testTag("dashboard_customer_row_${row.key}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isCustomerSelectionMode) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (!isChecked) selectedCustomerKeys.add(row.key)
                                        } else {
                                            selectedCustomerKeys.remove(row.key)
                                        }
                                    },
                                    modifier = Modifier.testTag("dashboard_customer_checkbox_${row.key}")
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("dashboard_customer_name_${row.key}")
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = "رقم الهاتف",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = row.phoneNumber.ifBlank { "بدون رقم هاتف" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("dashboard_customer_phone_${row.key}")
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Formatters.formatAmount(row.balanceDue, settings.defaultCurrency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = balanceColor,
                                    modifier = Modifier.testTag("dashboard_customer_balance_${row.key}")
                                )
                                Text(
                                    text = if (row.balanceDue > 0.01) "عليه" else if (row.balanceDue < -0.01) "له رصيد" else "خالص",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = balanceColor
                                )
                            }
                            IconButton(
                                onClick = { batchDispatchTargets = listOf(row) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_customer_send_msg_btn_${row.key}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sms,
                                    contentDescription = "إرسال رسالة للعميل ${row.fullName}",
                                    tint = OfficialBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (idx < filteredDisplayCustomers.take(12).lastIndex) {
                            HorizontalDivider(color = alphaDividerColor())
                        }
                    }
                    if (filteredDisplayCustomers.size > 12) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = onNavigateCustomers,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("عرض جميع العملاء (${filteredDisplayCustomers.size})")
                        }
                    }
                }
            }
        }

        item(key = "monthly_overview_chart") {
            val outstandingDebtVal = if (debtUiState.debts.isNotEmpty()) {
                debtUiState.totalPendingAmount
            } else {
                snapshot.outstandingBalance
            }
            val nowCal = remember { Calendar.getInstance() }
            val monthEndMillis = remember(nowCal.timeInMillis) {
                (nowCal.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }.timeInMillis
            }
            val daysRemainingInMonth = remember(nowCal.timeInMillis) {
                (nowCal.getActualMaximum(Calendar.DAY_OF_MONTH) - nowCal.get(Calendar.DAY_OF_MONTH)).coerceAtLeast(0)
            }
            val paidThisMonthTotal = remember(snapshot.collectedThisMonth, debtUiState.debts) {
                snapshot.collectedThisMonth + debtUiState.debts
                    .filter { it.status == DebtStatuses.PAID }
                    .sumOf { it.amount }
            }
            val upcomingMonthAlerts = remember(
                debtUiState.debts,
                transactions,
                reminders,
                customers,
                snapshot.currency,
                daysRemainingInMonth
            ) {
                DebtDeadlineNotifier.evaluateDueAlerts(
                    debts = debtUiState.debts,
                    transactions = transactions,
                    reminders = reminders,
                    customers = customers,
                    currency = snapshot.currency,
                    nowMillis = System.currentTimeMillis(),
                    leadDays = daysRemainingInMonth
                ).filter {
                    it.urgency == DeadlineUrgency.APPROACHING && it.dueDateMillis <= monthEndMillis
                }
            }
            MonthlyDebtOverviewCard(
                totalOutstanding = outstandingDebtVal,
                paidThisMonth = paidThisMonthTotal,
                upcomingDeadlines = upcomingMonthAlerts,
                currency = snapshot.currency,
                currentDayOfMonth = nowCal.get(Calendar.DAY_OF_MONTH),
                daysInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH),
                monthTitle = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("ar")).format(nowCal.time)
            )
        }

        item(key = "top_customers_debt_pie_chart") {
            TopCustomersDebtPieChartCard(
                customers = customers,
                customerSummaries = debtUiState.customerSummaries,
                currency = settings.defaultCurrency,
                onOpenCustomerDetails = onNavigateCustomerDetails
            )
        }

        // Pending Transfers Alert
        if (snapshot.unpostedTransfersCount > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNavigateTransfers)
                        .testTag("pending_transfers_alert_card"),
                    colors = CardDefaults.cardColors(containerColor = WarningOrange.copy(alpha = 0.12f)),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CurrencyExchange,
                                contentDescription = "حوالات معلقة",
                                tint = WarningOrange
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "يوجد ${snapshot.unpostedTransfersCount} حوالة بانتظار المطابقة أو الاعتماد",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "الحوالات المعلقة لا تؤثر على أرصدة العملاء حتى يتم اعتمادها",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "مراجعة",
                            style = MaterialTheme.typography.labelLarge,
                            color = WarningOrange,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "إجمالي الديون",
                        value = Formatters.formatAmount(snapshot.totalDebtsAndOpening, snapshot.currency),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        accentColor = DebtRed,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateReports
                    )
                    KpiMetricCard(
                        title = "إجمالي المدفوعات",
                        value = Formatters.formatAmount(snapshot.totalPaymentsAndCredits, snapshot.currency),
                        icon = Icons.AutoMirrored.Filled.TrendingDown,
                        accentColor = PaidGreen,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateReports
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "تحصيل اليوم",
                        value = Formatters.formatAmount(snapshot.collectedToday, snapshot.currency),
                        icon = Icons.Default.Payments,
                        accentColor = OfficialBlue,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateTransactions
                    )
                    KpiMetricCard(
                        title = "أرصدة دائنة للعملاء",
                        value = Formatters.formatAmount(snapshot.customerCreditBalance, snapshot.currency),
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = OfficialNavy,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateCustomers
                    )
                }
            }
        }

        // Quick Actions
        item(key = "quick_actions") {
            SectionCard {
                Text(
                    text = "إجراءات سريعة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onNavigateAddDebt,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_add_debt_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = DebtRed)
                    ) {
                        Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة دين")
                    }
                    Button(
                        onClick = onNavigateAddPayment,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_add_payment_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = PaidGreen)
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تسجيل سداد")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateAddCustomer,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_add_customer_btn")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("عميل جديد", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onNavigateTransfers,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_transfers_btn")
                    ) {
                        Icon(Icons.Default.CurrencyExchange, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("الحوالات", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateSms,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_sms_btn")
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تذكير SMS", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onNavigateImport,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_import_btn")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("استيراد", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onNavigateAiAssistant,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_ai_btn")
                    ) {
                        Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("المساعد", maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val iconPalette = LocalAppIconTintPalette.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateYemenFinance,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_yemen_finance_btn")
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = iconPalette.primaryTint, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("صرافو اليمن", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onNavigateIconChanger,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_icon_changer_btn")
                    ) {
                        Icon(Icons.Default.Apps, contentDescription = null, tint = iconPalette.secondaryTint, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("الأيقونات", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onNavigateReminders,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_auto_reminders_btn")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = iconPalette.highlightTint, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تذكير للكل", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item(key = "physical_quick_access_strip") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PhysicalQuickAccessPanel(
                    title = "وصول سريع (جهة اتصال / صورة / ملف / موقع)",
                    compact = true,
                    onContactPicked = { picked ->
                        physicalActionNotice = "جهة الاتصال: ${picked.displayName} ${picked.phoneNumber}"
                    },
                    onPhotoPicked = { media ->
                        physicalActionNotice = "تم اختيار الصورة: ${media.displayName}"
                    },
                    onFilePicked = { file ->
                        physicalActionNotice = "تم فتح الملف: ${file.displayName}"
                    },
                    onLocationPicked = { loc ->
                        physicalActionNotice = "الإحداثيات الحالية: ${loc.formattedCoords}"
                        openLocationInMaps(context, loc.latitude, loc.longitude, settings.storeName)
                    },
                    onStatusMessage = { msg -> physicalActionNotice = msg }
                )
                physicalActionNotice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialBlue,
                        modifier = Modifier.testTag("dashboard_physical_notice")
                    )
                }
            }
        }

        if (debtUiState.customerSummaries.isNotEmpty()) {
            item(key = "customer_debt_summaries") {
                SectionCard(modifier = Modifier.testTag("dashboard_customer_debt_summary_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ملخص الديون لكل عميل",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "الإجمالي القائم: ${Formatters.formatAmount(debtUiState.globalOutstandingDebt, snapshot.currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = DebtRed,
                            modifier = Modifier.testTag("dashboard_global_outstanding_debt")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    debtUiState.customerSummaries.take(5).forEach { summary ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${summary.customerName} (${summary.debtCount} ديون)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "مدفوع: ${Formatters.formatAmount(summary.totalPaid, snapshot.currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PaidGreen
                                )
                            }
                            Text(
                                text = Formatters.formatAmount(summary.remainingDebt, snapshot.currency),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = if (summary.remainingDebt > 0.01) DebtRed else PaidGreen
                            )
                        }
                    }
                }
            }
        }

        // Registered Debts from Room DebtDao (via DebtViewModel)
        item(key = "debts_section_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "قائمة الديون (${debtUiState.filteredDebts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("debts_section_header")
                    )
                    FilledTonalButton(
                        onClick = { showQuickAddDebtModal = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_quick_add_debt_modal_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة سريعة (AI)")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val exportFilterLabel = debtUiState.selectedStatusFilter ?: "جميع الديون"
                    OutlinedButton(
                        onClick = {
                            val doc = DebtReportExporter.buildDebtReportDocument(
                                debts = debtUiState.filteredDebts,
                                currency = settings.defaultCurrency,
                                storeName = settings.storeName,
                                filterLabel = exportFilterLabel,
                                customersFallback = customers
                            )
                            StatementExporter.shareExportedFile(context, "DebtReport.pdf", "application/pdf") {
                                StatementExporter.exportPdf(it, doc)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_export_debts_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تصدير PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            val doc = DebtReportExporter.buildDebtReportDocument(
                                debts = debtUiState.filteredDebts,
                                currency = settings.defaultCurrency,
                                storeName = settings.storeName,
                                filterLabel = exportFilterLabel,
                                customersFallback = customers
                            )
                            StatementExporter.shareExportedFile(context, "DebtReport.csv", "text/csv") {
                                StatementExporter.exportCsv(it, doc)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_export_debts_csv_btn")
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تصدير CSV")
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = debtUiState.selectedStatusFilter == null,
                        onClick = { debtViewModel.setStatusFilter(null) },
                        label = { Text("الكل (${debtUiState.debts.size})") }
                    )
                    listOf(
                        DebtStatuses.PENDING,
                        DebtStatuses.PARTIAL,
                        DebtStatuses.PAID,
                        DebtStatuses.OVERDUE
                    ).forEach { statusOption ->
                        FilterChip(
                            selected = debtUiState.selectedStatusFilter == statusOption,
                            onClick = { debtViewModel.setStatusFilter(statusOption) },
                            label = { Text(statusOption) }
                        )
                    }
                }
            }
        }

        if (debtUiState.filteredDebts.isEmpty()) {
            item(key = "debts_empty_state") {
                EmptyStateView(
                    icon = Icons.Default.AddCard,
                    title = "لا توجد ديون مسجلة في هذه القائمة",
                    description = "اضغط على زر إضافة دين لإدراج سجل دين جديد في قاعدة البيانات المحلية.",
                    actionLabel = "إضافة دين",
                    onAction = onNavigateAddDebt
                )
            }
        } else {
            items(debtUiState.filteredDebts, key = { "debt_${it.id}" }) { debt ->
                val isPaid = debt.status == DebtStatuses.PAID
                val statusColor = when (debt.status) {
                    DebtStatuses.PAID -> PaidGreen
                    DebtStatuses.PARTIAL -> WarningOrange
                    else -> DebtRed
                }
                SectionCard(
                    modifier = Modifier
                        .clickable { selectedDebtId = debt.id }
                        .testTag("debt_item_${debt.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = debt.customerName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = debt.dueDate?.let { "الاستحقاق: ${Formatters.formatDate(it)}" }
                                    ?: "بدون موعد استحقاق",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatAmount(debt.amount, settings.defaultCurrency),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = debt.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                val nextStatus = if (isPaid) DebtStatuses.PENDING else DebtStatuses.PAID
                                debtViewModel.updateDebtStatus(debt, nextStatus)
                            },
                            modifier = Modifier.testTag("debt_toggle_status_${debt.id}")
                        ) {
                            Text(if (isPaid) "إعادة إلى غير مدفوع" else "تحديد كمدفوع")
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "أحدث المعاملات المالية",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "عرض الكل",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .clickable(onClick = onNavigateTransactions)
                        .padding(8.dp)
                )
            }
        }

        if (transactions.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "لا توجد معاملات مالية بعد",
                    description = "ابدأ بإضافة عميل جديد أو استيراد قاعدة بيانات أو تسجيل حوالة واردة.",
                    actionLabel = "إضافة عميل جديد",
                    onAction = onNavigateAddCustomer
                )
            }
        } else {
            items(transactions.take(6), key = { it.transaction.id }) { item ->
                val tx = item.transaction
                val isDebit = tx.signedImpact >= 0
                SectionCard(
                    modifier = Modifier.clickable { onNavigateCustomerDetails(tx.customerId) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.customerName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${tx.title} • ${Formatters.formatDate(tx.transactionDate)}" +
                                    if (tx.isReversed) " (معكوسة)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${if (isDebit) "+" else "-"}${Formatters.formatAmount(tx.amount, tx.currency)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (tx.isReversed) MaterialTheme.colorScheme.onSurfaceVariant
                            else if (isDebit) DebtRed else PaidGreen
                        )
                    }
                }
            }
        }
    }
    }

    if (selectedDebt != null) {
        val normalizedDebtName = Formatters.normalizeName(selectedDebt.customerName)
        val matchedCustomer = remember(customers, normalizedDebtName) {
            customers.firstOrNull {
                Formatters.normalizeName(it.customer.fullName) == normalizedDebtName
            }
        }
        val matchedTransactions = remember(transactions, matchedCustomer, normalizedDebtName) {
            transactions.filter { txItem ->
                if (matchedCustomer != null) {
                    txItem.transaction.customerId == matchedCustomer.customer.id
                } else {
                    Formatters.normalizeName(txItem.customerName) == normalizedDebtName
                }
            }
        }
        val matchedPayments = remember(debtUiState.payments, selectedDebt, normalizedDebtName) {
            debtUiState.payments.filter { p ->
                p.debtId == selectedDebt.id ||
                    (p.debtId == null && Formatters.normalizeName(p.customerName) == normalizedDebtName)
            }
        }
        DebtDetailsBottomSheet(
            debt = selectedDebt,
            currency = settings.defaultCurrency,
            customerTransactions = matchedTransactions,
            matchedCustomer = matchedCustomer,
            onToggleStatus = { targetDebt, nextStatus ->
                debtViewModel.updateDebtStatus(targetDebt, nextStatus)
            },
            onOpenCustomerProfile = onNavigateCustomerDetails,
            onDismiss = { selectedDebtId = null },
            debtPayments = matchedPayments,
            onRecordPartialPayment = { targetDebt, amount, method, notes ->
                debtViewModel.recordPartialPayment(
                    debt = targetDebt,
                    amount = amount,
                    paymentMethod = method,
                    notes = notes,
                    customerId = matchedCustomer?.customer?.id
                )
            }
        )
    }

    if (showQuickAddDebtModal) {
        AddDebtModalDialog(
            customers = customers,
            currency = settings.defaultCurrency,
            aiParseState = debtAiParseState,
            onParseWithAi = { desc -> viewModel.parseDebtDescriptionWithAi(desc) },
            onResetAiState = { viewModel.resetDebtAiParseState() },
            onSaveDebt = { customerName, amount, dueDateMillis, status ->
                debtViewModel.addDebt(
                    customerName = customerName,
                    amount = amount,
                    dueDate = dueDateMillis,
                    status = status
                )
            },
            onDismiss = { showQuickAddDebtModal = false }
        )
    }

    batchDispatchTargets?.let { targets ->
        BatchBalanceMessageDialog(
            targets = targets,
            fullTotalBalance = fullTotalBalance,
            currency = settings.defaultCurrency,
            storeName = settings.storeName,
            contactPhone = settings.contactPhone,
            onSendSingleSms = { row, messageText ->
                viewModel.logSmsAction(
                    customerId = row.customerId,
                    customerName = row.fullName,
                    phoneNumber = row.phoneNumber,
                    channel = "SMS",
                    messageBody = messageText,
                    status = if (row.phoneNumber.isBlank()) "LOGGED_NO_PHONE" else "SENT"
                )
                if (row.phoneNumber.isNotBlank()) {
                    SmsHelper.openSmsApp(context, row.phoneNumber, messageText)
                }
            },
            onSendSingleWhatsApp = { row, messageText ->
                viewModel.logSmsAction(
                    customerId = row.customerId,
                    customerName = row.fullName,
                    phoneNumber = row.phoneNumber,
                    channel = "WHATSAPP",
                    messageBody = messageText,
                    status = if (row.phoneNumber.isBlank()) "LOGGED_NO_PHONE" else "SENT"
                )
                if (row.phoneNumber.isNotBlank()) {
                    SmsHelper.openWhatsApp(context, row.phoneNumber, messageText)
                }
            },
            onSendAllConfirmed = { list ->
                val payload = list.map { row ->
                    CustomerBalanceMessageTarget(
                        customerId = row.customerId,
                        customerName = row.fullName,
                        phoneNumber = row.phoneNumber,
                        dueAmountOnCustomer = row.balanceDue,
                        fullTotalBalance = fullTotalBalance
                    )
                }
                viewModel.sendBatchBalanceMessages(
                    targets = payload,
                    currency = settings.defaultCurrency,
                    storeName = settings.storeName,
                    contactPhone = settings.contactPhone,
                    channel = "SMS"
                ) { sentCount, _ ->
                    physicalActionNotice = "تم إرسال وتسجيل رسالة الرصيد لـ ${list.size} عميل (أُرسلت: $sentCount)"
                    // If single recipient has a valid phone, also open SMS composer convenience
                    val singleWithPhone = if (list.size == 1) list.firstOrNull { it.phoneNumber.isNotBlank() } else null
                    if (singleWithPhone != null) {
                        val msg = SmsHelper.buildCustomerBalanceMessage(
                            customerName = singleWithPhone.fullName,
                            dueAmountOnCustomer = singleWithPhone.balanceDue,
                            fullTotalBalance = fullTotalBalance,
                            currency = settings.defaultCurrency,
                            storeName = settings.storeName,
                            contactPhone = settings.contactPhone
                        )
                        SmsHelper.openSmsApp(context, singleWithPhone.phoneNumber, msg)
                    }
                    batchDispatchTargets = null
                    isCustomerSelectionMode = false
                    selectedCustomerKeys.clear()
                }
            },
            onDismiss = { batchDispatchTargets = null }
        )
    }
}

@Composable
private fun alphaDividerColor(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

@Composable
private fun BatchBalanceMessageDialog(
    targets: List<DashboardCustomerBalanceRow>,
    fullTotalBalance: Double,
    currency: String,
    storeName: String,
    contactPhone: String,
    onSendSingleSms: (DashboardCustomerBalanceRow, String) -> Unit,
    onSendSingleWhatsApp: (DashboardCustomerBalanceRow, String) -> Unit,
    onSendAllConfirmed: (List<DashboardCustomerBalanceRow>) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("batch_balance_message_dialog"),
        title = {
            Text(
                text = "إرسال رسالة برصيد كل عميل (${targets.size})",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        color = OfficialBlue.copy(alpha = 0.1f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "الرصيد الإجمالي الكامل في النظام: ${Formatters.formatAmount(fullTotalBalance, currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = OfficialBlue,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                items(targets, key = { it.key }) { row ->
                    val composed = remember(row, fullTotalBalance, currency, storeName, contactPhone) {
                        SmsHelper.buildCustomerBalanceMessage(
                            customerName = row.fullName,
                            dueAmountOnCustomer = row.balanceDue,
                            fullTotalBalance = fullTotalBalance,
                            currency = currency,
                            storeName = storeName,
                            contactPhone = contactPhone
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${row.fullName} • ${row.phoneNumber.ifBlank { "بدون رقم" }}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = Formatters.formatAmount(row.balanceDue, currency),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = DebtRed
                                )
                            }
                            Text(
                                text = composed,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSendSingleSms(row, composed) },
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                ) {
                                    Text("SMS", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onSendSingleWhatsApp(row, composed) },
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                ) {
                                    Text("واتساب", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSendAllConfirmed(targets) },
                colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                modifier = Modifier.testTag("batch_balance_send_all_confirm_btn")
            ) {
                Text("إرسال وحفظ للجميع (${targets.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}

@Composable
private fun MonthlyDebtOverviewCard(
    totalOutstanding: Double,
    paidThisMonth: Double,
    upcomingDeadlines: List<DebtDeadlineAlert>,
    currency: String,
    currentDayOfMonth: Int,
    daysInMonth: Int,
    monthTitle: String
) {
    val upcomingTotal = remember(upcomingDeadlines) { upcomingDeadlines.sumOf { it.amount } }
    SectionCard(modifier = Modifier.testTag("dashboard_monthly_chart_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = OfficialBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "التحليل الشهري والالتزامات ($monthTitle)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = WarningOrange.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "${upcomingDeadlines.size} مواعيد",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningOrange,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "القائم المتبقي",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatAmount(totalOutstanding, currency),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = DebtRed,
                    modifier = Modifier.testTag("dashboard_monthly_outstanding_value")
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "المسدد هذا الشهر",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatAmount(paidThisMonth, currency),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PaidGreen,
                    modifier = Modifier.testTag("dashboard_monthly_paid_value")
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "استحقاقات قادمة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatAmount(upcomingTotal, currency),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = WarningOrange,
                    modifier = Modifier.testTag("dashboard_monthly_upcoming_value")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        val gridLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
                .testTag("dashboard_monthly_overview_chart")
        ) {
            val chartHeight = size.height - 26f
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                val y = chartHeight * (1f - frac)
                drawLine(
                    color = gridLineColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.5f,
                    pathEffect = dashEffect
                )
            }

            val maxVal = max(1.0, max(totalOutstanding, max(paidThisMonth, upcomingTotal)))
            val bars = listOf(
                totalOutstanding to DebtRed,
                paidThisMonth to PaidGreen,
                upcomingTotal to WarningOrange
            )
            val slotW = size.width / bars.size
            val barW = (slotW * 0.42f).coerceAtLeast(24f)

            bars.forEachIndexed { index, (amount, color) ->
                val ratio = (amount / maxVal).toFloat().coerceIn(0f, 1f)
                val barH = if (amount > 0.0) (ratio * (chartHeight - 10f)).coerceAtLeast(10f) else 6f
                val left = index * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(color, color.copy(alpha = 0.65f))
                    ),
                    topLeft = Offset(left, chartHeight - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(14f, 14f)
                )
            }

            // Current-month timeline strip (days 1..daysInMonth) at bottom
            val timelineY = size.height - 10f
            drawLine(
                color = OfficialBlue.copy(alpha = 0.28f),
                start = Offset(12f, timelineY),
                end = Offset(size.width - 12f, timelineY),
                strokeWidth = 4f
            )
            val usableW = (size.width - 24f).coerceAtLeast(1f)
            val safeDays = daysInMonth.coerceAtLeast(1)
            val todayX = 12f + ((currentDayOfMonth - 1).toFloat() / (safeDays - 1).coerceAtLeast(1)) * usableW
            drawCircle(
                color = OfficialBlue,
                radius = 6f,
                center = Offset(todayX, timelineY)
            )
            val cal = Calendar.getInstance()
            upcomingDeadlines.forEach { alert ->
                cal.timeInMillis = alert.dueDateMillis
                val day = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, safeDays)
                val x = 12f + ((day - 1).toFloat() / (safeDays - 1).coerceAtLeast(1)) * usableW
                drawCircle(
                    color = WarningOrange,
                    radius = 7f,
                    center = Offset(x, timelineY)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            Text("المتبقي", style = MaterialTheme.typography.labelSmall, color = DebtRed)
            Text("المدفوع", style = MaterialTheme.typography.labelSmall, color = PaidGreen)
            Text("مواعيد الشهر", style = MaterialTheme.typography.labelSmall, color = WarningOrange)
        }

        if (upcomingDeadlines.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_monthly_deadlines_list"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "أقرب مواعيد السداد هذا الشهر:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                upcomingDeadlines.take(3).forEach { alert ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${alert.customerName} • ${Formatters.formatDate(alert.dueDateMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (alert.amount > 0.0) {
                            Text(
                                text = Formatters.formatAmount(alert.amount, alert.currency),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = WarningOrange
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class HubTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
fun MoreHubScreen(
    onOpenTransactions: () -> Unit,
    onOpenStatements: () -> Unit,
    onOpenSmsMessaging: () -> Unit,
    onOpenSmsTemplates: () -> Unit,
    onOpenSmsHistory: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenAiDeveloper: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenCloudSync: () -> Unit = {},
    onOpenYemenFinance: () -> Unit = {},
    onOpenIconChanger: () -> Unit = {},
    onOpenAppPermissions: () -> Unit = {}
) {
    val iconPalette = LocalAppIconTintPalette.current
    val sections = remember(iconPalette) {
        listOf(
            "العمليات والكشوفات" to listOf(
                HubTile("بنوك وشركات صرافة اليمن", "دليل 33 بنكاً وشركة صرافة ومحفظة + محلل رسائل الحوالات AI", Icons.Default.AccountBalance, iconPalette.primaryTint, onOpenYemenFinance),
                HubTile("المعاملات المالية", "دفتر القيود الكامل والعكس المحاسبي", Icons.AutoMirrored.Filled.ReceiptLong, iconPalette.secondaryTint, onOpenTransactions),
                HubTile("كشوفات حساب العملاء", "كشف حساب تفصيلي وتصدير PDF / Excel / CSV", Icons.Default.Description, iconPalette.primaryTint, onOpenStatements),
                HubTile("التقارير المالية", "تحليلات الديون والتحصيلات والشركات", Icons.Default.Assessment, iconPalette.highlightTint, onOpenStatements)
            ),
            "الرسائل والتذكيرات التلقائية" to listOf(
                HubTile("التذكير التلقائي لجميع العملاء", "جدولة وتوليد تذكيرات ذكية لكل العملاء المدينين ومصمم AI", Icons.Default.NotificationsActive, WarningOrange, onOpenReminders),
                HubTile("إرسال SMS وواتساب", "تجهيز وإرسال التذكيرات للعملاء", Icons.Default.Sms, iconPalette.primaryTint, onOpenSmsMessaging),
                HubTile("قوالب الرسائل", "تعديل القوالب والمتغيرات التلقائية", Icons.Default.Description, iconPalette.secondaryTint, onOpenSmsTemplates),
                HubTile("سجل الرسائل", "متابعة الرسائل المجهزة والمفتوحة", Icons.Default.History, iconPalette.primaryTint, onOpenSmsHistory)
            ),
            "السحابة والنسخ الاحتياطي" to listOf(
                HubTile("المزامنة والربط بـ Google Drive", "ربط حساب Google Drive فقط مع مزامنة يومية تلقائية", Icons.Default.CloudSync, iconPalette.primaryTint, onOpenCloudSync),
                HubTile("استيراد قواعد البيانات", "SQLite / CSV / XLSX / JSON / PDF", Icons.Default.UploadFile, iconPalette.secondaryTint, onOpenImport),
                HubTile("النسخ الاحتياطي والاستعادة", "ملف SmartDebtManager-backup.json", Icons.Default.Backup, iconPalette.highlightTint, onOpenBackup)
            ),
            "الذكاء الاصطناعي والتطوير" to listOf(
                HubTile("المساعد المحاسبي الذكي", "تحليلات فورية من قاعدة البيانات وخطط تحصيل AI", Icons.Default.Psychology, iconPalette.primaryTint, onOpenAiAssistant),
                HubTile("المطور الذكي والفحص", "فحص السلامة والاختبارات والتشخيص", Icons.Default.Build, iconPalette.secondaryTint, onOpenAiDeveloper)
            ),
            "التخصيص والإعدادات وحول التطبيق" to listOf(
                HubTile("مغيّر الأيقونات والأنماط", "تبديل أيقونة التطبيق الرئيسية وألوان الأيقونات والشكل الحديث", Icons.Default.Apps, iconPalette.secondaryTint, onOpenIconChanger),
                HubTile("إعدادات المظهر", "الألوان، الوضع الليلي، الخطوط، الأنماط", Icons.Default.Palette, iconPalette.primaryTint, onOpenAppearance),
                HubTile("صلاحيات التطبيق والخصوصية", "إدارة أذونات الإشعارات وجهات الاتصال والموقع", Icons.Default.VerifiedUser, iconPalette.highlightTint, onOpenAppPermissions),
                HubTile("إعدادات التطبيق", "السياسات المحاسبية، أسعار الصرف، الخصوصية", Icons.Default.Settings, iconPalette.secondaryTint, onOpenAppSettings),
                HubTile("حول التطبيق", "مدير الديون الذكي برو SMS", Icons.Default.Info, iconPalette.primaryTint, onOpenAbout)
            )
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AppTopBar(title = "جميع الوحدات والأدوات", subtitle = "جميع الوحدات والأدوات المتكاملة")
        }
        sections.forEach { (header, tiles) ->
            item {
                Text(
                    text = header,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(tiles, key = { it.title }) { tile ->
                SectionCard(
                    modifier = Modifier
                        .clickable(onClick = tile.onClick)
                        .testTag("hub_item_${tile.title}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tile.tint.copy(alpha = 0.12f)
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = tile.title,
                                tint = tile.tint,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = tile.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = tile.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
