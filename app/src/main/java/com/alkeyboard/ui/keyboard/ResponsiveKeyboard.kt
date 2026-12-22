package com.alkeyboard.ui.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Preserve the selected height unless the keyboard would occupy too much of a short display. */
internal fun compactKeyboardScale(requestedScale: Float, screenHeightDp: Int, desiredHeightDp: Float, rowCount: Int = 4): Float {
    if (screenHeightDp <= 0 || desiredHeightDp <= 0f) return requestedScale
    val available = screenHeightDp * 0.60f
    val fixed = (desiredHeightDp - rowCount * 56f * requestedScale).coerceAtLeast(0f)
    return min(requestedScale, (available - fixed) / (rowCount * 56f)).coerceAtLeast(min(requestedScale, .5f))
}

/** Visible tools, leaving one slot for overflow when the complete row cannot fit. */
internal fun toolbarCapacity(widthDp: Float, count: Int): Int {
    val slots = floor(widthDp / 34f).toInt().coerceAtLeast(0)
    return if (slots >= count) count else (slots - 1).coerceAtLeast(0)
}

/** Keep the chosen color if it remains readable, otherwise use the better contrasting neutral. */
internal fun readableColor(preferred: Color, background: Color): Color {
    val behind = background.luminance()
    fun contrast(color: Color): Float {
        val front = color.luminance()
        return (max(front, behind) + .05f) / (min(front, behind) + .05f)
    }
    if (preferred.alpha >= .85f && contrast(preferred) >= 4.5f) return preferred
    return if (contrast(Color.Black) >= contrast(Color.White)) Color.Black else Color.White
}
