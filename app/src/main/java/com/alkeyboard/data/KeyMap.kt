package com.alkeyboard.data

import java.text.BreakIterator
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONArray

/** One key on the default letter layout. [secondary] is the character inserted on hold. */
data class KeySpec(
    val id: String,
    val primary: String,
    val secondary: String?,
    val alternates: List<String> = emptyList(),
) {
    val holdChoices: List<String> get() = (listOfNotNull(secondary) + alternates).filter { it.isNotEmpty() }.distinct().take(KeyMap.MAX_HOLD_CHOICES)
}

object DefaultLayout {
    private val accents = mapOf(
        'a' to "á à â ä ã å æ", 'e' to "é è ê ë", 'i' to "í ì î ï", 'o' to "ó ò ô ö õ ø œ",
        'u' to "ú ù û ü", 'n' to "ñ", 'c' to "ç", 's' to "ß š", 'y' to "ý ÿ",
        'z' to "ž ź ż", 'l' to "ł", 'd' to "ð ď", 'r' to "ř",
    )
    private fun row(letters: String, secondaries: String) =
        letters.mapIndexed { i, c ->
            KeySpec(c.toString(), c.toString(), secondaries[i].toString(), accents[c]?.split(' ').orEmpty())
        }

    val rows: List<List<KeySpec>> = listOf(
        row("qwertyuiop", "1234567890"),
        row("asdfghjkl", "@#&*-+=()"),
        row("zxcvbnm", "_\$\"':;/"),
    )
    val comma = KeySpec("comma", ",", null)
    val period = KeySpec("period", ".", null)

    val all: List<KeySpec> = rows.flatten() + comma + period
    val spanishEnye = KeySpec("ñ", "ñ", "~")
    val spanishComma = comma.copy(secondary = "¿", alternates = listOf("¡", ";"))
    val spanishPeriod = period.copy(secondary = "¡", alternates = listOf("¿", "!", "?"))
    val spanishRows = listOf(rows[0], rows[1] + spanishEnye, rows[2])
    val byId: Map<String, KeySpec> = (all + spanishEnye).associateBy { it.id }
}

/**
 * User changes to the default letter layout. A null field means "use the default".
 * An empty [secondary] means "no hold character".
 */
data class KeyOverride(val primary: String? = null, val secondary: String? = null, val alternates: List<String>? = null)

class KeyMap(val overrides: Map<String, KeyOverride>) {

    fun resolve(spec: KeySpec): KeySpec {
        val o = overrides[spec.id] ?: return spec
        val secondary = when {
            o.secondary == null -> spec.secondary
            o.secondary.isEmpty() -> null
            else -> o.secondary
        }
        val alternates = o.alternates ?: if (o.secondary == "") emptyList() else spec.alternates
        return spec.copy(primary = o.primary ?: spec.primary, secondary = secondary, alternates = alternates)
    }

    fun with(id: String, override: KeyOverride, def: KeySpec? = DefaultLayout.byId[id]): KeyMap {
        val next = overrides.toMutableMap()
        val cleaned = KeyOverride(
            primary = override.primary?.takeIf { it != def?.primary },
            secondary = override.secondary?.takeIf { it != (def?.secondary ?: "") },
            alternates = override.alternates?.filter(::isValidKeyText)?.distinct()?.take(MAX_HOLD_CHOICES - 1)
                ?.takeIf { it != def?.alternates || (override.secondary == "" && it.isNotEmpty()) },
        )
        if (cleaned.primary == null && cleaned.secondary == null && cleaned.alternates == null) next.remove(id) else next[id] = cleaned
        return KeyMap(next)
    }

    fun isDefault(id: String) = id !in overrides

    fun toJson(): String {
        val root = JSONObject()
        overrides.forEach { (id, o) ->
            val entry = JSONObject()
            o.primary?.let { entry.put("p", it) }
            o.secondary?.let { entry.put("s", it) }
            o.alternates?.let { values -> entry.put("a", JSONArray().also { array -> values.forEach(array::put) }) }
            root.put(id, entry)
        }
        return root.toString()
    }

    override fun equals(other: Any?) = other is KeyMap && other.overrides == overrides
    override fun hashCode() = overrides.hashCode()

    companion object {
        const val MAX_HOLD_CHOICES = 8
        val Empty = KeyMap(emptyMap())

        /** Bad or unknown JSON falls back to the default layout instead of crashing the keyboard. */
        fun fromJson(json: String?): KeyMap {
            if (json.isNullOrBlank()) return Empty
            return try {
                val root = JSONObject(json)
                val map = buildMap {
                    root.keys().forEach { id ->
                        if (id !in DefaultLayout.byId) return@forEach
                        val e = root.optJSONObject(id) ?: return@forEach
                        val p = (e.opt("p") as? String)?.takeIf(::isValidKeyText)
                        val s = (e.opt("s") as? String)?.takeIf { it.isEmpty() || isValidKeyText(it) }
                        val a = e.optJSONArray("a")?.let { array ->
                            (0 until minOf(array.length(), MAX_HOLD_CHOICES - 1)).mapNotNull { array.opt(it) as? String }
                                .filter(::isValidKeyText).distinct()
                        }
                        if (p != null || s != null || a != null) put(id, KeyOverride(p, s, a))
                    }
                }
                KeyMap(map)
            } catch (_: JSONException) {
                Empty
            }
        }

        /** True for exactly one user-perceived character (an emoji or accented letter counts as one). */
        fun isValidKeyText(text: String): Boolean {
            if (text.isBlank()) return false
            val it = BreakIterator.getCharacterInstance()
            it.setText(text)
            it.next()
            return it.current() == text.length
        }
    }
}
