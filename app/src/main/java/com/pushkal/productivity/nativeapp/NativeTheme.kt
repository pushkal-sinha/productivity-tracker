package com.pushkal.productivity.nativeapp

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class AppPalette(val label: String) {
    FOREST("Forest"), OCEAN("Ocean"), LAVENDER("Lavender"), SUNSET("Sunset"),
    ROSE("Rose"), MIDNIGHT("Midnight"), MONOCHROME("Monochrome"), MINT("Mint"), CLAY("Clay"), DUSK("Dusk"), CITRUS("Citrus")
}
enum class AppearanceMode { SYSTEM, LIGHT, DARK }

data class PaletteTokens(
    val primary: Long, val secondary: Long, val background: Long, val surface: Long,
    val surfaceVariant: Long, val onBackground: Long, val onSurfaceVariant: Long, val accent: Long
)

object NativePalettes {
    private val light = mapOf(
        AppPalette.FOREST to PaletteTokens(0xFF173B30,0xFF2F7654,0xFFFFF7F1,0xFFFFFCF8,0xFFF0E9E7,0xFF1B2925,0xFF706D72,0xFFC9F158),
        AppPalette.OCEAN to PaletteTokens(0xFF176B87,0xFF36A9C5,0xFFF3FAFC,0xFFE5F1F5,0xFFD8EAF0,0xFF102B35,0xFF58717A,0xFF36A9C5),
        AppPalette.LAVENDER to PaletteTokens(0xFF6850A4,0xFFAA91E8,0xFFFAF8FF,0xFFF0ECF8,0xFFE8E0F4,0xFF251C38,0xFF746B83,0xFFAA91E8),
        AppPalette.SUNSET to PaletteTokens(0xFFB6532D,0xFFE7A33E,0xFFFFF8F1,0xFFF7EADF,0xFFF0DDCE,0xFF382116,0xFF806B5D,0xFFE7A33E),
        AppPalette.ROSE to PaletteTokens(0xFF9C4566,0xFFE58BA9,0xFFFFF7FA,0xFFF6E9EE,0xFFF0DCE4,0xFF351D27,0xFF806875,0xFFE58BA9),
        AppPalette.MIDNIGHT to PaletteTokens(0xFF465DAB,0xFF8EA5FF,0xFFF5F6FF,0xFFE9ECF8,0xFFDDE2F3,0xFF171D35,0xFF68718F,0xFF8EA5FF),
        AppPalette.MONOCHROME to PaletteTokens(0xFF343434,0xFF858585,0xFFFAFAFA,0xFFEFEFEF,0xFFE3E3E3,0xFF171717,0xFF666666,0xFF858585),
        AppPalette.MINT to PaletteTokens(0xFF287A68,0xFF79BDA8,0xFFF2FAF6,0xFFE5F2EC,0xFFD7EAE1,0xFF17352D,0xFF617A70,0xFF79BDA8),
        AppPalette.CLAY to PaletteTokens(0xFF8B513C,0xFFC98B6D,0xFFFBF5F0,0xFFF1E5DC,0xFFEAD9CE,0xFF35251E,0xFF806D62,0xFFC98B6D),
        AppPalette.DUSK to PaletteTokens(0xFF665A91,0xFFA89CCB,0xFFF7F5FC,0xFFEAE7F2,0xFFDFDAEC,0xFF28243B,0xFF716D83,0xFFA89CCB),
        AppPalette.CITRUS to PaletteTokens(0xFF687A25,0xFFB1C65A,0xFFFAFBEF,0xFFF0F2D9,0xFFE6EBC7,0xFF293016,0xFF717957,0xFFB1C65A)
    )
    private val dark = mapOf(
        AppPalette.FOREST to PaletteTokens(0xFF0F2A22,0xFF2F6B4F,0xFF0D1C17,0xFF1B2924,0xFF22362D,0xFFF1F0F7,0xFFA5A2B8,0xFFC9F158),
        AppPalette.OCEAN to PaletteTokens(0xFF62C4E0,0xFF398DA8,0xFF081A21,0xFF102A34,0xFF193A46,0xFFEAF8FC,0xFF91B4C0,0xFF62C4E0),
        AppPalette.LAVENDER to PaletteTokens(0xFFC2AEFF,0xFF8871C4,0xFF171322,0xFF292137,0xFF392D4A,0xFFF5F0FF,0xFFB4A9C9,0xFFC2AEFF),
        AppPalette.SUNSET to PaletteTokens(0xFFFFB477,0xFFB86C43,0xFF21140F,0xFF382319,0xFF4A3022,0xFFFFF1E6,0xFFC5A18A,0xFFFFB477),
        AppPalette.ROSE to PaletteTokens(0xFFFFA9C4,0xFFB85F80,0xFF21131A,0xFF38212C,0xFF4A2B39,0xFFFFF0F5,0xFFC5A0AF,0xFFFFA9C4),
        AppPalette.MIDNIGHT to PaletteTokens(0xFFAAB9FF,0xFF6679C5,0xFF101426,0xFF1C2440,0xFF293354,0xFFF0F2FF,0xFFA0AACB,0xFFAAB9FF),
        AppPalette.MONOCHROME to PaletteTokens(0xFFE0E0E0,0xFF929292,0xFF111111,0xFF222222,0xFF303030,0xFFF5F5F5,0xFFB0B0B0,0xFFE0E0E0),
        AppPalette.MINT to PaletteTokens(0xFF7ED0B6,0xFF3F927C,0xFF0C1E19,0xFF18352C,0xFF23473B,0xFFEAF8F1,0xFFA0BDB1,0xFF7ED0B6),
        AppPalette.CLAY to PaletteTokens(0xFFE4A17E,0xFFAA6D50,0xFF211611,0xFF38261E,0xFF4B3429,0xFFFFF0E7,0xFFC6A697,0xFFE4A17E),
        AppPalette.DUSK to PaletteTokens(0xFFC3B5F0,0xFF8C7DBB,0xFF171522,0xFF29263A,0xFF3B3651,0xFFF4F0FF,0xFFB1A9C8,0xFFC3B5F0),
        AppPalette.CITRUS to PaletteTokens(0xFFC4D96B,0xFF849A3A,0xFF171B0C,0xFF2A3217,0xFF3B4620,0xFFF5F8E7,0xFFB5C092,0xFFC4D96B)
    )
    fun tokens(palette: AppPalette, darkMode: Boolean): PaletteTokens =
        (if (darkMode) dark else light).getValue(palette)

