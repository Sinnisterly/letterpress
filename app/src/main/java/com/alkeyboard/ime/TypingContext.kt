package com.alkeyboard.ime

import java.io.InputStream
import java.util.Locale
import kotlin.math.ln

enum class CorrectionMode(val label: String) {
    Conservative("Conservative"), Balanced("Balanced"), Aggressive("Aggressive"),
}

/** A snapshot taken from the active editor, never retained as a writing history. */
data class TypingContext(
    val previous: String? = null,
    val mode: CorrectionMode = CorrectionMode.Balanced,
    val learned: Map<String, Int> = emptyMap(),
)

/** The most frequent followers of each word, with a bounded contribution to the ranking. */
class BigramModel private constructor(private val followers: Map<String, List<Pair<String, Long>>>) {
    fun next(previous: String?, limit: Int, learned: Map<String, Int> = emptyMap()): List<String> {
        val choices = followers[previous?.lowercase(Locale.ROOT)] ?: return emptyList()
        if (limit <= 0) return emptyList()
        val ranked = if (learned.isEmpty()) choices else choices.sortedByDescending {
            ln(it.second.toDouble()) + ln(1.0 + (learned[it.first] ?: 0)) * 1.2
        }
        return ranked.take(limit).map { it.first }
    }

    fun boost(previous: String?, word: String): Double {
        val choices = followers[previous?.lowercase(Locale.ROOT)] ?: return 0.0
        val count = choices.firstOrNull { it.first == word }?.second ?: return 0.0
        return (4.0 + ln(count.toDouble() / choices.first().second)).coerceAtLeast(0.0)
    }

    companion object {
        val Empty = BigramModel(emptyMap())

        fun parse(input: InputStream, dictionary: WordDictionary): BigramModel {
            val groups = HashMap<String, MutableMap<String, Long>>()
            input.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val fields = line.split(' ')
                    if (fields.size != 3) return@forEach
                    val (a, b, rawCount) = fields
                    val count = rawCount.toLongOrNull()?.takeIf { it > 0 } ?: return@forEach
                    if (!dictionary.contains(a) || !dictionary.contains(b)) return@forEach
                    val group = groups.getOrPut(a) { HashMap() }
                    group[b] = maxOf(group[b] ?: 0L, count)
                }
            }
            return BigramModel(groups.mapValues { (_, group) ->
                group.entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
                    .take(24).map { it.key to it.value }
            })
        }
    }
}
