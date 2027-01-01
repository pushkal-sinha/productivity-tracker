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
    ThemePreset("Forest", "#174B3A", "#246B52", "#F5F7F6", "#8FBF45"),
    ThemePreset("Blue", "#1C7ED6", "#1864AB", "#F4F7FA", "#1C7ED6"),
    ThemePreset("Purple", "#7040A8", "#563080", "#F7F5FA", "#8E44D6"),
    ThemePreset("Teal", "#087F8C", "#06636D", "#F3F8F8", "#0C9B9B"),
    ThemePreset("Crimson", "#B4233A", "#861B2C", "#FAF5F6", "#DC143C"),
    ThemePreset("Midnight", "#0A1A2F", "#1D4ED8", "#F4F6F9", "#0D9488")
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
        // OLED black canvas, with the selected palette retained for accents.
        val darkPrimary = primary
        MyDayColors(
            forest = darkPrimary,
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
            paper = bg,
            card = Color.White,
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