    fun colorScheme(palette: AppPalette, darkMode: Boolean): ColorScheme {
        val p = tokens(palette, darkMode)
        fun c(value: Long) = Color(value)
        val primary = c(p.primary)
        val secondary = c(p.secondary)
        val accent = c(p.accent)
        val surface = c(p.surface)
        val background = c(p.background)
        val variant = c(p.surfaceVariant)
        val foreground = c(p.onBackground)
        val muted = c(p.onSurfaceVariant)
        val primaryContainer = if (darkMode) variant else androidx.compose.ui.graphics.lerp(surface, primary, .16f)
        val secondaryContainer = if (darkMode) androidx.compose.ui.graphics.lerp(surface, secondary, .28f) else androidx.compose.ui.graphics.lerp(surface, secondary, .22f)
        val tertiaryContainer = if (darkMode) androidx.compose.ui.graphics.lerp(surface, accent, .22f) else androidx.compose.ui.graphics.lerp(surface, accent, .30f)
        val base = if (darkMode) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = primary, secondary = secondary, tertiary = accent,
            onPrimary = if (darkMode && palette != AppPalette.FOREST) background else Color.White,
            onSecondary = if (darkMode) Color.White else Color(0xFF17251C),
            onTertiary = Color(0xFF17251C),
            primaryContainer = primaryContainer, onPrimaryContainer = foreground,
            secondaryContainer = secondaryContainer, onSecondaryContainer = foreground,
            tertiaryContainer = tertiaryContainer, onTertiaryContainer = foreground,
            background = background, surface = surface, surfaceVariant = variant,
            surfaceContainerLowest = background, surfaceContainerLow = surface,
            surfaceContainer = variant, surfaceContainerHigh = androidx.compose.ui.graphics.lerp(surface, variant, .7f),
            surfaceContainerHighest = variant, surfaceBright = surface, surfaceDim = variant,
            onBackground = foreground, onSurface = foreground, onSurfaceVariant = muted,
            outline = muted, outlineVariant = variant, inverseSurface = foreground, inverseOnSurface = background,
            inversePrimary = accent, surfaceTint = primary
        )
    }
}
