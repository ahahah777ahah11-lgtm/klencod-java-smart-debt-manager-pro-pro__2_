package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.IconTintPreset

data class AppIconTintPalette(
    val preset: IconTintPreset = IconTintPreset.MATCH_THEME,
    val primaryTint: Color = OfficialNavy,
    val secondaryTint: Color = OfficialBlue,
    val highlightTint: Color = PaidGreen
)

val LocalAppIconTintPalette = staticCompositionLocalOf { AppIconTintPalette() }
val LocalAppCompactDensity = staticCompositionLocalOf { false }

private val OfficialLightColorScheme = lightColorScheme(
    primary = OfficialNavy,
    onPrimary = OfficialWhite,
    primaryContainer = Color(0xFFD6E8F5),
    onPrimaryContainer = OfficialNavy,
    secondary = OfficialBlue,
    onSecondary = OfficialWhite,
    secondaryContainer = Color(0xFFD8F0F8),
    onSecondaryContainer = Color(0xFF064B66),
    tertiary = OfficialTurquoise,
    onTertiary = OfficialNavy,
    tertiaryContainer = Color(0xFFD4F9FA),
    onTertiaryContainer = Color(0xFF004D50),
    background = OfficialBackground,
    onBackground = OfficialMainText,
    surface = OfficialWhite,
    onSurface = OfficialMainText,
    surfaceVariant = Color(0xFFEAF0F6),
    onSurfaceVariant = OfficialSecondaryText,
    outline = OfficialBorder,
    outlineVariant = Color(0xFFD0D7E2),
    error = DebtRed,
    onError = OfficialWhite,
    errorContainer = DebtRedContainer,
    onErrorContainer = DebtRed
)

private val RedWhiteLightColorScheme = lightColorScheme(
    primary = CrimsonRed,
    onPrimary = OfficialWhite,
    primaryContainer = Color(0xFFFDE8EB),
    onPrimaryContainer = CrimsonRed,
    secondary = CrimsonSecondary,
    onSecondary = OfficialWhite,
    secondaryContainer = Color(0xFFF9D7DC),
    onSecondaryContainer = CrimsonSecondary,
    tertiary = OfficialBlue,
    onTertiary = OfficialWhite,
    background = CrimsonBackground,
    onBackground = OfficialMainText,
    surface = OfficialWhite,
    onSurface = OfficialMainText,
    surfaceVariant = Color(0xFFF6F1F2),
    onSurfaceVariant = OfficialSecondaryText,
    outline = OfficialBorder,
    outlineVariant = Color(0xFFE2D8DA),
    error = DebtRed,
    onError = OfficialWhite,
    errorContainer = DebtRedContainer,
    onErrorContainer = DebtRed
)

private val TealLightColorScheme = lightColorScheme(
    primary = ModernTealPrimary,
    onPrimary = OfficialWhite,
    primaryContainer = Color(0xFFD5F0F2),
    onPrimaryContainer = ModernTealPrimary,
    secondary = ModernTealSecondary,
    onSecondary = OfficialWhite,
    secondaryContainer = Color(0xFFDCF3F5),
    onSecondaryContainer = ModernTealPrimary,
    tertiary = OfficialNavy,
    onTertiary = OfficialWhite,
    background = OfficialBackground,
    onBackground = OfficialMainText,
    surface = OfficialWhite,
    onSurface = OfficialMainText,
    surfaceVariant = Color(0xFFE6F1F2),
    onSurfaceVariant = OfficialSecondaryText,
    outline = OfficialBorder,
    error = DebtRed,
    onError = OfficialWhite,
    errorContainer = DebtRedContainer,
    onErrorContainer = DebtRed
)

private val EmeraldLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = OfficialWhite,
    primaryContainer = Color(0xFFD7F3E7),
    onPrimaryContainer = Color(0xFF064E34),
    secondary = EmeraldSecondary,
    onSecondary = OfficialWhite,
    secondaryContainer = Color(0xFFE1F7EE),
    onSecondaryContainer = EmeraldPrimary,
    tertiary = OfficialNavy,
    onTertiary = OfficialWhite,
    background = Color(0xFFF3F8F6),
    onBackground = OfficialMainText,
    surface = OfficialWhite,
    onSurface = OfficialMainText,
    surfaceVariant = Color(0xFFE6F0EC),
    onSurfaceVariant = OfficialSecondaryText,
    outline = OfficialBorder,
    error = DebtRed,
    onError = OfficialWhite,
    errorContainer = DebtRedContainer,
    onErrorContainer = DebtRed
)

