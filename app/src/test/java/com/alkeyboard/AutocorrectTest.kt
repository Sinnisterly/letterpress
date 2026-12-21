package com.alkeyboard

import androidx.test.core.app.ApplicationProvider
import com.alkeyboard.ime.InputConnectionEditor
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.ShiftState
import com.alkeyboard.ime.TypingPolicy
import com.alkeyboard.ime.WordEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutocorrectTest {
    private lateinit var ic: RecordingInputConnection
    private lateinit var c: KeyboardController

    @Before
    fun setUp() {
        ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        c = KeyboardController(InputConnectionEditor({ ic }), engine = { engine })
        c.policy = TypingPolicy(autocorrect = true, autoCapitalize = false)
    }

    private fun type(s: String) = s.forEach { if (it == ' ') c.space() else c.typePrimary(it.toString()) }

    @Test
    fun aTypoIsFixedWhenSpaceIsPressed() {
        type("teh ")
        assertEquals("the ", ic.text)
    }

    @Test
    fun punctuationAlsoTriggersTheFix() {
        type("recieve.")
        assertEquals("receive.", ic.text)
    }

    @Test
    fun backspaceRightAfterAFixRestoresTheTypedWord() {
        type("teh ")
        c.backspace()
        assertEquals("teh", ic.text)
        // The restored word is not fixed a second time.
        c.space()
        assertEquals("teh ", ic.text)
    }

    @Test
    fun backspaceAfterAnythingElseJustDeletes() {
        type("teh x")
        c.backspace()
        assertEquals("the ", ic.text)
        c.backspace()
        assertEquals("the", ic.text)
    }

    @Test
    fun correctWordsAreUntouched() {
        type("hello world ")
        assertEquals("hello world ", ic.text)
    }

    @Test
    fun namesInTheMiddleOfASentenceAreNotChanged() {
        type("see Samsung phones ")
        assertEquals("see Samsung phones ", ic.text)
    }

    @Test
    fun switchedOffMeansNoChanges() {
        c.policy = TypingPolicy(autocorrect = false)
        type("teh ")
        assertEquals("teh ", ic.text)
    }

    @Test
    fun enterAlsoFixesTheLastWord() {
        type("teh")
        c.enter()
        assertEquals("the\n", ic.text)
    }

    @Test
    fun theFirstLetterOfASentenceIsCapitalizedWhenAsked() {
        c.policy = TypingPolicy(autocorrect = false, autoCapitalize = true)
        c.reset()
        assertEquals(ShiftState.Once, c.state.value.shift)
        type("hi")
        assertEquals("Hi", ic.text)
        type(". ")
        assertEquals(ShiftState.Once, c.state.value.shift)
        type("ok")
        assertEquals("Hi. Ok", ic.text)
        assertEquals(ShiftState.Off, c.state.value.shift)
    }

    @Test
    fun aSwipedWordGetsASpaceAndTheOtherChoicesStayAvailable() {
        type("so ")
        c.commitSwipe(listOf("hello", "jello", "hells"))
        assertEquals("so hello ", ic.text)
        assertEquals(listOf("jello", "hells"), c.suggestions())
        c.applySuggestion("jello")
        assertEquals("so jello ", ic.text)
    }

    @Test
    fun aSwipeStartedRightAfterALetterAddsASpaceFirst() {
        type("so")
        c.commitSwipe(listOf("hello"))
        assertEquals("so hello ", ic.text)
    }

    @Test
    fun suggestionsOfferTheWordBeingTyped() {
        type("hel")
        assertTrue(c.suggestions().any { it == "hello" || it == "help" })
    }

    private companion object {
        val engine = WordEngine(TestDictionary.dictionary)
    }
}
