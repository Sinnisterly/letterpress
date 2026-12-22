package com.alkeyboard.data

/** Bundled language packs stay available offline. Assets and spelling behavior are selected together. */
enum class TypingLanguage(
    val label: String,
    val tag: String,
    val wordAsset: String,
    val phraseAsset: String,
    val extraAsset: String? = null,
    val minimumCorrectionCount: Long,
) {
    English("English", "en", "words_en.txt", "bigrams_en.txt", "words_en_extra.txt", 1_000_000L),
    Spanish("Español", "es", "words_es.txt", "bigrams_es.txt", minimumCorrectionCount = 1_000L),
    ;

    fun swipeLetter(letter: Char): Char = if (this == Spanish) foldVowel(letter) else letter

    companion object {
        fun fromTag(tag: String?): TypingLanguage = entries.firstOrNull { it.tag == tag } ?: English

        /** Accented Spanish vowels share the same physical key; ñ has its own key. */
        fun foldVowel(letter: Char): Char = when (letter) {
            'á' -> 'a'
            'é' -> 'e'
            'í' -> 'i'
            'ó' -> 'o'
            'ú', 'ü' -> 'u'
            else -> letter
        }
    }
}
