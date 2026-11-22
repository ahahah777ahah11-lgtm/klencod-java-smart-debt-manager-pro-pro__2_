package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.GoogleDriveSyncManager
import com.example.domain.Formatters
import com.example.ui.components.AppTopBar
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.SectionCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DebtRed
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.OfficialNavy
import com.example.ui.theme.OfficialTurquoise
import com.example.ui.theme.PaidGreen
import com.example.ui.viewmodel.CloudSyncViewModel
import java.io.File

fun Context.findActivityOrSelf(): Context {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return this
}

@Composable
fun CloudSyncScreen(
    cloudSyncViewModel: CloudSyncViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activityContext = remember(context) { context.findActivityOrSelf() }
    val driveState by cloudSyncViewModel.driveLinkState.collectAsStateWithLifecycle()
    val driveSyncInProgress by cloudSyncViewModel.driveSyncInProgress.collectAsStateWithLifecycle()
    val driveSyncMessage by cloudSyncViewModel.driveSyncMessage.collectAsStateWithLifecycle()
    val authInProgress by cloudSyncViewModel.authInProgress.collectAsStateWithLifecycle()
    val authError by cloudSyncViewModel.authError.collectAsStateWithLifecycle()

    var manualEmail by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }
    var showUnlinkDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cloudSyncViewModel.refreshDriveState(context)
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "الربط والمزامنة عبر Google Drive",
                subtitle = if (driveState.isLinked) driveState.accountEmail else "ربط حصري عبر Google Drive مع مزامنة يومية تلقائية",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("cloud_sync_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(Brush.linearGradient(listOf(OfficialNavy, OfficialBlue)))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ledger_banner),
                        contentDescription = "خلفية مزامنة Google Drive",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.20f)
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AddToDrive,
                                contentDescription = "Google Drive",
                                tint = OfficialTurquoise,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "الربط والنسخ الاحتياطي عبر Google Drive فقط",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Text(
                            text = "يعمل التطبيق مباشرة دون شاشة تسجيل دخول معقدة؛ يتم ربط حسابك عبر Google Drive لحفظ نسخك الاحتياطية ومزامنة الديون والدفعات تلقائياً كل يوم.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            if (!authError.isNullOrBlank()) {
                item {
                    WarningBanner(
                        text = authError!!,
                        isError = true,
                        modifier = Modifier.testTag("drive_error_banner")
                    )
                }
            }

            if (!driveSyncMessage.isNullOrBlank()) {
                item {
                    WarningBanner(
                        text = driveSyncMessage!!,
                        isError = false,
                        modifier = Modifier.testTag("drive_status_banner")
                    )
                }
            }

            if (driveState.isLinked) {
                item {
                    SectionCard(modifier = Modifier.testTag("drive_linked_account_card")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = driveState.displayName.ifBlank { "حساب Google Drive" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = driveState.accountEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("drive_linked_email_text")
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = PaidGreen.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = null,
                                        tint = PaidGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "مرتبط بـ Drive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PaidGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = OfficialBlue
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "المزامنة اليومية التلقائية",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (driveState.dailyAutoSyncEnabled) {
                                            "مفعّلة (تتم تلقائياً كل 24 ساعة عبر WorkManager)"
                                        } else {
                                            "متوقفة حالياً — يمكنك تفعيلها للمزامنة اليومية"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = driveState.dailyAutoSyncEnabled,
                                onCheckedChange = { enabled ->
                                    cloudSyncViewModel.setGoogleDriveDailyAutoSync(context, enabled)
                                },
                                modifier = Modifier.testTag("drive_daily_auto_sync_switch")
                            )
                        }
                    }
                }

                item {
                    SectionCard {
                        Text(
                            text = "ملخص آخر مزامنة عبر Google Drive",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CloudStatColumn("العملاء", "${driveState.lastCustomersCount}", Modifier.weight(1f))
                            CloudStatColumn("الديون", "${driveState.lastDebtsCount}", Modifier.weight(1f))
                            CloudStatColumn("الدفعات", "${driveState.lastPaymentsCount}", Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (driveState.lastSyncAtMillis > 0L) {
                                "آخر مزامنة: ${Formatters.formatDateTime(driveState.lastSyncAtMillis)}"
                            } else {
                                "لم يتم تنفيذ أول مزامنة بعد — اضغط «مزامنة الآن» أدناه."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Button(
                        onClick = { cloudSyncViewModel.syncGoogleDriveNow(context) },
                        enabled = !driveSyncInProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("drive_sync_now_button")
                    ) {
                        if (driveSyncInProgress) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("جاري المزامنة إلى Google Drive...")
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مزامنة وحفظ نسخة الآن في Google Drive")
                        }
                    }
                }

                if (driveState.lastArchivePath.isNotBlank() && File(driveState.lastArchivePath).exists()) {
                    item {
                        OutlinedButton(
                            onClick = {
                                GoogleDriveSyncManager.launchSaveToGoogleDriveIntent(
                                    context = context,
                                    archiveFile = File(driveState.lastArchivePath)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("drive_upload_file_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("رفع ملف النسخة يدوياً إلى تطبيق Google Drive")
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { showUnlinkDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DebtRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("drive_unlink_button")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إلغاء ربط حساب Google Drive")
                    }
                }
            } else {
                item {
                    SectionCard(modifier = Modifier.testTag("drive_link_form_card")) {
                        Text(
                            text = "ربط حساب Google Drive للمزامنة اليومية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "اختر حساب Google من الجهاز أو أدخل بريد Google Drive لربط النسخ الاحتياطي وتفعيل المزامنة التلقائية يومياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = { cloudSyncViewModel.launchGoogleDriveAccountLinking(activityContext) },
                            enabled = !authInProgress,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("drive_choose_google_account_button")
                        ) {
                            if (authInProgress) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جاري اختيار الحساب...")
                            } else {
                                Icon(Icons.Default.AddToDrive, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("ربط عبر حساب Google على الجهاز")
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                        OutlinedTextField(
                            value = manualEmail,
                            onValueChange = { manualEmail = it },
                            label = { Text("بريد حساب Google Drive *") },
                            placeholder = { Text("example@gmail.com") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drive_email_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualName,
                            onValueChange = { manualName = it },
                            label = { Text("اسم العرض (اختياري)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drive_display_name_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                cloudSyncViewModel.linkGoogleDriveWithEmail(context, manualEmail, manualName)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("drive_link_email_button")
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ربط Google Drive وتفعيل المزامنة اليومية")
                        }
                    }
                }
            }
        }
    }

    if (showUnlinkDialog) {
        ConfirmActionDialog(
            title = "إلغاء ربط Google Drive",
            message = "سيتم فك ارتباط حساب Google Drive وإيقاف المزامنة اليومية التلقائية. ستظل كافة سجلاتك المحلية محفوظة على الجهاز.",
            confirmText = "إلغاء الربط",
            isDestructive = true,
            onConfirm = {
                showUnlinkDialog = false
                cloudSyncViewModel.unlinkGoogleDrive(context)
            },
            onDismiss = { showUnlinkDialog = false }
        )
    }
}

@Composable
private fun CloudStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = OfficialBlue
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

