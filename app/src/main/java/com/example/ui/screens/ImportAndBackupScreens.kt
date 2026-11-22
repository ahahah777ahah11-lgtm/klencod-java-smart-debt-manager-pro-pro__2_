package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.io.BackupManager
import com.example.data.io.ImportTargetField
import com.example.data.io.StatementExporter
import com.example.domain.Formatters
import com.example.ui.components.AppTopBar
import com.example.ui.components.SectionCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.BackupUiState
import com.example.ui.viewmodel.ImportUiState
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
    var name = "imported_file"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) {
            name = cursor.getString(idx) ?: name
        }
    }
    return name
}

@Composable
fun ImportDatabaseScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.importState.collectAsStateWithLifecycle()
    val importHistory by viewModel.importHistory.collectAsStateWithLifecycle()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = resolveDisplayName(context, uri)
            viewModel.inspectImportFile(context, uri, name)
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = "استيراد قواعد البيانات والملفات", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = OfficialBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "الاستيراد الذكي وتصحيح الأخطاء التلقائي",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "يدعم ملفات «Ledger Pro» و«مدير الحسابات الذكي (.db, .zip, .bak)» و«المتطلبات (Requirements)» و«مدير المهام الذكي (Smart Task Manager)» • Excel (.xlsx, .xls) • CSV • JSON • PDF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = PaidGreen.copy(alpha = 0.12f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "✓ التصحيح التلقائي للأخطاء وتحليل الأعمدة والتحديث التلقائي مفعّلة",
                            style = MaterialTheme.typography.labelSmall,
                            color = PaidGreen,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("pick_import_file_button")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اختيار ملف أو قاعدة بيانات للاستيراد")
                    }
                }
            }

            when (val s = state) {
                is ImportUiState.Idle -> {
                    item {
                        WarningBanner(
                            text = "ملاحظة ذكية: يتم تحليل الأعمدة وربط الجداول (العملاء ↔ المهام/المتطلبات) وإصلاح الأرقام العربية والتواريخ والترميز والقيم الشاذة تلقائياً، كما يتم تسجيل عمود الرصيد كرصيد افتتاحي موثق."
                        )
                    }
                }

                is ImportUiState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is ImportUiState.Error -> {
                    item {
                        WarningBanner(text = s.message, isError = true)
                    }
                }

                is ImportUiState.Completed -> {
                    item {
                        SectionCard(modifier = Modifier.testTag("import_completed_card")) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PaidGreen)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("اكتمل الاستيراد والتحديث التلقائي بنجاح", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PaidGreen)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(s.result.summary, style = MaterialTheme.typography.bodyMedium)
                            if (s.result.fixedErrorsCount > 0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "• تم إصلاح ${s.result.fixedErrorsCount} خطأ تلقائياً" +
                                        if (s.result.fixBreakdown.isNotEmpty()) " (${s.result.fixBreakdown.take(4).joinToString("، ")})" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OfficialBlue
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Sync, contentDescription = null, tint = PaidGreen)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "تم تحديث الفهارس وجدولة التذكيرات والتطبيق تلقائياً ✓",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PaidGreen
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = { viewModel.resetImportState() }) {
                                Text("استيراد ملف آخر")
                            }
                        }
                    }
                }

                is ImportUiState.Inspected -> {
                    val src = s.source
                    item {
                        SectionCard(modifier = Modifier.testTag("import_inspection_summary_card")) {
                            Text("نتائج الفحص: ${src.fileName} (${src.fileFormat})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            AssistChip(
                                onClick = {},
                                label = { Text("المصدر: ${src.detectedSourceProfile.labelAr}") },
                                leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                                modifier = Modifier.testTag("import_source_profile_chip")
                            )
                            Text("سلامة الملف: ${src.integrityStatus} • عدد الصفوف الصالحة: ${src.rows.size}", style = MaterialTheme.typography.bodySmall)
                            src.warnings.forEach { w ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("• $w", style = MaterialTheme.typography.labelSmall, color = OfficialBlue)
                            }
                            if (src.tables.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("الجداول المكتشفة:", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    src.tables.forEach { tbl ->
                                        FilterChip(
                                            selected = tbl.tableName == src.selectedTable,
                                            onClick = { viewModel.switchSqliteTable(context, tbl.tableName) },
                                            label = { Text("${tbl.tableName} (${tbl.rowCount})") }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { viewModel.runAiImportAnalysis() },
                                enabled = !s.aiRefining,
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("ai_column_analysis_btn")
                            ) {
                                Icon(Icons.Default.Psychology, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (s.aiRefining) "جاري التحليل الذكي وتصحيح الأخطاء..." else "إعادة تحليل الأعمدة وتصحيح الأخطاء (AI)")
                            }
                            s.aiNote?.let { note ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(note, style = MaterialTheme.typography.labelSmall, color = OfficialBlue)
                            }
                        }
                    }

                    if (src.autoFixes.isNotEmpty()) {
                        item {
                            SectionCard(modifier = Modifier.testTag("import_auto_fixes_card")) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = PaidGreen)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "تقرير تصحيح الأخطاء التلقائي (${src.autoFixes.size} إصلاح)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PaidGreen
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                src.autoFixes.take(6).forEach { fix ->
                                    val prefix = if (fix.rowNumber > 0) "صف ${fix.rowNumber}" else "بنية الملف"
                                    Text(
                                        text = "• [$prefix | ${fix.columnName}] ${fix.issueTypeAr}: «${fix.beforeValue}» ← «${fix.afterValue}»",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (src.autoFixes.size > 6) {
                                    Text(
                                        text = "+ و${src.autoFixes.size - 6} إصلاحات إضافية تم تطبيقها تلقائياً قبل الحفظ.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OfficialBlue
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text("تحليل الأعمدة وتعيين الحقول الهدف (${src.mappings.size} عمود):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    itemsIndexed(src.mappings) { idx, map ->
                        var expanded by remember { mutableStateOf(false) }
                        val insight = src.columnInsights.firstOrNull { it.columnName == map.originalColumn }
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = map.isApproved,
                                        onCheckedChange = { checked ->
                                            viewModel.updateColumnMapping(idx, map.suggestedField, checked)
                                        }
                                    )
                                    Column {
                                        Text("${map.originalColumn} ← ${map.detectedMeaningAr}", fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "الثقة: ${map.confidence}% • ${map.explanationAr}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (insight != null) {
                                            Text(
                                                text = "النوع المكتشف: ${insight.inferredTypeAr} • الاكتمال: ${insight.completenessPercent}%" +
                                                    if (insight.fixedIssuesCount > 0) " • مُصلح: ${insight.fixedIssuesCount}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PaidGreen
                                            )
                                        }
                                        if (map.sampleValues.isNotEmpty()) {
                                            Text(
                                                text = "عينات: ${map.sampleValues.take(3).joinToString(" | ")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OfficialBlue
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Box {
                                OutlinedButton(onClick = { expanded = true }) {
                                    Text("الحقل الهدف: ${map.suggestedField.labelAr}")
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    ImportTargetField.entries.forEach { field ->
                                        DropdownMenuItem(
                                            text = { Text(field.labelAr) },
                                            onClick = {
                                                viewModel.updateColumnMapping(idx, field, field != ImportTargetField.IGNORE)
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Preview first 3 rows
                    if (src.rows.isNotEmpty()) {
                        item {
                            SectionCard {
                                Text("معاينة أول 3 سجلات بعد التنظيف والتصحيح:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(6.dp))
                                src.rows.take(3).forEachIndexed { rIdx, r ->
                                    Text(
                                        text = "${rIdx + 1}. " + r.entries.take(4).joinToString(" | ") { "${it.key}: ${it.value}" },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = { viewModel.executeImport(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("execute_import_button")
                        ) {
                            Text("تأكيد وتنفيذ الاستيراد والتحديث التلقائي")
                        }
                    }
                }
            }

            if (importHistory.isNotEmpty()) {
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("سجل عمليات الاستيراد السابقة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                items(importHistory, key = { it.id }) { h ->
                    SectionCard {
                        Text("${h.fileName} (${h.fileFormat})", fontWeight = FontWeight.Bold)
                        Text(h.summary, style = MaterialTheme.typography.bodySmall)
                        Text(Formatters.formatDateTime(h.createdAt), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun BackupAndRestoreScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.backupState.collectAsStateWithLifecycle()
    val history by viewModel.backupHistory.collectAsStateWithLifecycle()

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.buildBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = resolveDisplayName(context, uri)
            viewModel.previewBackupUri(context, uri, name)
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = "النسخ الاحتياطي والاستعادة", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard {
                    Text("إنشاء نسخة احتياطية كاملة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "اسم الملف المعتمد: ${BackupManager.DEFAULT_BACKUP_FILENAME}. يشمل جميع العملاء، المعاملات، الحوالات، التخصيصات، الشركات، التذكيرات، القوالب، السجلات، والإعدادات.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { exportDocLauncher.launch(BackupManager.DEFAULT_BACKUP_FILENAME) },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_backup_btn")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("حفظ ملف النسخة")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val json = viewModel.buildBackupJson()
                                    StatementExporter.shareExportedFile(
                                        context = context,
                                        fileName = BackupManager.DEFAULT_BACKUP_FILENAME,
                                        mimeType = "application/json"
                                    ) { out -> out.write(json.toByteArray(Charsets.UTF_8)) }
                                }
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("مشاركة")
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Text("استعادة من نسخة احتياطية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "يتم التحقق من صحة الملف ومعاينة محتوياته ثم إنشاء نسخة أمان تلقائية للبيانات الحالية قبل الاستعادة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { openBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("pick_restore_backup_btn")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اختيار ملف SmartDebtManager-backup.json")
                    }
                }
            }

            when (val s = state) {
                is BackupUiState.Idle -> Unit
                is BackupUiState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is BackupUiState.Error -> {
                    item { WarningBanner(text = s.message, isError = true) }
                }
                is BackupUiState.Success -> {
                    item {
                        SectionCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PaidGreen)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("تمت الاستعادة بنجاح", fontWeight = FontWeight.Bold, color = PaidGreen)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(s.message, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is BackupUiState.ReadyForRestore -> {
                    val p = s.preview
                    item {
                        SectionCard {
                            Text("معاينة الاستعادة: ${s.fileName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("إصدار المخطط: ${p.schemaVersion} | تاريخ التصدير: ${Formatters.formatDateTime(p.exportedAt)}")
                            Text("العملاء: ${p.customersCount} | المعاملات: ${p.transactionsCount} | الحوالات: ${p.transfersCount}")
                            Text("التخصيصات: ${p.allocationsCount} | التذكيرات: ${p.remindersCount} | القوالب: ${p.templatesCount}")
                            p.warnings.forEach { w ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("• $w", style = MaterialTheme.typography.labelSmall, color = DebtRed)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.confirmRestoreBackup(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PaidGreen),
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("confirm_restore_btn")
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تأكيد الاستعادة")
                                }
                                OutlinedButton(onClick = { viewModel.resetBackupState() }) {
                                    Text("إلغاء")
                                }
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                item {
                    Text("سجل النسخ الاحتياطي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                items(history, key = { it.id }) { h ->
                    SectionCard {
                        Text("${h.operationType} • ${h.fileName}", fontWeight = FontWeight.Bold)
                        Text(
                            text = "عملاء: ${h.customersCount} | معاملات: ${h.transactionsCount} | حوالات: ${h.transfersCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("${h.notes} (${Formatters.formatDateTime(h.createdAt)})", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
