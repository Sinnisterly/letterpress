package com.alkeyboard.data

import org.json.JSONObject

/** Only appearance, layout and toolbar preferences travel with a theme. Media is stored separately. */
data class ThemeProfile(val name: String, val appearance: KeyboardSettings, val fontName: String? = null, val hasBackground: Boolean = false, val hasSource: Boolean = false,
    val spaceLabelFollowsLanguage: Boolean = appearance.spaceLabel == appearance.typingLanguage.label,
) {
    fun applyTo(current: KeyboardSettings, background: String? = null, font: String? = null): KeyboardSettings = current.copy(
        inputColor = appearance.inputColor,
        actionColor = appearance.actionColor,
        tintColor = appearance.tintColor,
        effectColor = appearance.effectColor,
        showKeyBackgrounds = appearance.showKeyBackgrounds,
        showSecondary = appearance.showSecondary,
        adaptiveContrast = appearance.adaptiveContrast,
        pressedFeedback = appearance.pressedFeedback,
        animateBackground = appearance.animateBackground,
        invert = appearance.invert,
        effectAuto = appearance.effectAuto,
        toolbar = appearance.toolbar,
        combineStrips = appearance.combineStrips,
        toolClipboard = appearance.toolClipboard,
        toolEdit = appearance.toolEdit,
        toolTranslate = appearance.toolTranslate,
        toolSwitch = appearance.toolSwitch,
        toolSettings = appearance.toolSettings,
        numberRow = appearance.numberRow,
        dim = appearance.dim,
        blur = appearance.blur,
        fontScale = appearance.fontScale,
        effectIntensity = appearance.effectIntensity,
        heightScale = appearance.heightScale,
        vignette = appearance.vignette,
        vignetteSize = appearance.vignetteSize,
        bottomShade = appearance.bottomShade,
        saturation = appearance.saturation,
        brightness = appearance.brightness,
        contrast = appearance.contrast,
        hue = appearance.hue,
        sepia = appearance.sepia,
        tintAmount = appearance.tintAmount,
        grain = appearance.grain,
        pixelate = appearance.pixelate,
        outlineWidth = appearance.outlineWidth,
        effectBlur = appearance.effectBlur,
        effectDistance = appearance.effectDistance,
        effectAngle = appearance.effectAngle,
        stripHeightDp = appearance.stripHeightDp,
        oneHandWidth = appearance.oneHandWidth,
        keyRadiusDp = appearance.keyRadiusDp,
        keyFillAlpha = appearance.keyFillAlpha,
        subTextScale = appearance.subTextScale,
        spaceLabelScale = appearance.spaceLabelScale,
        bottomPaddingDp = appearance.bottomPaddingDp,
        holdDelayMs = appearance.holdDelayMs,
        textEffect = appearance.textEffect,
        toolLabels = appearance.toolLabels,
        oneHanded = appearance.oneHanded,
        emojiTheme = appearance.emojiTheme,
        spaceLabel = if (spaceLabelFollowsLanguage) current.typingLanguage.label else appearance.spaceLabel,
        keyMap = appearance.keyMap,
        backgroundFile = background, fontFile = font, activeProfile = name,
        fontRevision = current.fontRevision + 1,
    )
}

object ThemeProfileCodec {
    const val MAX_MANIFEST_BYTES = 64 * 1024
    fun validName(name: String) = name.length in 1..60 && name.none { it.isISOControl() }