private val RoyalGoldLightColorScheme = lightColorScheme(
    primary = RoyalGoldPrimary,
    onPrimary = OfficialWhite,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF5E3E02),
    secondary = RoyalGoldSecondary,
    onSecondary = OfficialWhite,
    secondaryContainer = Color(0xFFFDF6DC),
    onSecondaryContainer = RoyalGoldPrimary,
    tertiary = OfficialNavy,
    onTertiary = OfficialWhite,
    background = Color(0xFFFAF8F3),
    onBackground = OfficialMainText,
    surface = OfficialWhite,
    onSurface = OfficialMainText,
    surfaceVariant = Color(0xFFF4EFE4),
    onSurfaceVariant = OfficialSecondaryText,
    outline = OfficialBorder,
    error = DebtRed,
    onError = OfficialWhite,
    errorContainer = DebtRedContainer,
    onErrorContainer = DebtRed
)

private val VioletProLightColorScheme = lightColorScheme(
    primary = VioletProPrimary,
    onPrimary = OfficialWhite,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = VioletProPrimary,
    secondary = VioletProSecondary,
    onSecondary = OfficialWhite,
    secondaryContainer = Color(0xFFF3EEFF),
    onSecondaryContainer = VioletProPrimary,
    tertiary = OfficialBlue,
    onTertiary = OfficialWhite,
    background = Color(0xFFF6F5FB),
    onBackground = OfficialMainText,
    surface = OfficialWhite,
    onSurface = OfficialMainText,
    surfaceVariant = Color(0xFFECEAF5),
    onSurfaceVariant = OfficialSecondaryText,
    outline = OfficialBorder,
    error = DebtRed,
    onError = OfficialWhite,
    errorContainer = DebtRedContainer,
    onErrorContainer = DebtRed
)

private val MidnightSlateLightColorScheme = lightColorScheme(
    primary = MidnightSlatePrimary,
    onPrimary = OfficialWhite,
    primaryContainer = Color(0xFFE2E8F0),
    onPrimaryContainer = MidnightSlatePrimary,
    secondary = MidnightSlateSecondary,
    onSecondary = OfficialWhite,
    secondaryContainer = Color(0xFFEAEEF5),
    onSecondaryContainer = MidnightSlatePrimary,
    tertiary = OfficialBlue,
    onTertiary = OfficialWhite,
    background = Color(0xFFF1F5F9),
    onBackground = OfficialMainText,
    surface = OfficialWhite,
    onSurface = OfficialMainText,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = OfficialSecondaryText,
    outline = OfficialBorder,
    error = DebtRed,
    onError = OfficialWhite,
    errorContainer = DebtRedContainer,
    onErrorContainer = DebtRed
)

private fun buildCustomLightScheme(primary: Color): ColorScheme {
    val onPrimary = if (primary.luminance() > 0.55f) Color(0xFF1A1A1A) else OfficialWhite
    val container = lerp(primary, Color.White, 0.84f)
    val secondary = lerp(primary, OfficialBlue, 0.45f)
    return lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = lerp(primary, Color.Black, 0.35f),
        secondary = secondary,
        onSecondary = OfficialWhite,
        secondaryContainer = lerp(secondary, Color.White, 0.84f),
        onSecondaryContainer = secondary,
        tertiary = OfficialTurquoise,
        onTertiary = OfficialNavy,
        background = OfficialBackground,
        onBackground = OfficialMainText,
        surface = OfficialWhite,
        onSurface = OfficialMainText,
        surfaceVariant = lerp(primary, Color.White, 0.90f),
        onSurfaceVariant = OfficialSecondaryText,
        outline = OfficialBorder,
        error = DebtRed,
        onError = OfficialWhite,
        errorContainer = DebtRedContainer,
        onErrorContainer = DebtRed
    )
}

