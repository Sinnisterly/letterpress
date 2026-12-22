package com.alkeyboard

import com.alkeyboard.data.LearningEvent
import com.alkeyboard.ime.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class M2ControllerTest {
    private class Field(var text: String = "") : EditorBridge {
        override fun commit(text: String) { this.text += text }
        override fun deleteBackward() { text = text.dropLast(1) }
        override fun deleteWordBackward() = Unit
        override fun moveCursor(steps: Int) = Unit
        override fun enter() { text += "\n" }
        override fun textBeforeCursor(max: Int) = text.takeLast(max)
        override fun replaceBefore(count: Int, text: String) { this.text = this.text.dropLast(count) + text }
        override fun fieldText() = text
        override fun replaceField(text: String) { this.text = text }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun secondThumbTapDoesNotDismissOtherKeysHold() = runTest {
        val field = Field()
        val controller = KeyboardController(field)
        val job = launch { controller.beginHold("q", "1", 300) }
        runCurrent()
        advanceTimeBy(301)
        runCurrent()
        controller.endHold("w", "w")
        assertEquals("q", controller.state.value.preview?.keyId)
        controller.endHold("q", "q")
        assertEquals("w1", field.text)
        job.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun simultaneousHoldsKeepIndependentSecondaryCharacters() = runTest {
        val field = Field()
        val controller = KeyboardController(field)
        val q = launch { controller.beginHold("q", "1", 300) }
        val w = launch { controller.beginHold("w", "2", 300) }
        runCurrent()
        advanceTimeBy(301)
        runCurrent()
        controller.endHold("q", "q")
        assertEquals("w", controller.state.value.preview?.keyId)
        controller.endHold("w", "w")
        assertEquals("12", field.text)
        q.cancel()
        w.cancel()
    }

    @Test
    fun learnedObservationsRequireAnOptedInOrdinaryField() {
        val field = Field("zorblax")
        val controller = KeyboardController(field)
        val events = mutableListOf<LearningEvent>()
        controller.onLearn = { events.add(it) }
        controller.space()
        assertTrue(events.isEmpty())
        field.text = "zorblax"
        controller.policy = TypingPolicy(learningEpoch = 5)
        controller.space()
        assertEquals(listOf(LearningEvent(5, "zorblax", 1)), events)
        field.text = "secret"
        controller.policy = TypingPolicy(sensitive = true, learningEpoch = 5)
        controller.space()
        assertEquals(1, events.size)
    }

    @Test
    fun undoAndSwipeAlternativesSupplyExplicitLearning() {
        val field = Field("helo")
        val engine = WordEngine(WordDictionary.parse("hello 10000000\nworld 10000000\nword 10000000\n".byteInputStream()))
        val controller = KeyboardController(field, engine = { engine })
        controller.policy = TypingPolicy(autocorrect = true, learningEpoch = 8)
        val events = mutableListOf<LearningEvent>()
        controller.onLearn = { events.add(it) }
        controller.space()
        assertEquals("hello ", field.text)
        assertTrue(events.isEmpty())
        controller.backspace()
        assertEquals("helo", field.text)
        assertEquals(LearningEvent(8, "helo", 3), events.last())
        controller.commitSwipe(listOf("world", "word"))
        controller.applySuggestion("word")
        assertEquals(LearningEvent(8, "word", 3), events.last())
    }

    @Test
    fun nextWordSuggestionUsesOnlyThePreviousWord() {
        val dictionary = WordDictionary.parse("good 10000000\nmorning 10000000\n".byteInputStream())
        val engine = WordEngine(dictionary, BigramModel.parse("good morning 10000000\n".byteInputStream(), dictionary))
        val field = Field("good ")
        val controller = KeyboardController(field, engine = { engine })
        assertEquals(listOf("morning"), controller.suggestions())
        controller.applySuggestion("morning")
        assertEquals("good morning ", field.text)
        field.text = "good. "
        assertEquals(emptyList<String>(), controller.suggestions())
        controller.policy = TypingPolicy(sensitive = true)
        field.text = "good "
        assertEquals(emptyList<String>(), controller.suggestions())
    }
}
