package com.alkeyboard

import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.ime.EditorBridge
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.TypingPolicy
import com.alkeyboard.ime.WordDictionary
import com.alkeyboard.ime.WordEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class EditorSelectionTest {
    @Test
    fun correctionMustNotReplaceTextBeforeSelection() {
        val editor = object : EditorBridge {
            var prefix = "teh"
            var selection = "test"
            override fun commit(text: String) { prefix += text; selection = "" }
            override fun deleteBackward() = Unit
            override fun deleteWordBackward() = Unit
            override fun moveCursor(steps: Int) = Unit
            override fun enter() = Unit
            override fun textBeforeCursor(max: Int) = prefix.takeLast(max)
            override fun selectedText() = selection
            override fun replaceBefore(count: Int, text: String) { prefix = prefix.dropLast(count) + text; selection = "" }
        }
        val engine = WordEngine(WordDictionary.parse("the 10000000\n".byteInputStream()))
        val controller = KeyboardController(editor, engine = { engine })
        controller.policy = TypingPolicy(autocorrect = true)
        controller.space()
        assertEquals("teh ", editor.prefix)
        assertEquals("", editor.selection)
    }

    @Test
    fun freshSettingsDoNotRecordClipboardHistory() {
        assertFalse(KeyboardSettings().clipboardHistory)
    }
}
