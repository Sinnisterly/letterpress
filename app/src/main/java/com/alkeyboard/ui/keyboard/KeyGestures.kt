package com.alkeyboard.ui.keyboard

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    onPress: () -> Unit = {},
    onRelease: (inside: Boolean) -> Unit = {},
    onCancel: () -> Unit = {},
    onDragX: ((Float) -> Unit)? = null,
): Modifier {
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val cancel by rememberUpdatedState(onCancel)
    val drag by rememberUpdatedState(onDragX)
    return pointerInput(Unit) {
        val slop = 12.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            press()
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    cancel()
                    return@awaitEachGesture
                }
                // A parent that took over the gesture (swipe typing) consumed the change before we saw it.
                if (change.isConsumed) {
                    cancel()
                    return@awaitEachGesture
                }
                if (!change.pressed) {
                    change.consume()
                    release(isInside(change, size, slop))
                    return@awaitEachGesture
                }
                drag?.let { d ->
                    val dx = change.positionChange().x
                    if (dx != 0f) d(dx)
                }
                change.consume()
            }
        }
    }
}

private fun isInside(change: PointerInputChange, size: IntSize, slop: Float): Boolean {
    val p: Offset = change.position
    return p.x >= -slop && p.y >= -slop && p.x <= size.width + slop && p.y <= size.height + slop
}
