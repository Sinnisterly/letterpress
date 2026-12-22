package com.alkeyboard

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.text.Editable
import android.text.Selection
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import com.alkeyboard.data.ClipCipher
import javax.crypto.KeyGenerator

/**
 * A stand-in for the text field the keyboard talks to. It keeps a real Editable, so commits,
 * deletes and cursor moves behave like a plain field, and it records every commit for exact checks.
 */
class RecordingInputConnection(context: Context) : BaseInputConnection(View(context), true) {
    val commits = mutableListOf<String>()

    val text: String get() = buffer.toString()
    val cursor: Int get() = Selection.getSelectionStart(buffer)

    private val buffer: Editable get() = getEditable()!!

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        commits += text.toString()
        return super.commitText(text, newCursorPosition)
    }

    override fun sendKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return true
        val e = buffer
        val pos = Selection.getSelectionStart(e)
        when (event.keyCode) {
            KeyEvent.KEYCODE_DEL -> if (pos > 0) e.delete(pos - 1, pos)
            KeyEvent.KEYCODE_ENTER -> super.commitText("\n", 1)
            KeyEvent.KEYCODE_DPAD_LEFT -> Selection.setSelection(e, (pos - 1).coerceAtLeast(0))
            KeyEvent.KEYCODE_DPAD_RIGHT -> Selection.setSelection(e, (pos + 1).coerceAtMost(e.length))
        }
        return true
    }
}

/** A cipher with an in-memory key. The Android Keystore does not exist under Robolectric. */
fun testClipCipher(): ClipCipher {
    val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    return ClipCipher { key }
}

/** Robolectric stamps clips with uptime; Android's ClipboardService uses wall-clock milliseconds. */
fun setClipboardTextForTest(manager: ClipboardManager, text: String, timestamp: Long = System.currentTimeMillis()) {
    val clip = ClipData.newPlainText("test", text)
    manager.setPrimaryClip(clip)
    val setter = clip.description.javaClass.getDeclaredMethod("setTimestamp", java.lang.Long.TYPE)
    setter.isAccessible = true
    setter.invoke(clip.description, timestamp)
}
