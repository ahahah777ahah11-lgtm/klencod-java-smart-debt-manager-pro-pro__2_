package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.dao.TransactionWithCustomer
import com.example.data.local.entity.Debt
import com.example.data.local.entity.DebtStatuses
import com.example.data.local.entity.Payment
import com.example.domain.Formatters
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.WarningOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtDetailsBottomSheet(
    debt: Debt,
    currency: String,
    customerTransactions: List<TransactionWithCustomer>,
    matchedCustomer: CustomerWithBalance?,
    onToggleStatus: (Debt, String) -> Unit,
    onOpenCustomerProfile: ((Long) -> Unit)?,
    onDismiss: () -> Unit,
    debtPayments: List<Payment> = emptyList(),
    onRecordPartialPayment: ((Debt, Double, String, String) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isPaid = debt.status == DebtStatuses.PAID
    val statusColor = when (debt.status) {
        DebtStatuses.PAID -> PaidGreen
        DebtStatuses.PARTIAL -> WarningOrange
        else -> DebtRed
    }
    val sortedTransactions = remember(customerTransactions) {
        customerTransactions.sortedByDescending { it.transaction.transactionDate }
    }
    val sortedPayments = remember(debtPayments) {
        debtPayments.sortedByDescending { it.paymentDate }
    }
    val paidPartialSum = remember(debt, sortedPayments) {
        if (debt.status == DebtStatuses.PAID) debt.amount
        else sortedPayments.sumOf { it.amount }.coerceAtMost(debt.amount)
    }
    val remainingForDebt = (debt.amount - paidPartialSum).coerceAtLeast(0.0)
    val latestTxDate = sortedTransactions.firstOrNull()?.transaction?.transactionDate

    var showPartialForm by remember(debt.id) { mutableStateOf(false) }
    var partialAmountText by remember(debt.id) { mutableStateOf("") }
    var partialMethod by remember(debt.id) { mutableStateOf("نقدي") }
    var partialNotes by remember(debt.id) { mutableStateOf("") }
    var partialError by remember(debt.id) { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("debt_detail_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("debt_sheet_content"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with customer name, amount, and status badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = debt.customerName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("debt_sheet_customer_name")
                    )
                    Text(
                        text = "تفاصيل سجل الدين رقم #${debt.id}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = debt.status,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("debt_sheet_status_badge")
                    )
                }
            }

            SectionCard(
                containerColor = statusColor.copy(alpha = 0.06f),
                borderColor = statusColor.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "قيمة الدين المسجل",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatAmount(debt.amount, currency),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "المدفوع: ${Formatters.formatAmount(paidPartialSum, currency)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PaidGreen,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("debt_sheet_paid_amount")
                    )
                    Text(
                        text = "المتبقي: ${Formatters.formatAmount(remainingForDebt, currency)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = DebtRed,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("debt_sheet_remaining_amount")
                    )
                }
                if (matchedCustomer != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "إجمالي رصيد الحساب (${matchedCustomer.customer.accountNumber}): ${
                            Formatters.formatAmount(matchedCustomer.netBalance, currency)
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Inline Partial Payment Form (when enabled and debt is not yet paid)
            if (onRecordPartialPayment != null && !isPaid) {
                FilledTonalButton(
                    onClick = { showPartialForm = !showPartialForm },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("debt_sheet_partial_payment_btn")
                ) {
                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (showPartialForm) "إخفاء نموذج الدفعة الجزئية" else "تسجيل دفعة جزئية لهذا الدين")
                }

                if (showPartialForm) {
                    SectionCard(modifier = Modifier.testTag("debt_sheet_partial_form")) {
                        Text(
                            text = "تسجيل دفعة جزئية (الحد المتبقي ${Formatters.formatAmount(remainingForDebt, currency)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (!partialError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            WarningBanner(text = partialError!!, isError = true)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = partialAmountText,
                            onValueChange = {
                                partialAmountText = it
                                partialError = null
                            },
                            label = { Text("مبلغ الدفعة الجزئية ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("debt_sheet_partial_amount_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("نقدي", "حوالة بنكية", "محفظة إلكترونية").forEach { method ->
                                FilterChip(
                                    selected = partialMethod == method,
                                    onClick = { partialMethod = method },
                                    label = { Text(method) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = partialNotes,
                            onValueChange = { partialNotes = it },
                            label = { Text("ملاحظة (اختياري)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("debt_sheet_partial_notes_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val parsed = Formatters.parseSafeAmount(partialAmountText)
                                if (parsed == null || parsed <= 0.0) {
                                    partialError = "أدخل مبلغاً صحيحاً أكبر من صفر"
                                } else {
                                    onRecordPartialPayment(debt, parsed, partialMethod, partialNotes)
                                    partialAmountText = ""
                                    partialNotes = ""
                                    showPartialForm = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("debt_sheet_partial_save_btn")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("حفظ الدفعة الجزئية")
                        }
                    }
                }
            }

            // Partial Payments Recorded List
            if (sortedPayments.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = null,
                        tint = PaidGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "الدفعات الجزئية المسجلة (${sortedPayments.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_sheet_payments_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sortedPayments.forEach { p ->
                        SectionCard(modifier = Modifier.testTag("debt_sheet_payment_${p.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "دفعة (${p.paymentMethod})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = Formatters.formatDateTime(p.paymentDate),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (p.notes.isNotBlank()) {
                                        Text(
                                            text = p.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "-${Formatters.formatAmount(p.amount, currency)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PaidGreen
                                )
                            }
                        }
                    }
                }
            }

            // Specific Dates Card
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = OfficialBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "التواريخ المحددة",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                DateDetailRow(
                    label = "تاريخ الاستحقاق",
                    value = debt.dueDate?.let { Formatters.formatDate(it) } ?: "غير محدد",
                    tag = "debt_sheet_due_date"
                )
                DateDetailRow(
                    label = "آخر حركة مسجلة",
                    value = latestTxDate?.let { Formatters.formatDateTime(it) } ?: "مسجل محلياً",
                    tag = "debt_sheet_last_activity"
                )
                if (matchedCustomer != null) {
                    DateDetailRow(
                        label = "تاريخ إنشاء حساب العميل",
                        value = Formatters.formatDate(matchedCustomer.customer.createdAt),
                        tag = "debt_sheet_customer_created"
                    )
                }
            }

            // Transaction History
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = OfficialBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "سجل المعاملات والتاريخ (${sortedTransactions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("debt_sheet_history_header")
                )
            }

            if (sortedTransactions.isEmpty()) {
                SectionCard {
                    Text(
                        text = "سجل الدين الأساسي • ${debt.status}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = debt.dueDate?.let { "موعد الاستحقاق: ${Formatters.formatDate(it)}" }
                            ?: "لا توجد حركات دفترية إضافية مرتبطة بهذا الاسم حتى الآن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_sheet_transactions_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sortedTransactions.take(25).forEach { item ->
                        val tx = item.transaction
                        val isDebit = tx.signedImpact >= 0
                        val txColor = if (tx.isReversed) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else if (isDebit) {
                            DebtRed
                        } else {
                            PaidGreen
                        }
                        SectionCard(modifier = Modifier.testTag("debt_sheet_tx_${tx.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tx.title} (${tx.type.labelAr})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = Formatters.formatDateTime(tx.transactionDate),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    tx.dueDate?.let { due ->
                                        Text(
                                            text = "الاستحقاق: ${Formatters.formatDate(due)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WarningOrange
                                        )
                                    }
                                    if (tx.notes.isNotBlank()) {
                                        Text(
                                            text = tx.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "${if (isDebit) "+" else "-"}${Formatters.formatAmount(tx.amount, tx.currency)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = txColor
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val nextStatus = if (isPaid) DebtStatuses.PENDING else DebtStatuses.PAID
                        onToggleStatus(debt, nextStatus)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPaid) DebtRed else PaidGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("debt_sheet_toggle_status_button")
                ) {
                    Text(if (isPaid) "إعادة إلى غير مدفوع" else "تحديد كمدفوع")
                }

                if (matchedCustomer != null && onOpenCustomerProfile != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenCustomerProfile(matchedCustomer.customer.id)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("debt_sheet_open_customer_button")
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ملف العميل")
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("debt_sheet_close_button")
            ) {
                Text("إغلاق")
            }
        }
    }
}

@Composable
private fun DateDetailRow(label: String, value: String, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag(tag)
        )
    }
}
