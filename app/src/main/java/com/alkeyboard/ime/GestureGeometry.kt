package com.alkeyboard.ime

/** Map stable key IDs to the letters they type now. Ambiguous duplicate letters are not swipe targets. */
internal fun <T> uniqueLetterPositions(positions: Map<String, T>, primary: (String) -> String?): Map<Char, T> {
    val unique = LinkedHashMap<Char, T>()
    val ambiguous = HashSet<Char>()
    for ((id, position) in positions) {
        val letter = primary(id)?.singleOrNull()?.lowercaseChar() ?: continue
        if ((letter !in 'a'..'z' && letter != 'ñ') || letter in ambiguous) continue
        if (letter in unique) {
            ambiguous.add(letter)
            unique.remove(letter)
        } else {
            unique[letter] = position
        }
    }
    return unique
}
