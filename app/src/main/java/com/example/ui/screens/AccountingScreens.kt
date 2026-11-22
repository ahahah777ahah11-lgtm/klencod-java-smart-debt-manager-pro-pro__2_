package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.data.repository.OverpaymentConfirmationRequiredException
import com.example.domain.Formatters
import com.example.ui.components.AppTopBar
import com.example.ui.components.BalanceBadge
import com.example.ui.components.CustomerSelectorDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PhysicalQuickAccessPanel
import com.example.ui.components.SectionCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DebtRed
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.UUID

@Composable
fun AddDebtScreen(
    preselectedCustomerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var selectedCustomerId by remember(preselectedCustomerId) { mutableStateOf(preselectedCustomerId.takeIf { it > 0 }) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var txType by remember { mutableStateOf(TransactionType.DEBT) }
    var amountText by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("دين مبيعات / خدمات") }
    var notes by remember { mutableStateOf("") }
    var hasDueDate by remember { mutableStateOf(false) }
    var dueDaysText by remember { mutableStateOf("30") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val idempotencyKey = remember { "debt_${UUID.randomUUID()}" }

    val selectedCustomer = remember(customers, selectedCustomerId) {
        customers.firstOrNull { it.customer.id == selectedCustomerId }
    }
    val parsedAmount = Formatters.parseSafeAmount(amountText) ?: 0.0

    Scaffold(
        topBar = { AppTopBar(title = "إضافة دين / تسوية مدينة", onBack = onBack) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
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

            // Customer picker card
            SectionCard(modifier = Modifier.clickable { showCustomerPicker = true }) {
                Text("العميل *", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedCustomer?.customer?.fullName ?: "اضغط لاختيار العميل",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (selectedCustomer != null) {
                        BalanceBadge(selectedCustomer.netBalance, settings.defaultCurrency)
                    }
                }
            }

            // Transaction Type
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(TransactionType.DEBT, TransactionType.OPENING_BALANCE, TransactionType.DEBIT_ADJUSTMENT).forEach { type ->
                    FilterChip(
                        selected = txType == type,
                        onClick = {
                            txType = type
                            title = type.labelAr
                        },
                        label = { Text(type.labelAr) }
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("المبلغ (${settings.defaultCurrency}) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("add_debt_amount_input")
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("بيان العملية") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات / تفاصيل الفاتورة") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            PhysicalQuickAccessPanel(
                title = "إرفاق مستند / موقع / جهة اتصال",
                compact = true,
                onContactPicked = { picked ->
                    val matched = customers.firstOrNull {
                        Formatters.normalizeName(it.customer.fullName) == Formatters.normalizeName(picked.displayName) ||
                            (picked.phoneNumber.isNotBlank() && it.customer.phoneNumber.contains(picked.phoneNumber))
                    }
                    if (matched != null) {
                        selectedCustomerId = matched.customer.id
                    } else {
                        notes = listOf(notes, "جهة اتصال: ${picked.displayName} ${picked.phoneNumber}").filter { it.isNotBlank() }.joinToString(" • ")
                    }
                },
                onPhotoPicked = { media ->
                    notes = listOf(notes, "صورة الفاتورة: ${media.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onFilePicked = { file ->
                    notes = listOf(notes, "ملف مرفق: ${file.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onLocationPicked = { loc ->
                    notes = listOf(notes, "موقع التوثيق: ${loc.formattedCoords}").filter { it.isNotBlank() }.joinToString(" • ")
                }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = hasDueDate,
                    onClick = { hasDueDate = !hasDueDate },
                    label = { Text("تحديد موعد استحقاق") }
                )
                if (hasDueDate) {
                    OutlinedTextField(
                        value = dueDaysText,
                        onValueChange = { dueDaysText = it },
                        label = { Text("بعد (أيام)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.width(120.dp)
                    )
                }
            }

            if (selectedCustomer != null && parsedAmount > 0.0) {
                SectionCard {
                    Text("معاينة الرصيد بعد التسجيل:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "الرصيد الجديد: ${Formatters.formatAmount(selectedCustomer.netBalance + parsedAmount, settings.defaultCurrency)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DebtRed
                    )
                }
            }

            Button(
                onClick = {
                    if (submitting) return@Button
                    val cid = selectedCustomerId
                    if (cid == null) {
                        errorMsg = "يرجى اختيار العميل أولاً"
                        return@Button
                    }
                    if (parsedAmount <= 0.0) {
                        errorMsg = "يرجى إدخال مبلغ صحيح أكبر من صفر"
                        return@Button
                    }
                    submitting = true
                    errorMsg = null
                    val now = System.currentTimeMillis()
                    val due = if (hasDueDate) {
                        val days = dueDaysText.toLongOrNull()?.coerceAtLeast(1L) ?: 30L
                        now + days * 86_400_000L
                    } else null

                    viewModel.addFinancialTransaction(
                        customerId = cid,
                        type = txType,
                        amount = parsedAmount,
                        title = title,
                        notes = notes,
                        transactionDate = now,
                        dueDate = due,
                        idempotencyKey = idempotencyKey,
                        allowOverpaymentConfirmed = false,
                        onSuccess = {
                            submitting = false
                            onBack()
                        },
                        onNeedsOverpaymentConfirm = { submitting = false },
                        onError = { msg ->
                            submitting = false
                            errorMsg = msg
                        }
                    )
                },
                enabled = !submitting,
                colors = ButtonDefaults.buttonColors(containerColor = DebtRed),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("save_debt_button")
            ) {
                Icon(Icons.Default.AddCard, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("اعتماد وتسجيل ${txType.labelAr}")
            }
        }
    }

    if (showCustomerPicker) {
        CustomerSelectorDialog(
            customers = customers,
            currency = settings.defaultCurrency,
            onSelect = {
                selectedCustomerId = it.customer.id
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddPaymentScreen(
    preselectedCustomerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var selectedCustomerId by remember(preselectedCustomerId) { mutableStateOf(preselectedCustomerId.takeIf { it > 0 }) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var txType by remember { mutableStateOf(TransactionType.PAYMENT) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var paymentDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("دفعة سداد - ${PaymentMethod.CASH.labelAr}") }
    var customTitleEdited by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var overpaymentPrompt by remember { mutableStateOf<OverpaymentConfirmationRequiredException?>(null) }
    val idempotencyKey = remember { "payment_${UUID.randomUUID()}" }

    val selectedCustomer = remember(customers, selectedCustomerId) {
        customers.firstOrNull { it.customer.id == selectedCustomerId }
    }
    val parsedAmount = Formatters.parseSafeAmount(amountText) ?: 0.0
    val nowMillis = remember { System.currentTimeMillis() }
    val yesterdayMillis = remember(nowMillis) { nowMillis - 86_400_000L }

    fun defaultTitleFor(type: TransactionType, method: PaymentMethod): String {
        return if (type == TransactionType.PAYMENT) {
            "دفعة سداد - ${method.labelAr}"
        } else {
            "تسوية دائنة - ${method.labelAr}"
        }
    }

    fun submit(confirmOverpayment: Boolean) {
        val cid = selectedCustomerId ?: run {
            errorMsg = "يرجى اختيار العميل أولاً"
            return
        }
        if (parsedAmount <= 0.0) {
            errorMsg = "يرجى إدخال مبلغ سداد صحيح أكبر من صفر"
            return
        }
        submitting = true
        errorMsg = null
        val ledgerNotes = buildString {
            append("طريقة السداد: ${paymentMethod.labelAr}")
            val extra = notes.trim()
            if (extra.isNotBlank()) {
                append(" • ")
                append(extra)
            }
        }
        viewModel.addFinancialTransaction(
            customerId = cid,
            type = txType,
            amount = parsedAmount,
            title = title.trim().ifBlank { defaultTitleFor(txType, paymentMethod) },
            notes = ledgerNotes,
            transactionDate = paymentDateMillis,
            dueDate = null,
            idempotencyKey = idempotencyKey,
            allowOverpaymentConfirmed = confirmOverpayment,
            onSuccess = {
                submitting = false
                onBack()
            },
            onNeedsOverpaymentConfirm = { ex ->
                submitting = false
                overpaymentPrompt = ex
            },
            onError = { msg ->
                submitting = false
                errorMsg = msg
            }
        )
    }

    Scaffold(
        topBar = { AppTopBar(title = "تسجيل سداد / تسوية دائنة", onBack = onBack) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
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

            SectionCard(
                modifier = Modifier
                    .clickable { showCustomerPicker = true }
                    .testTag("payment_customer_selector")
            ) {
                Text("العميل *", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedCustomer?.customer?.fullName ?: "اضغط لاختيار العميل",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (selectedCustomer != null) {
                            Text(
                                text = selectedCustomer.customer.accountNumber,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (selectedCustomer != null) {
                        BalanceBadge(selectedCustomer.netBalance, settings.defaultCurrency)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TransactionType.PAYMENT, TransactionType.CREDIT_ADJUSTMENT).forEach { type ->
                    FilterChip(
                        selected = txType == type,
                        onClick = {
                            txType = type
                            if (!customTitleEdited) {
                                title = defaultTitleFor(type, paymentMethod)
                            }
                        },
                        label = { Text(type.labelAr) },
                        modifier = Modifier.testTag("payment_type_${type.name}")
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("المبلغ (${settings.defaultCurrency}) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_payment_amount_input")
            )

            if (selectedCustomer != null && selectedCustomer.netBalance > 0.0) {
                OutlinedButton(
                    onClick = { amountText = Formatters.formatPlainNumber(selectedCustomer.netBalance) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("payment_full_balance_button")
                ) {
                    Text("سداد كامل الرصيد (${Formatters.formatAmount(selectedCustomer.netBalance, settings.defaultCurrency)})")
                }
            }

            // Payment Method Selection
            Text(
                text = "طريقة السداد *",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentMethod.entries.forEach { method ->
                    val methodIcon = when (method) {
                        PaymentMethod.CASH -> Icons.Default.Payments
                        PaymentMethod.BANK_TRANSFER -> Icons.Default.AccountBalance
                        PaymentMethod.CHEQUE -> Icons.AutoMirrored.Filled.ReceiptLong
                        PaymentMethod.WALLET -> Icons.Default.AccountBalanceWallet
                    }
                    FilterChip(
                        selected = paymentMethod == method,
                        onClick = {
                            paymentMethod = method
                            if (!customTitleEdited) {
                                title = defaultTitleFor(txType, method)
                            }
                        },
                        leadingIcon = {
                            Icon(methodIcon, contentDescription = null)
                        },
                        label = { Text(method.labelAr) },
                        modifier = Modifier.testTag("payment_method_${method.name}")
                    )
                }
            }

            // Payment Date Selection
            Text(
                text = "تاريخ السداد *",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = Formatters.formatDate(paymentDateMillis) == Formatters.formatDate(nowMillis),
                    onClick = { paymentDateMillis = nowMillis },
                    label = { Text("اليوم") },
                    modifier = Modifier.testTag("payment_date_today_chip")
                )
                FilterChip(
                    selected = Formatters.formatDate(paymentDateMillis) == Formatters.formatDate(yesterdayMillis),
                    onClick = { paymentDateMillis = yesterdayMillis },
                    label = { Text("أمس") },
                    modifier = Modifier.testTag("payment_date_yesterday_chip")
                )
            }
            SectionCard(
                modifier = Modifier
                    .clickable { showDatePicker = true }
                    .testTag("payment_date_selector")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "التاريخ المحدد للقيد",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatDate(paymentDateMillis),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("payment_selected_date_text")
                        )
                    }
                    IconButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "اختر تاريخ السداد",
                            tint = PaidGreen
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    customTitleEdited = true
                },
                label = { Text("بيان السداد") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_payment_title_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات / رقم السند أو المرجع") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_payment_notes_input")
            )

            PhysicalQuickAccessPanel(
                title = "توثيق سند السداد بالصورة أو الملف أو الموقع",
                compact = true,
                onContactPicked = { picked ->
                    val matched = customers.firstOrNull {
                        Formatters.normalizeName(it.customer.fullName) == Formatters.normalizeName(picked.displayName) ||
                            (picked.phoneNumber.isNotBlank() && it.customer.phoneNumber.contains(picked.phoneNumber))
                    }
                    if (matched != null) {
                        selectedCustomerId = matched.customer.id
                    } else {
                        notes = listOf(notes, "جهة اتصال: ${picked.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                    }
                },
                onPhotoPicked = { media ->
                    notes = listOf(notes, "صورة السند: ${media.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onFilePicked = { file ->
                    notes = listOf(notes, "إيصال: ${file.displayName}").filter { it.isNotBlank() }.joinToString(" • ")
                },
                onLocationPicked = { loc ->
                    notes = listOf(notes, "موقع التحصيل: ${loc.formattedCoords}").filter { it.isNotBlank() }.joinToString(" • ")
                }
            )

            if (selectedCustomer != null && parsedAmount > 0.0) {
                val remaining = selectedCustomer.netBalance - parsedAmount
                SectionCard(modifier = Modifier.testTag("payment_ledger_preview_card")) {
                    Text("معاينة القيد في دفتر المعاملات:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${paymentMethod.labelAr} • ${Formatters.formatDate(paymentDateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (remaining >= 0) {
                            "الرصيد المتبقي: ${Formatters.formatAmount(remaining, settings.defaultCurrency)}"
                        } else {
                            "رصيد دائن فائض للعميل: ${Formatters.formatAmount(-remaining, settings.defaultCurrency)}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PaidGreen
                    )
                }
            }

            Button(
                onClick = { if (!submitting) submit(confirmOverpayment = false) },
                enabled = !submitting,
                colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("save_payment_button")
            ) {
                Icon(Icons.Default.Payments, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("اعتماد وتسجيل ${txType.labelAr}")
            }
        }
    }

    if (showCustomerPicker) {
        CustomerSelectorDialog(
            customers = customers,
            currency = settings.defaultCurrency,
            onSelect = {
                selectedCustomerId = it.customer.id
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = paymentDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { paymentDateMillis = it }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("payment_date_confirm_button")
                ) {
                    Text("تأكيد")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("إلغاء")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    overpaymentPrompt?.let { ex ->
        AlertDialog(
            onDismissRequest = { overpaymentPrompt = null },
            title = { Text("تأكيد السداد الزائد (رصيد دائن)") },
            text = {
                Text(
                    "مبلغ السداد (${Formatters.formatAmount(ex.paymentAmount, settings.defaultCurrency)}) يتجاوز المديونية الحالية (${Formatters.formatAmount(ex.currentBalance, settings.defaultCurrency)}). " +
                        "هل تريد تسجيل الفائض (${Formatters.formatAmount(ex.excessAmount, settings.defaultCurrency)}) كرصيد دائن لصالح العميل؟"
                )
            },
            confirmButton = {
                Button(onClick = {
                    overpaymentPrompt = null
                    submit(confirmOverpayment = true)
                }) { Text("تأكيد وتسجيل الفائض") }
            },
            dismissButton = {
                OutlinedButton(onClick = { overpaymentPrompt = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
fun FinancialTransactionsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenCustomer: (Long) -> Unit
) {
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var reverseTarget by remember { mutableStateOf<TransactionWithCustomer?>(null) }
    var reverseReason by remember { mutableStateOf("") }

    val filtered = remember(transactions, search, typeFilter) {
        transactions.filter { item ->
            val t = item.transaction
            val matchesType = typeFilter == null || t.type == typeFilter
            val matchesSearch = search.isBlank() ||
                Formatters.normalizeName(item.customerName).contains(Formatters.normalizeName(search)) ||
                t.title.contains(search, ignoreCase = true) ||
                t.notes.contains(search, ignoreCase = true)
            matchesType && matchesSearch
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = "المعاملات المالية", subtitle = "دفتر القيود الكامل (${filtered.size})", onBack = onBack) }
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
                label = { Text("بحث باسم العميل أو البيان") },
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
                    selected = typeFilter == null,
                    onClick = { typeFilter = null },
                    label = { Text("الكل") }
                )
                TransactionType.entries.forEach { t ->
                    FilterChip(
                        selected = typeFilter == t,
                        onClick = { typeFilter = t },
                        label = { Text(t.labelAr) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateView(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "لا توجد معاملات مطابقة",
                    description = "سيظهر هنا السجل الكامل للديون والمدفوعات والتسويات والقيود العكسية."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 10.dp)
                ) {
                    items(filtered, key = { it.transaction.id }) { item ->
                        val t = item.transaction
                        val isDebit = t.signedImpact >= 0
                        SectionCard(modifier = Modifier.clickable { onOpenCustomer(t.customerId) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.customerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${t.title} (${t.type.labelAr})", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "${Formatters.formatDateTime(t.transactionDate)}" +
                                            if (t.isReversed) " • [تم عكس القيد]" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (t.notes.isNotBlank()) {
                                        Text(t.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${if (isDebit) "+" else "-"}${Formatters.formatAmount(t.amount, t.currency)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (t.isReversed) MaterialTheme.colorScheme.onSurfaceVariant else if (isDebit) DebtRed else PaidGreen
                                    )
                                    if (!t.isReversed && t.type != TransactionType.REVERSAL) {
                                        IconButton(
                                            onClick = {
                                                reverseTarget = item
                                                reverseReason = ""
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "عكس القيد", tint = DebtRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    reverseTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reverseTarget = null },
            title = { Text("إنشاء قيد عكسي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "سيتم إنشاء قيد عكسي لمعاملة (${target.transaction.title}) بمبلغ ${Formatters.formatAmount(target.transaction.amount, target.transaction.currency)} دون حذف السجل التاريخي."
                    )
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
                        viewModel.reverseTransaction(target.transaction.id, reverseReason)
                        reverseTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DebtRed)
                ) { Text("تأكيد القيد العكسي") }
            },
            dismissButton = {
                TextButton(onClick = { reverseTarget = null }) { Text("إلغاء") }
            }
        )
    }
}
