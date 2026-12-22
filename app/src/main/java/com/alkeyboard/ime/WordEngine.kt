package com.alkeyboard.ime

import java.io.InputStream
import com.alkeyboard.data.TypingLanguage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.floor

/** A language-specific word list with usage counts, sorted so prefixes can be found by binary search. */
class WordDictionary private constructor(
    private val words: Array<String>,
    private val counts: LongArray,
    val language: TypingLanguage,
) {
    private val index = HashMap<String, Int>(words.size * 2).also { m -> words.forEachIndexed { i, w -> m[w] = i } }

    private val byLength = words.indices.groupBy { words[it].length }.mapValues { (_, entries) -> entries.toIntArray() }
    private val masks = IntArray(words.size) { letterMask(words[it]) }
    private val byEnds = words.indices.filter { words[it].length >= 2 }.groupBy { ends(language.swipeLetter(words[it].first()), language.swipeLetter(words[it].last())) }
        .mapValues { (_, entries) -> entries.toIntArray() }
    private val logCounts = DoubleArray(words.size) { ln(counts[it].toDouble()) }

    val size: Int get() = words.size
    internal val highestCount: Long = counts.maxOrNull() ?: 0L

    internal fun indexesOfLength(length: Int): IntArray = byLength[length] ?: EMPTY
    internal fun indexesWithEnds(first: Char, last: Char): IntArray = byEnds[ends(first, last)] ?: EMPTY
    internal fun maskAt(i: Int): Int = masks[i]
    internal fun logCountAt(i: Int): Double = logCounts[i]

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
        private val EMPTY = IntArray(0)
        private fun ends(first: Char, last: Char): Int = (first.code shl 16) or last.code

        internal fun letterMask(word: String): Int {
            var mask = 0
            for (c in word) {
                val letter = if (c == 'ñ') 'n' else TypingLanguage.foldVowel(c)
                if (letter in 'a'..'z') mask = mask or (1 shl (letter - 'a'))
            }
            return mask
        }

        /** Original entries keep their counts; supplemental entries only fill gaps. */
        fun parse(input: InputStream, extra: InputStream? = null, language: TypingLanguage = TypingLanguage.English): WordDictionary {
            val entries = HashMap<String, Long>(100_000)
            fun read(source: InputStream) {
                source.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val space = line.indexOf(' ')
                        if (space <= 0) continue
                        val word = line.substring(0, space).removePrefix("\uFEFF").lowercase(Locale.ROOT)
                        val count = line.substring(space + 1).trim().toLongOrNull()?.takeIf { it > 0 } ?: continue
                        if (word.isNotEmpty()) entries.putIfAbsent(word, count)
                    }
                }
            }
            read(input)
            extra?.let(::read)
            val sorted = entries.keys.sorted().toTypedArray()
            return WordDictionary(sorted, LongArray(sorted.size) { entries.getValue(sorted[it]) }, language)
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
class WordEngine(val dictionary: WordDictionary, private val bigrams: BigramModel = BigramModel.Empty) {
    val language: TypingLanguage get() = dictionary.language
    private val spellingForms: Map<String, String> get() =
        if (language == TypingLanguage.English) CONTRACTIONS else SPANISH_ACCENTS

    /** The user's own words by lowercase form. They are left alone by autocorrect and offered as suggestions. */
    @Volatile
    private var mine: Map<String, String> = emptyMap()

    fun setMyWords(words: List<String>) {
        mine = words.associateBy { it.lowercase(Locale.ROOT) }
    }

