package com.alkeyboard.ime

import java.io.InputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min

/** An English word list with usage counts, sorted so prefixes can be found by binary search. */
class WordDictionary private constructor(
    private val words: Array<String>,
    private val counts: LongArray,
) {
    private val index = HashMap<String, Int>(words.size * 2).also { m -> words.forEachIndexed { i, w -> m[w] = i } }

    val size: Int get() = words.size

    fun contains(word: String): Boolean = index.containsKey(word)

    fun count(word: String): Long = index[word]?.let { counts[it] } ?: 0L

    fun wordAt(i: Int): String = words[i]

    fun countAt(i: Int): Long = counts[i]

    /** The index range of words that start with [prefix]. */
    fun prefixRange(prefix: String): IntRange {
        var lo = 0
        var hi = words.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (words[mid] < prefix) lo = mid + 1 else hi = mid
        }
        val from = lo
        var to = from
        while (to < words.size && words[to].startsWith(prefix)) to++
        return from until to
    }

    companion object {
        /** Reads lines of "word count". Lines that do not parse are skipped. */
        fun parse(input: InputStream): WordDictionary {
            val pairs = ArrayList<Pair<String, Long>>(60_000)
            input.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val space = line.indexOf(' ')
                    if (space <= 0) continue
                    val count = line.substring(space + 1).trim().toLongOrNull() ?: continue
                    pairs.add(line.substring(0, space) to count)
                }
            }
            pairs.sortBy { it.first }
            return WordDictionary(Array(pairs.size) { pairs[it].first }, LongArray(pairs.size) { pairs[it].second })
        }
    }
}

/** Where each letter sits on a QWERTY keyboard, used to decide which typing mistakes are likely. */
internal object KeyGrid {
    private val rows = listOf("qwertyuiop" to 0.0, "asdfghjkl" to 0.5, "zxcvbnm" to 1.5)
    private val pos = HashMap<Char, Pair<Double, Double>>().also { m ->
        rows.forEachIndexed { r, (letters, offset) -> letters.forEachIndexed { c, ch -> m[ch] = (c + offset) to r.toDouble() } }
    }

    // The keyboard geometry is fixed. Calculate adjacency once instead of inside every edit-distance cell.
    private val neighbors = Array(26) { a ->
        BooleanArray(26) { b ->
            val p = pos.getValue('a' + a)
            val q = pos.getValue('a' + b)
            hypot(p.first - q.first, p.second - q.second) <= 1.2
        }
    }

    fun adjacent(a: Char, b: Char): Boolean =
        a in 'a'..'z' && b in 'a'..'z' && neighbors[a - 'a'][b - 'a']
}

/** A correction candidate: the word, how far it is from what was typed, and a ranking score. */
data class Candidate(val word: String, val cost: Double, val score: Double)

/**
 * Suggestions and autocorrect from a bundled word list. It runs on the phone and never sends text anywhere.
 */
class WordEngine(val dictionary: WordDictionary) {

    /** The user's own words by lowercase form. They are left alone by autocorrect and offered as suggestions. */
    @Volatile
    private var mine: Map<String, String> = emptyMap()

    fun setMyWords(words: List<String>) {
        mine = words.associateBy { it.lowercase(Locale.ROOT) }
    }

    /** Words to show above the keys for the word being typed. Empty when nothing has been typed. */
    fun suggest(typed: String, limit: Int = 3): List<String> {
        if (typed.isEmpty()) return emptyList()
        val lower = typed.lowercase(Locale.ROOT)
        val out = LinkedHashSet<String>()
        val own = mine
        val isMine = lower in own
        val known = isMine || dictionary.contains(lower)
        if (!known && lower.length > 1) out.add(lower)
        if (known) out.add(lower)
        val fix = if (isMine) null else correction(lower)
        if (fix != null) out.add(fix)
        own.keys.filter { it.startsWith(lower) && it != lower }.sortedBy { it.length }.take(2).forEach(out::add)
        for (w in completions(lower, limit + 2)) out.add(w)
        if (out.size < limit && lower.length > 2) {
            for (c in candidates(lower, SUGGEST_MAX_COST).take(limit + 2)) out.add(c.word)
        }
        return out.take(limit).map { own[it] ?: matchCase(it, typed) }
    }

    /**
     * The word autocorrect would put in place of [typed], or null to leave it alone. Only clear typos are
     * changed: unknown words with a close, common match.
     */
    fun correct(typed: String): String? {
        if (typed == "i") return "I"
        if (typed.length < 2 || typed.any { !it.isLetter() && it != '\'' }) return null
        val lower = typed.lowercase(Locale.ROOT)
        if (lower in mine) return null
        if (lower.startsWith("i'")) return if (typed[0] == 'i') "I" + typed.substring(1) else null
        CONTRACTIONS[lower]?.let { return matchCase(it, typed) }
        if (lower.contains('\'')) return null
        val fix = correction(lower) ?: return null
        return matchCase(fix, typed)
    }

