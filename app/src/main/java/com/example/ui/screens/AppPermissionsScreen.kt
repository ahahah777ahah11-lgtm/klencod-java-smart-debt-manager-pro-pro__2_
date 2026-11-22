package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.components.AppTopBar
import com.example.ui.components.SectionCard
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.WarningOrange

data class AppPermissionsStatus(
    val notificationsGranted: Boolean,
    val contactsGranted: Boolean,
    val coarseLocationGranted: Boolean,
    val fineLocationGranted: Boolean
) {
    val locationGranted: Boolean get() = coarseLocationGranted || fineLocationGranted
    val grantedCount: Int
        get() = listOf(notificationsGranted, contactsGranted, locationGranted).count { it }
}

fun readAppPermissionStatuses(context: Context): AppPermissionsStatus {
    val notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val contacts = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    return AppPermissionsStatus(
        notificationsGranted = notifications,
        contactsGranted = contacts,
        coarseLocationGranted = coarse,
        fineLocationGranted = fine
    )
}

@Composable
fun AppPermissionsOverviewCard(
    onOpenFullPermissions: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val status = remember(refreshTick) { readAppPermissionStatuses(context) }

    val requestAllLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    SectionCard(modifier = modifier.testTag("app_permissions_overview_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Security, contentDescription = null, tint = OfficialBlue)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "أذونات وصلاحيات التطبيق",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ممنوحة: ${status.grantedCount} من 3 صلاحيات اختيارية",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("permissions_summary_count")
                    )
                }
            }
            if (onOpenFullPermissions != null) {
                OutlinedButton(
                    onClick = onOpenFullPermissions,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_app_permissions_screen_btn")
                ) {
                    Text("إدارة")
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val toRequest = buildList {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        add(Manifest.permission.READ_CONTACTS)
                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                    }.toTypedArray()
                    requestAllLauncher.launch(toRequest)
                },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("grant_all_permissions_btn")
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("طلب الصلاحيات")
            }
        }
    }
}

@Composable
fun AppPermissionsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val status = remember(refreshTick) { readAppPermissionStatuses(context) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }

    val contactsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    val batchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "صلاحيات التطبيق والخصوصية",
                subtitle = "${status.grantedCount} / 3 صلاحيات فعّالة",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("app_permissions_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PermissionRowCard(
                    title = "إشعارات التنبيه (POST_NOTIFICATIONS)",
                    description = "لإرسال تنبيهات تلقائية بمواعيد سداد الديون القريبة والمتأخرة عبر WorkManager.",
                    icon = Icons.Default.NotificationsActive,
                    granted = status.notificationsGranted,
                    actionLabel = if (status.notificationsGranted) "مفعّلة" else "منح صلاحية الإشعارات",
                    tag = "permission_card_notifications",
                    buttonTag = "permission_btn_notifications",
                    onGrantClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            refreshTick++
                        }
                    }
                )
            }

            item {
                PermissionRowCard(
                    title = "جهات الاتصال (READ_CONTACTS)",
                    description = "لاستيراد اسم ورقم العميل بسرعة عند الضغط على زر جهة الاتصال الفيزيائي.",
                    icon = Icons.Default.Contacts,
                    granted = status.contactsGranted,
                    actionLabel = if (status.contactsGranted) "مفعّلة" else "منح صلاحية جهات الاتصال",
                    tag = "permission_card_contacts",
                    buttonTag = "permission_btn_contacts",
                    onGrantClick = {
                        contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                )
            }

            item {
                PermissionRowCard(
                    title = "الموقع الجغرافي (الموقع التقريبي والدقيق)",
                    description = "لتوثيق موقع التحصيل أو عنوان العميل وفتحه مباشرة على الخرائط عند الطلب.",
                    icon = Icons.Default.LocationOn,
                    granted = status.locationGranted,
                    actionLabel = if (status.locationGranted) "مفعّلة" else "منح صلاحية الموقع",
                    tag = "permission_card_location",
                    buttonTag = "permission_btn_location",
                    onGrantClick = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    }
                )
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = PaidGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ميزات آمنة بدون صلاحيات تخزين (Google Play Compliant)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• اختيار الصور يستخدم Android Photo Picker مباشرة دون الحاجة لصلاحيات التخزين أو الوسائط.\n" +
                            "• استيراد وحفظ الملفات يستخدم منتقي المستندات الآمن (SAF OpenDocument).\n" +
                            "• الاتصال ورسائل SMS وواتساب تفتح عبر تطبيقات النظام دون الحاجة لصلاحيات حساسة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val list = buildList {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    add(Manifest.permission.READ_CONTACTS)
                                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                                }.toTypedArray()
                                batchLauncher.launch(list)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("permissions_request_all_btn")
                        ) {
                            Text("تفعيل الكل")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                ).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("permissions_open_system_settings_btn")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إعدادات النظام")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRowCard(
    title: String,
    description: String,
    icon: ImageVector,
    granted: Boolean,
    actionLabel: String,
    tag: String,
    buttonTag: String,
    onGrantClick: () -> Unit
) {
    val badgeColor: Color = if (granted) PaidGreen else WarningOrange
    SectionCard(modifier = Modifier.testTag(tag)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = badgeColor)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (granted) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = badgeColor, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = if (granted) "ممنوحة" else "غير ممنوحة",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onGrantClick,
            enabled = !granted,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag(buttonTag)
        ) {
            Text(actionLabel)
        }
    }
}
