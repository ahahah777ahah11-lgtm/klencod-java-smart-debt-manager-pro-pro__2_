package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.TransferCompanyEntity
import com.example.data.local.entity.TransferStatus
import com.example.data.repository.ManualAllocationInput
import com.example.data.repository.TransferAllocationMode
import com.example.data.repository.TransferApprovalResult
import com.example.domain.Formatters
import com.example.domain.TransferMatcher
import com.example.ui.components.AppTopBar
import com.example.ui.components.BalanceBadge
import com.example.ui.components.CustomerSelectorDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.TransferStatusBadge
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.MainViewModel
import kotlin.math.abs

@Composable
fun IncomingTransfersScreen(
    viewModel: MainViewModel,
    onOpenTransferMatching: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
    onOpenYemenFinance: (() -> Unit)? = null
) {
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    val companies by viewModel.companies.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var statusFilter by remember { mutableStateOf<TransferStatus?>(null) }
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(transfers, statusFilter, search) {
        transfers.filter { item ->
            val tr = item.transfer
            val matchesStatus = statusFilter == null || tr.status == statusFilter
            val matchesSearch = search.isBlank() ||
                tr.referenceNumber.contains(search, ignoreCase = true) ||
                tr.companyName.contains(search, ignoreCase = true) ||
                tr.senderName.contains(search, ignoreCase = true) ||
                tr.receiverName.contains(search, ignoreCase = true) ||
                (item.matchedCustomerName?.contains(search, ignoreCase = true) == true)
            matchesStatus && matchesSearch
        }
    }

    Scaffold(
        topBar = {
            if (onBack != null) {
                AppTopBar(title = "الحوالات الواردة", subtitle = "إدارة وترحيل الحوالات", onBack = onBack)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_transfer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة حوالة واردة")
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
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("بحث برقم المرجع (مثل ت/8000011) أو المرسل أو الشركة") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("الكل (${transfers.size})") }
                )
                TransferStatus.entries.forEach { st ->
                    val count = transfers.count { it.transfer.status == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text("${st.labelAr} ($count)") }
                    )
                }
            }

            if (onOpenYemenFinance != null) {
                Spacer(modifier = Modifier.height(6.dp))
                FilledTonalButton(
                    onClick = onOpenYemenFinance,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("open_yemen_finance_from_transfers_btn")
                ) {
                    Icon(Icons.Default.AccountBalance, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("دليل بنوك وصرافي اليمن ومحلل رسائل الحوالات AI")
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.CurrencyExchange,
                    title = "لا توجد حوالات مطابقة",
                    description = "سجّل الحوالات الواردة من النجم أو الامتياز إكسبرس أو دادية أو الأقوى موني أو HP، وسيتم مطابقتها واعتمادها كدفعة تلقائياً.",
                    actionLabel = "إضافة حوالة واردة",
                    onAction = { showAddDialog = true }
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 84.dp)
                ) {
                    items(filtered, key = { it.transfer.id }) { item ->
                        val tr = item.transfer
                        SectionCard(
                            modifier = Modifier
                                .clickable { onOpenTransferMatching(tr.id) }
                                .testTag("transfer_card_${tr.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tr.companyName} • مرجع: ${tr.referenceNumber}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "المرسل: ${tr.senderName.ifBlank { "-" }} | المستلم: ${tr.receiverName.ifBlank { "-" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "العميل: ${item.matchedCustomerName ?: "غير مطابق بعد (${tr.matchConfidence}%)"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (item.matchedCustomerName != null) OfficialBlue else DebtRed
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.formatAmount(tr.originalAmount, tr.currency),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    TransferStatusBadge(tr.status)
                                }
                            }
                            if (tr.transferFees > 0.0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "الرسوم: ${Formatters.formatAmount(tr.transferFees, tr.currency)} | الصافي المستلم: ${Formatters.formatAmount(tr.netAmount, tr.currency)} | دفعة العميل: ${Formatters.formatAmount(tr.customerPaymentAmount, tr.currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddTransferDialog(
            companies = companies.filter { it.isActive },
            currency = settings.defaultCurrency,
            deductFeesFromCustomer = settings.deductTransferFeesFromCustomer,
            onDismiss = { showAddDialog = false },
            onSave = { company, customName, ref, sender, senderPhone, receiver, receiverPhone, amt, fees, receipt, notes, onErr ->
                val companyName = company?.name ?: customName
                viewModel.createIncomingTransfer(
                    companyId = company?.id,
                    companyName = companyName,
                    referenceNumber = ref,
                    senderName = sender,
                    senderPhone = senderPhone,
                    receiverName = receiver,
                    receiverPhone = receiverPhone,
                    originalAmount = amt,
                    transferFees = fees,
                    transferDate = System.currentTimeMillis(),
                    receiptNumber = receipt,
                    notes = notes,
                    onSuccess = { newId ->
                        showAddDialog = false
                        onOpenTransferMatching(newId)
                    },
                    onError = onErr
                )
            }
        )
    }
}

@Composable
private fun AddTransferDialog(
    companies: List<TransferCompanyEntity>,
    currency: String,
    deductFeesFromCustomer: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        company: TransferCompanyEntity?,
        customName: String,
        reference: String,
        senderName: String,
        senderPhone: String,
        receiverName: String,
        receiverPhone: String,
        amount: Double,
        fees: Double,
        receipt: String,
        notes: String,
        onError: (String) -> Unit
    ) -> Unit
) {
    var selectedCompany by remember(companies) { mutableStateOf(companies.firstOrNull()) }
    var useCustomCompany by remember { mutableStateOf(companies.isEmpty()) }
    var customCompanyName by remember { mutableStateOf("") }
    var referenceNumber by remember { mutableStateOf("") }
    var senderName by remember { mutableStateOf("") }
    var senderPhone by remember { mutableStateOf("") }
    var receiverName by remember { mutableStateOf("") }
    var receiverPhone by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var feesText by remember { mutableStateOf("0") }
    var receiptNumber by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val origAmt = Formatters.parseSafeAmount(amountText) ?: 0.0
    val feesAmt = Formatters.parseSafeAmount(feesText) ?: 0.0
    val netAmt = (origAmt - feesAmt).coerceAtLeast(0.0)
    val custCredit = if (deductFeesFromCustomer) netAmt else origAmt

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تسجيل حوالة واردة جديدة") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!errorMsg.isNullOrBlank()) WarningBanner(text = errorMsg!!, isError = true)

                Text("شركة التحويل:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    companies.forEach { comp ->
                        FilterChip(
                            selected = !useCustomCompany && selectedCompany?.id == comp.id,
                            onClick = {
                                useCustomCompany = false
                                selectedCompany = comp
                            },
                            label = { Text(comp.name) }
                        )
                    }
                    FilterChip(
                        selected = useCustomCompany,
                        onClick = { useCustomCompany = true },
                        label = { Text("شركة مخصصة") }
                    )
                }
                if (useCustomCompany) {
                    OutlinedTextField(
                        value = customCompanyName,
                        onValueChange = { customCompanyName = it },
                        label = { Text("اسم الشركة المخصصة *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = referenceNumber,
                    onValueChange = { referenceNumber = it },
                    label = { Text("رقم المرجع (مثال: ت/8000011) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("transfer_ref_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("مبلغ الحوالة الأصلي ($currency) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("transfer_amount_input")
                )
                OutlinedTextField(
                    value = feesText,
                    onValueChange = { feesText = it },
                    label = { Text("رسوم الحوالة ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (origAmt > 0) {
                    Text(
                        text = "الصافي المستلم: ${Formatters.formatAmount(netAmt, currency)} | دفعة العميل: ${Formatters.formatAmount(custCredit, currency)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialBlue
                    )
                }
                OutlinedTextField(
                    value = senderName,
                    onValueChange = { senderName = it },
                    label = { Text("اسم المرسل") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("transfer_sender_input")
                )
                OutlinedTextField(
                    value = senderPhone,
                    onValueChange = { senderPhone = it },
                    label = { Text("هاتف المرسل") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = receiverName,
                    onValueChange = { receiverName = it },
                    label = { Text("اسم المستلم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = receiverPhone,
                    onValueChange = { receiverPhone = it },
                    label = { Text("هاتف المستلم") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = receiptNumber,
                    onValueChange = { receiptNumber = it },
                    label = { Text("رقم الإيصال") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (origAmt <= 0.0) {
                        errorMsg = "يرجى إدخال مبلغ صحيح"
                        return@Button
                    }
                    onSave(
                        if (useCustomCompany) null else selectedCompany,
                        customCompanyName,
                        referenceNumber,
                        senderName,
                        senderPhone,
                        receiverName,
                        receiverPhone,
                        origAmt,
                        feesAmt,
                        receiptNumber,
                        notes
                    ) { msg -> errorMsg = msg }
                },
                modifier = Modifier.testTag("save_transfer_button")
            ) { Text("حفظ الحوالة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun TransferMatchingScreen(
    transferId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenCustomer: (Long) -> Unit
) {
    val transferItem by viewModel.observeTransfer(transferId).collectAsStateWithLifecycle(initialValue = null)
    val allocations by viewModel.observeTransferAllocations(transferId).collectAsStateWithLifecycle(initialValue = emptyList())
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val tr = transferItem?.transfer
    if (tr == null) {
        AppTopBar(title = "مطابقة وترحيل الحوالة", onBack = onBack)
        return
    }

    val candidates = remember(tr, customers) {
        TransferMatcher.findMatches(tr, customers)
    }

    var selectedCustomerId by remember(tr.id, tr.customerId) { mutableStateOf(tr.customerId ?: candidates.firstOrNull()?.customer?.customer?.id) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var allocationMode by remember {
        mutableStateOf(
            if (settings.autoAllocateOldestDebts) TransferAllocationMode.AUTO_FIFO else TransferAllocationMode.UNALLOCATED
        )
    }
    val manualInputs = remember { mutableStateMapOf<Long, String>() }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var overpaymentConfirm by remember { mutableStateOf<TransferApprovalResult.NeedsOverpaymentConfirmation?>(null) }
    var showReverseDialog by remember { mutableStateOf(false) }
    var reverseReason by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }

    val selectedCustomer = remember(customers, selectedCustomerId) {
        customers.firstOrNull { it.customer.id == selectedCustomerId }
    }
    val customerDebts by (selectedCustomerId?.let { viewModel.observeCustomerDebts(it) }
        ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsStateWithLifecycle(initialValue = emptyList())

    fun executeApproval(overpaymentConfirmed: Boolean) {
        val cid = selectedCustomerId ?: run {
            errorMsg = "يرجى اختيار العميل أولاً"
            return
        }
        val manualList = if (allocationMode == TransferAllocationMode.MANUAL) {
            customerDebts.mapNotNull { d ->
                val v = Formatters.parseSafeAmount(manualInputs[d.transaction.id].orEmpty()) ?: 0.0
                if (v > 0.0) ManualAllocationInput(d.transaction.id, v) else null
            }
        } else emptyList()

        processing = true
        errorMsg = null
        viewModel.approveAndPostTransfer(
            transferId = tr.id,
            customerId = cid,
            allocationMode = allocationMode,
            manualAllocations = manualList,
            overpaymentConfirmed = overpaymentConfirmed
        ) { res ->
            processing = false
            when (res) {
                is TransferApprovalResult.Posted -> {
                    // Stays or displays posted badge automatically from Room Flow
                }
                is TransferApprovalResult.NeedsOverpaymentConfirmation -> {
                    overpaymentConfirm = res
                }
                is TransferApprovalResult.Rejected -> {
                    errorMsg = res.reason
                }
            }
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "مطابقة وترحيل الحوالة",
                subtitle = "${tr.companyName} • ${tr.referenceNumber}",
                onBack = onBack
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
            if (!errorMsg.isNullOrBlank()) {
                item { WarningBanner(text = errorMsg!!, isError = true) }
            }

            // Transfer summary card
            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ملخص الحوالة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TransferStatusBadge(tr.status)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("المرسل: ${tr.senderName.ifBlank { "-" }} (${tr.senderPhone.ifBlank { "-" }})")
                    Text("المستلم: ${tr.receiverName.ifBlank { "-" }} (${tr.receiverPhone.ifBlank { "-" }})")
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("المبلغ الأصلي: ${Formatters.formatAmount(tr.originalAmount, tr.currency)}")
                    Text("رسوم التحويل: ${Formatters.formatAmount(tr.transferFees, tr.currency)}")
                    Text("الصافي المستلم: ${Formatters.formatAmount(tr.netAmount, tr.currency)}")
                    Text(
                        text = "دفعة السداد المعتمدة للعميل: ${Formatters.formatAmount(tr.customerPaymentAmount, tr.currency)}",
                        fontWeight = FontWeight.Bold,
                        color = PaidGreen
                    )
                    if (tr.receiptNumber.isNotBlank()) Text("رقم الإيصال: ${tr.receiptNumber}")
                    if (tr.notes.isNotBlank()) Text("ملاحظات: ${tr.notes}")
                }
            }

            if (tr.status == TransferStatus.POSTED_TO_ACCOUNT) {
                item {
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PaidGreen)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تم ترحيل الحوالة بنجاح وإنشاء دفعة سداد واحدة (#${tr.linkedPaymentTransactionId})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PaidGreen
                            )
                        }
                        if (selectedCustomer != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("العميل: ${selectedCustomer.customer.fullName}")
                                TextButton(onClick = { onOpenCustomer(selectedCustomer.customer.id) }) {
                                    Text("فتح حساب العميل")
                                }
                            }
                        }
                        if (allocations.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("تفاصيل التخصيص المسجلة:", style = MaterialTheme.typography.labelLarge)
                            allocations.forEach { al ->
                                Text(
                                    text = "• ${al.allocationType.labelAr}: ${Formatters.formatAmount(al.allocatedAmount, tr.currency)}" +
                                        (al.debtTransactionId?.let { " (دين #$it)" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showReverseDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DebtRed),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("عكس الحوالة والدفعة (قيد عكسي)")
                        }
                    }
                }
            } else {
                // Suggested matches
                item {
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ترشيحات مطابقة العميل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showCustomerPicker = true }) {
                                Text("اختيار يدوي")
                            }
                        }
                        if (candidates.isEmpty()) {
                            Text(
                                text = "لم يتم العثور على مطابقة تلقائية مؤكدة. يرجى اختيار العميل يدوياً.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            candidates.take(4).forEach { cand ->
                                val isSelected = selectedCustomerId == cand.customer.customer.id
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedCustomerId = cand.customer.customer.id }
                                        .padding(vertical = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { selectedCustomerId = cand.customer.customer.id }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cand.customer.customer.fullName, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "ثقة المطابقة: ${cand.confidenceScore}% • ${cand.reasons.joinToString("، ")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (cand.isHighConfidence) PaidGreen else DebtRed
                                            )
                                        }
                                        BalanceBadge(cand.customer.netBalance, tr.currency)
                                    }
                                    LinearProgressIndicator(
                                        progress = { cand.confidenceScore / 100f },
                                        modifier = Modifier.fillMaxWidth().padding(start = 40.dp, top = 4.dp),
                                        color = if (cand.isHighConfidence) PaidGreen else OfficialBlue
                                    )
                                }
                            }
                        }
                        if (selectedCustomer != null) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            Text(
                                text = "العميل المختار: ${selectedCustomer.customer.fullName} (الرصيد الحالي: ${Formatters.formatAmount(selectedCustomer.netBalance, tr.currency)})",
                                style = MaterialTheme.typography.titleSmall,
                                color = OfficialBlue
                            )
                        }
                    }
                }

                // Allocation mode
                item {
                    SectionCard {
                        Text("سياسة تخصيص الدفعة على الديون", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        listOf(
                            TransferAllocationMode.AUTO_FIFO to "تخصيص تلقائي على أقدم الديون أولاً (FIFO)",
                            TransferAllocationMode.MANUAL to "تخصيص يدوي على ديون محددة",
                            TransferAllocationMode.UNALLOCATED to "دفعة عامة غير مخصصة على الحساب"
                        ).forEach { (mode, label) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { allocationMode = mode }
                            ) {
                                RadioButton(selected = allocationMode == mode, onClick = { allocationMode = mode })
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        if (allocationMode == TransferAllocationMode.MANUAL && customerDebts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val manualSum = customerDebts.sumOf { d ->
                                Formatters.parseSafeAmount(manualInputs[d.transaction.id].orEmpty()) ?: 0.0
                            }
                            Text(
                                text = "المخصص: ${Formatters.formatAmount(manualSum, tr.currency)} من أصل ${Formatters.formatAmount(tr.customerPaymentAmount, tr.currency)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (abs(manualSum - tr.customerPaymentAmount) <= 0.01) PaidGreen else DebtRed
                            )
                            customerDebts.filter { it.remainingUnallocated > 0.01 }.forEach { debt ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(debt.transaction.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "المتبقي: ${Formatters.formatAmount(debt.remainingUnallocated, tr.currency)} (${Formatters.formatDate(debt.transaction.transactionDate)})",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    OutlinedTextField(
                                        value = manualInputs[debt.transaction.id].orEmpty(),
                                        onValueChange = { manualInputs[debt.transaction.id] = it },
                                        label = { Text("المبلغ") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Action buttons
                if (tr.status !in listOf(TransferStatus.REJECTED, TransferStatus.CANCELLED, TransferStatus.DUPLICATE, TransferStatus.REVERSED)) {
                    item {
                        Button(
                            onClick = { if (!processing) executeApproval(overpaymentConfirmed = false) },
                            enabled = !processing && selectedCustomerId != null,
                            colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("approve_post_transfer_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("اعتماد وترحيل كدفعة لحساب العميل")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.updateTransferStatus(tr.id, TransferStatus.REJECTED) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DebtRed),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("رفض")
                            }
                            OutlinedButton(
                                onClick = { viewModel.updateTransferStatus(tr.id, TransferStatus.CANCELLED) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                            ) {
                                Text("إلغاء الحوالة")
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
            currency = tr.currency,
            onSelect = {
                selectedCustomerId = it.customer.id
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }

    overpaymentConfirm?.let { ov ->
        AlertDialog(
            onDismissRequest = { overpaymentConfirm = null },
            title = { Text("تأكيد الرصيد الدائن الفائض") },
            text = {
                Text(
                    "مبلغ الحوالة (${Formatters.formatAmount(ov.paymentAmount, tr.currency)}) أكبر من مديونية العميل الحالية (${Formatters.formatAmount(ov.currentBalance, tr.currency)}). " +
                        "سيتم تصفية الديون الحالية وحفظ الفائض (${Formatters.formatAmount(ov.excessAmount, tr.currency)}) كرصيد دائن للعميل. هل توافق؟"
                )
            },
            confirmButton = {
                Button(onClick = {
                    overpaymentConfirm = null
                    executeApproval(overpaymentConfirmed = true)
                }) { Text("موافقة وترحيل") }
            },
            dismissButton = {
                TextButton(onClick = { overpaymentConfirm = null }) { Text("إلغاء") }
            }
        )
    }

    if (showReverseDialog) {
        AlertDialog(
            onDismissRequest = { showReverseDialog = false },
            title = { Text("عكس الحوالة المرحلة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيتم إنشاء قيد عكسي للدفعة المرتبطة وإلغاء تخصيصاتها دون حذف السجل التاريخي.")
                    OutlinedTextField(
                        value = reverseReason,
                        onValueChange = { reverseReason = it },
                        label = { Text("سبب العكس") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reversePostedTransfer(tr.id, reverseReason)
                        showReverseDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DebtRed)
                ) { Text("تأكيد العكس") }
            },
            dismissButton = {
                TextButton(onClick = { showReverseDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
