package com.alkeyboard.ime

import kotlin.math.sqrt
import kotlin.math.abs
import java.util.PriorityQueue
import kotlin.math.ln

data class Pt(val x: Float, val y: Float, val timeMillis: Long = 0)

/** Shortlists plausible key sequences, then compares their order and shape with the actual finger path. */
class SwipeDecoder(private val dictionary: WordDictionary) {

    fun decode(
        path: List<Pt>,
        keys: Map<Char, Pt>,
        keyWidth: Float,
        limit: Int = 3,
        extraWords: List<String> = emptyList(),
        contextScore: (String) -> Double = { 0.0 },
    ): List<String> {
        if (path.size < 2 || keys.isEmpty() || !keyWidth.isFinite() || keyWidth <= 0f || limit <= 0 ||
            path.any { !it.x.isFinite() || !it.y.isFinite() }
        ) return emptyList()
        val userLength = length(path)
        if (!userLength.isFinite() || userLength < keyWidth * MIN_SWIPE_KEYS) return emptyList()
        val user = resample(path, SAMPLES)
        val starts = nearKeys(path.first(), keys, keyWidth)
        val ends = nearKeys(path.last(), keys, keyWidth)
        if (starts.isEmpty() || ends.isEmpty()) return emptyList()

        val coverageByKey = FloatArray(27) { Float.POSITIVE_INFINITY }
        val centers = Array<Pt?>(27) { null }
        for ((letter, center) in keys) {
            val index = keyIndex(letter)
            if (index < 0) continue
            centers[index] = center
            coverageByKey[index] = path.minOf { dist(center, it) } / keyWidth
        }
        val steps = Array(27) { first ->
            FloatArray(27) { last ->
                val a = centers[first]
                val b = centers[last]
                if (a != null && b != null) dist(a, b) else Float.POSITIVE_INFINITY
            }
        }
        val coarse = PriorityQueue<Coarse>(COARSE_SHORTLIST, compareByDescending { it.score })
        fun consider(word: String, logCount: Double, endpointError: Float) {
            val geometry = measure(word, steps, coverageByKey) ?: return
            val ratio = userLength / geometry.first
            if (ratio < 0.4f || ratio > 2.4f) return
            val prior = COVERAGE_WEIGHT * geometry.second + END_WEIGHT * endpointError -
                FREQUENCY_WEIGHT * logCount
            val context = contextScore(word).coerceIn(0.0, 8.0)
            val score = prior + abs(ln(ratio.toDouble())) * 0.7 - COARSE_CONTEXT_WEIGHT * context
            val worst = coarse.peek()
            if (coarse.size < COARSE_SHORTLIST || worst == null || score < worst.score) {
                if (coarse.size == COARSE_SHORTLIST) coarse.poll()
                coarse.add(Coarse(word, score, prior, context))
            }
        }
        for (first in starts) for (last in ends) {
            val endpointError = (dist(path.first(), keys.getValue(first)) + dist(path.last(), keys.getValue(last))) / keyWidth
            for (i in dictionary.indexesWithEnds(first, last)) {
                consider(dictionary.wordAt(i), dictionary.logCountAt(i), endpointError)
            }
        }
        // Explicit personal vocabulary is small and separate from the immutable bundled dictionary.
        for (word in extraWords.asSequence().distinct().take(1024)) {
            if (word.length !in 2..30 || dictionary.contains(word)) continue
            val first = dictionary.language.swipeLetter(word.first())
            val last = dictionary.language.swipeLetter(word.last())
            if (first !in starts || last !in ends) continue
            val endpointError = (dist(path.first(), keys.getValue(first)) + dist(path.last(), keys.getValue(last))) / keyWidth
            consider(word, ln(5_000_000.0), endpointError)
        }
        val shortlist = ArrayList<Scored>(SHORTLIST)
        for (entry in coarse) {
            val ideal = idealPath(entry.word, keys) ?: continue
            val idealSamples = resample(ideal, SAMPLES)
            var shape = 0.0
            for (k in 0 until SAMPLES) shape += dist(user[k], idealSamples[k]) / keyWidth
            val score = shape / SAMPLES + entry.prior
            val pos = shortlist.indexOfFirst { it.score > score }.let { if (it < 0) shortlist.size else it }
            if (pos < SHORTLIST) {
                shortlist.add(pos, Scored(entry.word, ideal, score, entry.context))
                if (shortlist.size > SHORTLIST) shortlist.removeAt(shortlist.lastIndex)
            }
        }
        // Order matters even when several words visit the same keys. A rounded corner need not pass exactly
        // over a center, so align letter stops monotonically to the observed path rather than requiring straight lines.
        val dwell = timedDwell(path, keys, keyWidth)
        val refined = shortlist.map { candidate ->
            val order = orderedError(candidate.stops, user, keyWidth)
            val hesitation = candidate.word.toSet().sumOf { dwell[dictionary.language.swipeLetter(it)] ?: 0.0 }
            val doubled = candidate.word.zipWithNext().filter { it.first == it.second }.map { it.first }.toSet()
            val repeatEvidence = doubled.sumOf { ((dwell[dictionary.language.swipeLetter(it)] ?: 0.0) - 0.12).coerceAtLeast(0.0) }
            val score = candidate.score + ORDER_WEIGHT * order - DWELL_WEIGHT * hesitation - REPEAT_WEIGHT * repeatEvidence
            candidate to score
        }
        val best = refined.minOfOrNull { it.second } ?: return emptyList()
        // Context can distinguish geometrically similar words, but must not turn an unrelated stroke into a phrase.
        return refined.sortedBy { (candidate, score) ->
            if (score - best <= CONTEXT_MARGIN) score - CONTEXT_WEIGHT * candidate.context else score
        }.take(limit).map { it.first.word }
    }

