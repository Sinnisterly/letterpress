package com.alkeyboard

import com.alkeyboard.ime.WordEngine
import com.alkeyboard.ime.KeyGrid
import com.alkeyboard.ime.WordDictionary
import kotlin.math.hypot
import kotlin.math.ln
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordEngineTest {
    private val engine = WordEngine(TestDictionary.dictionary)

    @Test
    fun commonTyposAreCorrected() {
        val typos = mapOf(
            "teh" to "the", "recieve" to "receive", "definately" to "definitely", "wich" to "which",
            "adn" to "and", "becuase" to "because", "thier" to "their", "freind" to "friend",
            "wierd" to "weird", "seperate" to "separate", "occured" to "occurred", "untill" to "until",
            "tommorow" to "tomorrow", "beleive" to "believe", "goverment" to "government", "realy" to "really",
            "somthing" to "something", "probaly" to "probably", "wnat" to "want", "jsut" to "just",
        )
        val misses = typos.filter { (typo, want) -> engine.correct(typo) != want }.map { (t, w) -> "$t->${engine.correct(t)} (want $w)" }
        assertTrue("Missed: $misses", misses.size <= 2)
    }

    @Test
    fun realWordsAreLeftAlone() {
        val words = listOf("hello", "there", "their", "from", "form", "world", "keyboard", "phone", "going", "would", "about", "people")
        for (w in words) assertNull("$w should not change", engine.correct(w))
    }

    @Test
    fun contractionsGetTheirApostrophe() {
        assertEquals("don't", engine.correct("dont"))
        assertEquals("can't", engine.correct("cant"))
        assertEquals("I'm", engine.correct("im"))
        assertEquals("I", engine.correct("i"))
        assertEquals("I'll", engine.correct("i'll"))
    }

    @Test
    fun capitalizationIsKept() {
        assertEquals("The", engine.correct("Teh"))
        assertEquals("THE", engine.correct("TEH"))
        assertEquals("Don't", engine.correct("Dont"))
    }

    @Test
    fun wordsWithApostrophesOrDigitsAreNotTouched() {
        assertNull(engine.correct("rock'n'roll"))
        assertNull(engine.correct("abc123"))
        assertNull(engine.correct("a"))
    }

    @Test
    fun suggestionsCompleteAndCorrect() {
        val completions = engine.suggest("hel")
        assertTrue("hel -> $completions", completions.any { it == "hello" || it == "help" })
        assertTrue("wnat -> ${engine.suggest("wnat")}", "want" in engine.suggest("wnat"))
        assertTrue(engine.suggest("").isEmpty())
        assertEquals("Hello", engine.suggest("Hello").first())
    }

    @Test
    fun myWordsAreNotCorrectedAndAreSuggested() {
        assertEquals("the", engine.correct("teh"))
        engine.setMyWords(listOf("teh", "Zorblax"))
        assertNull(engine.correct("teh"))
        assertNull(engine.correct("Teh"))
        assertEquals("Zorblax", engine.suggest("zor").first { it.startsWith("Z") })
        assertEquals("Zorblax", engine.suggest("zorblax").first())
        engine.setMyWords(emptyList())
        assertEquals("the", engine.correct("teh"))
    }

    @Test
    fun correctionIsFastEnoughToRunOnSpace() {
        val words = listOf("teh", "recieve", "somthing", "tommorow", "freind", "wierd", "keybord", "helo", "thnks", "pleae")
        val start = System.nanoTime()
        repeat(5) { words.forEach(engine::correct) }
        val perWordMs = (System.nanoTime() - start) / 1e6 / (5 * words.size)
        println("autocorrect: ${"%.1f".format(perWordMs)} ms per word on the JVM")
        assertTrue("took $perWordMs ms", perWordMs < 60)
    }

    @Test
    fun cachedAdjacencyMatchesEveryQwertyKeyPair() {
        val positions = buildMap {
            listOf("qwertyuiop" to 0.0, "asdfghjkl" to 0.5, "zxcvbnm" to 1.5).forEachIndexed { row, (letters, offset) ->
                letters.forEachIndexed { col, letter -> put(letter, (col + offset) to row.toDouble()) }
            }
        }
        for ((a, p) in positions) for ((b, q) in positions) {
            assertEquals(hypot(p.first - q.first, p.second - q.second) <= 1.2, KeyGrid.adjacent(a, b))
        }
        assertTrue(!KeyGrid.adjacent('é', 'e'))
    }

    @Test
    fun reusedEditBuffersGiveTheSameCandidatesAsFreshBuffers() {
        val dictionary = WordDictionary.parse("cat 9000000\ncats 8000000\ncatch 7000000\ncoat 6000000\ncar 5000000\nact 4000000\nat 3000000\n".byteInputStream())
        val e = WordEngine(dictionary)
        for (word in listOf("cat", "cta", "ca", "catch", "coats")) {
            val expected = (0 until dictionary.size).mapNotNull { index ->
                val candidate = dictionary.wordAt(index)
                if (kotlin.math.abs(candidate.length - word.length) > 2) return@mapNotNull null
                val cost = WordEngine.editCost(word, candidate, 1.6)
                if (cost > 1.6) return@mapNotNull null
                val penalty = if (candidate[0] == word[0]) 0.0 else 0.4
                com.alkeyboard.ime.Candidate(candidate, cost, ln(dictionary.countAt(index).toDouble()) - 6.0 * (cost + penalty))
            }.sortedByDescending { it.score }
            assertEquals(expected, e.candidates(word, 1.6))
        }
    }

}
