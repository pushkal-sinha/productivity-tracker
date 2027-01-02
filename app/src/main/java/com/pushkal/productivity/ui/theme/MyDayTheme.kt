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
    ThemePreset("Forest", "#103B2C", "#143E30", "#F5F7F6", "#587A2B"),
    ThemePreset("Blue", "#155FA8", "#103D69", "#F4F7FA", "#174A78"),
    ThemePreset("Purple", "#583184", "#38204F", "#F7F5FA", "#593477"),
    ThemePreset("Teal", "#06616C", "#043F46", "#F3F8F8", "#08666B"),
    ThemePreset("Crimson", "#8C1B2D", "#58101D", "#FAF5F6", "#9B2638"),
    ThemePreset("Maroon", "#501426", "#481827", "#F8F3F4", "#874354"),
    ThemePreset("Burgundy", "#40192A", "#421B2B", "#F8F3F5", "#783B52"),
    ThemePreset("Coffee", "#473025", "#493126", "#F7F3EF", "#805638"),
    ThemePreset("Mocha", "#38271F", "#4A3529", "#F6F2EE", "#79583F"),
    ThemePreset("Terracotta", "#803925", "#683020", "#FAF4F1", "#985238"),
    ThemePreset("Sage", "#526B58", "#405747", "#F3F6F1", "#78927A"),
    ThemePreset("Olive", "#424A1F", "#41491F", "#F6F6F0", "#737A3B"),
    ThemePreset("Beige & Olive", "#62613B", "#4D4B2D", "#F3EBDD", "#8A8750"),
    ThemePreset("Slate", "#283748", "#2D3D50", "#F3F5F7", "#4D6785"),
    ThemePreset("Midnight", "#0A1A2F", "#102A68", "#F4F6F9", "#086B65"),
    ThemePreset("Dark Blue", "#123B70", "#0B2545", "#071426", "#4D9DFF"),
    ThemePreset("Dark Green", "#174B35", "#103B2A", "#071B13", "#57C58A"),
    ThemePreset("Black & White", "#171717", "#333333", "#FFFFFF", "#111111")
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
        lime = Color(0xFF587A2B),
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
        val isDarkBlue = preset.name == "Dark Blue"
        val isDarkGreen = preset.name == "Dark Green"
        val isSage = preset.name == "Sage"
        val isOlive = preset.name == "Olive"
        val isBeigeOlive = preset.name == "Beige & Olive"
        val isBlackAndWhite = preset.name == "Black & White"
        val isNewTheme = isDarkBlue || isDarkGreen || isSage || isOlive || isBeigeOlive
        MyDayColors(
            forest = when {
                isBlackAndWhite -> Color(0xFFBDBDBD)
                isNewTheme -> Color.Black
                else -> primary
            },
            second = when {
                isBlackAndWhite -> Color(0xFF777777)
                isNewTheme -> Color(0xFF151515)
                else -> secondary
            },
            paper = when {
                isDarkBlue || isDarkGreen -> parseHexColor(preset.backgroundHex)
                isSage -> Color(0xFF18221B)
                isOlive -> Color(0xFF1C1D12)
                isBeigeOlive -> Color(0xFF242219)
                else -> Color.Black
            },
            card = when {
                isNewTheme -> Color(0xFF242424)
                isBlackAndWhite -> Color(0xFF2B2B2B)
                else -> Color(0xFF171717)
            },
            ink = if (isBlackAndWhite) Color(0xFFD0D0D0) else Color(0xFFF5F5F5),
            mute = when {
                isBlackAndWhite -> Color(0xFF999999)
                isNewTheme -> Color(0xFFAAAAAA)
                else -> Color(0xFFB3B3B3)
            },
            lime = when {
                isBlackAndWhite -> Color(0xFFB0B0B0)
                isNewTheme -> Color.Black
                else -> accent
            },
            onAccent = if (isBlackAndWhite) Color(0xFF242424) else Color.White,
            isDark = true
        )
    } else {
        val isDarkBlue = preset.name == "Dark Blue"
        val isDarkGreen = preset.name == "Dark Green"
        val isSage = preset.name == "Sage"
        val isOlive = preset.name == "Olive"
        val isBeigeOlive = preset.name == "Beige & Olive"
        val isBlackAndWhite = preset.name == "Black & White"
        val bg = when {
            isDarkBlue -> Color(0xFFF2F6FC)
            isDarkGreen -> Color(0xFFF2F7F3)
            isSage -> Color(0xFFF2F5F0)
            isOlive -> Color(0xFFF5F5EA)
            isBeigeOlive -> Color(0xFFF3EBDD)
            else -> parseHexColor(preset.backgroundHex)
        }
        MyDayColors(
            forest = primary,
            second = secondary,
            paper = bg,
            card = when {
                isDarkBlue -> Color(0xFFE7EFF9)
                isDarkGreen -> Color(0xFFE7F0E9)
                isSage -> Color(0xFFE3EAE1)
                isOlive -> Color(0xFFE9EAD8)
                isBeigeOlive -> Color(0xFFE9E0CD)
                isBlackAndWhite -> Color(0xFFF4F4F4)
                else -> Color(0xFFF0EDE5)
            },
            ink = when {
                isDarkBlue -> Color(0xFF142B45)
                isDarkGreen -> Color(0xFF183327)
                isSage -> Color(0xFF293B2E)
                isOlive -> Color(0xFF35391F)
                isBeigeOlive -> Color(0xFF393821)
                isBlackAndWhite -> Color(0xFF171717)
                else -> Color(0xFF202A27)
            },
            mute = when {
                isDarkBlue -> Color(0xFF536A82)
                isDarkGreen -> Color(0xFF587263)
                isSage -> Color(0xFF607563)
                isOlive -> Color(0xFF70734A)
                isBeigeOlive -> Color(0xFF77734F)
                isBlackAndWhite -> Color(0xFF626262)
                else -> Color(0xFF66736E)
            },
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