    private data class Coarse(val word: String, val score: Double, val prior: Double, val context: Double)
    private data class Scored(val word: String, val stops: List<Pt>, val score: Double, val context: Double)

    private fun keyIndex(letter: Char): Int = when (letter) {
        in 'a'..'z' -> letter - 'a'
        'ñ' -> 26
        else -> -1
    }

    private fun nearKeys(p: Pt, keys: Map<Char, Pt>, keyWidth: Float): Set<Char> =
        keys.filter { dist(it.value, p) <= keyWidth * START_RADIUS }.keys

    private fun idealPath(word: String, keys: Map<Char, Pt>): List<Pt>? {
        val pts = ArrayList<Pt>(word.length)
        var last = ' '
        for (raw in word) {
            val c = dictionary.language.swipeLetter(raw)
            if (c == last || c == '\'') continue
            pts.add(keys[c] ?: return null)
            last = c
        }
        return if (pts.size >= 2) pts else null
    }

    /** A cheap first pass: key coverage and path length, without allocating a template for every word. */
    private fun measure(word: String, steps: Array<FloatArray>, coverageByKey: FloatArray): Pair<Float, Double>? {
        var total = 0.0
        var count = 0
        var idealLength = 0f
        var last = -1
        for (c in word) {
            if (c == '\'') continue
            val letter = keyIndex(dictionary.language.swipeLetter(c))
            if (letter < 0) return null
            if (letter == last) continue
            val distance = coverageByKey[letter]
            if (distance > MAX_LETTER_MISS) return null
            if (last >= 0) idealLength += steps[last][letter]
            last = letter
            total += distance
            count++
        }
        return if (count < 2 || idealLength <= 0f) null else idealLength to total / count
    }

    /** The smallest mean key distance achievable while following the observed points in order. */
    private fun orderedError(stops: List<Pt>, samples: List<Pt>, keyWidth: Float): Double {
        var previous = DoubleArray(samples.size) { Double.POSITIVE_INFINITY }
        var next = DoubleArray(samples.size)
        previous[0] = dist(stops.first(), samples.first()).toDouble() / keyWidth
        for (i in 1 until stops.size) {
            var best = Double.POSITIVE_INFINITY
            for (j in samples.indices) {
                if (j > 0) best = minOf(best, previous[j - 1])
                next[j] = best + dist(stops[i], samples[j]) / keyWidth
            }
            val swap = previous
            previous = next
            next = swap
        }
        return (previous.last() / stops.size).coerceAtMost(3.0)
    }

    /** Slow movement near a key supplies weak evidence of intent; timestamps and paths stay in memory. */
    private fun timedDwell(path: List<Pt>, keys: Map<Char, Pt>, keyWidth: Float): Map<Char, Double> {
        val total = path.last().timeMillis - path.first().timeMillis
        if (total <= 0) return emptyMap()
        val scores = HashMap<Char, Double>()
        for (i in 1 until path.size) {
            val a = path[i - 1]
            val b = path[i]
            val dt = (b.timeMillis - a.timeMillis).coerceIn(0, 150)
            if (dt == 0L || dist(a, b) > keyWidth * 0.45f) continue
            val center = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
            val nearest = keys.minByOrNull { dist(it.value, center) } ?: continue
            if (dist(nearest.value, center) <= keyWidth * 0.7f) {
                scores[nearest.key] = (scores[nearest.key] ?: 0.0) + dt.toDouble() / total
            }
        }
        return scores
    }

    companion object {
        private const val SAMPLES = 40
        private const val COARSE_SHORTLIST = 256
        private const val SHORTLIST = 48
        private const val START_RADIUS = 1.7f
        private const val MIN_SWIPE_KEYS = 0.55f
        private const val MAX_LETTER_MISS = 1.65
        private const val COVERAGE_WEIGHT = 0.6
        private const val END_WEIGHT = 0.7
        private const val FREQUENCY_WEIGHT = 0.07
        private const val ORDER_WEIGHT = 0.45
        private const val DWELL_WEIGHT = 0.24
        private const val REPEAT_WEIGHT = 0.4
        private const val COARSE_CONTEXT_WEIGHT = 0.12
        private const val CONTEXT_WEIGHT = 0.35
        private const val CONTEXT_MARGIN = 0.65

        internal fun dist(a: Pt, b: Pt): Float {
            val dx = a.x - b.x
            val dy = a.y - b.y
            return sqrt(dx * dx + dy * dy)
        }

        internal fun length(p: List<Pt>): Float {
            var total = 0f
            for (i in 1 until p.size) total += dist(p[i - 1], p[i])
            return total
        }

        internal fun resample(p: List<Pt>, n: Int): List<Pt> {
            val distance = FloatArray(p.size)
            for (i in 1 until p.size) distance[i] = distance[i - 1] + dist(p[i - 1], p[i])
            val total = distance.last()
            if (total == 0f) return List(n) { p.first() }
            val step = total / (n - 1)
            val out = ArrayList<Pt>(n)
            out.add(p.first())
            var segment = 1
            for (i in 1 until n - 1) {
                val target = step * i
                while (segment < p.lastIndex && distance[segment] <= target) segment++
                val from = p[segment - 1]
                val to = p[segment]
                val span = distance[segment] - distance[segment - 1]
                val fraction = if (span > 0f) ((target - distance[segment - 1]) / span).coerceIn(0f, 1f) else 0f
                out.add(Pt(from.x + (to.x - from.x) * fraction, from.y + (to.y - from.y) * fraction))
            }
            out.add(p.last())
            return out
        }
    }
}
