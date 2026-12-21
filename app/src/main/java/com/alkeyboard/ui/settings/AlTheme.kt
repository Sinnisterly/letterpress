package com.alkeyboard.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.alkeyboard.R

/** Lead type: a graphite type case, warm paper white for text, and one brass accent. */
object Palette {
    val Ink = Color(0xFF16171A)
    val Plate = Color(0xFF1F2126)
    val Rule = Color(0xFF34373E)
    val Mist = Color(0xFF9AA1AD)
    val Paper = Color(0xFFEFECE6)
    val Brass = Color(0xFFD3AE5A)
    val Alert = Color(0xFFE88A78)
}

@OptIn(ExperimentalTextApi::class)
private fun franklin(weight: Int) = Font(
    R.font.libre_franklin,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

@OptIn(ExperimentalTextApi::class)
private fun bodoni(weight: Int) = Font(
    R.font.bodoni_moda_italic,
    weight = FontWeight(weight),
    style = FontStyle.Italic,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.opticalSizing(40.sp)),
)

/** Body and controls: the grotesque printing shops used for forms and handbills. */
val Franklin = FontFamily(franklin(400), franklin(500), franklin(600), franklin(800))

/** Headings only: a high-contrast italic, set large enough that the thin strokes survive. */
val Bodoni = FontFamily(bodoni(500), bodoni(700))

private fun style(size: Int, line: Int, weight: Int, tracking: Float = 0f, family: FontFamily = Franklin) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = FontWeight(weight),
    letterSpacing = tracking.sp,
)

private val AlTypography = Typography(
    headlineMedium = style(38, 42, 700, -0.5f, Bodoni),
    headlineSmall = style(28, 32, 700, -0.3f, Bodoni),
    titleLarge = style(20, 28, 600, 0f),
    titleMedium = style(17, 24, 600, 0f),
    bodyLarge = style(16, 24, 400),
    bodyMedium = style(14, 20, 400),
    bodySmall = style(13, 18, 400),
    labelLarge = style(15, 20, 600),
    labelMedium = style(13, 16, 500),
)

private val AlColors = darkColorScheme(
    primary = Palette.Brass,
    onPrimary = Palette.Ink,
    secondary = Palette.Brass,
    onSecondary = Palette.Ink,
    background = Palette.Ink,
    onBackground = Palette.Paper,
    surface = Palette.Ink,
    onSurface = Palette.Paper,
    surfaceVariant = Palette.Plate,
    onSurfaceVariant = Palette.Mist,
    outline = Palette.Rule,
    outlineVariant = Palette.Rule,
    error = Palette.Alert,
    onError = Palette.Ink,
    surfaceContainer = Palette.Plate,
    surfaceContainerHigh = Palette.Plate,
    surfaceContainerHighest = Palette.Plate,
)

@Composable
fun AlTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AlColors, typography = AlTypography, content = content)
}