private fun buildDarkScheme(preset: String, customPrimaryHex: String): ColorScheme {
    val customColor = parseHexColorOrDefault(customPrimaryHex, OfficialNavy)
    val darkPrimary = when (preset) {
        "RED_WHITE" -> Color(0xFFFF6B7D)
        "TEAL_MODERN" -> Color(0xFF4CD4DC)
        "EMERALD_GREEN" -> Color(0xFF4ADE80)
        "ROYAL_GOLD" -> Color(0xFFFBBF24)
        "VIOLET_PRO" -> Color(0xFFC084FC)
        "MIDNIGHT_SLATE" -> Color(0xFF94A3B8)
        "CUSTOM" -> lerp(customColor, Color.White, 0.45f)
        else -> Color(0xFF4CA8D8)
    }
    val darkContainer = when (preset) {
        "RED_WHITE" -> Color(0xFF5D1320)
        "TEAL_MODERN" -> Color(0xFF0A4A50)
        "EMERALD_GREEN" -> Color(0xFF0B462F)
        "ROYAL_GOLD" -> Color(0xFF4D3404)
        "VIOLET_PRO" -> Color(0xFF391D61)
        "MIDNIGHT_SLATE" -> Color(0xFF283548)
        "CUSTOM" -> lerp(customColor, DarkBackground, 0.45f)
        else -> OfficialNavy
    }
    return darkColorScheme(
        primary = darkPrimary,
        onPrimary = DarkBackground,
        primaryContainer = darkContainer,
        onPrimaryContainer = OfficialWhite,
        secondary = OfficialTurquoise,
        onSecondary = DarkBackground,
        secondaryContainer = Color(0xFF0E4B5A),
        onSecondaryContainer = OfficialWhite,
        tertiary = WarningYellow,
        background = DarkBackground,
        onBackground = DarkMainText,
        surface = DarkSurface,
        onSurface = DarkMainText,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = DarkSecondaryText,
        outline = DarkOutline,
        outlineVariant = Color(0xFF23394D),
        error = Color(0xFFFF7A7A),
        onError = DarkBackground,
        errorContainer = Color(0xFF4D1A1A),
        onErrorContainer = Color(0xFFFFCACA)
    )
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

fun buildAppShapes(cardCornerStyle: String): Shapes = when (cardCornerStyle) {
    "PILL_SOFT" -> Shapes(
        extraSmall = RoundedCornerShape(12.dp),
        small = RoundedCornerShape(18.dp),
        medium = RoundedCornerShape(24.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(32.dp)
    )
    "SHARP_PRO" -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(10.dp),
        extraLarge = RoundedCornerShape(12.dp)
    )
    else -> AppShapes
}

@Composable
fun SmartDebtTheme(
    themeMode: String = "SYSTEM",
    colorSchemePreset: String = "NAVY_OFFICIAL",
    customPrimaryColorHex: String = "#103B59",
    iconTintPreset: String = "MATCH_THEME",
    cardCornerStyle: String = "ROUNDED",
    compactDensity: Boolean = false,
    fontFamilyPreset: String = "CAIRO",
    fontScaleMultiplier: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) {
        buildDarkScheme(colorSchemePreset, customPrimaryColorHex)
    } else {
        when (colorSchemePreset) {
            "RED_WHITE" -> RedWhiteLightColorScheme
            "TEAL_MODERN" -> TealLightColorScheme
            "EMERALD_GREEN" -> EmeraldLightColorScheme
            "ROYAL_GOLD" -> RoyalGoldLightColorScheme
            "VIOLET_PRO" -> VioletProLightColorScheme
            "MIDNIGHT_SLATE" -> MidnightSlateLightColorScheme
            "CUSTOM" -> buildCustomLightScheme(parseHexColorOrDefault(customPrimaryColorHex, OfficialNavy))
            else -> OfficialLightColorScheme
        }
    }

    val tintEnum = IconTintPreset.fromId(iconTintPreset)
    val resolvedIconPalette = if (tintEnum == IconTintPreset.MATCH_THEME) {
        AppIconTintPalette(
            preset = tintEnum,
            primaryTint = colorScheme.primary,
            secondaryTint = colorScheme.secondary,
            highlightTint = PaidGreen
        )
    } else {
        AppIconTintPalette(
            preset = tintEnum,
            primaryTint = tintEnum.primaryTint,
            secondaryTint = tintEnum.secondaryTint,
            highlightTint = tintEnum.highlightTint
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAppIconTintPalette provides resolvedIconPalette,
        LocalAppCompactDensity provides compactDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildAppTypography(fontFamilyPreset, fontScaleMultiplier),
            shapes = buildAppShapes(cardCornerStyle),
            content = content
        )
    }
}
