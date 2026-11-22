package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.ReminderStatus
import com.example.data.local.entity.SmsTemplateEntity
import com.example.domain.Formatters
import com.example.domain.SmsHelper
import com.example.domain.TemplateCategories
import com.example.notifications.DeadlineUrgency
import com.example.notifications.DebtDeadlineNotifier
import com.example.notifications.DebtDeadlineScheduler
import com.example.ui.components.AppTopBar
import com.example.ui.components.BalanceBadge
import com.example.ui.components.CustomerSelectorDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DebtRed
import com.example.ui.theme.LocalAppIconTintPalette
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.WarningOrange
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SmartReminderAiState

@Composable
fun SmsMessagingScreen(
    preselectedCustomerId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val context = LocalContext.current
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val templates by viewModel.smsTemplates.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val activeCustomers = remember(customers) { customers.filter { it.customer.status == CustomerStatus.ACTIVE } }
    val selectedIds = remember(preselectedCustomerId) {
        mutableStateListOf<Long>().apply {
            if (preselectedCustomerId > 0) add(preselectedCustomerId)
        }
    }
    var selectedCategory by remember { mutableStateOf(TemplateCategories.ALL) }
    val filteredTemplates = remember(templates, selectedCategory) {
        if (selectedCategory == TemplateCategories.ALL) {
            templates
        } else {
            templates.filter { tpl ->
                tpl.category == selectedCategory ||
                    (selectedCategory == TemplateCategories.FRIENDLY && tpl.category == "REMINDER")
            }
        }
    }
    var selectedTemplate by remember(templates) {
        mutableStateOf(templates.firstOrNull { it.isDefault } ?: templates.firstOrNull())
    }
    var customMessage by remember(selectedTemplate) {
        mutableStateOf(selectedTemplate?.body ?: "مرحباً {اسم_العميل}، رصيدكم المستحق هو {الرصيد}.")
    }
    var queueIndex by remember { mutableIntStateOf(0) }
    var statusFeedback by remember { mutableStateOf<String?>(null) }

    val overdueCustomerIds = remember(transactions, activeCustomers) {
        val now = System.currentTimeMillis()
        val dueCids = transactions
            .map { it.transaction }
            .filter { !it.isReversed && it.dueDate != null && it.dueDate < now }
            .map { it.customerId }
            .toSet()
        activeCustomers.filter { it.netBalance > 0.01 && (it.customer.id in dueCids || it.netBalance > 0.01) }
            .map { it.customer.id }
    }

    val selectedCustomers = remember(activeCustomers, selectedIds.toList()) {
        activeCustomers.filter { it.customer.id in selectedIds }
    }
    val previewCustomer = selectedCustomers.getOrNull(queueIndex.coerceIn(0, (selectedCustomers.size - 1).coerceAtLeast(0)))
    val renderedPreview = remember(previewCustomer, customMessage, settings) {
        if (previewCustomer != null) SmsHelper.renderTemplate(customMessage, previewCustomer, settings)
        else customMessage
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "تذكيرات SMS وواتساب",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenTemplates) {
                        Icon(Icons.Default.Description, contentDescription = "القوالب")
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Default.History, contentDescription = "سجل الرسائل")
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
            if (!statusFeedback.isNullOrBlank()) {
                item { WarningBanner(text = statusFeedback!!) }
            }

            item {
                SectionCard {
                    Text("1. تحديد العملاء (${selectedCustomers.size} محدد)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = {
                            selectedIds.clear()
                            selectedIds.addAll(activeCustomers.filter { it.netBalance > 0.01 }.map { it.customer.id })
                            queueIndex = 0
                        }) { Text("تحديد المدينين") }
                        OutlinedButton(onClick = {
                            selectedIds.clear()
                            selectedIds.addAll(overdueCustomerIds)
                            queueIndex = 0
                        }) { Text("المتأخرون") }
                        OutlinedButton(onClick = {
                            selectedIds.clear()
                            queueIndex = 0
                        }) { Text("مسح التحديد") }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (activeCustomers.isEmpty()) {
                        Text("لا يوجد عملاء نشطون بعد.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column {
                            activeCustomers.take(15).forEach { cwb ->
                                val checked = cwb.customer.id in selectedIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (checked) selectedIds.remove(cwb.customer.id) else selectedIds.add(cwb.customer.id)
                                            queueIndex = 0
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                if (it) {
                                                    if (!checked) selectedIds.add(cwb.customer.id)
                                                } else selectedIds.remove(cwb.customer.id)
                                                queueIndex = 0
                                            }
                                        )
                                        Column {
                                            Text(cwb.customer.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(cwb.customer.phoneNumber.ifBlank { "بدون رقم هاتف" }, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    BalanceBadge(cwb.netBalance, settings.defaultCurrency)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Text("2. اختيار القالب وتعديل النص", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            TemplateCategories.ALL,
                            TemplateCategories.FRIENDLY,
                            TemplateCategories.BALANCE,
                            TemplateCategories.OVERDUE,
                            TemplateCategories.PAYMENT_CONFIRMATION,
                            TemplateCategories.DISTINCTIVE
                        ).forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(TemplateCategories.labelAr(cat)) },
                                modifier = Modifier.testTag("template_category_chip_$cat")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filteredTemplates.forEach { tpl ->
                            FilterChip(
                                selected = selectedTemplate?.id == tpl.id,
                                onClick = {
                                    selectedTemplate = tpl
                                    customMessage = tpl.body
                                },
                                label = { Text(tpl.name) },
                                modifier = Modifier.testTag("sms_template_chip_${tpl.id}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customMessage,
                        onValueChange = { customMessage = it },
                        label = { Text("نص الرسالة (مع المتغيرات)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("3. المعاينة والإرسال", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (selectedCustomers.size > 1) {
                            Text(
                                text = "عميل ${queueIndex + 1} من ${selectedCustomers.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = OfficialBlue
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (previewCustomer == null) {
                        Text("اختر عميلاً واحداً على الأقل لمعاينة رسالته.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            text = "المستلم: ${previewCustomer.customer.fullName} (${previewCustomer.customer.phoneNumber})",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(renderedPreview, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val res = SmsHelper.openSmsApp(context, previewCustomer.customer.phoneNumber, renderedPreview)
                                    res.onSuccess {
                                        viewModel.logSmsAction(
                                            customerId = previewCustomer.customer.id,
                                            customerName = previewCustomer.customer.fullName,
                                            phoneNumber = previewCustomer.customer.phoneNumber,
                                            channel = "SMS",
                                            messageBody = renderedPreview,
                                            status = "OPENED_IN_SMS_APP"
                                        )
                                        statusFeedback = "تم فتح تطبيق الرسائل للعميل ${previewCustomer.customer.fullName}. يتم تأكيد الإرسال من تطبيق الرسائل نفسه."
                                    }.onFailure {
                                        statusFeedback = it.localizedMessage
                                    }
                                },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("open_sms_app_button")
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("فتح تطبيق SMS")
                            }
                            Button(
                                onClick = {
                                    val res = SmsHelper.openWhatsApp(context, previewCustomer.customer.phoneNumber, renderedPreview)
                                    res.onSuccess {
                                        viewModel.logSmsAction(
                                            customerId = previewCustomer.customer.id,
                                            customerName = previewCustomer.customer.fullName,
                                            phoneNumber = previewCustomer.customer.phoneNumber,
                                            channel = "WHATSAPP",
                                            messageBody = renderedPreview,
                                            status = "OPENED_IN_WHATSAPP"
                                        )
                                        statusFeedback = "تم فتح محادثة واتساب للعميل ${previewCustomer.customer.fullName}."
                                    }.onFailure {
                                        statusFeedback = it.localizedMessage
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("open_whatsapp_button")
                            ) {
                                Text("فتح واتساب")
                            }
                        }
                        if (selectedCustomers.size > 1) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { queueIndex = (queueIndex + 1) % selectedCustomers.size },
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                            ) {
                                Text("الانتقال للعميل التالي في القائمة")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmsTemplatesScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val templates by viewModel.smsTemplates.collectAsStateWithLifecycle()
    var selectedCategory by remember { mutableStateOf(TemplateCategories.ALL) }
    var editing by remember { mutableStateOf<SmsTemplateEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val displayedTemplates = remember(templates, selectedCategory) {
        if (selectedCategory == TemplateCategories.ALL) {
            templates
        } else {
            templates.filter { tpl ->
                tpl.category == selectedCategory ||
                    (selectedCategory == TemplateCategories.FRIENDLY && tpl.category == "REMINDER")
            }
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = "قوالب الرسائل", subtitle = "${displayedTemplates.size} قالب", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editing = SmsTemplateEntity(name = "", body = "", category = TemplateCategories.FRIENDLY)
                    showEditor = true
                },
                modifier = Modifier.testTag("templates_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة قالب")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    TemplateCategories.ALL,
                    TemplateCategories.FRIENDLY,
                    TemplateCategories.BALANCE,
                    TemplateCategories.OVERDUE,
                    TemplateCategories.PAYMENT_CONFIRMATION,
                    TemplateCategories.DISTINCTIVE
                ).forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(TemplateCategories.labelAr(cat)) },
                        modifier = Modifier.testTag("templates_screen_category_chip_$cat")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("sms_templates_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(displayedTemplates, key = { it.id }) { tpl ->
                    SectionCard(modifier = Modifier.testTag("sms_template_card_${tpl.id}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tpl.name + if (tpl.isDefault) " (افتراضي)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = TemplateCategories.labelAr(tpl.category),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OfficialBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(tpl.body, style = MaterialTheme.typography.bodySmall)
                            }
                            Column {
                                IconButton(onClick = { viewModel.setDefaultSmsTemplate(tpl.id) }) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = "تعيين كافتراضي",
                                        tint = if (tpl.isDefault) OfficialBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = {
                                    editing = tpl
                                    showEditor = true
                                }) {
                                    Icon(Icons.Default.Description, contentDescription = "تعديل")
                                }
                                IconButton(onClick = { viewModel.deleteSmsTemplate(tpl.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = DebtRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor && editing != null) {
        var name by remember(editing) { mutableStateOf(editing!!.name) }
        var body by remember(editing) { mutableStateOf(editing!!.body) }
        var category by remember(editing) {
            mutableStateOf(
                if (editing!!.category == "REMINDER") TemplateCategories.FRIENDLY else editing!!.category
            )
        }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing!!.id == 0L) "قالب جديد" else "تعديل القالب") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم القالب") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("تصنيف القالب:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            TemplateCategories.FRIENDLY,
                            TemplateCategories.BALANCE,
                            TemplateCategories.OVERDUE,
                            TemplateCategories.PAYMENT_CONFIRMATION,
                            TemplateCategories.DISTINCTIVE
                        ).forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(TemplateCategories.labelAr(cat)) },
                                modifier = Modifier.testTag("template_editor_category_chip_$cat")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("نص القالب") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("إدراج متغير:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SmsHelper.TEMPLATE_VARIABLES.forEach { (variable, _) ->
                            AssistChip(
                                onClick = { body = "$body $variable".trim() },
                                label = { Text(variable) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && body.isNotBlank()) {
                        viewModel.saveSmsTemplate(
                            editing!!.copy(
                                name = name.trim(),
                                body = body.trim(),
                                category = category
                            )
                        )
                        showEditor = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
fun SmsHistoryScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val logs by viewModel.smsLogs.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }

    val filtered = remember(logs, search) {
        if (search.isBlank()) logs else logs.filter {
            it.customerName.contains(search, ignoreCase = true) ||
                it.phoneNumber.contains(search) ||
                it.messageBody.contains(search, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = "سجل الرسائل", subtitle = "${filtered.size} سجل", onBack = onBack) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp)) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("بحث في سجل الرسائل") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.History,
                    title = "لا يوجد سجل رسائل",
                    description = "عند فتح رسالة SMS أو واتساب للعميل سيتم توثيقها هنا."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filtered, key = { it.id }) { log ->
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(log.customerName, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (log.channel == "WHATSAPP") "واتساب" else "SMS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (log.channel == "WHATSAPP") PaidGreen else OfficialBlue
                                )
                            }
                            Text(
                                text = "${log.phoneNumber} • ${Formatters.formatDateTime(log.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(log.messageBody, style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = when (log.status) {
                                    "OPENED_IN_SMS_APP" -> "الحالة: تم فتح تطبيق الرسائل بالرسالة الجاهزة"
                                    "OPENED_IN_WHATSAPP" -> "الحالة: تم فتح محادثة واتساب بالرسالة الجاهزة"
                                    else -> "الحالة: مجهزة"
                                },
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

@Composable
fun RemindersScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val debts by viewModel.debts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val smartReminderAiState by viewModel.smartReminderAiState.collectAsStateWithLifecycle()
    val iconPalette = LocalAppIconTintPalette.current

    var showAddDialog by remember { mutableStateOf(false) }
    var showSmartComposerDialog by remember { mutableStateOf(false) }
    var batchReminderFeedback by remember { mutableStateOf<String?>(null) }
    var scheduleConfig by remember { mutableStateOf(DebtDeadlineScheduler.getConfig(context)) }
    var hasNotifPermission by remember { mutableStateOf(DebtDeadlineNotifier.hasNotificationPermission(context)) }
    var notificationFeedback by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            DebtDeadlineScheduler.scheduleDailyCheck(context, leadDays = scheduleConfig.leadDays)
            scheduleConfig = DebtDeadlineScheduler.getConfig(context)
            notificationFeedback = "تم تفعيل إشعارات مواعيد استحقاق الديون يومياً"
        } else {
            notificationFeedback = "يرجى السماح بصلاحية الإشعارات لاستلام تنبيهات مواعيد الديون"
        }
    }

    val activeAlerts = remember(debts, transactions, reminders, customers, settings.defaultCurrency, scheduleConfig.leadDays) {
        DebtDeadlineNotifier.evaluateDueAlerts(
            debts = debts,
            transactions = transactions,
            reminders = reminders,
            customers = customers,
            currency = settings.defaultCurrency,
            leadDays = scheduleConfig.leadDays
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { AppTopBar(title = "التذكيرات وإشعارات الاستحقاق", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "إضافة تذكير")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("reminders_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "notification_schedule_card") {
                SectionCard(modifier = Modifier.testTag("reminders_notification_schedule_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الإشعارات المجدولة لمواعيد الديون",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (scheduleConfig.enabled) {
                                    "فحص يومي تلقائي عند ${String.format(java.util.Locale.US, "%02d:%02d", scheduleConfig.hour, scheduleConfig.minute)}"
                                } else {
                                    "الإشعارات المجدولة متوقفة حالياً"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = scheduleConfig.enabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !DebtDeadlineNotifier.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        DebtDeadlineScheduler.scheduleDailyCheck(context, leadDays = scheduleConfig.leadDays)
                                        scheduleConfig = DebtDeadlineScheduler.getConfig(context)
                                        notificationFeedback = "تم تفعيل الفحص اليومي لإشعارات مواعيد السداد"
                                    }
                                } else {
                                    DebtDeadlineScheduler.cancelScheduledChecks(context)
                                    scheduleConfig = DebtDeadlineScheduler.getConfig(context)
                                    notificationFeedback = "تم إيقاف الإشعارات المجدولة"
                                }
                            },
                            modifier = Modifier.testTag("notification_schedule_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "التنبيه قبل موعد الاستحقاق بـ:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 7).forEach { days ->
                            FilterChip(
                                selected = scheduleConfig.leadDays == days,
                                onClick = {
                                    DebtDeadlineScheduler.setLeadDays(context, days)
                                    scheduleConfig = DebtDeadlineScheduler.getConfig(context)
                                    if (scheduleConfig.enabled) {
                                        DebtDeadlineScheduler.scheduleDailyCheck(context, leadDays = days)
                                    }
                                },
                                label = { Text(if (days == 1) "يوم واحد" else "$days أيام") },
                                modifier = Modifier.testTag("notification_lead_days_$days")
                            )
                        }
                    }

                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("منح صلاحية الإشعارات")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !DebtDeadlineNotifier.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val sent = DebtDeadlineNotifier.dispatchDeadlineAlerts(context, activeAlerts)
                                notificationFeedback = if (sent > 0) {
                                    "تم إرسال إشعار تنبيه لـ $sent من مواعيد الديون القريبة أو المتأخرة"
                                } else {
                                    "لا توجد ديون قريبة من الاستحقاق أو متأخرة حالياً"
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("notification_check_now_button")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("فحص وإرسال تنبيه الآن (${activeAlerts.size})")
                    }

                    if (!notificationFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = notificationFeedback!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = OfficialBlue,
                            modifier = Modifier.testTag("notification_feedback_text")
                        )
                    }
                }
            }

            item(key = "auto_reminder_all_card") {
                SectionCard(modifier = Modifier.testTag("auto_reminder_all_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "التذكير التلقائي الشامل لجميع العملاء",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "توليد وجدولة تذكيرات ذكية تلقائية لكافة العملاء المدينين دون تكرار",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoRemindAllEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(autoRemindAllEnabled = enabled) }
                            },
                            modifier = Modifier.testTag("auto_remind_all_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("نطاق العملاء المشمولين:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL_DEBTORS" to "جميع العملاء المدينين",
                            "OVERDUE_ONLY" to "المتأخرون فقط",
                            "UPCOMING_AND_OVERDUE" to "قريبو الاستحقاق والمتأخرون"
                        ).forEach { (scopeId, label) ->
                            FilterChip(
                                selected = settings.autoRemindScope == scopeId,
                                onClick = { viewModel.updateSettings { it.copy(autoRemindScope = scopeId) } },
                                label = { Text(label) },
                                modifier = Modifier.testTag("auto_remind_scope_$scopeId")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("التكرار كل:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 3, 7, 14).forEach { days ->
                            FilterChip(
                                selected = settings.autoRemindIntervalDays == days,
                                onClick = { viewModel.updateSettings { it.copy(autoRemindIntervalDays = days) } },
                                label = { Text(if (days == 1) "يومياً" else "$days أيام") },
                                modifier = Modifier.testTag("auto_remind_interval_$days")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("قناة التذكير الافتراضية:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "SMS" to "SMS",
                            "WHATSAPP" to "واتساب",
                            "NOTIFICATION" to "إشعار محلي"
                        ).forEach { (chId, label) ->
                            FilterChip(
                                selected = settings.autoRemindChannel == chId,
                                onClick = { viewModel.updateSettings { it.copy(autoRemindChannel = chId) } },
                                label = { Text(label) },
                                modifier = Modifier.testTag("auto_remind_channel_$chId")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            viewModel.generateAutoRemindersForAllCustomers(
                                scope = settings.autoRemindScope,
                                intervalDays = settings.autoRemindIntervalDays,
                                channel = settings.autoRemindChannel
                            ) { res ->
                                batchReminderFeedback = "تم إنشاء ${res.createdCount} تذكير تلقائي (${res.skippedExistingCount} تذكير قائم مسبقاً) من إجمالي ${res.totalEligibleCustomers} عميل."
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("generate_auto_reminders_all_btn")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("توليد تذكيرات تلقائية لجميع العملاء الآن")
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.resetSmartReminderAiState()
                            showSmartComposerDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("ai_compose_reminder_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = iconPalette.secondaryTint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("صياغة رسالة تذكير ذكية بالذكاء الاصطناعي")
                    }

                    batchReminderFeedback?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = PaidGreen,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("auto_reminder_batch_feedback")
                        )
                    }
                }
            }

            if (activeAlerts.isNotEmpty()) {
                item(key = "deadline_alerts_header") {
                    Text(
                        text = "تنبيهات الاستحقاق والمتأخرات (${activeAlerts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("deadline_alerts_section")
                    )
                }
                items(activeAlerts, key = { "alert_${it.id}" }) { alert ->
                    val isOverdue = alert.urgency == DeadlineUrgency.OVERDUE
                    val alertColor = if (isOverdue) DebtRed else WarningOrange
                    SectionCard(modifier = Modifier.testTag("deadline_alert_card_${alert.id}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = alert.urgency.labelAr,
                                        tint = alertColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = alert.customerName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = alert.formatStatusText(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = alertColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = alert.sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (alert.amount > 0.0) {
                                    Text(
                                        text = Formatters.formatAmount(alert.amount, alert.currency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = alertColor
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = alertColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = alert.urgency.labelAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = alertColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (alert.customerPhone.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val msg = "مرحباً ${alert.customerName}، نود تذكيركم بموعد سداد المبلغ المستحق (${Formatters.formatAmount(alert.amount, alert.currency)}) بتاريخ ${Formatters.formatDate(alert.dueDateMillis)}."
                                        SmsHelper.openSmsApp(context, alert.customerPhone, msg)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("إرسال SMS")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "manual_reminders_header") {
                Text(
                    text = "التذكيرات اليدوية المجدولة (${reminders.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (reminders.isEmpty()) {
                item(key = "manual_reminders_empty") {
                    EmptyStateView(
                        icon = Icons.Default.NotificationsActive,
                        title = "لا توجد تذكيرات يدوية مضافة",
                        description = "يمكنك إضافة تذكير مخصص لأي عميل عبر زر الإضافة بالأسفل.",
                        actionLabel = "إضافة تذكير",
                        onAction = { showAddDialog = true }
                    )
                }
            } else {
                items(reminders, key = { it.reminder.id }) { item ->
                    val r = item.reminder
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.customerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(r.title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "الموعد: ${Formatters.formatDate(r.dueDate)} • ${r.channel} • ${r.status.labelAr}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = {
                                    when (r.channel) {
                                        "WHATSAPP" -> SmsHelper.openWhatsApp(context, item.customerPhone, r.message)
                                        "CALL" -> SmsHelper.openDialer(context, item.customerPhone)
                                        else -> SmsHelper.openSmsApp(context, item.customerPhone, r.message)
                                    }
                                    viewModel.updateReminderStatus(r.id, ReminderStatus.SENT_PREPARED)
                                }) {
                                    Icon(
                                        imageVector = if (r.channel == "CALL") Icons.Default.Call else Icons.Default.Sms,
                                        contentDescription = "تنفيذ التذكير",
                                        tint = OfficialBlue
                                    )
                                }
                                IconButton(onClick = { viewModel.updateReminderStatus(r.id, ReminderStatus.COMPLETED) }) {
                                    Icon(Icons.Default.Check, contentDescription = "إتمام", tint = PaidGreen)
                                }
                                IconButton(onClick = { viewModel.deleteReminder(r.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = DebtRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var selectedCustomerId by remember { mutableStateOf(customers.firstOrNull()?.customer?.id) }
        var showPicker by remember { mutableStateOf(false) }
        var title by remember { mutableStateOf("تذكير بسداد الدفعة") }
        var message by remember { mutableStateOf("مرحباً، نود تذكيركم بموعد سداد الدفعة المستحقة.") }
        var daysText by remember { mutableStateOf("3") }
        var channel by remember { mutableStateOf("SMS") }

        val cust = customers.firstOrNull { it.customer.id == selectedCustomerId }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("تذكير جديد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(cust?.customer?.fullName ?: "اختر العميل")
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("نص التذكير") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = daysText,
                        onValueChange = { daysText = it },
                        label = { Text("بعد عدد أيام") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("SMS", "WHATSAPP", "CALL").forEach { ch ->
                            FilterChip(selected = channel == ch, onClick = { channel = ch }, label = { Text(ch) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cid = selectedCustomerId ?: return@Button
                    val days = daysText.toLongOrNull()?.coerceAtLeast(0L) ?: 1L
                    viewModel.addReminder(
                        customerId = cid,
                        title = title,
                        message = message,
                        dueDate = System.currentTimeMillis() + days * 86_400_000L,
                        channel = channel
                    )
                    showAddDialog = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("إلغاء") } }
        )

        if (showPicker) {
            CustomerSelectorDialog(
                customers = customers,
                currency = settings.defaultCurrency,
                onSelect = {
                    selectedCustomerId = it.customer.id
                    showPicker = false
                },
                onDismiss = { showPicker = false }
            )
        }
    }

    if (showSmartComposerDialog) {
        val eligibleDebtors = remember(customers) {
            customers.filter { it.customer.status == CustomerStatus.ACTIVE && it.netBalance > 0.01 }
                .ifEmpty { customers }
        }
        var selectedCustId by remember(eligibleDebtors) { mutableStateOf(eligibleDebtors.firstOrNull()?.customer?.id) }
        var showComposerCustomerPicker by remember { mutableStateOf(false) }
        var selectedTone by remember { mutableStateOf("ودي") }
        val selectedCust = remember(eligibleDebtors, selectedCustId) {
            eligibleDebtors.firstOrNull { it.customer.id == selectedCustId }
        }

        AlertDialog(
            onDismissRequest = { showSmartComposerDialog = false },
            title = { Text("مصمم رسائل التحصيل الذكي") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showComposerCustomerPicker = true },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    ) {
                        Text(selectedCust?.let { "${it.customer.fullName} (${Formatters.formatAmount(it.netBalance, settings.defaultCurrency)})" } ?: "اختر العميل")
                    }
                    Text("أسلوب الرسالة:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ودي", "رسمي", "حازم").forEach { tone ->
                            FilterChip(
                                selected = selectedTone == tone,
                                onClick = { selectedTone = tone },
                                label = { Text(tone) },
                                modifier = Modifier.testTag("ai_tone_chip_$tone")
                            )
                        }
                    }
                    Button(
                        onClick = {
                            selectedCust?.let { viewModel.composeSmartReminder(it, selectedTone) }
                        },
                        enabled = selectedCust != null && smartReminderAiState !is SmartReminderAiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("ai_compose_generate_btn")
                    ) {
                        if (smartReminderAiState is SmartReminderAiState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("جاري الصياغة...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("توليد نص الرسالة")
                        }
                    }

                    when (val st = smartReminderAiState) {
                        is SmartReminderAiState.Success -> {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = PaidGreen.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (st.isCloud) "نص ذكي مولّد سحابياً:" else "نص تذكير جاهز (محلي):",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PaidGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = st.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.testTag("ai_compose_result_text")
                                    )
                                    if (selectedCust != null) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { SmsHelper.openSmsApp(context, selectedCust.customer.phoneNumber, st.text) },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("SMS") }
                                            OutlinedButton(
                                                onClick = { SmsHelper.openWhatsApp(context, selectedCust.customer.phoneNumber, st.text) },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("واتساب") }
                                        }
                                    }
                                }
                            }
                        }
                        is SmartReminderAiState.Error -> {
                            WarningBanner(text = st.message, isError = true)
                        }
                        else -> Unit
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSmartComposerDialog = false }) { Text("إغلاق") }
            }
        )

        if (showComposerCustomerPicker) {
            CustomerSelectorDialog(
                customers = eligibleDebtors,
                currency = settings.defaultCurrency,
                onSelect = {
                    selectedCustId = it.customer.id
                    showComposerCustomerPicker = false
                },
                onDismiss = { showComposerCustomerPicker = false }
            )
        }
    }
}
