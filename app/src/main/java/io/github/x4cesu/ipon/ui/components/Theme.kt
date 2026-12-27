package io.github.x4cesu.ipon.ui.components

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
import io.github.x4cesu.ipon.R

/** The approved Banknotes look. Values come from design/design.md. */
@Immutable
data class IponColors(
    val background: Color,
    val bar: Color,
    val ink: Color,
    val soft: Color,
    val line: Color,
    val main: Color,
    val onMain: Color,
    val good: Color,
    val bad: Color,
    val warn: Color,
    val chartIn: Color,
    val chartOut: Color,
)

private val LightColors = IponColors(
    background = Color(0xFFF0EEF8), bar = Color.White, ink = Color(0xFF231942), soft = Color(0xFF625A7C), line = Color(0xFFD8D3E8),
    main = Color(0xFF5A35AB), onMain = Color.White, good = Color(0xFF14713F), bad = Color(0xFFB3203C), warn = Color(0xFFE88A1A),
    chartIn = Color(0xFF177A50), chartOut = Color(0xFF7A4FD0),
)

private val DarkColors = IponColors(
    background = Color(0xFF19122E), bar = Color(0xFF221A3B), ink = Color(0xFFF1EDFC), soft = Color(0xFFB3A9CF), line = Color(0xFF3A3058),
    main = Color(0xFFBDA4FF), onMain = Color(0xFF221148), good = Color(0xFF6FD79C), bad = Color(0xFFFF93A4), warn = Color(0xFFF5A742),
    chartIn = Color(0xFF2FA56F), chartOut = Color(0xFF9A78EC),
)

private val LocalColors = staticCompositionLocalOf { LightColors }

val colors: IponColors @Composable get() = LocalColors.current
val type: Typography @Composable get() = MaterialTheme.typography

@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = Font(
    R.font.archivo, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

private val Archivo = FontFamily(listOf(400, 650, 700).map { archivo(it, 100f) })
private val ArchivoWide = FontFamily(archivo(750, 112f), archivo(800, 118f))

private fun style(size: Double, line: Int, weight: Int, family: FontFamily = Archivo) = TextStyle(
    fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight),
    // Digits line up in columns.
    fontFeatureSettings = "tnum",
    letterSpacing = if (weight == 800) (-0.02).em else 0.em,
)

private val IponType = Typography(
    displayLarge = style(60.0, 66, 800, ArchivoWide),
    displayMedium = style(48.0, 54, 800, ArchivoWide),
    displaySmall = style(38.0, 44, 800, ArchivoWide),
    headlineLarge = style(28.0, 34, 750, ArchivoWide),
    headlineMedium = style(28.0, 34, 750, ArchivoWide),
    headlineSmall = style(24.0, 30, 700),
    titleLarge = style(19.0, 25, 700),
    titleMedium = style(16.0, 22, 650),
    titleSmall = style(14.0, 19, 650),
    bodyLarge = style(16.0, 22, 400),
    bodyMedium = style(14.0, 19, 400),
    bodySmall = style(14.0, 19, 400),
    labelLarge = style(15.0, 20, 650),
    labelMedium = style(12.5, 16, 650),
    labelSmall = style(12.5, 16, 400),
)

@Composable
fun IponTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkColors else LightColors
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.main, onPrimary = c.onMain, primaryContainer = c.main, onPrimaryContainer = c.onMain,
        secondary = c.main, onSecondary = c.onMain, secondaryContainer = c.line, onSecondaryContainer = c.ink,
        tertiary = c.main, onTertiary = c.onMain, tertiaryContainer = c.main, onTertiaryContainer = c.onMain,
        background = c.background, onBackground = c.ink, surface = c.bar, onSurface = c.ink,
        surfaceVariant = c.line, onSurfaceVariant = c.soft, surfaceTint = c.bar,
        surfaceContainerLowest = c.bar, surfaceContainerLow = c.bar, surfaceContainer = c.bar,
        surfaceContainerHigh = c.bar, surfaceContainerHighest = c.bar,
        outline = c.soft, outlineVariant = c.line, error = c.bad, onError = c.bar,
        inverseSurface = c.ink, inverseOnSurface = c.background, inversePrimary = if (dark) LightColors.main else DarkColors.main,
    )
    CompositionLocalProvider(LocalColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = IponType, content = content)
    }
}
