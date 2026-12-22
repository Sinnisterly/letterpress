package com.alkeyboard.ui.keyboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.TextEffect
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Resolved sizes and colors for drawing keys. Built once per settings change. */
@Immutable
class KeyboardStyle(
    val settings: KeyboardSettings, val fontFamily: FontFamily,
    heightScale: Float = settings.heightScale, labelScale: Float = 1f,
    val input: Color = Color(settings.inputColor), val action: Color = Color(settings.actionColor),
) {
    val rowHeight: Dp = (BASE_ROW_DP * heightScale).dp
    val primarySize: TextUnit = (BASE_PRIMARY_SP * settings.fontScale * labelScale).sp
    val secondarySize: TextUnit = (BASE_SECONDARY_SP * settings.fontScale * settings.subTextScale * labelScale).sp
    val spaceLabelSize: TextUnit = (BASE_SECONDARY_SP * settings.fontScale * settings.spaceLabelScale * labelScale).sp
    val actionLabelSize: TextUnit = (BASE_ACTION_SP * settings.fontScale * labelScale).sp

    companion object {
        const val BASE_ROW_DP = 56f
        const val BASE_PRIMARY_SP = 24f
        const val BASE_SECONDARY_SP = 11f
        const val BASE_ACTION_SP = 16f
    }
}

/** One copy of the text drawn behind the letters: shifted, optionally stroked, in its own color. */
private class FxLayer(val color: Color, val dx: Dp, val dy: Dp, val stroke: Dp = 0.dp)

/** The effect color: the user's pick, or black or white opposite the letters. Strength scales the opacity. */
private fun fxColor(s: KeyboardSettings, text: Color): Color {
    val base = if (s.effectAuto) (if (text.luminance() > 0.5f) Color.Black else Color.White) else Color(s.effectColor)
    return base.copy(alpha = base.alpha * (0.3f + 0.7f * s.effectIntensity).coerceIn(0f, 1f))
}

private fun fxDirection(s: KeyboardSettings): Pair<Float, Float> {
    val rad = Math.toRadians(s.effectAngle.toDouble())
    return cos(rad).toFloat() to sin(rad).toFloat()
}

/** Copies drawn behind the main text. Shadow and glow are not here: they ride on the main text as a blurred shadow. */
private fun fxLayers(s: KeyboardSettings, text: Color): List<FxLayer> {
    val c = fxColor(s, text)
    val (ux, uy) = fxDirection(s)
    val d = s.effectDistance
    return when (s.textEffect) {
        TextEffect.Outline -> listOf(FxLayer(c, 0.dp, 0.dp, stroke = (s.outlineWidth * 2).dp))
        TextEffect.Extrude -> {
            val steps = ceil(d).toInt().coerceIn(1, 8)
            (steps downTo 1).map { k -> FxLayer(c, (ux * d * k / steps).dp, (uy * d * k / steps).dp) }
        }
        TextEffect.Emboss -> {
            val a = (0.3f + 0.7f * s.effectIntensity).coerceIn(0f, 1f)
            listOf(
                FxLayer(Color.White.copy(alpha = a), (-ux * d / 2).dp, (-uy * d / 2).dp),
                FxLayer(Color.Black.copy(alpha = a), (ux * d / 2).dp, (uy * d / 2).dp),
            )
        }
        else -> emptyList()
    }
}

/** Shadow and glow are a blurred shadow of the text itself. */
private fun fxShadow(s: KeyboardSettings, text: Color, density: Float): Shadow? {
    val c = fxColor(s, text)
    val (ux, uy) = fxDirection(s)
    return when (s.textEffect) {
        TextEffect.Shadow -> Shadow(c, Offset(ux * s.effectDistance * density, uy * s.effectDistance * density), s.effectBlur * density)
        TextEffect.Glow -> Shadow(c, Offset.Zero, max(1f, s.effectBlur) * density * (0.6f + s.effectIntensity))
        else -> null
    }
}

/** Text with the user's chosen readability effect. */
@Composable
fun KeyLabel(
    text: String,
    color: Color,
    size: TextUnit,
    style: KeyboardStyle,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
) {
    val s = style.settings
    val density = LocalDensity.current
    val base = TextStyle(
        fontFamily = style.fontFamily,
        fontSize = size,
        color = color,
        fontWeight = weight,
        textAlign = TextAlign.Center,
    )
    val shadow = fxShadow(s, color, density.density) ?: if (s.adaptiveContrast && s.textEffect == TextEffect.Off)
        Shadow(if (color.luminance() > .5f) Color.Black else Color.White, Offset.Zero, 2f * density.density) else null
    val layers = fxLayers(s, color)
    if (layers.isEmpty() && s.textEffect != TextEffect.Glow) {
        androidx.compose.material3.Text(text, modifier, style = base.copy(shadow = shadow), maxLines = 1, softWrap = false)
        return
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // A glow is two stacked shadows, which reads brighter than one.
        if (s.textEffect == TextEffect.Glow) {
            androidx.compose.material3.Text(text, style = base.copy(shadow = shadow), maxLines = 1, softWrap = false)
        }
        layers.forEach { layer ->
            val layerStyle = if (layer.stroke > 0.dp) {
                base.copy(color = layer.color, drawStyle = Stroke(with(density) { layer.stroke.toPx() }, join = StrokeJoin.Round))
            } else {
                base.copy(color = layer.color)
            }
            androidx.compose.material3.Text(
                text,
                Modifier.offset(layer.dx, layer.dy),
                style = layerStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
        androidx.compose.material3.Text(text, style = base.copy(shadow = shadow), maxLines = 1, softWrap = false)
    }
}

/** An icon with a stand-in for the text effect. Vectors cannot be stroked or blurred, so copies are drawn around it. */
@Composable
fun KeyIcon(icon: ImageVector, style: KeyboardStyle, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    val s = style.settings
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val c = fxColor(s, style.action)
        val (ux, uy) = fxDirection(s)
        val copies: List<Triple<Dp, Dp, Color>> = when (s.textEffect) {
            TextEffect.Off -> emptyList()
            TextEffect.Shadow -> listOf(Triple((ux * s.effectDistance).dp, (uy * s.effectDistance).dp, c))
            TextEffect.Extrude -> listOf(Triple((ux * s.effectDistance).dp, (uy * s.effectDistance).dp, c))
            TextEffect.Emboss -> listOf(
                Triple((-ux * s.effectDistance / 2).dp, (-uy * s.effectDistance / 2).dp, Color.White.copy(alpha = c.alpha)),
                Triple((ux * s.effectDistance / 2).dp, (uy * s.effectDistance / 2).dp, Color.Black.copy(alpha = c.alpha)),
            )
            TextEffect.Outline, TextEffect.Glow -> {
                val r = if (s.textEffect == TextEffect.Outline) s.outlineWidth else max(1f, s.effectBlur / 2)
                val a = if (s.textEffect == TextEffect.Glow) c.alpha * 0.5f else c.alpha
                (0 until 8).map { k ->
                    val t = Math.toRadians(45.0 * k)
                    Triple((cos(t) * r).toFloat().dp, (sin(t) * r).toFloat().dp, c.copy(alpha = a))
                }
            }
        }
        copies.forEach { (dx, dy, col) ->
            Icon(icon, contentDescription = null, tint = col, modifier = Modifier.size(size).offset(dx, dy))
        }
        Icon(icon, contentDescription = null, tint = style.action, modifier = Modifier.size(size))
    }
}
