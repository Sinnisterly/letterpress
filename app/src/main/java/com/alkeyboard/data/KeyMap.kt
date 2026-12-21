package com.alkeyboard.data

import java.text.BreakIterator
import org.json.JSONException
import org.json.JSONObject

/** One key on the default letter layout. [secondary] is the character inserted on hold. */
data class KeySpec(val id: String, val primary: String, val secondary: String?)

object DefaultLayout {
    private fun row(letters: String, secondaries: String) =
        letters.mapIndexed { i, c -> KeySpec(c.toString(), c.toString(), secondaries[i].toString()) }

    val rows: List<List<KeySpec>> = listOf(
        row("qwertyuiop", "1234567890"),
        row("asdfghjkl", "@#&*-+=()"),
        row("zxcvbnm", "_\$\"':;/"),
    )
    val comma = KeySpec("comma", ",", null)
    val period = KeySpec("period", ".", null)

    val all: List<KeySpec> = rows.flatten() + comma + period
    val byId: Map<String, KeySpec> = all.associateBy { it.id }
}

/**
 * User changes to the default letter layout. A null field means "use the default".
 * An empty [secondary] means "no hold character".
 */
data class KeyOverride(val primary: String? = null, val secondary: String? = null)

class KeyMap(val overrides: Map<String, KeyOverride>) {

    fun resolve(spec: KeySpec): KeySpec {
        val o = overrides[spec.id] ?: return spec
        val secondary = when {
            o.secondary == null -> spec.secondary
            o.secondary.isEmpty() -> null
            else -> o.secondary
        }
        return spec.copy(primary = o.primary ?: spec.primary, secondary = secondary)
    }

    fun with(id: String, override: KeyOverride): KeyMap {
        val next = overrides.toMutableMap()
        val def = DefaultLayout.byId[id]
        val cleaned = KeyOverride(
            primary = override.primary?.takeIf { it != def?.primary },
            secondary = override.secondary?.takeIf { it != (def?.secondary ?: "") },
        )
        if (cleaned.primary == null && cleaned.secondary == null) next.remove(id) else next[id] = cleaned
        return KeyMap(next)
    }

    fun isDefault(id: String) = id !in overrides

    fun toJson(): String {
        val root = JSONObject()
        overrides.forEach { (id, o) ->
            val entry = JSONObject()
            o.primary?.let { entry.put("p", it) }
            o.secondary?.let { entry.put("s", it) }
            root.put(id, entry)
        }
        return root.toString()
    }

    override fun equals(other: Any?) = other is KeyMap && other.overrides == overrides
    override fun hashCode() = overrides.hashCode()

    companion object {
        val Empty = KeyMap(emptyMap())

        /** Bad or unknown JSON falls back to the default layout instead of crashing the keyboard. */
        fun fromJson(json: String?): KeyMap {
            if (json.isNullOrBlank()) return Empty
            return try {
                val root = JSONObject(json)
                val map = buildMap {
                    root.keys().forEach { id ->
                        if (id !in DefaultLayout.byId) return@forEach
                        val e = root.getJSONObject(id)
                        val p = if (e.has("p")) e.getString("p").takeIf(::isValidKeyText) else null
                        val s = if (e.has("s")) e.getString("s").takeIf { it.isEmpty() || isValidKeyText(it) } else null
                        if (p != null || s != null) put(id, KeyOverride(p, s))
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
