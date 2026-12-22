package com.alkeyboard.ui.keyboard

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Touch handling shared by every key.
 *
 * - [onPress] fires on finger down.
 * - [onRelease] fires on finger up. `inside` is false when the finger ended far outside the key.
 * - [onDragX] receives horizontal movement in pixels while the finger is down (used by the spacebar).
 * Each key tracks its own finger, so two fingers on two keys work independently.
 */
@Composable
fun Modifier.keyGestures(
    pressedFeedback: Boolean = true,
    onPress: () -> Unit = {},
    onRelease: (inside: Boolean) -> Unit = {},
    onCancel: () -> Unit = {},
    onDragX: ((Float) -> Unit)? = null,
    onMove: ((Offset, Offset) -> Unit)? = null,
    onReleaseAt: ((Offset, Offset, Boolean) -> Unit)? = null,
): Modifier {
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val cancel by rememberUpdatedState(onCancel)
    val drag by rememberUpdatedState(onDragX)
    val move by rememberUpdatedState(onMove)
    val releaseAt by rememberUpdatedState(onReleaseAt)
    val pressed = remember { mutableStateOf(false) }
    val withFeedback = if (pressedFeedback) drawWithContent {
        drawContent()
        if (pressed.value) drawRoundRect(Color.White.copy(alpha = .20f), cornerRadius = CornerRadius(6.dp.toPx()))
    } else this
    return withFeedback.pointerInput(Unit) {
        val slop = 12.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            var released = false
            try {
                pressed.value = true
                press()
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (change.isConsumed) return@awaitEachGesture
                    if (!change.pressed) {
                        change.consume()
                        released = true
                        val inside = isInside(change, size, slop)
                        val positional = releaseAt
                        if (positional != null) positional(change.position, down.position, inside) else release(inside)
                        return@awaitEachGesture
                    }
                    move?.invoke(change.position, down.position)
                    drag?.let { d ->
                        val dx = change.positionChange().x
                        if (dx != 0f) d(dx)
                    }
                    change.consume()
                }
            } finally {
                pressed.value = false
                if (!released) cancel()
            }
        }
    }
}

private fun isInside(change: PointerInputChange, size: IntSize, slop: Float): Boolean {
    val p: Offset = change.position
    return p.x >= -slop && p.y >= -slop && p.x <= size.width + slop && p.y <= size.height + slop
}
