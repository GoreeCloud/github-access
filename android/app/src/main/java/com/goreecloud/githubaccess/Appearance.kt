package com.goreecloud.githubaccess

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The blue palette the founder approved on December 24, 2026. */
internal fun normalizedAppearance(value: String?) = if (value == "dark") "dark" else "light"

/** Roles that Material does not have. Every text pair is checked in AppearanceTest. */
@Immutable
internal data class Blue(
    val dark: Boolean,
    val ground: Color,
    val text: Color,
    val muted: Color,
    val top: Color,
    val onTop: Color,
    val softTop: Color,
    val chip: Color,
    val bar: Color,
    val rail: Color,
    val divider: Color,
    val field: Color,
    val ring: Color,
    val behind: Color,
    val link: Color,
    val action: Color,
    val onAction: Color,
    val quietAction: Color,
    val onQuietAction: Color,
    val failed: Color,
    val passed: Color,
    val passedText: Color,
    val stateGround: Color,
    val stateText: Color,
    val skeleton: Color,
)

internal val Navy = Color(0xFF1E3A8A)
internal val Sun = Color(0xFFFFC53D)
internal val Ink = Color(0xFF0B2A6B)

internal val LightBlue = Blue(
    dark = false,
    ground = Color.White,
    text = Color(0xFF0F1B3D),
    muted = Color(0xFF42517A),
    top = Navy,
    onTop = Color.White,
    softTop = Color(0xFFDBEAFE),
    chip = Color(0xFF2F4DA3),
    bar = Color(0xFFEEF3FD),
    rail = Color(0xFFBFD2F7),
    divider = Color(0xFFD5DFF3),
    field = Color(0xFF6F82B8),
    ring = Color(0xFF2563EB),
    behind = Color(0xFFB26A00),
    link = Color(0xFF1D4ED8),
    action = Color(0xFF2563EB),
    onAction = Color.White,
    quietAction = Color(0xFFE1EAFC),
    onQuietAction = Color(0xFF14286B),
    failed = Color(0xFFC4123A),
    passed = Color(0xFF1B7F5C),
    passedText = Color(0xFF1B6E50),
    stateGround = Color(0xFFCFE0FF),
    stateText = Color(0xFF35446F),
    skeleton = Color(0xFFD3DFF7),
)

internal val DarkBlue = Blue(
    dark = true,
    ground = Color(0xFF0B1430),
    text = Color(0xFFEEF3FF),
    muted = Color(0xFFB4C4EA),
    top = Color(0xFF0B1430),
    onTop = Color(0xFFEEF3FF),
    softTop = Color(0xFFB4C4EA),
    chip = Color(0xFF1C2C5E),
    bar = Color(0xFF18264F),
    rail = Color(0xFF2F4583),
    divider = Color(0xFF22315F),
    field = Color(0xFF6F82B8),
    ring = Color(0xFFA9C5FF),
    behind = Color(0xFFF2B45A),
    link = Color(0xFFA9C5FF),
    action = Color(0xFFA9C5FF),
    onAction = Color(0xFF0B1F57),
    quietAction = Color(0xFF1C2C5E),
    onQuietAction = Color(0xFFEEF3FF),
    failed = Color(0xFFD6336C),
    passed = Color(0xFF1B7F5C),
    passedText = Color(0xFF8FE3C4),
    stateGround = Color(0xFF16244F),
    stateText = Color(0xFFC6D3F2),
    skeleton = Color(0xFF22315F),
)

internal fun bluePalette(mode: String) = if (normalizedAppearance(mode) == "dark") DarkBlue else LightBlue
internal val LocalBlue = staticCompositionLocalOf { LightBlue }

internal fun appearanceScheme(b: Blue): ColorScheme {
    val base = if (b.dark) darkColorScheme() else lightColorScheme()
    val raised = if (b.dark) Color(0xFF14204A) else Color.White
    return base.copy(
        primary = b.action, onPrimary = b.onAction, primaryContainer = b.quietAction, onPrimaryContainer = b.onQuietAction,
        secondary = b.action, onSecondary = b.onAction, secondaryContainer = b.quietAction, onSecondaryContainer = b.onQuietAction,
        tertiary = b.action, onTertiary = b.onAction, tertiaryContainer = b.quietAction, onTertiaryContainer = b.onQuietAction,
        background = b.ground, onBackground = b.text, surface = b.ground, onSurface = b.text,
        surfaceVariant = b.bar, onSurfaceVariant = b.muted, outline = b.field, outlineVariant = b.divider,
        error = if (b.dark) Color(0xFFFFB3C4) else b.failed, onError = if (b.dark) Color(0xFF4A0418) else Color.White,
        surfaceContainer = raised, surfaceContainerLow = raised, surfaceContainerHigh = raised, surfaceContainerHighest = b.bar,
        surfaceContainerLowest = b.ground, surfaceBright = raised, surfaceDim = b.bar, surfaceTint = b.action,
    )
}

/** Hanken Grotesk, SIL Open Font License 1.1, see docs/HankenGrotesk-OFL.txt. Kept in the app, never fetched. */
@OptIn(ExperimentalTextApi::class)
private fun hanken(weight: Int) = Font(R.font.hanken_grotesk, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
internal val Hanken = FontFamily(hanken(400), hanken(500), hanken(600), hanken(700))

private fun style(size: Int, line: Int, weight: Int, tracking: Double = 0.0) =
    TextStyle(fontFamily = Hanken, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = tracking.em)

internal val BlueType = Typography(
    displaySmall = style(34, 38, 700, -0.02),
    headlineLarge = style(32, 36, 700, -0.02),
    headlineMedium = style(28, 33, 700, -0.02),
    headlineSmall = style(24, 30, 700, -0.01),
    titleLarge = style(20, 26, 700),
    titleMedium = style(17, 22, 600),
    titleSmall = style(16, 22, 700),
    bodyLarge = style(16, 23, 400),
    bodyMedium = style(15, 21, 400),
    bodySmall = style(14, 20, 400),
    labelLarge = style(16, 22, 700),
    labelMedium = style(14, 19, 500),
    labelSmall = style(12, 16, 500),
)

@Composable
internal fun BlueTheme(mode: String, content: @Composable () -> Unit) {
    val palette = bluePalette(mode)
    CompositionLocalProvider(LocalBlue provides palette) {
        MaterialTheme(colorScheme = appearanceScheme(palette), typography = BlueType, content = content)
    }
}
