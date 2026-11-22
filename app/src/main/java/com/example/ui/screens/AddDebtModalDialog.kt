package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.dao.CustomerWithBalance
import com.example.data.local.entity.DebtStatuses
import com.example.domain.Formatters
import com.example.ui.components.PhysicalQuickAccessPanel
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.DebtAiParseState
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDebtModalDialog(
    customers: List<CustomerWithBalance>,
    currency: String,
    aiParseState: DebtAiParseState,
    onParseWithAi: (String) -> Unit,
    onResetAiState: () -> Unit,
    onSaveDebt: (customerName: String, amount: Double, dueDateMillis: Long?, status: String) -> Unit,
    onDismiss: () -> Unit
) {
    var aiPromptText by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var dueDateMillis by remember { mutableStateOf<Long?>(null) }
    var notesText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(aiParseState) {
        if (aiParseState is DebtAiParseState.Success) {
            val draft = aiParseState.draft
            if (draft.customerName.isNotBlank()) {
                customerName = draft.customerName
            }
            if (draft.amount > 0.0) {
                amountText = if (draft.amount % 1.0 == 0.0) {
                    draft.amount.toLong().toString()
                } else {
                    draft.amount.toString()
                }
            }
            if (draft.dueDateMillis != null) {
                dueDateMillis = draft.dueDateMillis
            }
            val combinedNote = listOfNotNull(
                draft.notes.takeIf { it.isNotBlank() },
                draft.currency.takeIf { it.isNotBlank() }?.let { "العملة المذكورة: $it" }
            ).joinToString(" • ")
            if (combinedNote.isNotBlank()) {
                notesText = combinedNote
            }
            validationError = null
        }
    }

    Dialog(
        onDismissRequest = {
            onResetAiState()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("add_debt_modal")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إضافة دين سريعة",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "أدخل وصفاً نصياً ليملأه الذكاء الاصطناعي أو عبئ الحقول مباشرة",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            onResetAiState()
                            onDismiss()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("modal_close_debt_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }

                // AI-Assisted Natural Language Input Box
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = OfficialBlue.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = OfficialBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "الإدخال الذكي (Firebase AI)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = OfficialBlue
                            )
                        }
                        OutlinedTextField(
                            value = aiPromptText,
                            onValueChange = { aiPromptText = it },
                            label = { Text("اكتب وصف الدين بالعربية أو الإنجليزية") },
                            placeholder = { Text("مثال: Ahmed owes 500 dollars by next Friday") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_debt_description_input")
                        )
                        FilledTonalButton(
                            onClick = { onParseWithAi(aiPromptText) },
                            enabled = aiParseState !is DebtAiParseState.Loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("ai_parse_debt_button")
                        ) {
                            if (aiParseState is DebtAiParseState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جاري التحليل بالذكاء الاصطناعي...")
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("تحليل وتعبئة الحقول تلقائياً")
                            }
                        }

                        if (aiParseState is DebtAiParseState.Error) {
                            WarningBanner(
                                text = aiParseState.message,
                                isError = true,
                                modifier = Modifier.testTag("ai_debt_error_banner")
                            )
                        } else if (aiParseState is DebtAiParseState.Success) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = PaidGreen.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_debt_success_banner")
                            ) {
                                Text(
                                    text = "تمت تعبئة الحقول تلقائياً من الوصف — راجع البيانات ثم اضغط حفظ.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PaidGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (!validationError.isNullOrBlank()) {
                    WarningBanner(
                        text = validationError!!,
                        isError = true,
                        modifier = Modifier.testTag("modal_debt_validation_error")
                    )
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it
                        validationError = null
                    },
                    label = { Text("اسم العميل *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("modal_debt_customer_input")
                )

                if (customers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        customers.take(6).forEach { c ->
                            FilterChip(
                                selected = Formatters.normalizeName(customerName) == Formatters.normalizeName(c.customer.fullName),
                                onClick = { customerName = c.customer.fullName },
                                label = { Text(c.customer.fullName) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        validationError = null
                    },
                    label = { Text("المبلغ ($currency) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("modal_debt_amount_input")
                )

                Text(
                    text = "موعد السداد المستحق:",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = dueDateMillis == null,
                        onClick = { dueDateMillis = null },
                        label = { Text("بدون موعد") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            dueDateMillis = System.currentTimeMillis() + 86_400_000L
                        },
                        label = { Text("غداً") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            dueDateMillis = System.currentTimeMillis() + 7L * 86_400_000L
                        },
                        label = { Text("بعد أسبوع") }
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("modal_debt_due_date_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "تحديد التاريخ",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = dueDateMillis?.let { Formatters.formatDate(it) } ?: "اختر تاريخاً",
                            modifier = Modifier.testTag("modal_debt_due_date_value")
                        )
                    }
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("ملاحظات / تفاصيل") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("modal_debt_notes_input")
                )

                PhysicalQuickAccessPanel(
                    title = "إرفاق سريع من الجهاز",
                    compact = true,
                    onContactPicked = { picked ->
                        if (picked.displayName.isNotBlank()) {
                            customerName = picked.displayName
                        }
                        if (picked.phoneNumber.isNotBlank()) {
                            notesText = listOf(notesText, "هاتف: ${picked.phoneNumber}")
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                        }
                    },
                    onPhotoPicked = { media ->
                        notesText = listOf(notesText, "صورة: ${media.displayName}")
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                    },
                    onFilePicked = { file ->
                        notesText = listOf(notesText, "ملف: ${file.displayName}")
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                    },
                    onLocationPicked = { loc ->
                        notesText = listOf(notesText, "الموقع: ${loc.formattedCoords}")
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onResetAiState()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("modal_cancel_debt_button")
                    ) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = {
                            val parsedAmount = Formatters.parseSafeAmount(amountText)
                            when {
                                customerName.isBlank() -> {
                                    validationError = "يرجى إدخال اسم العميل"
                                }
                                parsedAmount == null || parsedAmount <= 0.0 -> {
                                    validationError = "يرجى إدخال مبلغ صحيح أكبر من صفر"
                                }
                                else -> {
                                    onSaveDebt(
                                        customerName.trim(),
                                        parsedAmount,
                                        dueDateMillis,
                                        DebtStatuses.PENDING
                                    )
                                    onResetAiState()
                                    onDismiss()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DebtRed),
                        modifier = Modifier
                            .weight(1.4f)
                            .minimumInteractiveComponentSize()
                            .testTag("modal_save_debt_button")
                    ) {
                        Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حفظ الدين")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueDateMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { picked ->
                        val cal = Calendar.getInstance().apply {
                            timeInMillis = picked
                            set(Calendar.HOUR_OF_DAY, 12)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        dueDateMillis = cal.timeInMillis
                    }
                    showDatePicker = false
                }) { Text("تأكيد") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
