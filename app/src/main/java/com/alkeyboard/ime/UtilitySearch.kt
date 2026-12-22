package com.alkeyboard.ime

import java.text.Normalizer
import java.util.Locale

private val diacritics = Regex("\\p{M}+")

internal fun searchKey(text: String): String =
    Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(diacritics, "")

internal fun filterLanguages(
    langs: List<Lang>, query: String, favorites: List<String>, ready: Set<String>,
): List<Lang> {
    val needle = searchKey(query.trim())
    return langs.filter { lang ->
        val locale = Locale.forLanguageTag(lang.code)
        val names = listOf(lang.code, lang.name, locale.getDisplayName(Locale.ENGLISH), locale.getDisplayName(locale))
        names.any { searchKey(it).contains(needle) }
    }.sortedWith(compareBy<Lang> { it.code !in favorites }.thenBy { it.code !in ready }.thenBy { searchKey(it.name) })
}

internal fun clipboardRows(pins: List<String>, recent: List<String>, historyEnabled: Boolean, query: String): List<Pair<String, Boolean>> {
    val needle = searchKey(query.trim())
    val rows = pins.map { it to true } + if (historyEnabled) recent.filterNot { it in pins }.map { it to false } else emptyList()
    return rows.filter { (text, _) -> searchKey(text).contains(needle) }
}