    private fun correction(lower: String): String? {
        if (lower.length < 2) return null
        val typedCount = dictionary.count(lower)
        val best = candidates(lower, maxCostFor(lower.length)).firstOrNull { it.word != lower } ?: return null
        val bestCount = dictionary.count(best.word)
        if (typedCount > 0) {
            // A real word is only replaced when it is far rarer than a one-slip neighbor ("adn" for "and").
            val slip = best.cost <= 0.65
            return if (slip && typedCount * RARE_RATIO < bestCount) best.word else null
        }
        return if (bestCount >= MIN_CORRECTION_COUNT) best.word else null
    }

    /** Dictionary words close to [lower], best first. */
    fun candidates(lower: String, maxCost: Double): List<Candidate> {
        val out = ArrayList<Candidate>()
        val n = lower.length
        val buffers = EditBuffers(n + 3)
        for (i in 0 until dictionary.size) {
            val w = dictionary.wordAt(i)
            if (abs(w.length - n) > 2) continue
            val cost = editCost(lower, w, maxCost, buffers)
            if (cost > maxCost) continue
            val count = dictionary.countAt(i)
            // Same first letter is a strong sign of intent, so a different one costs a little extra.
            val first = if (w[0] == lower[0]) 0.0 else 0.4
            out.add(Candidate(w, cost, ln(count.toDouble()) - COST_WEIGHT * (cost + first)))
        }
        out.sortByDescending { it.score }
        return out
    }

    private fun completions(lower: String, limit: Int): List<String> {
        if (lower.isEmpty()) return emptyList()
        val range = dictionary.prefixRange(lower)
        if (range.isEmpty()) return emptyList()
        return range.asSequence()
            .filter { dictionary.wordAt(it) != lower }
            .sortedByDescending { dictionary.countAt(it) }
            .take(limit)
            .map { dictionary.wordAt(it) }
            .toList()
    }

    private fun maxCostFor(length: Int): Double = when {
        length <= 2 -> 0.6
        length <= 4 -> 1.0
        else -> 1.6
    }

    companion object {
        private const val COST_WEIGHT = 6.0
        private const val SUGGEST_MAX_COST = 1.6
        private const val MIN_CORRECTION_COUNT = 1_000_000L
        private const val RARE_RATIO = 2000

        val CONTRACTIONS: Map<String, String> = mapOf(
            "dont" to "don't", "cant" to "can't", "wont" to "won't", "didnt" to "didn't", "doesnt" to "doesn't",
            "isnt" to "isn't", "arent" to "aren't", "wasnt" to "wasn't", "werent" to "weren't", "hasnt" to "hasn't",
            "havent" to "haven't", "hadnt" to "hadn't", "shouldnt" to "shouldn't", "couldnt" to "couldn't",
            "wouldnt" to "wouldn't", "im" to "I'm", "ive" to "I've", "youre" to "you're", "theyre" to "they're",
            "thats" to "that's", "whats" to "what's", "hes" to "he's", "shes" to "she's", "theres" to "there's",
            "heres" to "here's", "itll" to "it'll", "youll" to "you'll", "theyll" to "they'll", "youve" to "you've",
            "weve" to "we've", "theyve" to "they've", "whos" to "who's", "wheres" to "where's",
        )

        /** Applies the typed word's capitalization to a lowercase result. */
        fun matchCase(word: String, typed: String): String = when {
            word.isEmpty() || typed.isEmpty() -> word
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase(Locale.ROOT)
            typed[0].isUpperCase() -> word.replaceFirstChar { it.uppercase(Locale.ROOT) }
            else -> word
        }

        /**
         * Weighted edit distance with early exit. Neighboring keys are a cheaper substitution, a missing letter
         * (especially a doubled one) is cheaper than an extra one, and swapping two letters costs less than two edits.
         */
        internal fun editCost(a: String, b: String, limit: Double): Double = editCost(a, b, limit, EditBuffers(b.length + 1))

        private class EditBuffers(size: Int) {
            val twoBack = DoubleArray(size)
            val previous = DoubleArray(size)
            val current = DoubleArray(size)
        }

        private fun editCost(a: String, b: String, limit: Double, buffers: EditBuffers): Double {
            val n = a.length
            val m = b.length
            if (abs(n - m) > limit + 1) return Double.MAX_VALUE
            // Each lookup owns its buffers, reused across candidates to avoid thousands of short-lived arrays.
            var prev2 = buffers.twoBack
            var prev = buffers.previous
            var cur = buffers.current
            for (j in 0..m) prev[j] = j.toDouble()
            for (i in 1..n) {
                cur[0] = i.toDouble()
                var rowMin = cur[0]
                for (j in 1..m) {
                    val ca = a[i - 1]
                    val cb = b[j - 1]
                    val sub = when {
                        ca == cb -> 0.0
                        KeyGrid.adjacent(ca, cb) -> 0.55
                        else -> 1.0
                    }
                    var best = prev[j - 1] + sub
                    val del = prev[j] + if (i > 1 && ca == a[i - 2]) 0.8 else 1.0
                    val ins = cur[j - 1] + if (j > 1 && cb == b[j - 2]) 0.7 else 0.9
                    best = min(best, min(del, ins))
                    if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) best = min(best, prev2[j - 2] + 0.6)
                    cur[j] = best
                    if (best < rowMin) rowMin = best
                }
                if (rowMin > limit) return Double.MAX_VALUE
                val t = prev2
                prev2 = prev
                prev = cur
                cur = t
            }
            return prev[m]
        }
    }
}
