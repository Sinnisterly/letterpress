package com.alkeyboard

import com.alkeyboard.ime.EditorBridge
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.TypingPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class TranslationSafetyTest {
    private class Field(var text: String) : EditorBridge {
        override fun commit(text: String) { this.text += text }
        override fun deleteBackward() = Unit
        override fun deleteWordBackward() = Unit
        override fun moveCursor(steps: Int) = Unit
        override fun enter() = Unit
        override fun textBeforeCursor(max: Int) = text.takeLast(max)
        override fun replaceBefore(count: Int, text: String) { this.text = this.text.dropLast(count) + text }
        override fun fieldText() = text
        override fun replaceField(text: String) { this.text = text }
    }

    @Test
    fun translationCanReplaceTheUnchangedSource() {
        val field = Field("hello")
        val controller = KeyboardController(field)
        assertEquals("hello", controller.textToTranslate())
        controller.replaceField("hola")
        assertEquals("hola", field.text)
    }

    @Test
    fun translationCannotReplaceTextInAnotherEditor() {
        val field = Field("hello")
        val controller = KeyboardController(field)
        controller.textToTranslate()
        field.text = "another field"
        controller.reset()
        controller.replaceField("hola")
        assertEquals("another field", field.text)
    }

    @Test
    fun translationCannotReplaceTextThatChangedWhileItWasRunning() {
        val field = Field("hello")
        val controller = KeyboardController(field)
        controller.textToTranslate()
        field.text = "hello world"
        controller.replaceField("hola")
        assertEquals("hello world", field.text)
    }

    @Test
    fun translationNeverWritesIntoPrivateFields() {
        val field = Field("hello")
        val controller = KeyboardController(field)
        controller.textToTranslate()
        controller.policy = TypingPolicy(sensitive = true)
        controller.replaceField("hola")
        assertEquals("hello", field.text)
    }
}
