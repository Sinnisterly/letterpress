package com.alkeyboard

import com.alkeyboard.ime.Pt
import com.alkeyboard.ime.SwipeDecoder
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class SwipeDecoderTest {
    private val decoder = SwipeDecoder(TestDictionary.dictionary)

    /** Key centers for a keyboard whose letter keys are one unit wide, laid out like the real one. */
    private val keys: Map<Char, Pt> = buildMap {
        "qwertyuiop".forEachIndexed { i, c -> put(c, Pt(i + 0.5f, 0.5f)) }
        "asdfghjkl".forEachIndexed { i, c -> put(c, Pt(i + 1.0f, 1.5f)) }
        "zxcvbnm".forEachIndexed { i, c -> put(c, Pt(i + 2.0f, 2.5f)) }
    }

    /**
     * A believable finger path: straight runs between the word's keys sampled at a steady spacing, interior
     * corners rounded a little, and a slow drift of up to [wobble] key widths. The first and last points
     * land within a quarter key of the first and last letters, as a real swipe starts and ends on a letter.
     */
    private fun swipe(word: String, rng: Random, wobble: Float): List<Pt> {
        val stops = ArrayList<Pt>()
        var last = ' '
        for (c in word) if (c != last) { stops.add(keys.getValue(c)); last = c }
        val pts = ArrayList<Pt>()
        for (i in 1 until stops.size) {
            val a = stops[i - 1]
            val b = stops[i]
            val len = kotlin.math.hypot(b.x - a.x, b.y - a.y)
            val steps = maxOf(3, (len / 0.25f).toInt())
            for (s in 0 until steps) {
                val t = s / steps.toFloat()
                pts.add(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            }
        }
        pts.add(stops.last())
        val smooth = pts.indices.map { i ->
            if (i == 0 || i == pts.lastIndex) pts[i] else {
                val p0 = pts[i - 1]; val p1 = pts[i]; val p2 = pts[i + 1]
                Pt((p0.x + p1.x + p2.x) / 3, (p0.y + p1.y + p2.y) / 3)
            }
        }
        var dx = 0f
        var dy = 0f
        return smooth.mapIndexed { i, p ->
            dx = 0.85f * dx + 0.15f * (rng.nextFloat() - 0.5f) * 2 * wobble
            dy = 0.85f * dy + 0.15f * (rng.nextFloat() - 0.5f) * 2 * wobble
            if (i == 0 || i == smooth.lastIndex) Pt(p.x + (rng.nextFloat() - 0.5f) * 0.5f, p.y + (rng.nextFloat() - 0.5f) * 0.5f) else Pt(p.x + dx, p.y + dy)
        }
    }

    private val common = listOf(
        "hello", "world", "thanks", "please", "because", "people", "should", "would", "about", "there",
        "friend", "morning", "tonight", "tomorrow", "something", "different", "important", "keyboard", "message", "wonderful",
        "yesterday", "birthday", "beautiful", "question", "number", "change", "family", "really", "always", "together",
        "remember", "problem", "welcome", "weekend", "dinner", "favorite", "picture", "awesome", "honestly", "sometimes",
        "phone", "great", "again", "never", "where", "which", "think", "other", "after", "first",
        "help", "hello", "hell", "hole", "pole", "poke", "tool", "toll", "wood", "good",
    )

    @Test
    fun swipedWordsAreFoundInTheTopThree() {
        val rng = Random(7)
        var top1 = 0
        var top3 = 0
        val misses = ArrayList<String>()
        val firstMisses = ArrayList<String>()
        for (w in common) {
            val result = decoder.decode(swipe(w, rng, 0.45f), keys, 1f)
            if (result.firstOrNull() == w) top1++ else firstMisses.add("$w -> $result")
            if (w in result) top3++ else misses.add("$w -> $result")
        }
        println("swipe: top1 $top1/${common.size}, top3 $top3/${common.size}; first-choice misses $firstMisses; misses $misses")
        assertTrue("top-3 was only $top3/${common.size}: $misses", top3 >= common.size * 95 / 100)
        assertTrue("top-1 was only $top1/${common.size}", top1 >= common.size * 85 / 100)
    }

    @Test
    fun aShortTapIsNotASwipe() {
        val tap = listOf(Pt(1.5f, 0.5f), Pt(1.55f, 0.52f), Pt(1.5f, 0.5f))
        assertTrue(decoder.decode(tap, keys, 1f).isEmpty())
    }

    @Test
    fun decodingIsFastEnough() {
        val rng = Random(3)
        val paths = common.take(20).map { swipe(it, rng, 0.3f) }
        val start = System.nanoTime()
        paths.forEach { decoder.decode(it, keys, 1f) }
        val ms = (System.nanoTime() - start) / 1e6 / paths.size
        println("swipe decode: ${"%.1f".format(ms)} ms per swipe on the JVM")
        assertTrue("took $ms ms", ms < 80)
    }
}
