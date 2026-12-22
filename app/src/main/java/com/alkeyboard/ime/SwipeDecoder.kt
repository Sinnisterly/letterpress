package com.alkeyboard.ime

import kotlin.math.hypot
import kotlin.math.ln

class Pt(val x: Float, val y: Float)

/**
 * Turns a finger path over the letter keys into words. Each candidate word is drawn as a line through its
 * key centers, resampled, and compared with the finger path. Common words win ties.
 */
class SwipeDecoder(private val dictionary: WordDictionary) {

    /**
     * @param path the finger positions in the same coordinates as [keys]
     * @param keys the center of each letter key
     * @param keyWidth the width of one letter key, which sets how forgiving the match is
     */
    fun decode(path: List<Pt>, keys: Map<Char, Pt>, keyWidth: Float, limit: Int = 3): List<String> {
        if (path.size < 2 || keys.isEmpty() || keyWidth <= 0f) return emptyList()
        val user = resample(path, SAMPLES)
        val userLength = length(path)
        if (userLength < keyWidth * MIN_SWIPE_KEYS) return emptyList()
        val starts = nearKeys(path.first(), keys, keyWidth)
        val ends = nearKeys(path.last(), keys, keyWidth)
        if (starts.isEmpty() || ends.isEmpty()) return emptyList()

        // Every candidate uses the same finger path. Measure its distance to each key once.
        val coverageByKey = keys.mapValues { (_, center) -> path.minOf { dist(center, it) } / keyWidth }
        val scored = ArrayList<Pair<String, Double>>()
        for (i in 0 until dictionary.size) {
            val w = dictionary.wordAt(i)
            if (w.length < 2 || w[0] !in starts || w[w.length - 1] !in ends) continue
            val ideal = idealPath(w, keys) ?: continue
            val idealLength = length(ideal)
            if (idealLength <= 0f) continue
            val ratio = userLength / idealLength
            if (ratio < 0.55f || ratio > 1.8f) continue

            val coverage = coverage(w, coverageByKey) ?: continue
            val idealSamples = resample(ideal, SAMPLES)
            var shape = 0.0
            for (k in 0 until SAMPLES) shape += dist(user[k], idealSamples[k]) / keyWidth
            shape /= SAMPLES

            // A finger starts on the first letter and lifts on the last, so those two points count extra.
            val ends = (dist(path.first(), keys.getValue(w[0])) + dist(path.last(), keys.getValue(w[w.length - 1]))) / keyWidth
            val score = shape + COVERAGE_WEIGHT * coverage + END_WEIGHT * ends -
                FREQUENCY_WEIGHT * ln(dictionary.countAt(i).toDouble())
            scored.add(w to score)
        }
        scored.sortBy { it.second }
        return scored.take(limit).map { it.first }
    }

    private fun nearKeys(p: Pt, keys: Map<Char, Pt>, keyWidth: Float): Set<Char> =
        keys.filter { dist(it.value, p) <= keyWidth * START_RADIUS }.keys

    /** The path through each letter of [word], with repeated letters collapsed into one stop. */
    private fun idealPath(word: String, keys: Map<Char, Pt>): List<Pt>? {
        val pts = ArrayList<Pt>(word.length)
        var last = ' '
        for (c in word) {
            if (c == last) continue
            pts.add(keys[c] ?: return null)
            last = c
        }
        return if (pts.size >= 2) pts else null
    }

    /**
     * The average distance, in key widths, from each letter of the word to the nearest point of the finger path.
     * Null when some letter is too far from the path for the word to be plausible.
     */
    private fun coverage(word: String, coverageByKey: Map<Char, Float>): Double? {
        var total = 0.0
        var count = 0
        var last = ' '
        for (c in word) {
            if (c == last) continue
            last = c
            val d = coverageByKey[c] ?: return null
            if (d > MAX_LETTER_MISS) return null
            total += d
            count++
        }
        return total / count
    }

    companion object {
        private const val SAMPLES = 40
        private const val START_RADIUS = 1.6f
        private const val MIN_SWIPE_KEYS = 1.5f
        private const val MAX_LETTER_MISS = 1.4
        private const val COVERAGE_WEIGHT = 0.6
        private const val END_WEIGHT = 0.7
        private const val FREQUENCY_WEIGHT = 0.07

        internal fun dist(a: Pt, b: Pt): Float = hypot(a.x - b.x, a.y - b.y)

        internal fun length(p: List<Pt>): Float {
            var total = 0f
            for (i in 1 until p.size) total += dist(p[i - 1], p[i])
            return total
        }

        /** [n] points spaced evenly along the path's length. */
        internal fun resample(p: List<Pt>, n: Int): List<Pt> {
            val total = length(p)
            if (total == 0f) return List(n) { p.first() }
            val step = total / (n - 1)
            val out = ArrayList<Pt>(n)
            out.add(p.first())
            var carried = 0f
            var i = 1
            var from = p.first()
            while (out.size < n - 1 && i < p.size) {
                val to = p[i]
                val seg = dist(from, to)
                if (carried + seg >= step && seg > 0f) {
                    val t = (step - carried) / seg
                    val np = Pt(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
                    out.add(np)
                    from = np
                    carried = 0f
                } else {
                    carried += seg
                    from = to
                    i++
                }
            }
            out.add(p.last())
            while (out.size < n) out.add(p.last())
            return out
        }
    }
}
