package com.example.domain

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color

enum class AppIconVariant(
    val id: String,
    val labelAr: String,
    val styleBadgeAr: String,
    val descriptionAr: String,
    val aliasClassName: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val accentColor: Color
) {
    DEFAULT(
        id = "DEFAULT",
        labelAr = "الأزرق الرسمي (الكلاسيكي)",
        styleBadgeAr = "الافتراضي",
        descriptionAr = "شعار الدفتر المحاسبي الأزرق البحري المعتمد",
        aliasClassName = "com.example.LauncherDefault",
        primaryColor = Color(0xFF103B59),
        secondaryColor = Color(0xFF087FA8),
        accentColor = Color(0xFF00D5D9)
    ),
    CRIMSON(
        id = "CRIMSON",
        labelAr = "الدرع القرمزي السريع",
        styleBadgeAr = "حماية وسرعة",
        descriptionAr = "درع أمان الحسابات بتدرج أحمر قرمزي مع شارة ذهبية",
        aliasClassName = "com.example.LauncherCrimson",
        primaryColor = Color(0xFFC0192F),
        secondaryColor = Color(0xFF730D1B),
        accentColor = Color(0xFFF59E0B)
    ),
    TEAL(
        id = "TEAL",
        labelAr = "المحفظة الفيروزية الحديثة",
        styleBadgeAr = "عصري",
        descriptionAr = "تصميم محفظة مالية أنيقة بتدرج فيروزي مشرق",
        aliasClassName = "com.example.LauncherTeal",
        primaryColor = Color(0xFF0A6C74),
        secondaryColor = Color(0xFF063F45),
        accentColor = Color(0xFF00D5D9)
    ),
    EMERALD(
        id = "EMERALD",
        labelAr = "المصرف الزمردي الموثوق",
        styleBadgeAr = "مصرفي",
        descriptionAr = "أعمدة مصرفية خضراء ترمز للنمو والاستقرار المالي",
        aliasClassName = "com.example.LauncherEmerald",
        primaryColor = Color(0xFF0F7B53),
        secondaryColor = Color(0xFF084B32),
        accentColor = Color(0xFFA7F3D0)
    ),
    GOLD(
        id = "GOLD",
        labelAr = "الدفتر الذهبي للأعمال",
        styleBadgeAr = "فاخر PRO",
        descriptionAr = "أيقونة تجارية ذهبية بارزة للتجار وشركات الصرافة",
        aliasClassName = "com.example.LauncherGold",
        primaryColor = Color(0xFFB47B09),
        secondaryColor = Color(0xFF5E3E02),
        accentColor = Color(0xFF188754)
    ),
    ROYAL(
        id = "ROYAL",
        labelAr = "الوميض البنفسجي الذكي",
        styleBadgeAr = "AI فائق",
        descriptionAr = "أيقونة عالية التباين للوصول السريع المدعوم بالذكاء الاصطناعي",
        aliasClassName = "com.example.LauncherRoyal",
        primaryColor = Color(0xFF5E35B1),
        secondaryColor = Color(0xFF311B92),
        accentColor = Color(0xFF38BDF8)
    ),
    MIDNIGHT(
        id = "MIDNIGHT",
        labelAr = "المؤشر الليلي الاحترافي",
        styleBadgeAr = "ليلي أنيق",
        descriptionAr = "خلفية كربونية داكنة مع رسم بياني مضيء للنمو",
        aliasClassName = "com.example.LauncherMidnight",
        primaryColor = Color(0xFF1E293B),
        secondaryColor = Color(0xFF0B1120),
        accentColor = Color(0xFF38BDF8)
    );

    companion object {
        fun fromId(id: String): AppIconVariant =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

enum class IconTintPreset(
    val id: String,
    val labelAr: String,
    val primaryTint: Color,
    val secondaryTint: Color,
    val highlightTint: Color
) {
    MATCH_THEME(
        id = "MATCH_THEME",
        labelAr = "مطابق لثيم التطبيق",
        primaryTint = Color(0xFF103B59),
        secondaryTint = Color(0xFF087FA8),
        highlightTint = Color(0xFF188754)
    ),
    NAVY_GOLD(
        id = "NAVY_GOLD",
        labelAr = "كحلي وذهبي ملكي",
        primaryTint = Color(0xFF103B59),
        secondaryTint = Color(0xFFC88A11),
        highlightTint = Color(0xFF087FA8)
    ),
    EMERALD_FRESH(
        id = "EMERALD_FRESH",
        labelAr = "أخضر مصرفي متجدد",
        primaryTint = Color(0xFF0F7B53),
        secondaryTint = Color(0xFF19A974),
        highlightTint = Color(0xFF0A6C74)
    ),
    CRIMSON_BOLD(
        id = "CRIMSON_BOLD",
        labelAr = "قرمزي وأزرق عالي التباين",
        primaryTint = Color(0xFFC0192F),
        secondaryTint = Color(0xFF087FA8),
        highlightTint = Color(0xFFE58A16)
    ),
    ROYAL_VIOLET(
        id = "ROYAL_VIOLET",
        labelAr = "بنفسجي تقني حديث",
        primaryTint = Color(0xFF522B89),
        secondaryTint = Color(0xFF7E4CC9),
        highlightTint = Color(0xFF0284C7)
    ),
    YEMEN_HERITAGE(
        id = "YEMEN_HERITAGE",
        labelAr = "ألوان الهوية اليمنية",
        primaryTint = Color(0xFFCE1126),
        secondaryTint = Color(0xFF1F2937),
        highlightTint = Color(0xFF0F7B53)
    ),
    MONOCHROME_SLATE(
        id = "MONOCHROME_SLATE",
        labelAr = "رمادي أردوازي رسمي",
        primaryTint = Color(0xFF334155),
        secondaryTint = Color(0xFF475569),
        highlightTint = Color(0xFF0EA5E9)
    );

    companion object {
        fun fromId(id: String): IconTintPreset =
            entries.firstOrNull { it.id == id } ?: MATCH_THEME
    }
}

enum class IconPreviewMaskShape(val id: String, val labelAr: String) {
    SQUIRCLE("SQUIRCLE", "مربع ناعم"),
    CIRCLE("CIRCLE", "دائري"),
    ROUNDED_SQUARE("ROUNDED_SQUARE", "مربع قياسي"),
    TEARDROP("TEARDROP", "دمعة حديثة")
}

object AppIconManager {

    fun getActiveLauncherIcon(context: Context): AppIconVariant {
        val pm = context.packageManager
        val pkg = context.packageName
        AppIconVariant.entries.forEach { variant ->
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, variant.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return variant
            }
        }
        return AppIconVariant.DEFAULT
    }

    fun applyLauncherIcon(context: Context, target: AppIconVariant): Result<AppIconVariant> = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName

        // Enable target component FIRST so the app always has an active LAUNCHER activity
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )

        // Disable all non-target aliases cleanly
        AppIconVariant.entries.forEach { variant ->
            if (variant != target) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, variant.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        target
    }
}
