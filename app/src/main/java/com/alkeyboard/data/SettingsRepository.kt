package com.alkeyboard.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.alkeyboard.ime.CorrectionMode
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.map

/** One instance per process. The keyboard service and the settings app share it, so edits show up live. */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "keyboard_settings")

fun Context.settingsRepository() = SettingsRepository(applicationContext.settingsDataStore)

class SettingsRepository(
    private val store: DataStore<Preferences>,
    private val clipCipher: ClipCipher = ClipCipher.Keystore,
) {

    val settings: Flow<KeyboardSettings> = store.data.retryWhen { error, attempt ->
        if (error !is IOException) false else {
            emit(emptyPreferences())
            delay((1000L shl attempt.coerceAtMost(5).toInt()).coerceAtMost(30_000))
            true
        }
    }.map { it.toSettings() }.flowOn(Dispatchers.IO)

    suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        store.edit { prefs ->
            val previous = prefs.toSettings()
            prefs.write(transform(previous), previous)
        }
    }

    /** A word observation updates only the encrypted vocabulary, not every visual keyboard setting. */
    suspend fun recordLearning(event: LearningEvent) {
        store.edit { prefs ->
            val language = TypingLanguage.fromTag(prefs[K.typingLanguage])
            if (prefs[K.learningEnabled] != true || prefs[K.learningEpoch] != event.epoch || language != event.language) return@edit
            val key = if (language == TypingLanguage.Spanish) K.learnedSpanish else K.learned
            val stored = prefs[key]
            val words = decodeLearned(stored, clipCipher)
            if (stored != null && words.isEmpty()) throw IOException("Saved writing preferences are unavailable.")
            val next = KeyboardSettings(
                typingLanguage = language, learningEnabled = true, learningEpoch = event.epoch,
                learnedWords = if (language == TypingLanguage.English) words else emptyMap(),
                learnedSpanishWords = if (language == TypingLanguage.Spanish) words else emptyMap(),
            ).learn(event).activeLearnedWords
            if (next != words) {
                prefs[key] = encodeLearned(next, clipCipher) ?: throw IOException("Could not encrypt writing preferences.")
            }
        }
    }

    private object K {
        val input = intPreferencesKey("input_color")
        val action = intPreferencesKey("action_color")
        val background = stringPreferencesKey("background_file")
        val dim = floatPreferencesKey("dim")
        val blur = floatPreferencesKey("blur")
        val font = stringPreferencesKey("font_file")
        val fontScale = floatPreferencesKey("font_scale")
        val effect = stringPreferencesKey("text_effect")
        val effectIntensity = floatPreferencesKey("effect_intensity")
        val height = floatPreferencesKey("height_scale")
        val bottom = intPreferencesKey("bottom_padding_dp")
        val hold = intPreferencesKey("hold_delay_ms")
        val keyBackgrounds = booleanPreferencesKey("key_backgrounds")
        val secondary = booleanPreferencesKey("show_secondary")
        val haptics = booleanPreferencesKey("haptics")
        // A new key, so the strip defaults to on for installs that saved the old default of off.
        val suggestions = booleanPreferencesKey("suggestion_strip")
        val autocorrect = booleanPreferencesKey("autocorrect")
        val correctionMode = stringPreferencesKey("correction_mode")
        val typingLanguage = stringPreferencesKey("typing_language")
        val learningEnabled = booleanPreferencesKey("learning_enabled")
        val learningEpoch = longPreferencesKey("learning_epoch")
        val learned = stringPreferencesKey("learned_words")
        val learnedSpanish = stringPreferencesKey("learned_words_es")
        val autoCapitalize = booleanPreferencesKey("auto_capitalize")
        val swipe = booleanPreferencesKey("swipe_typing")
        val keyMap = stringPreferencesKey("key_map")
        val vignette = floatPreferencesKey("vignette")
        val vignetteSize = floatPreferencesKey("vignette_size")
        val bottomShade = floatPreferencesKey("bottom_shade")
        val saturation = floatPreferencesKey("saturation")
        val brightness = floatPreferencesKey("brightness")
        val contrast = floatPreferencesKey("contrast")
        val hue = floatPreferencesKey("hue")
        val sepia = floatPreferencesKey("sepia")
        val tintColor = intPreferencesKey("tint_color")
        val tintAmount = floatPreferencesKey("tint_amount")
        val invert = booleanPreferencesKey("invert")
        val grain = floatPreferencesKey("grain")
        val pixelate = floatPreferencesKey("pixelate")
        val effectAuto = booleanPreferencesKey("effect_auto")
        val effectColor = intPreferencesKey("effect_color")
        val outlineWidth = floatPreferencesKey("outline_width")
        val effectBlur = floatPreferencesKey("effect_blur")
        val effectDistance = floatPreferencesKey("effect_distance")
        val effectAngle = floatPreferencesKey("effect_angle")
        val toolbar = booleanPreferencesKey("toolbar")
        val toolLabels = stringPreferencesKey("tool_labels")
        val combineStrips = booleanPreferencesKey("combine_strips")
        val stripHeightDp = floatPreferencesKey("strip_height")
        val toolClipboard = booleanPreferencesKey("tool_clipboard")
        val toolEdit = booleanPreferencesKey("tool_edit")
        val toolTranslate = booleanPreferencesKey("tool_translate")
        val toolSwitch = booleanPreferencesKey("tool_switch")
        val toolSettings = booleanPreferencesKey("tool_settings")
        val translateSource = stringPreferencesKey("translate_source")
        val translateTarget = stringPreferencesKey("translate_target")
        val numberRow = booleanPreferencesKey("number_row")
        val translateWifiOnly = booleanPreferencesKey("translate_wifi_only")
        val translateFavorites = stringPreferencesKey("translate_favorites")
        val clipboardHistory = booleanPreferencesKey("clipboard_history")
        val clipboardExpiry = stringPreferencesKey("clipboard_expiry")
        val oneHandWidth = floatPreferencesKey("one_hand_width")
        val keyRadiusDp = floatPreferencesKey("key_radius")
        val keyFillAlpha = floatPreferencesKey("key_fill_alpha")
        val spaceLabel = stringPreferencesKey("space_label")
        val subTextScale = floatPreferencesKey("sub_text_scale")
        val spaceLabelScale = floatPreferencesKey("space_label_scale")
        val doubleSpacePeriod = booleanPreferencesKey("double_space_period")
        val keySound = booleanPreferencesKey("key_sound")
        val soundVolume = floatPreferencesKey("sound_volume")
        val oneHanded = stringPreferencesKey("one_hand_side")
        val hapticLevel = stringPreferencesKey("haptic_level")
        val emojiTheme = stringPreferencesKey("emoji_theme")
        val adaptiveContrast = booleanPreferencesKey("adaptive_contrast")
        val pressedFeedback = booleanPreferencesKey("pressed_feedback")
        val animateBackground = booleanPreferencesKey("animate_background")
        val activeProfile = stringPreferencesKey("active_profile")
        val fontRevision = longPreferencesKey("font_revision")
        val pinned = stringPreferencesKey("pinned_clips")
        val myWords = stringPreferencesKey("my_words")
    }

    private fun Preferences.toSettings(): KeyboardSettings {
        val d = KeyboardSettings()
        return KeyboardSettings(
            inputColor = this[K.input] ?: d.inputColor,
            actionColor = this[K.action] ?: d.actionColor,
            backgroundFile = this[K.background],
            dim = (this[K.dim] ?: d.dim).coerceIn(0f, KeyboardSettings.MAX_DIM),
            blur = (this[K.blur] ?: d.blur).coerceIn(0f, KeyboardSettings.MAX_BLUR),
            fontFile = this[K.font],
            fontScale = (this[K.fontScale] ?: d.fontScale)
                .coerceIn(KeyboardSettings.MIN_FONT_SCALE, KeyboardSettings.MAX_FONT_SCALE),
            textEffect = this[K.effect]?.let { n -> TextEffect.entries.firstOrNull { it.name == n } } ?: d.textEffect,
            effectIntensity = (this[K.effectIntensity] ?: d.effectIntensity).coerceIn(0f, 1f),
            heightScale = (this[K.height] ?: d.heightScale)
                .coerceIn(KeyboardSettings.MIN_HEIGHT_SCALE, KeyboardSettings.MAX_HEIGHT_SCALE),
            bottomPaddingDp = (this[K.bottom] ?: d.bottomPaddingDp).coerceIn(0, KeyboardSettings.MAX_BOTTOM_PADDING_DP),
            holdDelayMs = (this[K.hold] ?: d.holdDelayMs)
                .coerceIn(KeyboardSettings.MIN_HOLD_MS, KeyboardSettings.MAX_HOLD_MS),
            showKeyBackgrounds = this[K.keyBackgrounds] ?: d.showKeyBackgrounds,
            showSecondary = this[K.secondary] ?: d.showSecondary,
            haptics = this[K.haptics] ?: d.haptics,
            suggestions = this[K.suggestions] ?: d.suggestions,
            autocorrect = this[K.autocorrect] ?: d.autocorrect,
            correctionMode = this[K.correctionMode]?.let { n -> CorrectionMode.entries.firstOrNull { it.name == n } } ?: d.correctionMode,
            typingLanguage = TypingLanguage.fromTag(this[K.typingLanguage]),
            learningEnabled = this[K.learningEnabled] ?: false,
            learningEpoch = this[K.learningEpoch] ?: 0L,
            learnedWords = if (this[K.learningEnabled] == true) decodeLearned(this[K.learned], clipCipher) else emptyMap(),
            learnedSpanishWords = if (this[K.learningEnabled] == true) decodeLearned(this[K.learnedSpanish], clipCipher) else emptyMap(),
            autoCapitalize = this[K.autoCapitalize] ?: d.autoCapitalize,
            swipe = this[K.swipe] ?: d.swipe,
            keyMap = KeyMap.fromJson(this[K.keyMap]),
            vignette = (this[K.vignette] ?: d.vignette).coerceIn(0f, 1f),
            vignetteSize = (this[K.vignetteSize] ?: d.vignetteSize).coerceIn(0f, 1f),
            bottomShade = (this[K.bottomShade] ?: d.bottomShade).coerceIn(0f, 1f),
            saturation = (this[K.saturation] ?: d.saturation).coerceIn(0f, 2f),
            brightness = (this[K.brightness] ?: d.brightness).coerceIn(-0.5f, 0.5f),
            contrast = (this[K.contrast] ?: d.contrast).coerceIn(0.5f, 1.5f),
            hue = (this[K.hue] ?: d.hue).coerceIn(0f, 360f),
            sepia = (this[K.sepia] ?: d.sepia).coerceIn(0f, 1f),
            tintColor = this[K.tintColor] ?: d.tintColor,
            tintAmount = (this[K.tintAmount] ?: d.tintAmount).coerceIn(0f, 1f),
            invert = this[K.invert] ?: d.invert,
            grain = (this[K.grain] ?: d.grain).coerceIn(0f, 1f),
            pixelate = (this[K.pixelate] ?: d.pixelate).coerceIn(0f, 1f),
            effectAuto = this[K.effectAuto] ?: d.effectAuto,
            effectColor = this[K.effectColor] ?: d.effectColor,
            outlineWidth = (this[K.outlineWidth] ?: d.outlineWidth).coerceIn(0.5f, 6f),
            effectBlur = (this[K.effectBlur] ?: d.effectBlur).coerceIn(0f, 16f),
            effectDistance = (this[K.effectDistance] ?: d.effectDistance).coerceIn(0f, 8f),
            effectAngle = (this[K.effectAngle] ?: d.effectAngle).coerceIn(0f, 360f),
            toolbar = this[K.toolbar] ?: d.toolbar,
            combineStrips = this[K.combineStrips] ?: d.combineStrips,
            toolLabels = this[K.toolLabels]?.let { n -> ToolLabels.entries.firstOrNull { it.name == n } } ?: d.toolLabels,
            stripHeightDp = (this[K.stripHeightDp] ?: d.stripHeightDp).coerceIn(KeyboardSettings.MIN_STRIP_DP, KeyboardSettings.MAX_STRIP_DP),
            toolClipboard = this[K.toolClipboard] ?: d.toolClipboard,
            toolEdit = this[K.toolEdit] ?: d.toolEdit,
            toolTranslate = this[K.toolTranslate] ?: d.toolTranslate,
            toolSwitch = this[K.toolSwitch] ?: d.toolSwitch,
            toolSettings = this[K.toolSettings] ?: d.toolSettings,
            translateSource = this[K.translateSource] ?: d.translateSource,
            translateTarget = this[K.translateTarget] ?: d.translateTarget,
            numberRow = this[K.numberRow] ?: d.numberRow,
            translateWifiOnly = this[K.translateWifiOnly] ?: d.translateWifiOnly,
            translateFavorites = this[K.translateFavorites].orEmpty().split(",").filter { it.matches(Regex("[a-z]{2,3}")) }.distinct().take(12),
            clipboardHistory = this[K.clipboardHistory] ?: d.clipboardHistory,
            clipboardExpiry = ClipboardExpiry.entries.firstOrNull { it.name == this[K.clipboardExpiry] } ?: d.clipboardExpiry,
            oneHandWidth = (this[K.oneHandWidth] ?: d.oneHandWidth).coerceIn(0.6f, 0.95f),
            keyRadiusDp = (this[K.keyRadiusDp] ?: d.keyRadiusDp).coerceIn(0f, 20f),
            keyFillAlpha = (this[K.keyFillAlpha] ?: d.keyFillAlpha).coerceIn(0f, 0.6f),
            spaceLabel = (this[K.spaceLabel] ?: d.spaceLabel).take(KeyboardSettings.MAX_SPACE_LABEL),
            subTextScale = (this[K.subTextScale] ?: d.subTextScale).coerceIn(KeyboardSettings.MIN_SUB_TEXT, KeyboardSettings.MAX_SUB_TEXT),
            spaceLabelScale = (this[K.spaceLabelScale] ?: d.spaceLabelScale).coerceIn(KeyboardSettings.MIN_SUB_TEXT, KeyboardSettings.MAX_SUB_TEXT),
            doubleSpacePeriod = this[K.doubleSpacePeriod] ?: d.doubleSpacePeriod,
            keySound = this[K.keySound] ?: d.keySound,
            soundVolume = (this[K.soundVolume] ?: d.soundVolume).coerceIn(0f, 1f),
            oneHanded = this[K.oneHanded]?.let { n -> OneHanded.entries.firstOrNull { it.name == n } } ?: d.oneHanded,
            hapticLevel = this[K.hapticLevel]?.let { n -> HapticLevel.entries.firstOrNull { it.name == n } } ?: d.hapticLevel,
            emojiTheme = this[K.emojiTheme]?.let { n -> EmojiTheme.entries.firstOrNull { it.name == n } } ?: d.emojiTheme,
            adaptiveContrast = this[K.adaptiveContrast] ?: d.adaptiveContrast,
            pressedFeedback = this[K.pressedFeedback] ?: d.pressedFeedback,
            animateBackground = this[K.animateBackground] ?: d.animateBackground,
            activeProfile = this[K.activeProfile],
            fontRevision = this[K.fontRevision] ?: 0L,
            pinnedClips = decodeClips(this[K.pinned], clipCipher),
            myWords = this[K.myWords].orEmpty().lines().mapNotNull(::cleanWord).distinct().take(KeyboardSettings.MAX_MY_WORDS),
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: KeyboardSettings, previous: KeyboardSettings) {
        this[K.input] = s.inputColor
        this[K.action] = s.actionColor
        if (s.backgroundFile == null) remove(K.background) else this[K.background] = s.backgroundFile
        this[K.dim] = s.dim
        this[K.blur] = s.blur
        if (s.fontFile == null) remove(K.font) else this[K.font] = s.fontFile
        this[K.fontScale] = s.fontScale
        this[K.effect] = s.textEffect.name
        this[K.effectIntensity] = s.effectIntensity
        this[K.height] = s.heightScale
        this[K.bottom] = s.bottomPaddingDp
        this[K.hold] = s.holdDelayMs
        this[K.keyBackgrounds] = s.showKeyBackgrounds
        this[K.secondary] = s.showSecondary
        this[K.haptics] = s.haptics
        this[K.suggestions] = s.suggestions
        this[K.autocorrect] = s.autocorrect
        this[K.correctionMode] = s.correctionMode.name
        this[K.typingLanguage] = s.typingLanguage.tag
        this[K.learningEnabled] = s.learningEnabled
        this[K.learningEpoch] = s.learningEpoch
        if (!s.learningEnabled || s.learningEpoch != previous.learningEpoch) {
            remove(K.learned)
            remove(K.learnedSpanish)
        } else {
            fun writeWords(key: Preferences.Key<String>, next: Map<String, Int>, old: Map<String, Int>) {
                if (next == old) return
                if (this[key] != null && old.isEmpty()) throw IOException("Saved writing preferences are unavailable.")
                if (next.isEmpty()) remove(key) else {
                    this[key] = encodeLearned(next, clipCipher) ?: throw IOException("Could not encrypt writing preferences.")
                }
            }
            writeWords(K.learned, s.learnedWords, previous.learnedWords)
            writeWords(K.learnedSpanish, s.learnedSpanishWords, previous.learnedSpanishWords)
        }
        this[K.autoCapitalize] = s.autoCapitalize
        this[K.swipe] = s.swipe
        this[K.keyMap] = s.keyMap.toJson()
        this[K.vignette] = s.vignette
        this[K.vignetteSize] = s.vignetteSize
        this[K.bottomShade] = s.bottomShade
        this[K.saturation] = s.saturation
        this[K.brightness] = s.brightness
        this[K.contrast] = s.contrast
        this[K.hue] = s.hue
        this[K.sepia] = s.sepia
        this[K.tintColor] = s.tintColor
        this[K.tintAmount] = s.tintAmount
        this[K.invert] = s.invert
        this[K.grain] = s.grain
        this[K.pixelate] = s.pixelate
        this[K.effectAuto] = s.effectAuto
        this[K.effectColor] = s.effectColor
        this[K.outlineWidth] = s.outlineWidth
        this[K.effectBlur] = s.effectBlur
        this[K.effectDistance] = s.effectDistance
        this[K.effectAngle] = s.effectAngle
        this[K.toolbar] = s.toolbar
        this[K.combineStrips] = s.combineStrips
        this[K.toolLabels] = s.toolLabels.name
        this[K.stripHeightDp] = s.stripHeightDp
        this[K.toolClipboard] = s.toolClipboard
        this[K.toolEdit] = s.toolEdit
        this[K.toolTranslate] = s.toolTranslate
        this[K.toolSwitch] = s.toolSwitch
        this[K.toolSettings] = s.toolSettings
        this[K.translateSource] = s.translateSource
        this[K.translateTarget] = s.translateTarget
        this[K.numberRow] = s.numberRow
        this[K.translateWifiOnly] = s.translateWifiOnly
        this[K.translateFavorites] = s.translateFavorites.filter { it.matches(Regex("[a-z]{2,3}")) }.distinct().take(12).joinToString(",")
        this[K.clipboardHistory] = s.clipboardHistory
        this[K.clipboardExpiry] = s.clipboardExpiry.name
        this[K.oneHandWidth] = s.oneHandWidth
        this[K.keyRadiusDp] = s.keyRadiusDp
        this[K.keyFillAlpha] = s.keyFillAlpha
        this[K.spaceLabel] = s.spaceLabel
        this[K.subTextScale] = s.subTextScale
        this[K.spaceLabelScale] = s.spaceLabelScale
        this[K.doubleSpacePeriod] = s.doubleSpacePeriod
        this[K.keySound] = s.keySound
        this[K.soundVolume] = s.soundVolume
        this[K.oneHanded] = s.oneHanded.name
        this[K.hapticLevel] = s.hapticLevel.name
        this[K.emojiTheme] = s.emojiTheme.name
        this[K.adaptiveContrast] = s.adaptiveContrast
        this[K.pressedFeedback] = s.pressedFeedback
        this[K.animateBackground] = s.animateBackground
        if (s.activeProfile == null) remove(K.activeProfile) else this[K.activeProfile] = s.activeProfile
        this[K.fontRevision] = s.fontRevision
        // An unrelated setting must never erase pins if the Keystore is temporarily unavailable.
        val stored = this[K.pinned]
        if (s.pinnedClips != previous.pinnedClips) {
            if (stored?.startsWith(ClipCipher.PREFIX) == true && previous.pinnedClips.isEmpty()) {
                throw IOException("Saved clipboard pins are unavailable. Try again later.")
            }
            val sealed = encodeClips(s.pinnedClips, clipCipher)
            if (s.pinnedClips.isNotEmpty() && sealed.isEmpty()) throw IOException("Could not encrypt clipboard pins.")
            this[K.pinned] = sealed
        } else if (stored != null && !stored.startsWith(ClipCipher.PREFIX) && s.pinnedClips.isNotEmpty()) {
            // Migrate older plaintext pins only when encryption succeeds.
            val sealed = encodeClips(s.pinnedClips, clipCipher)
            if (sealed.isNotEmpty()) this[K.pinned] = sealed
        }
        this[K.myWords] = s.myWords.joinToString("\n")
    }
}

