package com.alkeyboard.data

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import java.io.File
import java.io.IOException
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max

/** Fractional crop in source coordinates, independent of decoder size and screen dimensions. */
data class BackgroundCrop(val left: Float, val top: Float, val width: Float, val height: Float) {
    val valid get() = listOf(left, top, width, height).all(Float::isFinite) && left >= 0f && top >= 0f &&
        width > 0f && height > 0f && left + width <= 1.0001f && top + height <= 1.0001f

    companion object {
        val Full = BackgroundCrop(0f, 0f, 1f, 1f)
        fun fromFrame(sourceWidth: Int, sourceHeight: Int, scale: Float, x: Float, y: Float, frameWidth: Float, frameHeight: Float): BackgroundCrop {
            require(sourceWidth > 0 && sourceHeight > 0 && scale > 0)
            val left = (-x / (sourceWidth * scale)).coerceIn(0f, 1f)
            val top = (-y / (sourceHeight * scale)).coerceIn(0f, 1f)
            return BackgroundCrop(left, top, (frameWidth / (sourceWidth * scale)).coerceIn(0f, 1f - left),
                (frameHeight / (sourceHeight * scale)).coerceIn(0f, 1f - top)).also { require(it.valid) }
        }
    }
}

object BackgroundLimits {
    const val MAX_SOURCE_BYTES = 24L * 1024 * 1024
    const val MAX_ANIMATION_BYTES = 8L * 1024 * 1024
    const val MAX_SOURCE_EDGE = 2400
    const val MAX_ANIMATION_EDGE = 1280
    const val MAX_ANIMATION_PIXELS = 1_000_000L
    const val MAX_SOURCE_PIXELS = 160_000_000L
    const val MAX_RAW_SOURCE_EDGE = 16_384

    fun acceptsStill(width: Int, height: Int, bytes: Long) = width in 1..MAX_RAW_SOURCE_EDGE && height in 1..MAX_RAW_SOURCE_EDGE &&
        width.toLong() * height <= MAX_SOURCE_PIXELS && bytes in 1..MAX_SOURCE_BYTES

    fun acceptsAnimation(width: Int, height: Int, bytes: Long) = width in 1..MAX_ANIMATION_EDGE && height in 1..MAX_ANIMATION_EDGE &&
        width.toLong() * height <= MAX_ANIMATION_PIXELS && bytes in 1..MAX_ANIMATION_BYTES
}

internal fun animationAllowed(enabled: Boolean, visible: Boolean, powerSave: Boolean, expensiveEffects: Boolean) =
    enabled && visible && !powerSave && !expensiveEffects

/** A bounded first frame. Unsupported or oversized animated files are rejected rather than flattened without warning. */
data class DecodedBackground(val bitmap: Bitmap, val animated: Boolean)

fun decodeBackground(file: File): DecodedBackground = decodeBackground(file, ImageDecoder::createSource)

internal fun decodeBackground(file: File, source: (File) -> ImageDecoder.Source): DecodedBackground {
    if (file.length() !in 1..BackgroundLimits.MAX_SOURCE_BYTES) throw IOException("Image is too large or empty.")
    var animated = false
    val bmp = ImageDecoder.decodeBitmap(source(file)) { decoder, info, _ ->
        val w = info.size.width
        val h = info.size.height
        if (!BackgroundLimits.acceptsStill(w, h, file.length())) throw IOException("Image dimensions are too large.")
        animated = info.isAnimated
        if (animated && !BackgroundLimits.acceptsAnimation(w, h, file.length())) throw IOException("Animations must be at most 1280 pixels per side, one megapixel, and 8 MB.")
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(max(1, ceil(max(w, h).toDouble() / BackgroundLimits.MAX_SOURCE_EDGE).toInt()))
    }
    return DecodedBackground(bmp, animated)
}

data class BackgroundMedia(val source: File, val crop: BackgroundCrop, val animated: Boolean)

internal fun encodeCrop(crop: BackgroundCrop, animated: Boolean): String = JSONObject().apply {
    put("left", crop.left.toDouble()); put("top", crop.top.toDouble()); put("width", crop.width.toDouble()); put("height", crop.height.toDouble())
    put("animated", animated)
}.toString()

internal fun decodeCrop(text: String): Pair<BackgroundCrop, Boolean> {
    val json = JSONObject(text)
    val crop = BackgroundCrop(json.getDouble("left").toFloat(), json.getDouble("top").toFloat(), json.getDouble("width").toFloat(), json.getDouble("height").toFloat())
    require(crop.valid) { "Invalid crop" }
    return crop to json.optBoolean("animated")
}
