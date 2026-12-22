package com.alkeyboard

import com.alkeyboard.ime.BigramModel
import com.alkeyboard.ime.CorrectionMode
import com.alkeyboard.ime.TypingContext
import com.alkeyboard.ime.WordDictionary
import com.alkeyboard.ime.WordEngine
import org.junit.Assert.*
import org.junit.Test

class M2EngineTest {
    private fun dictionary(text: String) = WordDictionary.parse(text.byteInputStream())

    @Test
    fun addedVocabularyKeepsOriginalCountsAndIgnoresInvalidEntries() {
        val words = WordDictionary.parse(
            "hello 8000000\nworld 9000000\n".byteInputStream(),
            "hello 30000000\nemoji 900000\ninvalid 0\nnope -1\n".byteInputStream(),
        )
        assertEquals(3, words.size)
        assertEquals(8000000L, words.count("hello"))
        assertTrue(words.contains("emoji"))
        assertFalse(words.contains("invalid"))
    }

    @Test
    fun precedingWordDisambiguatesSimilarCandidates() {
        val words = dictionary("morning 10000000\nmourning 10000000\n")
        val phrases = BigramModel.parse("good morning 10000000\nin mourning 10000000\n".byteInputStream(), words)
        val engine = WordEngine(words, phrases)
        assertEquals("morning", engine.correct("mornng", TypingContext(previous = "good")))
        assertEquals("mourning", engine.suggest("mourn", context = TypingContext(previous = "in")).first { it != "mourn" })
    }

    @Test
    fun nextWordSuggestionsRequireContextAndRankByFrequency() {
        val words = dictionary("good 10000000\nmorning 10000000\nevening 8000000\n")
        val phrases = BigramModel.parse("good morning 20000000\ngood evening 10000000\n".byteInputStream(), words)
        val engine = WordEngine(words, phrases)
        assertEquals(listOf("morning", "evening"), engine.suggest("", context = TypingContext(previous = "good")))
        assertTrue(engine.suggest("").isEmpty())
        assertEquals("evening", engine.suggest("", context = TypingContext(previous = "good", learned = mapOf("evening" to 5))).first())
    }

    @Test
    fun learnedWordIsProtectedAndSuggestedWithoutChangingGlobalDictionary() {
        val words = dictionary("hello 10000000\nworld 40000000\n")
        val engine = WordEngine(words)
        val personal = TypingContext(learned = mapOf("helo" to 3, "zorblax" to 4))
        assertEquals("hello", engine.correct("helo"))
        assertNull(engine.correct("helo", personal))
        assertTrue("zorblax" in engine.suggest("zor", context = personal))
        assertFalse(words.contains("zorblax"))
        assertFalse("zorblax" in engine.suggest("zor"))
        assertTrue("zorblax" in engine.personalSwipeWords(personal))
        engine.setMyWords(listOf("Zorblax"))
        assertEquals("Zorblax", engine.personalDisplay("zorblax"))
        assertTrue("zorblax" in engine.personalSwipeWords(TypingContext()))
    }

    @Test
    fun conservativeModeLeavesRecognizedRareWordsAlone() {
        val words = dictionary("adn 1000\nand 100000000\n")
        val engine = WordEngine(words)
        assertEquals("and", engine.correct("adn"))
        assertNull(engine.correct("adn", TypingContext(mode = CorrectionMode.Conservative)))
    }

    @Test
    fun candidateFiltersMatchExhaustiveSearchOnVariedWords() {
        val words = dictionary("word 10000\nwords 10000\nworld 100000\nworn 100000\nwork 10000\nwood 10000\nward 10000\nwarded 999\n")
        val engine = WordEngine(words)
        for (typed in listOf("wrod", "wrld", "wood", "warked", "words", "warded")) {
            val expected = (0 until words.size).map { words.wordAt(it) }
                .filter { kotlin.math.abs(it.length - typed.length) <= 2 && WordEngine.editCost(typed, it, 1.6) <= 1.6 }.toSet()
            assertEquals(expected, engine.candidates(typed, 1.6).map { it.word }.toSet())
        }
        assertTrue(engine.candidates("", 1.6).isEmpty())
    }
}