internal fun encodeClips(clips: List<String>, cipher: ClipCipher): String {
    if (clips.isEmpty()) return ""
    val json = org.json.JSONArray().also { arr -> clips.take(KeyboardSettings.MAX_PINNED).forEach(arr::put) }.toString()
    return cipher.seal(json) ?: ""
}

/** Reads sealed clips. Clips saved as plain JSON by an earlier version are still read, then sealed on the next save. */
internal fun decodeClips(stored: String?, cipher: ClipCipher): List<String> {
    if (stored.isNullOrBlank()) return emptyList()
    val json = if (stored.startsWith(ClipCipher.PREFIX)) cipher.open(stored) ?: return emptyList() else stored
    return try {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).map { arr.getString(it) }.take(KeyboardSettings.MAX_PINNED)
    } catch (_: org.json.JSONException) {
        emptyList()
    }
}


internal fun encodeLearned(words: Map<String, Int>, cipher: ClipCipher): String? {
    val json = org.json.JSONObject()
    words.entries.take(MAX_LEARNED_WORDS).forEach { (word, count) -> json.put(word, count) }
    return cipher.seal(json.toString())
}

/** Unlike older pinned clips, learned vocabulary has never had a plaintext storage format. */
internal fun decodeLearned(stored: String?, cipher: ClipCipher): Map<String, Int> {
    if (stored.isNullOrBlank()) return emptyMap()
    val plain = cipher.open(stored) ?: return emptyMap()
    return try {
        val json = org.json.JSONObject(plain)
        buildMap {
            json.keys().asSequence().take(MAX_LEARNED_WORDS).forEach { word ->
                val count = json.optInt(word)
                if (cleanWord(word) == word && word.any(Char::isLetter) && count in 1..MAX_LEARNED_WEIGHT) put(word, count)
            }
        }
    } catch (_: org.json.JSONException) {
        emptyMap()
    }
}
