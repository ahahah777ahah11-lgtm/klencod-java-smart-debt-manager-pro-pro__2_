package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.domain.AppAutoUpdateManager
import com.example.domain.AppIconVariant
import com.example.domain.Formatters
import com.example.domain.IconTintPreset
import com.example.ui.components.AppTopBar
import com.example.ui.components.SectionCard
import com.example.ui.theme.LocalAppIconTintPalette
import com.example.ui.theme.parseHexColorOrDefault
import com.example.ui.viewmodel.MainViewModel

@Composable
fun AppearanceSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenIconChanger: () -> Unit = {}
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val iconPalette = LocalAppIconTintPalette.current
    var customHexInput by remember(settings.customPrimaryColorHex) { mutableStateOf(settings.customPrimaryColorHex) }

    val colorPresets = remember {
        listOf(
            "NAVY_OFFICIAL" to ("الأزرق الرسمي" to Color(0xFF103B59)),
            "RED_WHITE" to ("القرمزي والأبيض" to Color(0xFFC0192F)),
            "TEAL_MODERN" to ("الفيروزي الحديث" to Color(0xFF0A6C74)),
            "EMERALD_GREEN" to ("الزمردي المصرفي" to Color(0xFF0F7B53)),
            "ROYAL_GOLD" to ("الذهبي للأعمال" to Color(0xFF8B5E00)),
            "VIOLET_PRO" to ("البنفسجي PRO" to Color(0xFF522B89)),
            "MIDNIGHT_SLATE" to ("الليلي الداكن" to Color(0xFF1D2939))
        )
    }

    val quickSwatches = remember {
        listOf("#103B59", "#087FA8", "#0F7B53", "#C0192F", "#8B5E00", "#522B89", "#D97706", "#0F172A")
    }

    Scaffold(
        topBar = { AppTopBar(title = "إعدادات المظهر والألوان والخطوط", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("appearance_settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard {
                    Text("وضع الإضاءة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("SYSTEM" to "حسب النظام", "LIGHT" to "نهاري", "DARK" to "ليلي").forEach { (key, label) ->
                            FilterChip(
                                selected = settings.themeMode == key,
                                onClick = { viewModel.updateSettings { it.copy(themeMode = key) } },
                                label = { Text(label) },
                                modifier = Modifier.testTag("theme_mode_$key")
                            )
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Text("لوحة الألوان المعتمدة (${colorPresets.size + 1} ثيمات)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        colorPresets.forEach { (key, pair) ->
                            val (label, swatchColor) = pair
                            FilterChip(
                                selected = settings.colorSchemePreset == key,
                                onClick = { viewModel.updateSettings { it.copy(colorSchemePreset = key) } },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("color_preset_$key")
                            )
                        }
                        FilterChip(
                            selected = settings.colorSchemePreset == "CUSTOM",
                            onClick = { viewModel.updateSettings { it.copy(colorSchemePreset = "CUSTOM") } },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColorOrDefault(settings.customPrimaryColorHex))
                                )
                            },
                            label = { Text("لون مخصص") },
                            modifier = Modifier.testTag("color_preset_CUSTOM")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("تخصيص لون رئيسي خاص:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickSwatches.forEach { hex ->
                            val color = parseHexColorOrDefault(hex)
                            val isSelected = settings.colorSchemePreset == "CUSTOM" &&
                                settings.customPrimaryColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        customHexInput = hex
                                        viewModel.updateSettings {
                                            it.copy(colorSchemePreset = "CUSTOM", customPrimaryColorHex = hex)
                                        }
                                    }
                                    .testTag("custom_swatch_${hex.removePrefix("#")}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = customHexInput,
                            onValueChange = { customHexInput = it },
                            label = { Text("كود اللون (#RRGGBB)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("custom_hex_input")
                        )
                        Button(
                            onClick = {
                                val normalized = if (customHexInput.startsWith("#")) customHexInput else "#$customHexInput"
                                viewModel.updateSettings {
                                    it.copy(colorSchemePreset = "CUSTOM", customPrimaryColorHex = normalized)
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("apply_custom_hex_btn")
                        ) { Text("تطبيق") }
                    }
                }
            }

            item {
                SectionCard {
                    val activeIcon = AppIconVariant.fromId(settings.appIconVariantId)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Apps, contentDescription = null, tint = iconPalette.primaryTint)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("أيقونة التطبيق وألوان الأيقونات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "الأيقونة الحالية: ${activeIcon.labelAr}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenIconChanger,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("appearance_open_icon_changer_btn")
                        ) {
                            Text("تغيير الأيقونة")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconTintPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.iconTintPreset == preset.id,
                                onClick = { viewModel.updateSettings { it.copy(iconTintPreset = preset.id) } },
                                label = { Text(preset.labelAr) }
                            )
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Text("شكل البطاقات وكثافة الواجهة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ROUNDED" to "انحناء قياسي",
                            "PILL_SOFT" to "حواف ناعمة",
                            "SHARP_PRO" to "نمط احترافي حاد"
                        ).forEach { (styleId, label) ->
                            FilterChip(
                                selected = settings.cardCornerStyle == styleId,
                                onClick = { viewModel.updateSettings { it.copy(cardCornerStyle = styleId) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "وضع العرض المكثف السريع",
                        subtitle = "تقليل الهوامش لعرض معلومات محاسبية أكثر في الشاشة",
                        checked = settings.compactDensity,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(compactDensity = v) } }
                    )
                }
            }

            item {
                SectionCard {
                    Text("الخط العربي المدمج محلياً", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "CAIRO" to "Cairo (الافتراضي)",
                            "TAJAWAL" to "Tajawal",
                            "IBM_PLEX" to "IBM Plex Arabic"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = settings.fontFamilyPreset == key,
                                onClick = { viewModel.updateSettings { it.copy(fontFamilyPreset = key) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("حجم الخط: ${(settings.fontScaleMultiplier * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.fontScaleMultiplier,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(fontScaleMultiplier = v) } },
                        valueRange = 0.85f..1.25f
                    )
                }
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("معاينة فورية للمظهر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "مدير الديون الذكي برو SMS — الرصيد: 50,000 ${settings.defaultCurrency}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}

@Composable
fun ApplicationSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenIconChanger: () -> Unit = {},
    onOpenYemenFinance: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenPermissions: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val companies by viewModel.companies.collectAsStateWithLifecycle()
    val autoUpdateState by viewModel.autoUpdateState.collectAsStateWithLifecycle()
    val iconPalette = LocalAppIconTintPalette.current

    var storeName by remember(settings.storeName) { mutableStateOf(settings.storeName) }
    var contactPhone by remember(settings.contactPhone) { mutableStateOf(settings.contactPhone) }
    var currency by remember(settings.defaultCurrency) { mutableStateOf(settings.defaultCurrency) }
    var sarRateText by remember(settings.preferredYemenCurrencyRateSar) {
        mutableStateOf(Formatters.formatPlainNumber(settings.preferredYemenCurrencyRateSar))
    }
    var usdRateText by remember(settings.preferredYemenCurrencyRateUsd) {
        mutableStateOf(Formatters.formatPlainNumber(settings.preferredYemenCurrencyRateUsd))
    }
    var newCompanyName by remember { mutableStateOf("") }
    var showCloudConsentDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { AppTopBar(title = "إعدادات التطبيق والخصوصية", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("application_settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard {
                    Text("الوصول السريع للإعدادات المتقدمة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenIconChanger,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("settings_open_icon_changer_btn")
                        ) {
                            Icon(Icons.Default.Apps, contentDescription = null, tint = iconPalette.primaryTint, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تغيير الأيقونة")
                        }
                        OutlinedButton(
                            onClick = onOpenYemenFinance,
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("settings_open_yemen_finance_btn")
                        ) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = iconPalette.secondaryTint, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("صرافو اليمن")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenReminders,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("settings_open_auto_reminders_btn")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = iconPalette.highlightTint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إعداد التذكير التلقائي لجميع العملاء")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("settings_open_permissions_btn")
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = iconPalette.primaryTint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إدارة أذونات وصلاحيات التطبيق")
                    }
                }
            }

            item {
                AppPermissionsOverviewCard(onOpenFullPermissions = onOpenPermissions)
            }

            item {
                SectionCard(modifier = Modifier.testTag("auto_update_settings_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = iconPalette.primaryTint)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("التحديثات التلقائية وتصحيح الاستيراد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "الإصدار ${autoUpdateState.installedVersionName} • الكتالوج v${autoUpdateState.dataCatalogVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingsToggleRow(
                        title = "التحديثات التلقائية داخل التطبيق",
                        subtitle = "تحديث القوائم المصرفية والقوالب وحالات الديون المتأخرة وسلامة البيانات تلقائياً في الخلفية",
                        checked = autoUpdateState.autoUpdateEnabled,
                        onCheckedChange = { enabled -> viewModel.setAutoUpdateEnabled(context, enabled) }
                    )
                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "التصحيح التلقائي لأخطاء الاستيراد",
                        subtitle = "تحليل الأعمدة وإصلاح الترميز والأرقام العربية والقيم السالبة عند استيراد المتطلبات أو مدير المهام الذكي",
                        checked = autoUpdateState.autoFixImportErrorsEnabled,
                        onCheckedChange = { enabled -> viewModel.setAutoFixImportErrorsEnabled(context, enabled) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = autoUpdateState.lastUpdateSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (autoUpdateState.lastAutoUpdateAtMillis > 0L) {
                        Text(
                            text = "آخر تحديث تلقائي: ${Formatters.formatDateTime(autoUpdateState.lastAutoUpdateAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.triggerAutomaticUpdateNow(context) },
                        enabled = !autoUpdateState.isUpdating,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("auto_update_now_btn")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (autoUpdateState.isUpdating) "جاري التحديث التلقائي..." else "تطبيق التحديثات التلقائية الآن")
                    }
                }
            }

            item {
                SectionCard {
                    Text("بيانات المتجر والعملة وأسعار الصرف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("اسم المتجر / النشاط") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = contactPhone,
                        onValueChange = { contactPhone = it },
                        label = { Text("رقم التواصل (يظهر في الرسائل)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = currency,
                        onValueChange = { currency = it },
                        label = { Text("العملة الافتراضية") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sarRateText,
                            onValueChange = { sarRateText = it },
                            label = { Text("سعر 1 ر.س باليمني") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = usdRateText,
                            onValueChange = { usdRateText = it },
                            label = { Text("سعر 1 $ باليمني") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            viewModel.updateSettings {
                                it.copy(
                                    storeName = storeName.trim().ifBlank { "متجري المحاسبي" },
                                    contactPhone = contactPhone.trim(),
                                    defaultCurrency = currency.trim().ifBlank { "ريال" },
                                    preferredYemenCurrencyRateSar = Formatters.parseSafeAmount(sarRateText)?.coerceAtLeast(1.0)
                                        ?: it.preferredYemenCurrencyRateSar,
                                    preferredYemenCurrencyRateUsd = Formatters.parseSafeAmount(usdRateText)?.coerceAtLeast(1.0)
                                        ?: it.preferredYemenCurrencyRateUsd
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_store_settings_btn")
                    ) { Text("حفظ بيانات المتجر والعملات") }
                }
            }

            item {
                SectionCard {
                    Text("السياسات المحاسبية والحوالات والتذكير التلقائي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = "تفعيل التذكير التلقائي لجميع العملاء المدينين",
                        subtitle = "جدولة وتوليد تذكيرات تلقائية لكل عميل لديه رصيد مستحق كل ${settings.autoRemindIntervalDays} يوم",
                        checked = settings.autoRemindAllEnabled,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoRemindAllEnabled = v) } }
                    )
                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "السماح بالرصيد الدائن للعميل عند السداد الزائد",
                        subtitle = "حفظ الفائض كرصيد دائن للعميل بدلاً من فقده",
                        checked = settings.allowCustomerCreditBalance,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(allowCustomerCreditBalance = v) } }
                    )
                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "طلب تأكيد قبل تسجيل السداد الزائد",
                        subtitle = "إظهار نافذة تأكيد عندما يتجاوز السداد أو الحوالة رصيد العميل",
                        checked = settings.requireConfirmationForOverpayment,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(requireConfirmationForOverpayment = v) } }
                    )
                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "خصم رسوم الحوالة من دفعة العميل",
                        subtitle = "إذا كان معطلاً تُفصل رسوم التحويل عن دفعة العميل",
                        checked = settings.deductTransferFeesFromCustomer,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(deductTransferFeesFromCustomer = v) } }
                    )
                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "التخصيص التلقائي لأقدم الديون (FIFO)",
                        subtitle = "توزيع الحوالات المعتمدة على أقدم الديون غير المسددة أولاً",
                        checked = settings.autoAllocateOldestDebts,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoAllocateOldestDebts = v) } }
                    )
                }
            }

            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("خصوصية الذكاء الاصطناعي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingsToggleRow(
                        title = "تفعيل الذكاء الاصطناعي السحابي (اختياري)",
                        subtitle = "معطل افتراضياً. عند التفعيل يعمل المساعد السحابي مع إبقاء المحاسبة محلية",
                        checked = settings.cloudAiEnabled && settings.cloudAiConsentGranted,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                showCloudConsentDialog = true
                            } else {
                                viewModel.updateSettings {
                                    it.copy(cloudAiEnabled = false, cloudAiConsentGranted = false, shareNamesWithCloudAi = false)
                                }
                            }
                        }
                    )
                    if (settings.cloudAiEnabled && settings.cloudAiConsentGranted) {
                        HorizontalDivider()
                        SettingsToggleRow(
                            title = "السماح بإرسال عينات أسماء عند تحليل الاستيراد",
                            subtitle = "عند التعطيل تُرسل أنماط الأعمدة مجهولة الهوية فقط",
                            checked = settings.shareNamesWithCloudAi,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(shareNamesWithCloudAi = v) } }
                        )
                    }
                }
            }

            item {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("بنوك وشركات الحوالات المدعومة (${companies.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { viewModel.importAllYemenProviders() }) {
                            Text("استيراد بنوك اليمن")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    companies.forEach { comp ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(comp.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = comp.isActive,
                                onCheckedChange = { viewModel.toggleCompanyActive(comp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newCompanyName,
                            onValueChange = { newCompanyName = it },
                            label = { Text("إضافة شركة مخصصة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = {
                            if (newCompanyName.isNotBlank()) {
                                viewModel.addCustomCompany(newCompanyName)
                                newCompanyName = ""
                            }
                        }) {
                            Icon(Icons.Default.Add, contentDescription = "إضافة")
                        }
                    }
                }
            }
        }
    }

    if (showCloudConsentDialog) {
        AlertDialog(
            onDismissRequest = { showCloudConsentDialog = false },
            title = { Text("موافقة خصوصية الذكاء الاصطناعي السحابي") },
            text = {
                Text(
                    "جميع وظائف المحاسبة والنسخ الاحتياطي والاستيراد تعمل محلياً بدون إنترنت. " +
                        "عند تفعيل الذكاء الاصطناعي السحابي قد يتم إرسال ملخصات الاستعلامات التي تطلبها إلى خدمة Gemini السحابية لتحليلها. هل توافق؟"
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateSettings { it.copy(cloudAiEnabled = true, cloudAiConsentGranted = true) }
                    showCloudConsentDialog = false
                }) { Text("موافق وتفعيل") }
            },
            dismissButton = {
                TextButton(onClick = { showCloudConsentDialog = false }) { Text("إبقاء الوضع المحلي فقط") }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AboutApplicationScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { AppTopBar(title = "حول التطبيق", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("مدير الديون الذكي برو SMS", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Smart Debt Manager Pro SMS", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("المعرف البرمجي: ${BuildConfig.APPLICATION_ID}")
                    Text("الإصدار: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    Text("قاعدة البيانات: Room / SQLite محلية بالكامل + مزامنة Firebase السحابية")
                }
            }

            item {
                SectionCard {
                    Text("الضمانات المحاسبية والمزايا الجديدة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("• دفتر قيود متكامل: الرصيد الافتتاحي + الديون + التسويات المدينة - المدفوعات - التسويات الدائنة.")
                    Text("• دعم شامل لبنوك وشركات صرافة ومحافظ اليمن مع محلل رسائل الحوالات بالذكاء الاصطناعي.")
                    Text("• استيراد ذكي مع تحليل الأعمدة وتصحيح الأخطاء التلقائي من قواعد بيانات المتطلبات ومدير المهام الذكي.")
                    Text("• تحديثات تلقائية داخل التطبيق لتحديث الفهارس والقوالب وحالات الديون تلقائياً في الخلفية.")
                    Text("• تذكير تلقائي ذكي وشامل لجميع العملاء المدينين عبر SMS وواتساب والإشعارات.")
                    Text("• مغيّر أيقونات التطبيق التكيفي وتخصيص كامل للألوان والخطوط والأنماط الحديثة.")
                    Text("• نسخ احتياطي آمن بصيغة JSON ومزامنة عبر الأجهزة.")
                }
            }
        }
    }
}