    fun encode(profile: ThemeProfile): String {
        require(validName(profile.name))
        val s = profile.appearance
        val appearance = JSONObject().apply {
            put("inputColor", s.inputColor)
            put("actionColor", s.actionColor)
            put("tintColor", s.tintColor)
            put("effectColor", s.effectColor)
            put("showKeyBackgrounds", s.showKeyBackgrounds)
            put("showSecondary", s.showSecondary)
            put("adaptiveContrast", s.adaptiveContrast)
            put("pressedFeedback", s.pressedFeedback)
            put("animateBackground", s.animateBackground)
            put("invert", s.invert)
            put("effectAuto", s.effectAuto)
            put("toolbar", s.toolbar)
            put("combineStrips", s.combineStrips)
            put("toolClipboard", s.toolClipboard)
            put("toolEdit", s.toolEdit)
            put("toolTranslate", s.toolTranslate)
            put("toolSwitch", s.toolSwitch)
            put("toolSettings", s.toolSettings)
            put("numberRow", s.numberRow)
            put("dim", s.dim.toDouble())
            put("blur", s.blur.toDouble())
            put("fontScale", s.fontScale.toDouble())
            put("effectIntensity", s.effectIntensity.toDouble())
            put("heightScale", s.heightScale.toDouble())
            put("vignette", s.vignette.toDouble())
            put("vignetteSize", s.vignetteSize.toDouble())
            put("bottomShade", s.bottomShade.toDouble())
            put("saturation", s.saturation.toDouble())
            put("brightness", s.brightness.toDouble())
            put("contrast", s.contrast.toDouble())
            put("hue", s.hue.toDouble())
            put("sepia", s.sepia.toDouble())
            put("tintAmount", s.tintAmount.toDouble())
            put("grain", s.grain.toDouble())
            put("pixelate", s.pixelate.toDouble())
            put("outlineWidth", s.outlineWidth.toDouble())
            put("effectBlur", s.effectBlur.toDouble())
            put("effectDistance", s.effectDistance.toDouble())
            put("effectAngle", s.effectAngle.toDouble())
            put("stripHeightDp", s.stripHeightDp.toDouble())
            put("oneHandWidth", s.oneHandWidth.toDouble())
            put("keyRadiusDp", s.keyRadiusDp.toDouble())
            put("keyFillAlpha", s.keyFillAlpha.toDouble())
            put("subTextScale", s.subTextScale.toDouble())
            put("spaceLabelScale", s.spaceLabelScale.toDouble())
            put("bottomPaddingDp", s.bottomPaddingDp)
            put("holdDelayMs", s.holdDelayMs)
            put("textEffect", s.textEffect.name)
            put("toolLabels", s.toolLabels.name)
            put("oneHanded", s.oneHanded.name)
            put("emojiTheme", s.emojiTheme.name)
            put("spaceLabel", s.spaceLabel)
            put("keyMap", s.keyMap.toJson())
        }
        return JSONObject().apply {
            put("version", 1)
            put("name", profile.name)
            put("appearance", appearance)
            profile.fontName?.let { put("fontName", it) }
            put("hasBackground", profile.hasBackground)
            put("hasSource", profile.hasSource)
            put("spaceLabelFollowsLanguage", profile.spaceLabelFollowsLanguage)
        }.toString()
    }

