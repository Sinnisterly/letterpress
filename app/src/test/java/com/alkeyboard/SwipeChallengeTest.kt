package com.alkeyboard

import com.alkeyboard.ime.Pt
import com.alkeyboard.ime.SwipeDecoder
import java.util.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/** Deliberately imperfect paths, separate from the original clean-template regression tests. */
class SwipeChallengeTest {
    private val keys = buildMap {
        "qwertyuiop".forEachIndexed { i, c -> put(c, Pt(i + 0.5f, 0.5f)) }
        "asdfghjkl".forEachIndexed { i, c -> put(c, Pt(i + 1f, 1.5f)) }
        "zxcvbnm".forEachIndexed { i, c -> put(c, Pt(i + 2f, 2.5f)) }
    }

    private fun mix(a: Pt, b: Pt, t: Float) = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    private fun roundedPath(word: String, random: Random): List<Pt> {
        val stops = word.fold(mutableListOf<Char>()) { list, letter ->
            if (list.lastOrNull() != letter) list.add(letter)
            list
        }.map { keys.getValue(it) }
        val points = mutableListOf(stops.first())
        for (i in 1 until stops.lastIndex) {
            val before = mix(stops[i - 1], stops[i], 0.67f)
            val after = mix(stops[i], stops[i + 1], 0.33f)
            points.add(before)
            for (k in 1..4) {
                val t = k / 5f
                points.add(mix(mix(before, stops[i], t), mix(stops[i], after, t), t))
            }
            points.add(after)
        }
        points.add(stops.last())
        var driftX = 0f
        var driftY = 0f
        return points.mapIndexed { i, point ->
            driftX = 0.55f * driftX + (random.nextFloat() - 0.5f) * 0.55f
            driftY = 0.55f * driftY + (random.nextFloat() - 0.5f) * 0.55f
            if (i == 0 || i == points.lastIndex) Pt(point.x + (random.nextFloat() - 0.5f) * 1.1f, point.y + (random.nextFloat() - 0.5f) * 1.1f)
            else Pt(point.x + driftX, point.y + driftY)
        }
    }

    @Test
    fun roundedNoisyPathsAreRecognized() {
        val words = listOf("meeting", "coffee", "probably", "ready", "typing", "friend", "work", "better",
            "feeling", "beautiful", "stuff", "message", "thank", "maybe", "sorry", "later", "weather",
            "tomorrow", "yours", "looking", "night", "morning", "right", "wrong", "first", "last",
            "week", "great", "where", "hello")
        val decoder = SwipeDecoder(TestDictionary.dictionary)
        val random = Random(611)
        var top1 = 0
        var top3 = 0
        val misses = mutableListOf<String>()
        for (word in words) {
            val candidates = decoder.decode(roundedPath(word, random), keys, 1f)
            if (candidates.firstOrNull() == word) top1++
            if (word in candidates) top3++ else misses.add("$word:$candidates")
        }
        println("rounded noisy swipe: top1 $top1/${words.size}, top3 $top3/${words.size}; misses $misses")
        assertTrue("Noisy paths: $misses", top3 >= words.size * 80 / 100)
    }
}
