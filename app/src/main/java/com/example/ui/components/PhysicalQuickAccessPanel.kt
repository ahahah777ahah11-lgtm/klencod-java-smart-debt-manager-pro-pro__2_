package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.theme.OfficialBlue
import com.example.ui.theme.OfficialTurquoise
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.WarningOrange
import java.util.Locale

data class PickedContactResult(
    val displayName: String,
    val phoneNumber: String
)

data class PickedMediaResult(
    val uri: Uri,
    val displayName: String
)

data class PickedLocationResult(
    val latitude: Double,
    val longitude: Double
) {
    val formattedCoords: String
        get() = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
}

fun openLocationInMaps(
    context: Context,
    latitude: Double,
    longitude: Double,
    label: String = ""
) {
    val encodedLabel = Uri.encode(label.ifBlank { "الموقع المحدد" })
    val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
    val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
            } else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: fallback
}

private fun resolvePickedContact(context: Context, contactUri: Uri): PickedContactResult? {
    return runCatching {
        var displayName = ""
        var phone = ""
        var contactId: String? = null
        context.contentResolver.query(
            contactUri,
            arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.DISPLAY_NAME,
                ContactsContract.Contacts.HAS_PHONE_NUMBER
            ),
            null,
            null,
            null
        )?.use { c ->
            if (c.moveToFirst()) {
                val idIdx = c.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIdx = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                val hasPhoneIdx = c.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)
                if (idIdx >= 0) contactId = c.getString(idIdx)
                if (nameIdx >= 0) displayName = c.getString(nameIdx).orEmpty()
                val hasPhone = if (hasPhoneIdx >= 0) c.getInt(hasPhoneIdx) > 0 else false
                if (hasPhone && contactId != null) {
                    context.contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                        arrayOf(contactId),
                        null
                    )?.use { pCursor ->
                        if (pCursor.moveToFirst()) {
                            val numIdx = pCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            if (numIdx >= 0) phone = pCursor.getString(numIdx).orEmpty()
                        }
                    }
                }
            }
        }
        if (displayName.isBlank() && phone.isBlank()) null
        else PickedContactResult(displayName = displayName.trim(), phoneNumber = phone.trim())
    }.getOrNull()
}

@SuppressLint("MissingPermission")
private fun readLastKnownLocation(context: Context): Location? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    var best: Location? = null
    providers.forEach { provider ->
        runCatching {
            val loc = manager.getLastKnownLocation(provider)
            if (loc != null && (best == null || loc.time > best!!.time)) {
                best = loc
            }
        }
    }
    return best
}

@Composable
fun PhysicalQuickAccessPanel(
    title: String = "الوصول السريع لأدوات الجهاز",
    compact: Boolean = false,
    onContactPicked: (PickedContactResult) -> Unit,
    onPhotoPicked: (PickedMediaResult) -> Unit,
    onFilePicked: (PickedMediaResult) -> Unit,
    onLocationPicked: (PickedLocationResult) -> Unit,
    onStatusMessage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val picked = resolvePickedContact(context, uri)
            if (picked != null) {
                onContactPicked(picked)
            } else {
                onStatusMessage?.invoke("تعذر قراءة بيانات جهة الاتصال المختارة")
            }
        }
    }

    val contactPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            contactPickerLauncher.launch(null)
        } else {
            onStatusMessage?.invoke("يتطلب الوصول لجهات الاتصال منح الصلاحية")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPhotoPicked(PickedMediaResult(uri, resolveDisplayName(context, uri, "صورة مرفقة")))
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onFilePicked(PickedMediaResult(uri, resolveDisplayName(context, uri, "ملف مرفق")))
        }
    }

    fun dispatchLocationLookup() {
        val loc = readLastKnownLocation(context)
        if (loc != null) {
            onLocationPicked(PickedLocationResult(loc.latitude, loc.longitude))
        } else {
            onStatusMessage?.invoke("فعّل خدمة الموقع (GPS) على الجهاز للحصول على الإحداثيات الحالية")
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fine = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fine || coarse) {
            dispatchLocationLookup()
        } else {
            onStatusMessage?.invoke("يتطلب تحديد الموقع منح صلاحية الموقع الجغرافي")
        }
    }

    SectionCard(modifier = modifier.testTag("physical_quick_access_panel")) {
        Text(
            text = title,
            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(if (compact) 8.dp else 10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PhysicalHardwareButton(
                label = "جهة اتصال",
                icon = Icons.Default.Contacts,
                accent = OfficialBlue,
                modifier = Modifier
                    .weight(1f)
                    .testTag("physical_btn_contact"),
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_CONTACTS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        contactPickerLauncher.launch(null)
                    } else {
                        contactPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                }
            )
            PhysicalHardwareButton(
                label = "صورة",
                icon = Icons.Default.PhotoLibrary,
                accent = OfficialTurquoise,
                modifier = Modifier
                    .weight(1f)
                    .testTag("physical_btn_photo"),
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
            PhysicalHardwareButton(
                label = "ملف",
                icon = Icons.Default.AttachFile,
                accent = WarningOrange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("physical_btn_file"),
                onClick = {
                    filePickerLauncher.launch(arrayOf("*/*"))
                }
            )
            PhysicalHardwareButton(
                label = "الموقع",
                icon = Icons.Default.LocationOn,
                accent = PaidGreen,
                modifier = Modifier
                    .weight(1f)
                    .testTag("physical_btn_location"),
                onClick = {
                    val fineGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val coarseGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (fineGranted || coarseGranted) {
                        dispatchLocationLookup()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun PhysicalHardwareButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.09f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.35f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
