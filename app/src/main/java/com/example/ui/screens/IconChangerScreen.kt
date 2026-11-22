package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppIconManager
import com.example.domain.AppIconVariant
import com.example.domain.IconPreviewMaskShape
import com.example.domain.IconTintPreset
import com.example.ui.components.AppTopBar
import com.example.ui.components.SectionCard
import com.example.ui.theme.LocalAppIconTintPalette
import com.example.ui.viewmodel.MainViewModel

@Composable
fun IconChangerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenAppearanceSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val iconPalette = LocalAppIconTintPalette.current

    val savedVariant = remember(settings.appIconVariantId) {
        AppIconVariant.fromId(settings.appIconVariantId)
    }
    var selectedMaskShape by remember { mutableStateOf(IconPreviewMaskShape.SQUIRCLE) }
    var previewVariant by remember(savedVariant) { mutableStateOf(savedVariant) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val previewShape: Shape = remember(selectedMaskShape) {
        when (selectedMaskShape) {
            IconPreviewMaskShape.CIRCLE -> CircleShape
            IconPreviewMaskShape.SQUIRCLE -> RoundedCornerShape(26.dp)
            IconPreviewMaskShape.ROUNDED_SQUARE -> RoundedCornerShape(16.dp)
            IconPreviewMaskShape.TEARDROP -> RoundedCornerShape(
                topStart = 32.dp,
                topEnd = 32.dp,
                bottomStart = 32.dp,
                bottomEnd = 8.dp
            )
        }
    }

    val previewScale by animateFloatAsState(
        targetValue = if (previewVariant == savedVariant) 1f else 1.05f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "icon_preview_scale"
    )
    val animatedPrimary by animateColorAsState(previewVariant.primaryColor, label = "icon_primary")
    val animatedSecondary by animateColorAsState(previewVariant.secondaryColor, label = "icon_secondary")

    Scaffold(
        topBar = {
            AppTopBar(
                title = "مغيّر الأيقونات والأنماط الذكي",
                subtitle = "تخصيص أيقونة التشغيل وألوان الأيقونات والشكل الحديث",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("icon_changer_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Adaptive Preview Studio Card
            item(key = "live_icon_studio_card") {
                SectionCard(modifier = Modifier.testTag("icon_studio_preview_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "معاينة أيقونة التطبيق الحية",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = previewVariant.labelAr,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = previewVariant.descriptionAr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(86.dp)
                                .scale(previewScale)
                                .clip(previewShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(animatedPrimary, animatedSecondary)
                                    )
                                )
                                .border(
                                    width = 2.dp,
                                    color = previewVariant.accentColor.copy(alpha = 0.7f),
                                    shape = previewShape
                                )
                                .testTag("live_adaptive_icon_preview"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconVectorForVariant(previewVariant),
                                contentDescription = previewVariant.labelAr,
                                tint = Color.White,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "شكل الإطار التكيفي (Adaptive Mask):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconPreviewMaskShape.entries.forEach { mask ->
                            FilterChip(
                                selected = selectedMaskShape == mask,
                                onClick = { selectedMaskShape = mask },
                                label = { Text(mask.labelAr) },
                                modifier = Modifier.testTag("icon_mask_${mask.id}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            viewModel.applyAppIconVariant(context, previewVariant)
                            feedbackMessage = "تم تفعيل أيقونة «${previewVariant.labelAr}» بنجاح. قد يستغرق مشغل النظام لحظات لتحديث الشاشة الرئيسية."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("apply_launcher_icon_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (previewVariant == savedVariant) {
                                "الأيقونة المطبقة حالياً (${previewVariant.styleBadgeAr})"
                            } else {
                                "تطبيق أيقونة الشاشة الرئيسية الآن"
                            }
                        )
                    }

                    feedbackMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = iconPalette.highlightTint,
                            modifier = Modifier.testTag("icon_changer_feedback")
                        )
                    }
                }
            }

            // 7 Distinct Launcher Icon Cards
            item(key = "launcher_variants_header") {
                Text(
                    text = "1. أنماط أيقونة الشاشة الرئيسية (${AppIconVariant.entries.size} تصاميم حديثة)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(AppIconVariant.entries, key = { it.id }) { variant ->
                val isPreviewed = previewVariant == variant
                val isApplied = savedVariant == variant
                SectionCard(
                    borderColor = if (isPreviewed) variant.primaryColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    containerColor = if (isPreviewed) variant.primaryColor.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .clickable {
                            previewVariant = variant
                        }
                        .testTag("icon_variant_card_${variant.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(variant.primaryColor, variant.secondaryColor)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconVectorForVariant(variant),
                                    contentDescription = variant.labelAr,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = variant.labelAr,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = variant.descriptionAr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isApplied) variant.primaryColor else variant.primaryColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (isApplied) "مفعّلة" else variant.styleBadgeAr,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isApplied) Color.White else variant.primaryColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // In-App Icon Color Customizer
            item(key = "in_app_icon_colors_section") {
                SectionCard(modifier = Modifier.testTag("in_app_icon_tint_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = iconPalette.primaryTint
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "2. تخصيص ألوان الأيقونات داخل التطبيق",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "تحكم في تدرج ألوان أيقونات البطاقات والعمليات في كافة شاشات النظام.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Live Strip of Module Icons with Current Palette
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ModuleIconBadge(Icons.AutoMirrored.Filled.ReceiptLong, "القيود", iconPalette.primaryTint)
                        ModuleIconBadge(Icons.Default.CurrencyExchange, "الحوالات", iconPalette.secondaryTint)
                        ModuleIconBadge(Icons.Default.NotificationsActive, "التذكير", iconPalette.highlightTint)
                        ModuleIconBadge(Icons.Default.AutoAwesome, "الذكاء", iconPalette.primaryTint)
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconTintPreset.entries.forEach { tint ->
                            val selected = settings.iconTintPreset == tint.id
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    viewModel.updateSettings { it.copy(iconTintPreset = tint.id) }
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(tint.primaryTint)
                                    )
                                },
                                label = { Text(tint.labelAr) },
                                modifier = Modifier.testTag("icon_tint_chip_${tint.id}")
                            )
                        }
                    }
                }
            }

            // Modern UI Geometry & Fast Compact Mode
            item(key = "modern_style_speed_section") {
                SectionCard(modifier = Modifier.testTag("modern_style_speed_card")) {
                    Text(
                        text = "3. الأنماط الحديثة والأداء السريع",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("انحناء البطاقات والأزرار:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ROUNDED" to "دائري قياسي (M3)",
                            "PILL_SOFT" to "حواف فائقة النعومة",
                            "SHARP_PRO" to "هندسي حاد وسريع"
                        ).forEach { (id, label) ->
                            FilterChip(
                                selected = settings.cardCornerStyle == id,
                                onClick = { viewModel.updateSettings { it.copy(cardCornerStyle = id) } },
                                label = { Text(label) },
                                modifier = Modifier.testTag("card_style_chip_$id")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("وضع العرض المكثف فائق السرعة", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("إظهار عدد أكبر من السجلات والحوالات في الشاشة الواحدة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.compactDensity,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(compactDensity = enabled) }
                            },
                            modifier = Modifier.testTag("compact_density_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenAppearanceSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_full_appearance_btn")
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("الانتقال إلى إعدادات الألوان والخطوط الكاملة")
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleIconBadge(
    icon: ImageVector,
    label: String,
    tint: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tint.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier
                    .padding(10.dp)
                    .size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun iconVectorForVariant(variant: AppIconVariant): ImageVector = when (variant) {
    AppIconVariant.DEFAULT -> Icons.AutoMirrored.Filled.ReceiptLong
    AppIconVariant.CRIMSON -> Icons.Default.Security
    AppIconVariant.TEAL -> Icons.Default.AccountBalanceWallet
    AppIconVariant.EMERALD -> Icons.Default.AccountBalance
    AppIconVariant.GOLD -> Icons.Default.Payments
    AppIconVariant.ROYAL -> Icons.Default.Bolt
    AppIconVariant.MIDNIGHT -> Icons.Default.TrendingUp
}
