package com.alkeyboard

import com.alkeyboard.ime.Pt
import com.alkeyboard.ime.SwipeDecoder
import com.alkeyboard.ime.WordDictionary
import org.junit.Assert.*
import org.junit.Test

class M2SwipeTest {
    private val keys = buildMap {
        "qwertyuiop".forEachIndexed { i, c -> put(c, Pt(i + 0.5f, 0.5f)) }
        "asdfghjkl".forEachIndexed { i, c -> put(c, Pt(i + 1f, 1.5f)) }
        "zxcvbnm".forEachIndexed { i, c -> put(c, Pt(i + 2f, 2.5f)) }
    }
    private val decoder = SwipeDecoder(WordDictionary.parse(
        "as 100000000\nat 70000000\nto 100000000\ntoo 40000000\ntook 10000000\nhello 10000000\nhelp 12000000\nworld 20000000\n".byteInputStream(),
    ))

    @Test
    fun nearbyLettersCanFormAShortSwipe() {
        val a = keys.getValue('a')
        val s = keys.getValue('s')
        assertEquals("as", decoder.decode(listOf(a, Pt(1.5f, 1.6f), s), keys, 1f).firstOrNull())
    }

    @Test
    fun confusionBetweenToAndTooCanBeResolvedByContext() {
        val path = listOf(keys.getValue('t'), Pt(6.5f, 0.8f), keys.getValue('o'))
        assertEquals("too", decoder.decode(path, keys, 1f, contextScore = { if (it == "too") 4.0 else 0.0 }).firstOrNull())
    }

    @Test
    fun hesitationCanFavorARepeatedLetterWithoutInventingAnExtraStop() {
        val decoder = SwipeDecoder(WordDictionary.parse("to 11000000\ntoo 10000000\n".byteInputStream()))
        val t = keys.getValue('t')
        val o = keys.getValue('o')
        val path = listOf(Pt(t.x, t.y, 0), Pt(6.5f, 0.6f, 40),
            Pt(o.x, o.y, 80), Pt(o.x, o.y, 170), Pt(o.x, o.y, 220))
        assertEquals("too", decoder.decode(path, keys, 1f).firstOrNull())
    }

    @Test
    fun roundedCornerPathStillFindsHello() {
        val path = listOf(
            Pt(6.0f, 1.5f, 0), Pt(5.0f, 1.25f, 20), Pt(3.1f, 0.8f, 50),
            Pt(3.0f, 0.9f, 65), Pt(4.5f, 1.1f, 90), Pt(7.5f, 1.45f, 125),
            Pt(8.7f, 1.4f, 170), Pt(8.7f, 0.6f, 200),
        )
        assertTrue("hello" in decoder.decode(path, keys, 1f))
    }

    @Test
    fun anExplicitPersonalWordCanBeSwipedEvenOutsideTheBundledDictionary() {
        val word = "zorblax"
        val points = word.map { keys.getValue(it) }
        assertEquals(word, decoder.decode(points, keys, 1f, extraWords = listOf(word)).firstOrNull())
    }

    @Test
    fun malformedOrStationaryPathIsNotDecoded() {
        val point = keys.getValue('a')
        assertTrue(decoder.decode(listOf(point, Pt(Float.NaN, 1f)), keys, 1f).isEmpty())
        assertTrue(decoder.decode(listOf(point, point), keys, 1f).isEmpty())
    }
}