    fun decode(text: String): ThemeProfile {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_MANIFEST_BYTES)
        try {
            val root = JSONObject(text)
            require(root.getInt("version") == 1) { "Unsupported theme version" }
            val name = root.getString("name").trim()
            require(validName(name)) { "Invalid profile name" }
            val a = root.getJSONObject("appearance")
            val d = KeyboardSettings()
            fun number(key: String, default: Double): Double {
                if (!a.has(key)) return default
                return (a.get(key) as? Number)?.toDouble()?.takeIf(Double::isFinite) ?: throw IllegalArgumentException("Invalid $key")
            }
            fun bool(key: String, default: Boolean) = if (a.has(key)) a.get(key) as? Boolean ?: throw IllegalArgumentException("Invalid $key") else default
            fun string(key: String, default: String) = if (a.has(key)) a.get(key) as? String ?: throw IllegalArgumentException("Invalid $key") else default
            val settings = KeyboardSettings(
                inputColor = number("inputColor", d.inputColor.toDouble()).also { require(it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() && it % 1.0 == 0.0) }.toInt(),
                actionColor = number("actionColor", d.actionColor.toDouble()).also { require(it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() && it % 1.0 == 0.0) }.toInt(),
                tintColor = number("tintColor", d.tintColor.toDouble()).also { require(it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() && it % 1.0 == 0.0) }.toInt(),
                effectColor = number("effectColor", d.effectColor.toDouble()).also { require(it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() && it % 1.0 == 0.0) }.toInt(),
                showKeyBackgrounds = bool("showKeyBackgrounds", d.showKeyBackgrounds),
                showSecondary = bool("showSecondary", d.showSecondary),
                adaptiveContrast = bool("adaptiveContrast", d.adaptiveContrast),
                pressedFeedback = bool("pressedFeedback", d.pressedFeedback),
                animateBackground = bool("animateBackground", d.animateBackground),
                invert = bool("invert", d.invert),
                effectAuto = bool("effectAuto", d.effectAuto),
                toolbar = bool("toolbar", d.toolbar),
                combineStrips = bool("combineStrips", d.combineStrips),
                toolClipboard = bool("toolClipboard", d.toolClipboard),
                toolEdit = bool("toolEdit", d.toolEdit),
                toolTranslate = bool("toolTranslate", d.toolTranslate),
                toolSwitch = bool("toolSwitch", d.toolSwitch),
                toolSettings = bool("toolSettings", d.toolSettings),
                numberRow = bool("numberRow", d.numberRow),
                dim = number("dim", d.dim.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..0.8f) },
                blur = number("blur", d.blur.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..24.0f) },
                fontScale = number("fontScale", d.fontScale.toDouble()).toFloat().also { require(it.isFinite() && it in 0.7f..1.4f) },
                effectIntensity = number("effectIntensity", d.effectIntensity.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                heightScale = number("heightScale", d.heightScale.toDouble()).toFloat().also { require(it.isFinite() && it in 0.75f..1.4f) },
                vignette = number("vignette", d.vignette.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                vignetteSize = number("vignetteSize", d.vignetteSize.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                bottomShade = number("bottomShade", d.bottomShade.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                saturation = number("saturation", d.saturation.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..2.0f) },
                brightness = number("brightness", d.brightness.toDouble()).toFloat().also { require(it.isFinite() && it in -0.5f..0.5f) },
                contrast = number("contrast", d.contrast.toDouble()).toFloat().also { require(it.isFinite() && it in 0.5f..1.5f) },
                hue = number("hue", d.hue.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..360.0f) },
                sepia = number("sepia", d.sepia.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                tintAmount = number("tintAmount", d.tintAmount.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                grain = number("grain", d.grain.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                pixelate = number("pixelate", d.pixelate.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..1.0f) },
                outlineWidth = number("outlineWidth", d.outlineWidth.toDouble()).toFloat().also { require(it.isFinite() && it in 0.5f..6.0f) },
                effectBlur = number("effectBlur", d.effectBlur.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..16.0f) },
                effectDistance = number("effectDistance", d.effectDistance.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..8.0f) },
                effectAngle = number("effectAngle", d.effectAngle.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..360.0f) },
                stripHeightDp = number("stripHeightDp", d.stripHeightDp.toDouble()).toFloat().also { require(it.isFinite() && it in 28.0f..64.0f) },
                oneHandWidth = number("oneHandWidth", d.oneHandWidth.toDouble()).toFloat().also { require(it.isFinite() && it in 0.6f..0.95f) },
                keyRadiusDp = number("keyRadiusDp", d.keyRadiusDp.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..20.0f) },
                keyFillAlpha = number("keyFillAlpha", d.keyFillAlpha.toDouble()).toFloat().also { require(it.isFinite() && it in 0.0f..0.6f) },
                subTextScale = number("subTextScale", d.subTextScale.toDouble()).toFloat().also { require(it.isFinite() && it in 0.5f..1.6f) },
                spaceLabelScale = number("spaceLabelScale", d.spaceLabelScale.toDouble()).toFloat().also { require(it.isFinite() && it in 0.5f..1.6f) },
                bottomPaddingDp = number("bottomPaddingDp", d.bottomPaddingDp.toDouble()).also { require(it in 0.0..48.0 && it % 1.0 == 0.0) }.toInt(),
                holdDelayMs = number("holdDelayMs", d.holdDelayMs.toDouble()).also { require(it in 200.0..600.0 && it % 1.0 == 0.0) }.toInt(),
                textEffect = enumValueOf<TextEffect>(string("textEffect", d.textEffect.name)),
                toolLabels = enumValueOf<ToolLabels>(string("toolLabels", d.toolLabels.name)),
                oneHanded = enumValueOf<OneHanded>(string("oneHanded", d.oneHanded.name)),
                emojiTheme = enumValueOf<EmojiTheme>(string("emojiTheme", d.emojiTheme.name)),
                spaceLabel = string("spaceLabel", d.spaceLabel).also { require(it.length <= KeyboardSettings.MAX_SPACE_LABEL) },
                keyMap = KeyMap.fromJson(string("keyMap", "{}").also { require(it.length <= 12000) }),
            )
            val font = if (root.has("fontName")) root.getString("fontName").also {
                require(it.matches(Regex("[A-Za-z0-9._ -]{1,80}\\.(?i:ttf|otf)")) && !it.startsWith('.')) { "Invalid font name" }
            } else null
            val hasBackground = root.optBoolean("hasBackground")
            val hasSource = root.optBoolean("hasSource")
            require(!hasSource || hasBackground)
            return ThemeProfile(name, settings, font, hasBackground, hasSource, root.optBoolean("spaceLabelFollowsLanguage", settings.spaceLabel == TypingLanguage.English.label))
        } catch (e: Exception) { throw IllegalArgumentException("Invalid theme profile: ${e.message.orEmpty().take(100)}", e) }
    }
}