    private data class LookupKey(val word: String, val maxCost: Double)
    private val cache = object : LinkedHashMap<LookupKey, List<Candidate>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LookupKey, List<Candidate>>) = size > 64
    }

    private var cacheEpoch = 0L

    internal fun clearLookupCache() {
        synchronized(cache) {
            cache.clear()
            cacheEpoch++
        }
    }

    internal fun contextBoost(word: String, context: TypingContext): Double =
        bigrams.boost(context.previous, word) + ln(1.0 + (context.learned[word] ?: 0)) * 1.2 +
            if (word in mine) 1.5 else 0.0

    internal fun personalSwipeWords(context: TypingContext): List<String> =
        (mine.keys.take(512) + context.learned.filterValues { it >= 3 }.keys.take(512)).distinct()

    internal fun personalDisplay(word: String): String = mine[word] ?: word

    /** Words to show above the keys, including a few likely followers after a completed word. */
    fun suggest(typed: String, limit: Int = 3, context: TypingContext = TypingContext()): List<String> {
        if (limit <= 0) return emptyList()
        if (typed.isEmpty()) return bigrams.next(context.previous, limit, context.learned)
        val lower = typed.lowercase(Locale.ROOT)
        if (lower.length > MAX_LOOKUP_LENGTH || lower.any { !it.isLetter() && it != '\'' }) return emptyList()
        val out = LinkedHashSet<String>()
        val own = mine
        val protected = lower in own || (context.learned[lower] ?: 0) >= 3
        val known = protected || dictionary.contains(lower)
        if (known || lower.length > 1) out.add(lower)
        val fix = if (protected) null else spellingForms[lower] ?: correction(lower, context)
        if (fix != null) out.add(fix)
        own.keys.filter { it.startsWith(lower) && it != lower }.sortedBy { it.length }.take(2).forEach(out::add)
        context.learned.entries.filter { it.key.startsWith(lower) && it.key != lower && it.value >= 2 }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length })
            .take(2).forEach { out.add(it.key) }
        for (w in completions(lower, limit + 2, context)) out.add(w)
        if (out.size < limit && lower.length > 2) {
            for (c in ranked(lower, SUGGEST_MAX_COST, context).take(limit + 2)) out.add(c.word)
        }
        return out.take(limit).map { own[it] ?: matchCase(it, typed) }
    }

    fun correct(typed: String): String? = correct(typed, TypingContext())

    /** Fixes clear spelling slips without replacing personal vocabulary or valid everyday words. */
    fun correct(typed: String, context: TypingContext): String? {
        if (language == TypingLanguage.English && typed == "i") return "I"
        if (typed.length !in 2..MAX_LOOKUP_LENGTH || typed.any { !it.isLetter() && it != '\'' }) return null
        val lower = typed.lowercase(Locale.ROOT)
        if (lower in mine || (context.learned[lower] ?: 0) >= 3) return null
        if (language == TypingLanguage.English && lower.startsWith("i'")) return if (typed[0] == 'i') "I" + typed.substring(1) else null
        spellingForms[lower]?.let { return matchCase(it, typed) }
        if (lower.contains('\'')) return null
        return correction(lower, context)?.let { matchCase(it, typed) }
    }

    private fun correction(lower: String, context: TypingContext): String? {
        if (lower.length !in 2..MAX_LOOKUP_LENGTH) return null
        val typedCount = dictionary.count(lower)
        val mode = context.mode
        if (typedCount > 0 && (language == TypingLanguage.Spanish || mode == CorrectionMode.Conservative || typedCount.toDouble() * RARE_RATIO >= dictionary.highestCount)) return null
        val ceiling = maxCostFor(lower.length) + when (mode) {
            CorrectionMode.Conservative -> -0.1
            CorrectionMode.Balanced -> 0.0
            CorrectionMode.Aggressive -> if (lower.length >= 4) 0.4 else 0.0
        }
        val best = ranked(lower, ceiling, context).firstOrNull { it.word != lower } ?: return null
        val bestCount = dictionary.count(best.word)
        if (typedCount > 0) {
            val slip = best.cost <= 0.65
            return if (slip && typedCount.toDouble() * RARE_RATIO < bestCount) best.word else null
        }
        val minCount = when (mode) {
            CorrectionMode.Conservative -> 2 * language.minimumCorrectionCount
            CorrectionMode.Balanced -> language.minimumCorrectionCount
            CorrectionMode.Aggressive -> language.minimumCorrectionCount / 2
        }
        return if (bestCount >= minCount || (context.learned[best.word] ?: 0) >= 3) best.word else null
    }

    private fun ranked(lower: String, maxCost: Double, context: TypingContext): List<Candidate> {
        val list = candidates(lower, maxCost)
        if (context.previous == null && context.learned.isEmpty()) return list
        return list.sortedByDescending { it.score + contextBoost(it.word, context) }
    }

    /** Length and letter masks are necessary conditions; the weighted distance still decides every match. */
    fun candidates(lower: String, maxCost: Double): List<Candidate> {
        if (lower.isEmpty() || lower.length > MAX_LOOKUP_LENGTH || !maxCost.isFinite() || maxCost < 0) return emptyList()
        val key = LookupKey(lower, maxCost)
        val epoch = synchronized(cache) {
            cache[key]?.let { return it }
            cacheEpoch
        }
        val out = ArrayList<Candidate>()
        val n = lower.length
        val mask = WordDictionary.letterMask(lower)
        val maxDifferent = (floor(maxCost / 0.55) * 2).toInt().coerceAtMost(26)
        val buffers = EditBuffers(n + 3)
        for (length in maxOf(1, n - 2)..n + 2) {
            for (i in dictionary.indexesOfLength(length)) {
                if (Integer.bitCount(mask xor dictionary.maskAt(i)) > maxDifferent) continue
                val w = dictionary.wordAt(i)
                val cost = editCost(lower, w, maxCost, buffers, language)
                if (cost > maxCost) continue
                val first = if (w[0] == lower[0]) 0.0 else 0.4
                out.add(Candidate(w, cost, dictionary.logCountAt(i) - COST_WEIGHT * (cost + first)))
            }
        }
        val result = out.sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.word })
        // Keep only small results; huge candidate lists should never occupy the cache.
        if (result.size <= 128) synchronized(cache) {
            if (epoch == cacheEpoch) cache[key] = result
        }
        return result
    }

    private fun completions(lower: String, limit: Int, context: TypingContext): List<String> {
        if (lower.isEmpty() || limit <= 0) return emptyList()
        val top = ArrayList<Pair<String, Double>>(limit)
        for (i in dictionary.prefixRange(lower)) {
            val word = dictionary.wordAt(i)
            if (word == lower) continue
            val score = dictionary.logCountAt(i) + contextBoost(word, context)
            val insert = top.indexOfFirst { it.second < score }.let { if (it < 0) top.size else it }
            if (insert < limit) {
                top.add(insert, word to score)
                if (top.size > limit) top.removeAt(top.lastIndex)
            }
        }
        return top.map { it.first }
    }

    private fun maxCostFor(length: Int): Double = when {
        length <= 2 -> 0.6
        length <= 4 -> 1.0
        else -> 1.6
    }

    companion object {
        private const val COST_WEIGHT = 6.0
        private const val MAX_LOOKUP_LENGTH = 40
        private const val SUGGEST_MAX_COST = 1.6
        private const val RARE_RATIO = 2000

        // Unambiguous missing accents in frequent Spanish words. Valid pairs such as si/sí and ano/año
        // are deliberately left to the user, since a different accent can change the meaning.
        private val SPANISH_ACCENTS = mapOf(
            "manana" to "mañana", "espanol" to "español", "tambien" to "también",
            "despues" to "después", "adios" to "adiós", "telefono" to "teléfono",
            "musica" to "música", "camion" to "camión", "corazon" to "corazón",
            "facil" to "fácil", "dificil" to "difícil", "miercoles" to "miércoles",
            "sabado" to "sábado",
            "informacion" to "información", "atencion" to "atención",
        )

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
        internal fun editCost(a: String, b: String, limit: Double): Double = editCost(a, b, limit, EditBuffers(b.length + 1), TypingLanguage.English)

        private class EditBuffers(size: Int) {
            val twoBack = DoubleArray(size)
            val previous = DoubleArray(size)
            val current = DoubleArray(size)
        }

        private fun spanishAdjacent(a: Char, b: Char): Boolean {
            val first = TypingLanguage.foldVowel(a)
            val second = TypingLanguage.foldVowel(b)
            if (first == 'ñ') return second in "lop"
            if (second == 'ñ') return first in "lop"
            return KeyGrid.adjacent(first, second)
        }

        private fun editCost(a: String, b: String, limit: Double, buffers: EditBuffers, language: TypingLanguage): Double {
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
                        language == TypingLanguage.Spanish && TypingLanguage.foldVowel(ca) == TypingLanguage.foldVowel(cb) -> 0.28
                        language == TypingLanguage.Spanish && spanishAdjacent(ca, cb) -> 0.55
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
