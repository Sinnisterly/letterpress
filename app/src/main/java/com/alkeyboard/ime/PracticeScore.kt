package com.alkeyboard.ime

import java.util.Locale

internal data class PracticeScore(val expectedWords: Int, val errors: Int)

/** Word edit distance tolerates a missing or extra word without shifting every following word. */
internal fun practiceScore(target: String, typed: String): PracticeScore {
    fun words(text: String): List<String> = text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}']+")).filter { it.isNotEmpty() }
    val expected = words(target)
    val actual = words(typed)
    var previous = IntArray(actual.size + 1) { it }
    var current = IntArray(actual.size + 1)
    for (i in expected.indices) {
        current[0] = i + 1
        for (j in actual.indices) {
            current[j + 1] = minOf(previous[j + 1] + 1, current[j] + 1, previous[j] + if (expected[i] == actual[j]) 0 else 1)
        }
        val swap = previous
        previous = current
        current = swap
    }
    return PracticeScore(expected.size, previous.last())
}
