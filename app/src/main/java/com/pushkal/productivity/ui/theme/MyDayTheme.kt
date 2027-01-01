package com.pushkal.productivity.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class ThemePreset(
    val name: String,
    val primaryHex: String,
    val secondaryHex: String,
    val backgroundHex: String,
    val accentHex: String,
    val forcedMode: String? = null
)

val MyDayThemes = listOf(
    ThemePreset("Red & Black", "#2A0A0F", "#A3132A", "#FBF7F7", "#FF5A68"),
    ThemePreset("Forest & Lime", "#0F2A22", "#2F6B4F", "#FBFAF5", "#C9F158"),
    ThemePreset("Classic Light", "#1F3A5F", "#3B6EA5", "#FFFFFF", "#9CC9FF", "light"),
    ThemePreset("Classic Dark", "#1C1F26", "#4A5160", "#F4F4F5", "#E4E7EE", "dark"),
    ThemePreset("Midnight", "#2B2166", "#7048C8", "#F5F4FB", "#FFB86B"),
    ThemePreset("Minimal", "#22252B", "#565D68", "#F7F7F8", "#B9C4FF"),
    ThemePreset("Ocean", "#06405C", "#0E8C96", "#F0F8FA", "#7FF0D4"),
    ThemePreset("Warm", "#5C3A14", "#B7791F", "#FDF8EF", "#FFD166"),
    ThemePreset("Nature", "#1F4A32", "#5D8A3C", "#F5F8F0", "#E3EE7A"),
    ThemePreset("Black & White", "#111111", "#444444", "#FFFFFF", "#111111"),
    ThemePreset("Lavender", "#3D315B", "#8067B5", "#F8F5FF", "#C4B2FF"),
    ThemePreset("Sunset", "#592B32", "#B85C45", "#FFF7F0", "#FFB36B"),
    ThemePreset("Slate", "#263746", "#607D8B", "#F3F6F8", "#9BC4D3")
)

@Immutable
data class MyDayColors(
    val forest: Color,
    val second: Color,
    val paper: Color,
    val card: Color,
    val ink: Color,
    val mute: Color,
    val lime: Color,
    val onAccent: Color,
    val isDark: Boolean
)

val LocalMyDayColors = staticCompositionLocalOf {
    MyDayColors(
        forest = Color(0xFF0F2A22),
        second = Color(0xFF2F6B4F),
        paper = Color(0xFFFBFAF5),
        card = Color(0xFFF1EFE8),
        ink = Color(0xFF13201B),
        mute = Color(0xFF5A6B63),
        lime = Color(0xFFC9F158),
        onAccent = Color(0xFF102015),
        isDark = false
    )
}

private fun parseHexColor(hex: String): Color =
    Color(AndroidColor.parseColor(hex))

private fun relativeLuminance(color: Color): Float {
    fun channel(c: Float): Float =
        if (c <= 0.03928f) c / 12.92f else Math.pow(((c + 0.055) / 1.055), 2.4).toFloat()
    return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) + 0.0722f * channel(color.blue)
}

private fun ensureDarkAccentContrast(accent: Color, fallback: Color): Color {
    val base = if (relativeLuminance(accent) < 0.22f) lerp(accent, Color(0xFFD8E6DF), 0.65f) else accent
    return if (relativeLuminance(base) < 0.18f) fallback else base
}

private fun resolveTokens(preset: ThemePreset, mode: String, systemDark: Boolean): MyDayColors {
    val effectiveMode = preset.forcedMode ?: mode
    val isDark = when (effectiveMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val primary = parseHexColor(preset.primaryHex)
    val secondary = parseHexColor(preset.secondaryHex)
    val bg = parseHexColor(preset.backgroundHex)
    val accent = parseHexColor(preset.accentHex)

    return if (isDark) {
        // Editorial dark palette: obsidian-tinted canvas, elevated slate cards, crisp luminous accents
        val darkPaper = lerp(Color(0xFF0A0D0C), primary, 0.12f)
        val darkCard = lerp(Color(0xFF131916), secondary, 0.11f)
        val darkForest = lerp(Color(0xFF142922), primary, 0.62f)
        val darkSecond = lerp(Color(0xFF1E352D), secondary, 0.52f)
        val darkLime = ensureDarkAccentContrast(accent, Color(0xFFC4F068))
        val onAccent = if (relativeLuminance(darkLime) > 0.38f) Color(0xFF0D1A12) else Color(0xFFF5F9F7)

        MyDayColors(
            forest = darkForest,
            second = darkSecond,
            paper = darkPaper,
            card = darkCard,
            ink = Color(0xFFF4F7F5),
            mute = Color(0xFF95A89F),
            lime = darkLime,
            onAccent = onAccent,
            isDark = true
        )
    } else {
        // Editorial light palette: soft linen paper with quiet tinted cards and high-contrast ink
        val lightCard = lerp(bg, primary, 0.045f)
        val onAccent = if (relativeLuminance(accent) > 0.42f) Color(0xFF102016) else Color.White

        MyDayColors(
            forest = primary,
            second = secondary,
            paper = bg,
            card = lightCard,
            ink = Color(0xFF121E19),
            mute = Color(0xFF5C6D65),
            lime = accent,
            onAccent = onAccent,
            isDark = false
        )
    }
}

private val AppTypography = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
)

@Composable
fun MyDayTheme(
    preset: ThemePreset = MyDayThemes[1],
    mode: String = "light",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val tokens = remember(preset, mode, systemDark) { resolveTokens(preset, mode, systemDark) }

    val colorScheme = if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.forest,
            onPrimary = Color.White,
            secondary = tokens.second,
            onSecondary = Color.White,
            tertiary = tokens.lime,
            onTertiary = tokens.onAccent,
            background = tokens.paper,
            onBackground = tokens.ink,
            surface = tokens.card,
            onSurface = tokens.ink,
            surfaceVariant = tokens.card,
            onSurfaceVariant = tokens.mute
        )
    } else {
        lightColorScheme(
            primary = tokens.forest,
            onPrimary = Color.White,
            secondary = tokens.second,
            onSecondary = Color.White,
            tertiary = tokens.lime,
            onTertiary = tokens.onAccent,
            background = tokens.paper,
            onBackground = tokens.ink,
            surface = tokens.card,
            onSurface = tokens.ink,
            surfaceVariant = tokens.card,
            onSurfaceVariant = tokens.mute
        )
    }

    CompositionLocalProvider(LocalMyDayColors provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
