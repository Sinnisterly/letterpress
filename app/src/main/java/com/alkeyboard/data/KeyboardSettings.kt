package com.alkeyboard.data

import com.alkeyboard.ime.CorrectionMode
import java.util.Locale

enum class TextEffect(val label: String) {
    Off("None"), Shadow("Shadow"), Outline("Outline"), Glow("Glow"), Extrude("3D"), Emboss("Emboss"),
}

enum class ToolLabels(val label: String) { Icons("Icons"), Words("Words"), Both("Both") }

enum class HapticLevel(val label: String) { System("System"), Light("Light"), Medium("Medium"), Strong("Strong") }

enum class OneHanded(val label: String) { Off("Off"), Left("Left"), Right("Right") }

enum class ClipboardExpiry(val label: String, val millis: Long) {
    FifteenMinutes("15 min", 15 * 60 * 1000L), OneHour("1 hour", 60 * 60 * 1000L), OneDay("24 hours", 24 * 60 * 60 * 1000L),
}

enum class EmojiTheme(val label: String) { Auto("Auto"), Light("Light"), Dark("Dark") }

/** Immutable snapshot of every user setting. Colors are ARGB ints. */
data class KeyboardSettings(
    val inputColor: Int = DEFAULT_INPUT_COLOR,
    val actionColor: Int = DEFAULT_ACTION_COLOR,
    val backgroundFile: String? = null,
    val dim: Float = 0f,
    val blur: Float = 0f,
    val fontFile: String? = null,
    val fontScale: Float = 1f,
    val textEffect: TextEffect = TextEffect.Shadow,
    val effectIntensity: Float = 0.35f,
    val heightScale: Float = 1f,
    val bottomPaddingDp: Int = 0,
    val holdDelayMs: Int = 300,
    val showKeyBackgrounds: Boolean = false,
    val showSecondary: Boolean = true,
    val haptics: Boolean = true,
    val suggestions: Boolean = true,
    val autocorrect: Boolean = true,
    val correctionMode: CorrectionMode = CorrectionMode.Balanced,
    val typingLanguage: TypingLanguage = TypingLanguage.English,
    val learningEnabled: Boolean = false,
    val learningEpoch: Long = 0,
    val learnedWords: Map<String, Int> = emptyMap(),
    val learnedSpanishWords: Map<String, Int> = emptyMap(),
    val autoCapitalize: Boolean = true,
    val swipe: Boolean = true,
    val keyMap: KeyMap = KeyMap.Empty,
    // Background effects. The neutral value of each leaves the picture untouched.
    val vignette: Float = 0f,
    /** How far the clear middle reaches: 0 is a tight spotlight, 1 darkens only the very corners. */
    val vignetteSize: Float = 0.5f,
    val bottomShade: Float = 0f,
    val saturation: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val hue: Float = 0f,
    val sepia: Float = 0f,
    val tintColor: Int = DEFAULT_TINT_COLOR,
    val tintAmount: Float = 0f,
    val invert: Boolean = false,
    val grain: Float = 0f,
    val pixelate: Float = 0f,
    // Text effect details. With [effectAuto] the color follows the text: dark behind light letters and the reverse.
    val effectAuto: Boolean = true,
    val effectColor: Int = DEFAULT_EFFECT_COLOR,
    val outlineWidth: Float = 1.5f,
    val effectBlur: Float = 4f,
    val effectDistance: Float = 2f,
    val effectAngle: Float = 90f,
    // Toolbar and tools.
    val toolbar: Boolean = true,
    val combineStrips: Boolean = false,
    val toolLabels: ToolLabels = ToolLabels.Icons,
    val stripHeightDp: Float = 40f,
    val toolClipboard: Boolean = true,
    val toolEdit: Boolean = true,
    val toolTranslate: Boolean = false,
    val toolSwitch: Boolean = true,
    val toolSettings: Boolean = true,
    val translateSource: String = "auto",
    val translateTarget: String = "es",
    val translateWifiOnly: Boolean = true,
    val translateFavorites: List<String> = emptyList(),
    val clipboardHistory: Boolean = false,
    val clipboardExpiry: ClipboardExpiry = ClipboardExpiry.OneHour,
    val pinnedClips: List<String> = emptyList(),
    /** Words the user added. They are never autocorrected and are offered as suggestions. */
    val myWords: List<String> = emptyList(),
    // Layout and feel.
    val numberRow: Boolean = false,
    val oneHanded: OneHanded = OneHanded.Off,
    val oneHandWidth: Float = 0.82f,
    val keyRadiusDp: Float = 8f,
    val keyFillAlpha: Float = 0.16f,
    val spaceLabel: String = "English",
    /** Scales the small hold characters above the letters. */
    val subTextScale: Float = 1f,
    /** Scales the language name above "Space". */
    val spaceLabelScale: Float = 0.7f,
    val doubleSpacePeriod: Boolean = true,
    val keySound: Boolean = false,
    val soundVolume: Float = 0.5f,
    val hapticLevel: HapticLevel = HapticLevel.System,
    val emojiTheme: EmojiTheme = EmojiTheme.Auto,
    val adaptiveContrast: Boolean = false,
    val pressedFeedback: Boolean = true,
    val animateBackground: Boolean = true,
    val activeProfile: String? = null,
    val fontRevision: Long = 0,
) {
    /** True when any background effect is active, so the cheap path can skip building a color filter. */
    val hasColorEffects: Boolean
        get() = saturation != 1f || brightness != 0f || contrast != 1f || hue != 0f || sepia != 0f ||
            tintAmount > 0f || invert

    /** How many background effects are switched on, for the dropdown's summary line. */
    val backgroundEffectCount: Int
        get() = listOf(
            dim > 0f, blur > 0f, vignette > 0f, bottomShade > 0f, saturation != 1f, brightness != 0f, contrast != 1f,
            hue != 0f, sepia > 0f, tintAmount > 0f, invert, grain > 0f, pixelate > 0f,
        ).count { it }

    /** Every background effect back at its neutral value. The picture and the tint color stay. */
    fun withoutBackgroundEffects() = copy(
        dim = 0f, blur = 0f, vignette = 0f, vignetteSize = 0.5f, bottomShade = 0f, saturation = 1f, brightness = 0f, contrast = 1f,
        hue = 0f, sepia = 0f, tintAmount = 0f, invert = false, grain = 0f, pixelate = 0f,
    )

    /** Every setting back at its default. Pinned clips stay, since they are saved text and not a setting. */
    fun resetToDefaults() = KeyboardSettings(
        pinnedClips = pinnedClips,
        myWords = myWords,
        fontRevision = fontRevision,
        learningEpoch = if (learningEnabled) learningEpoch + 1 else learningEpoch,
    )

    fun setLearning(enabled: Boolean): KeyboardSettings =
        if (enabled == learningEnabled) this else copy(learningEnabled = enabled, learningEpoch = learningEpoch + 1, learnedWords = emptyMap(), learnedSpanishWords = emptyMap())

    fun clearLearning(): KeyboardSettings = copy(learningEpoch = learningEpoch + 1, learnedWords = emptyMap(), learnedSpanishWords = emptyMap())

    val activeLearnedWords: Map<String, Int> get() =
        if (typingLanguage == TypingLanguage.Spanish) learnedSpanishWords else learnedWords

    fun withTypingLanguage(language: TypingLanguage): KeyboardSettings =
        if (language == typingLanguage) this else copy(
            typingLanguage = language,
            spaceLabel = if (spaceLabel == typingLanguage.label) language.label else spaceLabel,
        )

    /** Store word counts only. The epoch prevents an old queued observation from undoing a reset. */
    fun learn(event: LearningEvent): KeyboardSettings {
        if (!learningEnabled || event.epoch != learningEpoch || event.language != typingLanguage || event.weight !in 1..3) return this
        val word = cleanWord(event.word)?.takeIf { it.any(Char::isLetter) }?.lowercase(Locale.ROOT) ?: return this
        val next = LinkedHashMap(activeLearnedWords)
        val old = next.remove(word) ?: 0
        if (old == MAX_LEARNED_WEIGHT) return this
        if (next.size >= MAX_LEARNED_WORDS) {
            val leastUsed = next.minByOrNull { it.value }?.key
            if (leastUsed != null) next.remove(leastUsed)
        }
        next[word] = (old + event.weight).coerceAtMost(MAX_LEARNED_WEIGHT)
        return if (typingLanguage == TypingLanguage.Spanish) copy(learnedSpanishWords = next) else copy(learnedWords = next)
    }

    /** Adds [input] to My words, newest first. Text that is not a usable word, or a list that is full, changes nothing. */
    fun withWord(input: String): KeyboardSettings {
        val word = cleanWord(input) ?: return this
        val rest = myWords.filterNot { it.equals(word, ignoreCase = true) }
        return if (rest.size >= MAX_MY_WORDS) this else copy(myWords = listOf(word) + rest)
    }

    /** True when the row above the keys is shown: suggestions, the toolbar, or both. */
    val hasStrip: Boolean get() = suggestions || toolbar

    /** Height of everything above the keys: the tool bar and the suggestion bar, or one shared bar when combined. */
    val stripRowsDp: Float
        get() = when {
            combineStrips -> if (suggestions || toolbar) stripHeightDp else 0f
            else -> (if (suggestions) stripHeightDp else 0f) + (if (toolbar) TOOL_ROW_DP else 0f)
        }
    /** Approximate keyboard height in dp, used to shape the background crop. [navigationDp] stands in for the gesture bar. */
    fun keyboardHeightDp(navigationDp: Float = 24f): Float =
        (if (numberRow) 5 else 4) * 56f * heightScale + 10f + bottomPaddingDp + navigationDp + stripRowsDp

    companion object {
        const val DEFAULT_INPUT_COLOR = 0xFF1E3A8A.toInt()
        const val DEFAULT_ACTION_COLOR = 0xFFFFFFFF.toInt()
        const val DEFAULT_TINT_COLOR = 0xFF3B6FD4.toInt()
        const val DEFAULT_EFFECT_COLOR = 0xFF000000.toInt()
        const val MAX_PINNED = 20
        const val MAX_MY_WORDS = 500
        const val MIN_WORD_LENGTH = 2
        const val MAX_WORD_LENGTH = 30
        const val TOOL_ROW_DP = 40f
        const val MIN_STRIP_DP = 28f
        const val MAX_STRIP_DP = 64f
        const val MAX_SPACE_LABEL = 14
        const val MIN_SUB_TEXT = 0.5f
        const val MAX_SUB_TEXT = 1.6f
        const val MIN_HOLD_MS = 200
        const val MAX_HOLD_MS = 600
        const val MAX_DIM = 0.8f
        const val MAX_BLUR = 24f
        const val MIN_FONT_SCALE = 0.7f
        const val MAX_FONT_SCALE = 1.4f
        const val MIN_HEIGHT_SCALE = 0.75f
        const val MAX_HEIGHT_SCALE = 1.4f
        const val MAX_BOTTOM_PADDING_DP = 48
    }
}

