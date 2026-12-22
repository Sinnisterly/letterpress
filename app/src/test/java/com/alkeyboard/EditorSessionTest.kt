package com.alkeyboard

import com.alkeyboard.ime.EditorBridge
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.Pt
import com.alkeyboard.ime.SwipeTyper
import com.alkeyboard.ime.SuggestionModel
import com.alkeyboard.ime.TypingPolicy
import com.alkeyboard.ime.WordDictionary
import com.alkeyboard.ime.WordEngine
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorSessionTest {
    private class BufferEditor(var text: String = "") : EditorBridge {
        override fun commit(text: String) { this.text += text }
        override fun deleteBackward() { text = text.dropLast(1) }
        override fun deleteWordBackward() { text = text.trimEnd().substringBeforeLast(' ', "") }
        override fun moveCursor(steps: Int) = Unit
        override fun enter() { commit("\n") }
        override fun textBeforeCursor(max: Int) = text.takeLast(max)
        override fun replaceBefore(count: Int, text: String) { this.text = this.text.dropLast(count) + text }
    }

    @Test
    fun swipeResultCannotLandInTheNextEditor() = runBlocking {
        val field = BufferEditor("first")
        val engine = WordEngine(WordDictionary.parse("hello 10000000\n".byteInputStream()))
        val controller = KeyboardController(field, engine = { engine })
        val swipe = SwipeTyper(controller) { engine }
        val keys = mapOf('h' to Pt(0f, 0f), 'e' to Pt(2f, 0f), 'l' to Pt(2f, 2f), 'o' to Pt(4f, 2f))
        val path = listOf(keys.getValue('h'), keys.getValue('e'), keys.getValue('l'), keys.getValue('o'))
        coroutineScope {
            swipe.finish(this, path, keys, 1f)
            field.text = "second"
            controller.reset()
        }
        assertEquals("second", field.text)
    }

    @Test
    fun swipeStillCommitsWhenTheEditorHasNotChanged() = runBlocking {
        val field = BufferEditor()
        val engine = WordEngine(WordDictionary.parse("hello 10000000\n".byteInputStream()))
        val controller = KeyboardController(field, engine = { engine })
        val swipe = SwipeTyper(controller) { engine }
        val keys = mapOf('h' to Pt(0f, 0f), 'e' to Pt(2f, 0f), 'l' to Pt(2f, 2f), 'o' to Pt(4f, 2f))
        val path = listOf(keys.getValue('h'), keys.getValue('e'), keys.getValue('l'), keys.getValue('o'))
        coroutineScope { swipe.finish(this, path, keys, 1f) }
        assertEquals("hello ", field.text)
    }

    @Test
    fun repeatStopsWhenControllerResets() = runBlocking {
        val field = BufferEditor("first")
        val controller = KeyboardController(field)
        val repeat = launch(start = CoroutineStart.UNDISPATCHED) { controller.repeatBackspace() }
        field.text = "second"
        controller.reset()
        delay(KeyboardController.REPEAT_START_MS + 75)
        repeat.cancel()
        assertEquals("second", field.text)
    }

    @Test
    fun resetDoesNotCarryDoubleSpaceToAnotherEditor() {
        val field = BufferEditor("first")
        val controller = KeyboardController(field, clock = { 1000L })
        controller.policy = TypingPolicy(doubleSpacePeriod = true)
        controller.space()
        field.text = "second "
        controller.reset()
        controller.space()
        assertEquals("second  ", field.text)
    }

    @Test
    fun suggestionsReadTheEditorOnTheCallingThread() = runBlocking {
        val caller = Thread.currentThread()
        val field = object : EditorBridge by BufferEditor("hel") {
            override fun textBeforeCursor(max: Int): String {
                assertEquals(caller, Thread.currentThread())
                return "hel"
            }
        }
        val engine = WordEngine(WordDictionary.parse("hello 10000000\n".byteInputStream()))
        val controller = KeyboardController(field, engine = { engine })
        coroutineScope {
            val suggestions = SuggestionModel(controller, this) { true }
            suggestions.refresh()
            delay(200)
            assertTrue("hello" in suggestions.items.value)
        }
    }

}
