package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.CloudAiResult
import com.example.ui.components.AppTopBar
import com.example.ui.components.SectionCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.MainViewModel

@Composable
fun AiAssistantScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenYemenFinance: (() -> Unit)? = null,
    onOpenReminders: (() -> Unit)? = null
) {
    val messages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val loading by viewModel.aiLoading.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    val cloudActive = settings.cloudAiEnabled && settings.cloudAiConsentGranted

    val quickPrompts = remember {
        listOf(
            "ما إجمالي الديون المستحقة؟",
            "من هم أعلى العملاء مديونية؟",
            "كم تم تحصيله هذا الشهر؟",
            "ما الحوالات المعلقة أو غير المرحلة؟",
            "خطة تحصيل وتذكير ذكية للعملاء المتأخرين",
            "تحليل حوالات البنوك وشركات الصرافة اليمنية",
            "هل يوجد عملاء مكررون؟"
        )
    }

    Scaffold(
        topBar = { AppTopBar(title = "المساعد المحاسبي الذكي", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (cloudActive) OfficialBlue.copy(alpha = 0.12f) else PaidGreen.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (cloudActive) Icons.Default.Psychology else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (cloudActive) OfficialBlue else PaidGreen
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (cloudActive) {
                                "الوضع الهجين: حسابات محلية + تحليل Gemini سحابي بموافقتك"
                            } else {
                                "الوضع المحلي الخاص: جميع التحليلات تعمل محلياً بدون إنترنت"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    OutlinedButton(onClick = onOpenSettings) {
                        Text("الخصوصية", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPrompts.forEach { q ->
                    AssistChip(
                        onClick = { viewModel.askAiAssistant(q) },
                        label = { Text(q) }
                    )
                }
            }
            if (onOpenYemenFinance != null || onOpenReminders != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    onOpenYemenFinance?.let { openYemen ->
                        OutlinedButton(
                            onClick = openYemen,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("ai_open_yemen_finance_btn")
                        ) {
                            Text("تحليل رسائل صرافي اليمن")
                        }
                    }
                    onOpenReminders?.let { openRem ->
                        OutlinedButton(
                            onClick = openRem,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("ai_open_reminders_btn")
                        ) {
                            Text("صياغة وتوليد التذكيرات")
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    SectionCard(
                        containerColor = if (msg.isUser) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ) {
                        Text(
                            text = if (msg.isUser) "أنت" else if (msg.isCloud) "المساعد الذكي (محلي + سحابي)" else "المساعد المحاسبي المحلي",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (loading) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("جاري الحساب والتحليل...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("اسأل عن الديون أو رصيد عميل...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("ai_assistant_input")
                )
                IconButton(
                    onClick = {
                        val q = input
                        input = ""
                        viewModel.askAiAssistant(q)
                    },
                    enabled = !loading && input.isNotBlank(),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_assistant_send_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال")
                }
            }
        }
    }
}

@Composable
fun AiDeveloperScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val report by viewModel.diagnosticReport.collectAsStateWithLifecycle()
    val cloudOutput by viewModel.developerCloudOutput.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (report == null) {
            viewModel.runSystemDiagnostics()
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = "المطور الذكي وفحص النظام", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                WarningBanner(
                    text = "سياسة الأمان: لا يقوم التطبيق بتعديل شيفرته التنفيذية ذاتياً. يتم فحص سلامة قاعدة البيانات والمعادلات المحاسبية محلياً، وأي تحديث برمجي يتطلب بيئة بناء موثوقة وتوقيعاً رسمياً."
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.runSystemDiagnostics() },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("run_diagnostics_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تشغيل الفحص الكامل")
                    }
                    if (settings.cloudAiEnabled && settings.cloudAiConsentGranted) {
                        OutlinedButton(
                            onClick = { viewModel.requestCloudDeveloperReview() },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("مراجعة سحابية")
                        }
                    }
                }
            }

            report?.let { rep ->
                item {
                    SectionCard {
                        Text(
                            text = "نتيجة الفحص: ${rep.passedCount} / ${rep.totalCount} اختبارات ناجحة",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (rep.passedCount == rep.totalCount) PaidGreen else DebtRed
                        )
                        Text(
                            text = "تاريخ الفحص: ${com.example.domain.Formatters.formatDateTime(rep.generatedAt)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                items(rep.checks) { chk ->
                    SectionCard {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (chk.passed) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (chk.passed) PaidGreen else DebtRed
                            )
                            Column {
                                Text(chk.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(chk.category, style = MaterialTheme.typography.labelSmall, color = OfficialBlue)
                                Text(chk.details, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            when (val c = cloudOutput) {
                is CloudAiResult.Loading -> {
                    item { CircularProgressIndicator() }
                }
                is CloudAiResult.Streaming -> {
                    item {
                        SectionCard {
                            Text("توصيات المطور الذكي (جاري البث):", fontWeight = FontWeight.Bold)
                            Text(c.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                is CloudAiResult.Success -> {
                    item {
                        SectionCard {
                            Text("تقرير توصيات المطور الذكي:", fontWeight = FontWeight.Bold, color = OfficialBlue)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(c.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                is CloudAiResult.Error -> {
                    item { WarningBanner(text = c.message, isError = true) }
                }
                else -> Unit
            }
        }
    }
}
