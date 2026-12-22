package com.alkeyboard

import android.view.inputmethod.ExtractedText
import android.view.inputmethod.InputConnection
import com.alkeyboard.ime.InputConnectionEditor
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranslationBridgeSafetyTest {
    @Test
    fun failedReplacementMustNotEraseOriginalText() {
        var text = "hello"
        var start = text.length
        var end = start
        val connection = Proxy.newProxyInstance(InputConnection::class.java.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
            when (method.name) {
                "getTextBeforeCursor" -> text.substring(0, start).takeLast(args!![0] as Int)
                "getTextAfterCursor" -> text.substring(end).take(args!![0] as Int)
                "getSelectedText" -> if (start == end) null else text.substring(start, end)
                "getExtractedText" -> ExtractedText().apply {
                    this.text = text
                    startOffset = 0
                    partialStartOffset = -1
                    partialEndOffset = -1
                    selectionStart = start
                    selectionEnd = end
                }
                "setSelection" -> { start = args!![0] as Int; end = args[1] as Int; true }
                "deleteSurroundingText" -> {
                    val from = (start - (args!![0] as Int)).coerceAtLeast(0)
                    val to = (end + (args[1] as Int)).coerceAtMost(text.length)
                    text = text.removeRange(from, to)
                    start = from; end = from; true
                }
                "commitText" -> false
                "beginBatchEdit", "endBatchEdit" -> true
                else -> null
            }
        } as InputConnection
        val editor = InputConnectionEditor({ connection })
        assertFalse(editor.replaceTranslation("hola"))
        assertEquals("hello", text)
        assertEquals(5, start)
        assertEquals(5, end)
    }
    @Test
    fun insertAfterSelectionDoesNotReplaceOriginal() {
        var text = "hello world"
        var start = 0
        var end = 5
        val connection = Proxy.newProxyInstance(InputConnection::class.java.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
            when (method.name) {
                "getTextBeforeCursor" -> text.substring(0, start).takeLast(args!![0] as Int)
                "getTextAfterCursor" -> text.substring(end).take(args!![0] as Int)
                "getSelectedText" -> if (start == end) null else text.substring(start, end)
                "getExtractedText" -> ExtractedText().apply {
                    this.text = text
                    startOffset = 0
                    partialStartOffset = -1
                    partialEndOffset = -1
                    selectionStart = start
                    selectionEnd = end
                }
                "setSelection" -> { start = args!![0] as Int; end = args[1] as Int; true }
                "commitText" -> {
                    val value = args!![0].toString()
                    text = text.replaceRange(start, end, value)
                    start += value.length
                    end = start
                    true
                }
                "beginBatchEdit", "endBatchEdit" -> true
                else -> null
            }
        } as InputConnection
        val editor = InputConnectionEditor({ connection })
        val selected = editor.translationInput()
        org.junit.Assert.assertTrue(editor.insertTranslation(" hola", selected))
        assertEquals("hello hola world", text)
    }
}
