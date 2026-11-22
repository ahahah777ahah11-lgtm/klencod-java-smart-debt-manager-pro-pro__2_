@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.io.DebtReportExporter
import com.example.data.io.StatementExporter
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.entity.Customer
import com.example.data.local.entity.CustomerStatus
import com.example.domain.Formatters
import com.example.domain.SmsHelper
import com.example.domain.TransferMatcher
import com.example.ui.components.AppTopBar
import com.example.ui.components.BalanceBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.CustomerMonthlyTrendsCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PhysicalQuickAccessPanel
import com.example.ui.components.SectionCard
import com.example.ui.components.TransferStatusBadge
import com.example.ui.components.WarningBanner
import com.example.ui.components.openLocationInMaps
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.CustomerFilter
import com.example.ui.viewmodel.CustomerSort
import com.example.ui.viewmodel.CustomerViewModel
import com.example.ui.viewmodel.MainViewModel
import java.util.UUID

@Composable
fun CustomersScreen(
    customerViewModel: CustomerViewModel,
    onOpenCustomerDetails: (Long) -> Unit,
    onOpenAddCustomer: () -> Unit,
    onOpenSms: (Long) -> Unit,
    onOpenStatement: (Long) -> Unit
) {
    val uiState by customerViewModel.uiState.collectAsStateWithLifecycle()
    var showBatchMarkPaidConfirm by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (!uiState.isSelectionMode) {
                FloatingActionButton(
                    onClick = onOpenAddCustomer,
                    modifier = Modifier.testTag("customers_fab_add")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة عميل")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "العملاء (${uiState.filteredCustomers.size + uiState.filteredDirectoryRecords.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("customers_header_title")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { customerViewModel.toggleSelectionMode() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("customers_toggle_multiselect_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckBox,
                            contentDescription = "تحديد متعدد",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (uiState.isSelectionMode) "إنهاء" else "تحديد")
                    }
                    Button(
                        onClick = onOpenAddCustomer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("customers_add_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة عميل")
                    }
                }
            }

            if (!uiState.statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                WarningBanner(
                    text = uiState.statusMessage!!,
                    isError = false,
                    modifier = Modifier
                        .clickable { customerViewModel.clearStatusMessage() }
                        .testTag("customers_batch_status_banner")
                )
            }

            if (uiState.isSelectionMode) {
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customers_selection_action_bar"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "تم تحديد ${uiState.selectedCount}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("customers_selection_count")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { customerViewModel.selectAllVisible() },
                                    modifier = Modifier.testTag("customers_select_all_btn")
                                ) {
                                    Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تحديد الكل")
                                }
                                TextButton(
                                    onClick = { customerViewModel.exitSelectionMode() },
                                    modifier = Modifier.testTag("customers_clear_selection_btn")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("إلغاء")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showBatchMarkPaidConfirm = true },
                                enabled = uiState.selectedCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("customers_batch_mark_paid_btn")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تحديد كمدفوع")
                            }
                            Button(
                                onClick = { showBatchDeleteConfirm = true },
                                enabled = uiState.selectedCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = DebtRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("customers_batch_delete_btn")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("حذف المحدد")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { customerViewModel.setSearchQuery(it) },
                label = { Text("بحث بالاسم، رقم الهاتف، أو رقم الحساب") },
                placeholder = { Text("اكتب اسم العميل أو رقم الهاتف للتصفية الفورية...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "بحث") },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { customerViewModel.setSearchQuery("") },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customers_search_input")
            )

            if (!uiState.isSelectionMode) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomerFilter.entries.forEach { f ->
                        FilterChip(
                            selected = uiState.filter == f,
                            onClick = { customerViewModel.setFilter(f) },
                            label = {
                                val label = when {
                                    f == CustomerFilter.DUPLICATES && uiState.duplicateIds.isNotEmpty() ->
                                        "${f.label} (${uiState.duplicateIds.size})"
                                    f == CustomerFilter.OVERDUE && uiState.overdueCustomerIds.isNotEmpty() ->
                                        "${f.label} (${uiState.overdueCustomerIds.size})"
                                    else -> f.label
                                }
                                Text(label)
                            },
                            modifier = Modifier.testTag("customers_filter_chip_${f.name}")
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الترتيب:", style = MaterialTheme.typography.labelMedium)
                    CustomerSort.entries.forEach { s ->
                        TextButton(onClick = { customerViewModel.setSort(s) }) {
                            Text(
                                text = s.label,
                                fontWeight = if (uiState.sort == s) FontWeight.Bold else FontWeight.Normal,
                                color = if (uiState.sort == s) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            val isListEmpty = uiState.filteredCustomers.isEmpty() && uiState.filteredDirectoryRecords.isEmpty()
            if (isListEmpty) {
                EmptyStateView(
                    icon = Icons.Default.People,
                    title = "لا يوجد عملاء مطابقون",
                    description = "أضف عميلاً جديداً أو غيّر خيارات البحث والفلتر.",
                    actionLabel = "إضافة عميل",
                    onAction = onOpenAddCustomer
                )
            } else {
                LazyColumn(
                    modifier = Modifier.testTag("customers_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(uiState.filteredCustomers, key = { "acct_${it.customer.id}" }) { item ->
                        val isSelected = item.customer.id in uiState.selectedLedgerCustomerIds
                        CustomerListCard(
                            item = item,
                            currency = uiState.currency,
                            isDuplicateFlagged = item.customer.id in uiState.duplicateIds,
                            isOverdue = item.customer.id in uiState.overdueCustomerIds,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    customerViewModel.toggleLedgerCustomerSelection(item.customer.id)
                                } else {
                                    onOpenCustomerDetails(item.customer.id)
                                }
                            },
                            onLongClick = {
                                customerViewModel.toggleLedgerCustomerSelection(item.customer.id)
                            },
                            onToggleSelect = {
                                customerViewModel.toggleLedgerCustomerSelection(item.customer.id)
                            },
                            onSms = { onOpenSms(item.customer.id) },
                            onStatement = { onOpenStatement(item.customer.id) }
                        )
                    }
                    items(uiState.filteredDirectoryRecords, key = { "dir_${it.id}" }) { record ->
                        val isSelected = record.id in uiState.selectedDirectoryCustomerIds
                        CustomerRecordCard(
                            record = record,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    customerViewModel.toggleDirectoryCustomerSelection(record.id)
                                }
                            },
                            onLongClick = {
                                customerViewModel.toggleDirectoryCustomerSelection(record.id)
                            },
                            onToggleSelect = {
                                customerViewModel.toggleDirectoryCustomerSelection(record.id)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showBatchMarkPaidConfirm) {
        ConfirmActionDialog(
            title = "تأكيد التسوية الجماعية للديون",
            message = "سيتم تسجيل سداد الأرصدة المستحقة وتحديث حالة الديون إلى «مدفوع» لعدد ${uiState.selectedCount} عميل محدد.",
            confirmText = "تحديد كمدفوع",
            isDestructive = false,
            onConfirm = {
                showBatchMarkPaidConfirm = false
                customerViewModel.markSelectedDebtsAsPaid()
            },
            onDismiss = { showBatchMarkPaidConfirm = false }
        )
    }

    if (showBatchDeleteConfirm) {
        ConfirmActionDialog(
            title = "تأكيد الحذف الجماعي",
            message = "سيتم حذف ${uiState.selectedCount} عميل محدد وجميع ديونهم ومعاملاتهم المرتبطة نهائياً. هل تريد المتابعة؟",
            confirmText = "حذف المحدد",
            isDestructive = true,
            onConfirm = {
                showBatchDeleteConfirm = false
                customerViewModel.deleteSelectedCustomers()
            },
            onDismiss = { showBatchDeleteConfirm = false }
        )
    }
}

@Composable
private fun CustomerRecordCard(
    record: Customer,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("customer_record_card_${record.id}"),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier.testTag("customer_record_checkbox_${record.id}")
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = record.phone.ifBlank { "بدون هاتف" } +
                        if (record.address.isNotBlank()) " • ${record.address}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = record.status,
                style = MaterialTheme.typography.labelMedium,
                color = OfficialBlue,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CustomerListCard(
    item: CustomerWithBalance,
    currency: String,
    isDuplicateFlagged: Boolean,
    isOverdue: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onSms: () -> Unit,
    onStatement: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("customer_card_${item.customer.id}"),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier.testTag("customer_checkbox_${item.customer.id}")
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.customer.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${item.customer.accountNumber} • ${item.customer.phoneNumber.ifBlank { "بدون هاتف" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isOverdue) {
                        Text(
                            text = "تنبيه: لديه التزام متأخر عن السداد",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = DebtRed,
                            modifier = Modifier.testTag("customer_overdue_badge_${item.customer.id}")
                        )
                    }
                    if (isDuplicateFlagged) {
                        Text(
                            text = "تنبيه: تشابه محتمل مع عميل آخر",
                            style = MaterialTheme.typography.labelSmall,
                            color = DebtRed
                        )
                    }
                }
                BalanceBadge(balance = item.netBalance, currency = currency)
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "الديون: ${Formatters.formatPlainNumber(item.openingBalance + item.totalDebts + item.totalDebitAdjustments)} | السداد: ${Formatters.formatPlainNumber(item.totalPayments + item.totalCreditAdjustments)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    IconButton(onClick = onSms, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Sms, contentDescription = "مراسلة", tint = OfficialBlue)
                    }
                    IconButton(onClick = onStatement, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Description, contentDescription = "كشف الحساب", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerDetailsScreen(
    customerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onAddDebt: (Long) -> Unit,
    onAddPayment: (Long) -> Unit,
    onOpenStatement: (Long) -> Unit,
    onOpenSms: (Long) -> Unit,
    onOpenTransferMatching: (Long) -> Unit
) {
    val context = LocalContext.current
    val customerWithBal by viewModel.observeCustomer(customerId).collectAsStateWithLifecycle(initialValue = null)
    val transactions by viewModel.observeCustomerTransactions(customerId).collectAsStateWithLifecycle(initialValue = emptyList())
    val transfers by viewModel.observeCustomerTransfers(customerId).collectAsStateWithLifecycle(initialValue = emptyList())
    val allDebts by viewModel.debts.collectAsStateWithLifecycle()
    val customerPayments by viewModel.observeCustomerPayments(customerId).collectAsStateWithLifecycle(initialValue = emptyList())
    val allPayments by viewModel.payments.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showArchiveConfirm by remember { mutableStateOf(false) }

    val cwb = customerWithBal
    if (cwb == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(title = "تفاصيل العميل", onBack = onBack)
            EmptyStateView(
                icon = Icons.Default.People,
                title = "جاري التحميل...",
                description = "يتم جلب بيانات العميل من قاعدة البيانات"
            )
        }
        return
    }

    val c = cwb.customer
    val currency = settings.defaultCurrency

    Scaffold(
        topBar = {
            AppTopBar(
                title = c.fullName,
                subtitle = "${c.accountNumber} • ${c.status.labelAr}",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onEdit(c.id) }) {
                        Icon(Icons.Default.Edit, contentDescription = "تعديل العميل")
                    }
                    IconButton(onClick = { showArchiveConfirm = true }) {
                        Icon(
                            imageVector = if (c.status == CustomerStatus.ACTIVE) Icons.Default.Archive else Icons.Default.Restore,
                            contentDescription = "أرشفة أو استعادة"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("رقم الهاتف: ${c.phoneNumber.ifBlank { "-" }}", style = MaterialTheme.typography.bodyMedium)
                            if (c.alternativePhone.isNotBlank()) {
                                Text("هاتف بديل: ${c.alternativePhone}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (c.address.isNotBlank()) {
                                Text("العنوان: ${c.address}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (c.notes.isNotBlank()) {
                                Text("ملاحظات: ${c.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        BalanceBadge(balance = cwb.netBalance, currency = currency)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("تفصيل المعادلة المحاسبية:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    FormulaRow("الرصيد الافتتاحي المدين", cwb.openingBalance, currency)
                    FormulaRow("(+) إجمالي الديون", cwb.totalDebts, currency)
                    FormulaRow("(+) التسويات المدينة", cwb.totalDebitAdjustments, currency)
                    FormulaRow("(-) إجمالي المدفوعات", cwb.totalPayments, currency)
                    FormulaRow("(-) التسويات الدائنة", cwb.totalCreditAdjustments, currency)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    FormulaRow("(=) الرصيد النهائي", cwb.netBalance, currency, bold = true)
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onAddDebt(c.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = DebtRed),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إضافة دين")
                    }
                    Button(
                        onClick = { onAddPayment(c.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تسجيل سداد")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onOpenStatement(c.id) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("كشف حساب")
                    }
                    OutlinedButton(
                        onClick = { onOpenSms(c.id) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("رسالة")
                    }
                    OutlinedButton(
                        onClick = { SmsHelper.openDialer(context, c.phoneNumber) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "اتصال")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val mergedPayments = (customerPayments + allPayments.filter {
                            Formatters.normalizeName(it.customerName) == Formatters.normalizeName(c.fullName)
                        }).distinctBy { it.id }
                        val doc = DebtReportExporter.buildCustomerFinancialReportDocument(
                            customerName = c.fullName,
                            accountNumber = c.accountNumber,
                            phone = c.phoneNumber,
                            customerId = c.id,
                            debts = allDebts,
                            payments = mergedPayments,
                            transactions = transactions,
                            currency = currency,
                            storeName = settings.storeName
                        )
                        StatementExporter.shareExportedFile(
                            context = context,
                            fileName = "CustomerFinancialReport_${c.accountNumber}.pdf",
                            mimeType = "application/pdf"
                        ) { out ->
                            StatementExporter.exportPdf(out, doc)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("customer_export_pdf_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تصدير التقرير المالي للعميل (PDF)")
                }
            }

            item {
                PhysicalQuickAccessPanel(
                    title = "إرفاق وتوثيق سريع للعميل",
                    compact = true,
                    onContactPicked = { picked ->
                        val updatedAlt = picked.phoneNumber.ifBlank { c.alternativePhone }
                        viewModel.updateCustomer(
                            c.copy(alternativePhone = updatedAlt),
                            onSuccess = {},
                            onError = {}
                        )
                    },
                    onPhotoPicked = { media ->
                        val newNotes = listOf(c.notes, "صورة: ${media.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                        viewModel.updateCustomer(c.copy(notes = newNotes), onSuccess = {}, onError = {})
                    },
                    onFilePicked = { file ->
                        val newNotes = listOf(c.notes, "مستند: ${file.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                        viewModel.updateCustomer(c.copy(notes = newNotes), onSuccess = {}, onError = {})
                    },
                    onLocationPicked = { loc ->
                        val updatedAddress = if (c.address.isBlank()) loc.formattedCoords else "${c.address} (${loc.formattedCoords})"
                        viewModel.updateCustomer(c.copy(address = updatedAddress), onSuccess = {}, onError = {})
                        openLocationInMaps(context, loc.latitude, loc.longitude, c.fullName)
                    }
                )
            }

            item {
                val mergedPayments = remember(customerPayments, allPayments, c.fullName) {
                    (customerPayments + allPayments.filter {
                        Formatters.normalizeName(it.customerName) == Formatters.normalizeName(c.fullName)
                    }).distinctBy { it.id }
                }
                CustomerMonthlyTrendsCard(
                    customers = listOf(cwb),
                    debts = allDebts,
                    payments = mergedPayments,
                    transactions = transactions,
                    currency = currency,
                    selectedCustomerKey = Formatters.normalizeName(c.fullName),
                    onSelectCustomerKey = {},
                    showCustomerSelector = false
                )
            }

            item {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("السجل المالي (${transactions.size})") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("الحوالات (${transfers.size})") })
                }
            }

            if (selectedTab == 0) {
                if (transactions.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.NotificationsActive,
                            title = "لا توجد حركات مالية",
                            description = "سجّل أول دين أو رصيد افتتاحي لهذا العميل."
                        )
                    }
                } else {
                    items(transactions.reversed(), key = { it.transaction.id }) { item ->
                        val t = item.transaction
                        val isDebit = t.signedImpact >= 0
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${t.type.labelAr} • ${Formatters.formatDate(t.transactionDate)}" +
                                            if (t.isReversed) " • [معكوسة]" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (t.notes.isNotBlank()) {
                                        Text(t.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    text = "${if (isDebit) "+" else "-"}${Formatters.formatAmount(t.amount, t.currency)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (t.isReversed) MaterialTheme.colorScheme.onSurfaceVariant else if (isDebit) DebtRed else PaidGreen
                                )
                            }
                        }
                    }
                }
            } else {
                if (transfers.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.Payments,
                            title = "لا توجد حوالات مرتبطة",
                            description = "عند مطابقة حوالة واردة لهذا العميل ستظهر هنا."
                        )
                    }
                } else {
                    items(transfers, key = { it.transfer.id }) { item ->
                        val tr = item.transfer
                        SectionCard(modifier = Modifier.clickable { onOpenTransferMatching(tr.id) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${tr.companyName} • ${tr.referenceNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(Formatters.formatDate(tr.transferDate), style = MaterialTheme.typography.bodySmall)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Formatters.formatAmount(tr.customerPaymentAmount, tr.currency), fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    TransferStatusBadge(tr.status)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showArchiveConfirm) {
        val archiving = c.status == CustomerStatus.ACTIVE
        ConfirmActionDialog(
            title = if (archiving) "أرشفة العميل" else "استعادة العميل",
            message = if (archiving) {
                "سيتم نقل العميل إلى الأرشيف مع الحفاظ التام على جميع معاملاته المالية وأرصدته."
            } else {
                "ستتم استعادة العميل إلى القائمة النشطة."
            },
            confirmText = if (archiving) "أرشفة" else "استعادة",
            onConfirm = {
                viewModel.toggleCustomerArchive(c)
                showArchiveConfirm = false
            },
            onDismiss = { showArchiveConfirm = false }
        )
    }
}

@Composable
private fun FormulaRow(label: String, amount: Double, currency: String, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = Formatters.formatAmount(amount, currency),
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun AddCustomerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    var accountNumber by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var altPhone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var openingBalanceText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (accountNumber.isBlank()) {
            accountNumber = viewModel.generateNextAccountNumber()
        }
    }

    val potentialDuplicates = remember(fullName, phone, accountNumber, customers) {
        if (fullName.isBlank() && phone.isBlank()) emptyList()
        else TransferMatcher.findPotentialDuplicateForForm(
            fullName = fullName,
            phone = phone,
            accountNumber = accountNumber,
            existing = customers.map { it.customer }
        )
    }

    Scaffold(
        topBar = { AppTopBar(title = "إضافة عميل جديد", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (potentialDuplicates.isNotEmpty()) {
                WarningBanner(
                    text = "تنبيه تكرار محتمل: يوجد عميل مشابه (${potentialDuplicates.first().fullName} - ${potentialDuplicates.first().phoneNumber})."
                )
            }
            if (!errorMsg.isNullOrBlank()) {
                WarningBanner(text = errorMsg!!, isError = true)
            }

            PhysicalQuickAccessPanel(
                title = "تعبئة وتوثيق سريع من الجهاز",
                compact = true,
                onContactPicked = { picked ->
                    if (picked.displayName.isNotBlank()) fullName = picked.displayName
                    if (picked.phoneNumber.isNotBlank()) phone = picked.phoneNumber
                },
                onPhotoPicked = { media ->
                    notes = listOf(notes, "صورة: ${media.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onFilePicked = { file ->
                    notes = listOf(notes, "ملف: ${file.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onLocationPicked = { loc ->
                    address = if (address.isBlank()) loc.formattedCoords else "$address (${loc.formattedCoords})"
                }
            )

            OutlinedTextField(
                value = accountNumber,
                onValueChange = { accountNumber = it },
                label = { Text("رقم الحساب") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("add_customer_account_input")
            )
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("الاسم الكامل *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("add_customer_name_input")
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("رقم الهاتف") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("add_customer_phone_input")
            )
            OutlinedTextField(
                value = altPhone,
                onValueChange = { altPhone = it },
                label = { Text("رقم هاتف بديل") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("العنوان") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = openingBalanceText,
                onValueChange = { openingBalanceText = it },
                label = { Text("الرصيد الافتتاحي المدين (اختياري)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("add_customer_opening_input")
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (submitting) return@Button
                    val opening = Formatters.parseSafeAmount(openingBalanceText) ?: 0.0
                    submitting = true
                    errorMsg = null
                    viewModel.addCustomer(
                        accountNumber = accountNumber,
                        fullName = fullName,
                        phoneNumber = phone,
                        alternativePhone = altPhone,
                        address = address,
                        notes = notes,
                        openingBalance = opening,
                        onSuccess = { id ->
                            submitting = false
                            onSaved(id)
                        },
                        onError = { msg ->
                            submitting = false
                            errorMsg = msg
                        }
                    )
                },
                enabled = !submitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("save_customer_button")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("حفظ العميل")
            }
        }
    }
}

@Composable
fun EditCustomerScreen(
    customerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val customerWithBal by viewModel.observeCustomer(customerId).collectAsStateWithLifecycle(initialValue = null)
    val c = customerWithBal?.customer

    if (c == null) {
        AppTopBar(title = "تعديل عميل", onBack = onBack)
        return
    }

    var accountNumber by remember(c.id) { mutableStateOf(c.accountNumber) }
    var fullName by remember(c.id) { mutableStateOf(c.fullName) }
    var phone by remember(c.id) { mutableStateOf(c.phoneNumber) }
    var altPhone by remember(c.id) { mutableStateOf(c.alternativePhone) }
    var address by remember(c.id) { mutableStateOf(c.address) }
    var notes by remember(c.id) { mutableStateOf(c.notes) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = { AppTopBar(title = "تعديل بيانات العميل", subtitle = c.accountNumber, onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!errorMsg.isNullOrBlank()) WarningBanner(text = errorMsg!!, isError = true)

            PhysicalQuickAccessPanel(
                title = "تحديث سريع من الهاتف",
                compact = true,
                onContactPicked = { picked ->
                    if (picked.displayName.isNotBlank()) fullName = picked.displayName
                    if (picked.phoneNumber.isNotBlank()) phone = picked.phoneNumber
                },
                onPhotoPicked = { media ->
                    notes = listOf(notes, "صورة: ${media.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onFilePicked = { file ->
                    notes = listOf(notes, "ملف: ${file.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onLocationPicked = { loc ->
                    address = if (address.isBlank()) loc.formattedCoords else "$address (${loc.formattedCoords})"
                }
            )

            OutlinedTextField(
                value = accountNumber,
                onValueChange = { accountNumber = it },
                label = { Text("رقم الحساب") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("الاسم الكامل *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("رقم الهاتف") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = altPhone,
                onValueChange = { altPhone = it },
                label = { Text("هاتف بديل") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("العنوان") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    viewModel.updateCustomer(
                        c.copy(
                            accountNumber = accountNumber,
                            fullName = fullName,
                            phoneNumber = phone,
                            alternativePhone = altPhone,
                            address = address,
                            notes = notes
                        ),
                        onSuccess = onBack,
                        onError = { errorMsg = it }
                    )
                },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
            ) {
                Text("حفظ التعديلات")
            }

            OutlinedButton(
                onClick = {
                    viewModel.toggleCustomerArchive(c)
                    onBack()
                },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (c.status == CustomerStatus.ACTIVE) Icons.Default.Archive else Icons.Default.Restore,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (c.status == CustomerStatus.ACTIVE) "أرشفة العميل (مع حفظ السجل)" else "استعادة العميل من الأرشيف")
            }
        }
    }
}
