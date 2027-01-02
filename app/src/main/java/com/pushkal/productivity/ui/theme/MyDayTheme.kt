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
    ThemePreset("Forest", "#103B2C", "#19513D", "#F5F7F6", "#8FBF45"),
    ThemePreset("Blue", "#155FA8", "#124C85", "#F4F7FA", "#155FA8"),
    ThemePreset("Purple", "#583184", "#40225F", "#F7F5FA", "#8E44D6"),
    ThemePreset("Teal", "#06616C", "#054B53", "#F3F8F8", "#0C9B9B"),
    ThemePreset("Crimson", "#8C1B2D", "#681422", "#FAF5F6", "#DC143C"),
    ThemePreset("Maroon", "#501426", "#692338", "#F8F3F4", "#C66A7B"),
    ThemePreset("Burgundy", "#40192A", "#59253A", "#F8F3F5", "#B65C7A"),
    ThemePreset("Coffee", "#473025", "#5B3E34", "#F7F3EF", "#C08A5B"),
    ThemePreset("Mocha", "#38271F", "#604838", "#F6F2EE", "#B78B68"),
    ThemePreset("Terracotta", "#803925", "#944A35", "#FAF4F1", "#D58A62"),
    ThemePreset("Olive", "#424A1F", "#596128", "#F6F6F0", "#A4A85A"),
    ThemePreset("Slate", "#283748", "#3D4D60", "#F3F5F7", "#6F91B5"),
    ThemePreset("Midnight", "#0A1A2F", "#173CA8", "#F4F6F9", "#0D9488")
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
        MyDayColors(
            forest = primary,
            second = secondary,
            paper = Color.Black,
            card = Color(0xFF171717),
            ink = Color(0xFFF5F5F5),
            mute = Color(0xFFB3B3B3),
            lime = accent,
            onAccent = Color.White,
            isDark = true
        )
    } else {
        val bg = parseHexColor(preset.backgroundHex)
        MyDayColors(
            forest = primary,
            second = secondary,
            paper = Color(0xFFF7F5EF),
            card = Color(0xFFF0EDE5),
            ink = Color(0xFF202A27),
            mute = Color(0xFF66736E),
            lime = accent,
            onAccent = Color.White,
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
            onPrimary = tokens.onAccent,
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
