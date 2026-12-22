package com.alkeyboard.ui.keyboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.BackgroundMedia
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private const val LUM_R = 0.213f
private const val LUM_G = 0.715f
private const val LUM_B = 0.072f

private val Identity = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

/** Returns the matrix that does [first] and then [second]. Both are 4x5 color matrices with offsets in 0..255. */
internal fun chain(first: FloatArray, second: FloatArray): FloatArray {
    val out = FloatArray(20)
    for (row in 0 until 4) {
        for (col in 0 until 5) {
            var sum = if (col == 4) second[row * 5 + 4] else 0f
            for (k in 0 until 4) sum += second[row * 5 + k] * first[k * 5 + col]
            out[row * 5 + col] = sum
        }
    }
    return out
}

private fun saturationMatrix(s: Float): FloatArray {
    val ir = LUM_R * (1 - s)
    val ig = LUM_G * (1 - s)
    val ib = LUM_B * (1 - s)
    return floatArrayOf(
        ir + s, ig, ib, 0f, 0f,
        ir, ig + s, ib, 0f, 0f,
        ir, ig, ib + s, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

private fun contrastBrightnessMatrix(contrast: Float, brightness: Float): FloatArray {
    val t = 255f * (0.5f * (1 - contrast) + brightness)
    return floatArrayOf(
        contrast, 0f, 0f, 0f, t,
        0f, contrast, 0f, 0f, t,
        0f, 0f, contrast, 0f, t,
        0f, 0f, 0f, 1f, 0f,
    )
}

private fun hueMatrix(degrees: Float): FloatArray {
    val a = Math.toRadians(degrees.toDouble())
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    return floatArrayOf(
        LUM_R + c * (1 - LUM_R) - s * LUM_R, LUM_G - c * LUM_G - s * LUM_G, LUM_B - c * LUM_B + s * (1 - LUM_B), 0f, 0f,
        LUM_R - c * LUM_R + s * 0.143f, LUM_G + c * (1 - LUM_G) + s * 0.140f, LUM_B - c * LUM_B - s * 0.283f, 0f, 0f,
        LUM_R - c * LUM_R - s * (1 - LUM_R), LUM_G - c * LUM_G + s * LUM_G, LUM_B + c * (1 - LUM_B) + s * LUM_B, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

private fun sepiaMatrix(amount: Float): FloatArray {
    val sepia = floatArrayOf(
        0.393f, 0.769f, 0.189f, 0f, 0f,
        0.349f, 0.686f, 0.168f, 0f, 0f,
        0.272f, 0.534f, 0.131f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
    return FloatArray(20) { Identity[it] * (1 - amount) + sepia[it] * amount }
}

private fun tintMatrix(color: Color, amount: Float): FloatArray {
    val k = amount * 0.6f
    return floatArrayOf(
        1 - k, 0f, 0f, 0f, color.red * k * 255f,
        0f, 1 - k, 0f, 0f, color.green * k * 255f,
        0f, 0f, 1 - k, 0f, color.blue * k * 255f,
        0f, 0f, 0f, 1f, 0f,
    )
}

private val InvertMatrix = floatArrayOf(
    -1f, 0f, 0f, 0f, 255f,
    0f, -1f, 0f, 0f, 255f,
    0f, 0f, -1f, 0f, 255f,
    0f, 0f, 0f, 1f, 0f,
)

/** The single color matrix for every color-type effect, or null when they are all at their neutral value. */
internal fun backgroundMatrix(s: KeyboardSettings): FloatArray? {
    if (!s.hasColorEffects) return null
    var m = Identity
    if (s.hue != 0f) m = chain(m, hueMatrix(s.hue))
    if (s.saturation != 1f) m = chain(m, saturationMatrix(s.saturation))
    if (s.sepia > 0f) m = chain(m, sepiaMatrix(s.sepia))
    if (s.contrast != 1f || s.brightness != 0f) m = chain(m, contrastBrightnessMatrix(s.contrast, s.brightness))
    if (s.tintAmount > 0f) m = chain(m, tintMatrix(Color(s.tintColor), s.tintAmount))
    if (s.invert) m = chain(m, InvertMatrix)
    return m
}

/** Shrinks the picture and scales it back up without smoothing, which gives big square pixels. */
private fun pixelated(image: ImageBitmap, amount: Float): ImageBitmap {
    val block = 2f + amount * 30f
    val w = max(8, (image.width / block).toInt())
    val h = max(8, (image.height / block).toInt())
    return android.graphics.Bitmap.createScaledBitmap(image.asAndroidBitmap(), w, h, true).asImageBitmap()
}

/** Everything the background can do: a color filter, pixelation, then overlays for vignette, shade, dim and grain. */
@Composable
internal fun KeyboardBackground(settings: KeyboardSettings, image: ImageBitmap?, modifier: Modifier, media: BackgroundMedia? = null, visible: Boolean = true) {
    Box(modifier.clipToBounds()) {
        val matrix = remember(settings) { backgroundMatrix(settings) }
        val filter = remember(matrix) { matrix?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
        Box(
            Modifier.fillMaxSize().then(
                if (filter != null) Modifier.graphicsLayer { colorFilter = filter } else Modifier,
            ),
        ) {
            if (image != null) {
                val amount = (settings.pixelate * 20).toInt() / 20f
                val shown = remember(image, amount) { if (amount > 0f) pixelated(image, amount) else image }
                val blurModifier = if (settings.blur > 0f && amount == 0f) {
                    Modifier.blur(settings.blur.dp, BlurredEdgeTreatment.Unbounded)
                } else {
                    Modifier
                }
                Image(
                    bitmap = shown,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = if (amount > 0f) FilterQuality.None else FilterQuality.Low,
                    modifier = Modifier.fillMaxSize().then(blurModifier),
                )
            } else {
                Box(Modifier.fillMaxSize().background(DefaultBackdrop))
            }
            AnimatedWallpaper(media, settings, visible)
        }
        if (settings.dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = settings.dim)))
        if (settings.bottomShade > 0f) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = settings.bottomShade * 0.9f)),
                ),
            )
        }
        if (settings.vignette > 0f) Vignette(settings.vignette, settings.vignetteSize)
        if (settings.grain > 0f) Grain(settings.grain)
    }
}

