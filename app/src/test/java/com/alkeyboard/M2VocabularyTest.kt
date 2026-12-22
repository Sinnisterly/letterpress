package com.alkeyboard

import com.alkeyboard.ime.BigramModel
import com.alkeyboard.ime.TypingContext
import com.alkeyboard.ime.WordEngine
import com.alkeyboard.ime.Pt
import com.alkeyboard.ime.SwipeDecoder
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class M2VocabularyTest {
    @Test
    fun supplementalVocabularyPreservesEveryOriginalWordCount() {
        val dictionary = TestDictionary.dictionary
        val original = File("src/main/assets/words_en.txt").readLines()
        original.forEach {
            val (word, count) = it.split(' ', limit = 2)
            assertEquals("Original word: $word", count.trim().toLong(), dictionary.count(word))
        }
        assertTrue(dictionary.size > 80000)
        val engine = WordEngine(dictionary)
        for (word in listOf("emoji", "wifi", "lol", "idk", "brb", "tbh", "gonna")) {
            assertTrue("$word is not in dictionary", dictionary.contains(word))
            assertNull("$word must not be changed", engine.correct(word))
        }
    }

    @Test
    fun actualBundledPhraseDataSuggestsCommonFollowers() {
        val dictionary = TestDictionary.dictionary
        val bigrams = File("src/main/assets/bigrams_en.txt").inputStream().use { BigramModel.parse(it, dictionary) }
        assertTrue("morning" in bigrams.next("good", 24))
        assertTrue("you" in bigrams.next("thank", 24))
        assertTrue(bigrams.boost("good", "morning") > bigrams.boost("good", "mourning"))
        val engine = WordEngine(dictionary, bigrams)
        assertTrue(engine.suggest("", context = TypingContext(previous = "thank")).isNotEmpty())
    }

    @Test
    fun sameSwipeCanFollowDifferentRealPhraseContexts() {
        val dictionary = TestDictionary.dictionary
        val bigrams = File("src/main/assets/bigrams_en.txt").inputStream().use { BigramModel.parse(it, dictionary) }
        val engine = WordEngine(dictionary, bigrams)
        val decoder = SwipeDecoder(dictionary)
        val keys = buildMap {
            "qwertyuiop".forEachIndexed { i, c -> put(c, Pt(i + 0.5f, 0.5f)) }
            "asdfghjkl".forEachIndexed { i, c -> put(c, Pt(i + 1f, 1.5f)) }
            "zxcvbnm".forEachIndexed { i, c -> put(c, Pt(i + 2f, 2.5f)) }
        }
        val path = listOf(keys.getValue('t'), Pt(6.5f, 0.6f), keys.getValue('o'))
        assertEquals("to", decoder.decode(path, keys, 1f, contextScore = { engine.contextBoost(it, TypingContext(previous = "going")) }).first())
        assertEquals("too", decoder.decode(path, keys, 1f, contextScore = { engine.contextBoost(it, TypingContext(previous = "far")) }).first())
    }

    @Test
    fun coldLookupsStayWithinExistingTypingBudget() {
        val engine = WordEngine(TestDictionary.dictionary)
        val typos = listOf("teh", "recieve", "somthing", "tommorow", "freind", "wierd", "keybord",
            "helo", "thnks", "pleae", "becuase", "mornng", "diferent", "quesion", "imporant",
            "wednsday", "togther", "peopel", "abotu", "wonderul")
        val start = System.nanoTime()
        typos.forEach(engine::correct)
        val millis = (System.nanoTime() - start) / 1e6 / typos.size
        println("cold correction: %.1f ms per word on JVM".format(millis))
        assertTrue("cold lookup took $millis ms", millis < 60)
    }
}