const val MAX_LEARNED_WORDS = 512
const val MAX_LEARNED_WEIGHT = 32

data class LearningEvent(val epoch: Long, val word: String, val weight: Int, val language: TypingLanguage = TypingLanguage.English)

/** A word that can go in My words: letters and apostrophes, 2 to 30 characters. Returns null for anything else. */
fun cleanWord(input: String): String? = input.trim().takeIf { w ->
    w.length in KeyboardSettings.MIN_WORD_LENGTH..KeyboardSettings.MAX_WORD_LENGTH && w.all { it.isLetter() || it == '\'' }
}

/** Parses #RGB, #RRGGBB or #AARRGGBB (the # is optional). Returns null for anything else. */
fun parseHexColor(input: String): Int? {
    val hex = input.trim().removePrefix("#")
    if (hex.isEmpty() || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    val expanded = when (hex.length) {
        3 -> hex.map { "$it$it" }.joinToString("")
        6, 8 -> hex
        else -> return null
    }
    val value = expanded.toLong(16)
    return if (expanded.length == 6) (0xFF000000L or value).toInt() else value.toInt()
}

/** Formats an ARGB int as #RRGGBB, or #AARRGGBB when it is not fully opaque. */
fun formatHexColor(color: Int): String =
    if ((color ushr 24) == 0xFF) "#%06X".format(color and 0xFFFFFF) else "#%08X".format(color)