/**
 * Darkens the edges with an ellipse that follows the keyboard's wide, short shape. Strength sets how dark the
 * corners get (full strength is black). Size sets where the clear middle ends. The fade is eased so it has no visible ring.
 */
@Composable
private fun Vignette(strength: Float, sizeSetting: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val h = size.height
        val k = size.width / h
        val center = Offset(size.width / 2, h / 2)
        // The gradient circle reaches the corners of an h-by-h square, then is stretched to the full width.
        val reach = h * 0.7072f
        val inner = 0.05f + 0.65f * sizeSetting
        val stops = Array(8) { i ->
            val t = i / 7f
            val eased = t * t * (3 - 2 * t)
            (inner + (1f - inner) * t) to Color.Black.copy(alpha = strength * eased)
        }
        withTransform({ scale(k, 1f, pivot = center) }) {
            drawRect(
                brush = Brush.radialGradient(colorStops = arrayOf(0f to Color.Transparent, *stops), center = center, radius = reach),
                topLeft = Offset(center.x - h / 2, 0f),
                size = androidx.compose.ui.geometry.Size(h, h),
            )
        }
    }
}

/** One tile of light and dark specks. It is made once, then repeated, so the cost does not depend on the keyboard's size. */
private val GrainTile: ImageBitmap by lazy {
    val cells = 64
    val block = 3
    val rnd = Random(7)
    val px = IntArray(cells * block * cells * block)
    val width = cells * block
    for (cy in 0 until cells) for (cx in 0 until cells) {
        if (rnd.nextFloat() > 0.4f) continue
        val color = if (rnd.nextBoolean()) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        for (dy in 0 until block) for (dx in 0 until block) px[(cy * block + dy) * width + cx * block + dx] = color
    }
    val bmp = android.graphics.Bitmap.createBitmap(width, width, android.graphics.Bitmap.Config.ARGB_8888)
    bmp.setPixels(px, 0, width, 0, 0, width, width)
    bmp.asImageBitmap()
}

/** Film grain: a fixed scatter of light and dark specks, so it does not shimmer. The slider only changes their opacity. */
@Composable
private fun Grain(strength: Float) {
    val brush = remember { ShaderBrush(ImageShader(GrainTile, TileMode.Repeated, TileMode.Repeated)) }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(brush, alpha = (strength * 0.85f).coerceIn(0f, 1f)) })
}
