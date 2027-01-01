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
    ThemePreset("Sage", "#23483B", "#5D9277", "#F5F8F4", "#B7D98B"),
    ThemePreset("Ocean", "#17445B", "#3989A4", "#F2F8FA", "#82D6D0"),
    ThemePreset("Lavender", "#44386A", "#8878B8", "#F7F5FC", "#C5B8F1"),
    ThemePreset("Terracotta", "#713F35", "#B96E55", "#FBF5F1", "#E9B18D"),
    ThemePreset("Blush", "#704456", "#B9788C", "#FBF5F7", "#E9B9C8"),
    ThemePreset("Slate", "#35465B", "#71869E", "#F4F7FA", "#A9C6E5"),
    ThemePreset("Monochrome", "#30343B", "#68717D", "#F6F7F8", "#C4CBD4")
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

private fun resolveTokens(preset: ThemePreset, mode: String, systemDark: Boolean): MyDayColors {
    val effectiveMode = preset.forcedMode ?: mode
    val isDark = when (effectiveMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val primary = parseHexColor(preset.primaryHex)
    val secondary = parseHexColor(preset.secondaryHex)
    val accent = parseHexColor(preset.accentHex)

    return if (isDark) {
        // Use a consistent neutral charcoal canvas; theme colors are accents, not the whole background.
        val darkPrimary = lerp(Color(0xFF2A3B3E), primary, 0.42f)
        MyDayColors(
            forest = darkPrimary,
            second = lerp(Color(0xFF40585B), secondary, 0.35f),
            paper = Color(0xFF151C20),
            card = Color(0xFF222C31),
            ink = Color(0xFFF3F6F5),
            mute = Color(0xFFACBAB6),
            lime = lerp(accent, Color.White, 0.16f),
            onAccent = Color(0xFF17201B),
            isDark = true
        )
    } else {
        val bg = parseHexColor(preset.backgroundHex)
        MyDayColors(
            forest = primary,
            second = secondary,
            paper = bg,
            card = Color.White,
            ink = Color(0xFF202A27),
            mute = Color(0xFF66736E),
            lime = accent,
            onAccent = Color(0xFF1B2922),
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
