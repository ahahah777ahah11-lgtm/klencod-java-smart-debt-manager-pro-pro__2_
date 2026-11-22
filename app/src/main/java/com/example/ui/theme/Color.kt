package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Official Smart Debt Manager Pro SMS Palette
val OfficialNavy = Color(0xFF103B59)
val OfficialBlue = Color(0xFF087FA8)
val OfficialTurquoise = Color(0xFF00D5D9)
val OfficialWhite = Color(0xFFFFFFFF)
val OfficialBackground = Color(0xFFF2F5FA)
val OfficialMainText = Color(0xFF252525)
val OfficialSecondaryText = Color(0xFF738096)
val OfficialBorder = Color(0xFFE5E7EB)

// Semantic Accounting Colors
val PaidGreen = Color(0xFF188754)
val PaidGreenContainer = Color(0xFFE6F4ED)
val DebtRed = Color(0xFFC93636)
val DebtRedContainer = Color(0xFFFBEAEA)
val WarningYellow = Color(0xFFF2C94C)
val WarningYellowContainer = Color(0xFFFEF7E0)
val WarningOrange = Color(0xFFE58A16)
val WarningOrangeContainer = Color(0xFFFDF0DF)

// Optional Red & White Theme
val CrimsonRed = Color(0xFFC0192F)
val CrimsonBackground = Color(0xFFFDFDFD)
val CrimsonSecondary = Color(0xFF8C1D2D)

// Optional Modern Teal Theme
val ModernTealPrimary = Color(0xFF0A6C74)
val ModernTealSecondary = Color(0xFF14919B)

// Optional Emerald Banking Theme
val EmeraldPrimary = Color(0xFF0F7B53)
val EmeraldSecondary = Color(0xFF19A974)

// Optional Royal Gold Business Theme
val RoyalGoldPrimary = Color(0xFF8B5E00)
val RoyalGoldSecondary = Color(0xFFC88A11)

// Optional Violet Pro AI Theme
val VioletProPrimary = Color(0xFF522B89)
val VioletProSecondary = Color(0xFF7E4CC9)

// Optional Midnight Carbon Theme
val MidnightSlatePrimary = Color(0xFF1D2939)
val MidnightSlateSecondary = Color(0xFF344054)

// Dark Mode Surfaces
val DarkBackground = Color(0xFF0B1620)
val DarkSurface = Color(0xFF122332)
val DarkSurfaceVariant = Color(0xFF1A3044)
val DarkOutline = Color(0xFF2D475E)
val DarkMainText = Color(0xFFF0F4F8)
val DarkSecondaryText = Color(0xFFA3B4C6)

fun parseHexColorOrDefault(hex: String, fallback: Color = OfficialNavy): Color {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        6 -> Color((0xFF000000L or parsed).toInt())
        8 -> Color(parsed.toInt())
        else -> fallback
    }
}
