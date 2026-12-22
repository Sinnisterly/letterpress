package com.alkeyboard.ui.keyboard

import android.view.ContextThemeWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.emoji2.emojipicker.EmojiPickerView

/** Emoji grid on top, with our own ABC and backspace bar underneath so the panel matches the rest of the keyboard. */
@Composable
fun EmojiPanel(
    style: KeyboardStyle,
    dark: Boolean,
    onEmoji: (String) -> Unit,
    onBackToLetters: () -> Unit,
    backspace: @Composable RowScope.() -> Unit,
    keyHaptic: () -> Unit,
    modifier: Modifier = Modifier,
    barHeight: Dp,
) {
    Column(modifier.testTag("emoji-panel")) {
        // The scrim keeps the tabs and headings legible whatever picture is behind them.
        key(dark) {
            AndroidView(
                factory = { context ->
                    val theme = if (dark) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar
                    EmojiPickerView(ContextThemeWrapper(context, theme)).apply {
                        emojiGridColumns = 8
                        setOnEmojiPickedListener { onEmoji(it.emoji) }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (dark) Color.Black.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.4f)),
            )
        }
        Row(Modifier.fillMaxWidth().height(barHeight)) {
            Box(
                Modifier
                    .weight(1.5f)
                    .fillMaxHeight()
                    .padding(2.dp)
                    .testTag("key-abc")
                    .semantics { role = Role.Button; contentDescription = "Return to keyboard"; onClick { keyHaptic(); onBackToLetters(); true } }
                    .keyGestures(pressedFeedback = style.settings.pressedFeedback, onPress = keyHaptic, onRelease = { inside -> if (inside) onBackToLetters() }),
                contentAlignment = Alignment.Center,
            ) { KeyLabel("ABC", style.action, style.actionLabelSize, style, weight = FontWeight.Medium) }
            Spacer(Modifier.weight(7f))
            backspace()
        }
    }
}
