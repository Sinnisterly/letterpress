package com.alkeyboard

import com.alkeyboard.data.TypingLanguage
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.LearningEvent
import com.alkeyboard.ime.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class SpanishLanguageTest {
    private val dictionary = WordDictionary.parse(
        File("src/main/assets/words_es.txt").inputStream(), language = TypingLanguage.Spanish
    )

    @Test
    fun spanishCorrectionsAreLanguageSpecificAndPreserveValidWords() {
        val engine = WordEngine(dictionary)
        assertTrue(dictionary.size > 40000)
        assertEquals("gracias", engine.correct("grcias"))
        assertEquals("mañana", engine.correct("manana"))
        assertEquals("español", engine.correct("espanol"))
        assertNull(engine.correct("como"))
        assertNull(engine.correct("ano"))
        assertNull(engine.correct("que"))
        assertNull(engine.correct("i"))
    }

    @Test
    fun spanishPhraseModelSuggestsSpanishFollowers() {
        val model = File("src/main/assets/bigrams_es.txt").inputStream().use { BigramModel.parse(it, dictionary) }
        val engine = WordEngine(dictionary, model)
        assertTrue("días" in engine.suggest("", context = TypingContext(previous = "buenos")))
    }

    @Test
    fun swipeCanUseEnyeAndFoldAccentedVowels() {
        val keys = buildMap {
            "qwertyuiop".forEachIndexed { i, c -> put(c, Pt(i + 0.5f, 0.5f)) }
            "asdfghjklñ".forEachIndexed { i, c -> put(c, Pt(i + 0.5f, 1.5f)) }
            "zxcvbnm".forEachIndexed { i, c -> put(c, Pt(i + 2f, 2.5f)) }
        }
        val small = WordDictionary.parse("mañana 100000\nmúsica 900000\nárbol 5000\n".byteInputStream(), language = TypingLanguage.Spanish)
        val decoder = SwipeDecoder(small)
        for (word in listOf("mañana", "música", "árbol")) {
            val path = word.map { keys.getValue(TypingLanguage.Spanish.swipeLetter(it)) }
            assertEquals(word, decoder.decode(path, keys, 1f).firstOrNull())
        }
    }

    @Test
    fun switchingLanguagesDoesNotMixLearnedWordsOrLoseCustomSpaceLabel() {
        val english = KeyboardSettings().setLearning(true).let { it.learn(LearningEvent(it.learningEpoch, "englishword", 3)) }
        val spanish = english.withTypingLanguage(TypingLanguage.Spanish)
        assertEquals("Español", spanish.spaceLabel)
        assertTrue(spanish.activeLearnedWords.isEmpty())
        val learned = spanish.learn(LearningEvent(spanish.learningEpoch, "español", 3, TypingLanguage.Spanish))
        assertEquals(mapOf("español" to 3), learned.activeLearnedWords)
        assertEquals(mapOf("englishword" to 3), learned.withTypingLanguage(TypingLanguage.English).activeLearnedWords)
        assertEquals("Custom", english.copy(spaceLabel = "Custom").withTypingLanguage(TypingLanguage.Spanish).spaceLabel)
        assertTrue(learned.clearLearning().activeLearnedWords.isEmpty())
    }
}
