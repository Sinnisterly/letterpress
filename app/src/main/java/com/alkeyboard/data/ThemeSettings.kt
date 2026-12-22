package com.alkeyboard.data

/** A page reset changes only the controls shown on that page. Personal data is never part of it. */
enum class ThemePage { Appearance, Fonts, KeyLayout, Typing, Extras }

fun KeyboardSettings.resetThemePage(page: ThemePage): KeyboardSettings {
    val d = KeyboardSettings()
    return when (page) {
        ThemePage.Appearance -> withoutBackgroundEffects().copy(
            inputColor = d.inputColor, actionColor = d.actionColor, tintColor = d.tintColor,
            showKeyBackgrounds = d.showKeyBackgrounds, keyFillAlpha = d.keyFillAlpha, keyRadiusDp = d.keyRadiusDp,
            showSecondary = d.showSecondary, adaptiveContrast = d.adaptiveContrast, pressedFeedback = d.pressedFeedback,
            animateBackground = d.animateBackground, activeProfile = null,
        )
        ThemePage.Fonts -> copy(fontFile = null, fontScale = d.fontScale, textEffect = d.textEffect,
            effectIntensity = d.effectIntensity, effectAuto = d.effectAuto, effectColor = d.effectColor,
            outlineWidth = d.outlineWidth, effectBlur = d.effectBlur, effectDistance = d.effectDistance,
            effectAngle = d.effectAngle, subTextScale = d.subTextScale, spaceLabelScale = d.spaceLabelScale, activeProfile = null)
        ThemePage.KeyLayout -> copy(keyMap = d.keyMap, heightScale = d.heightScale, bottomPaddingDp = d.bottomPaddingDp,
            numberRow = d.numberRow, oneHanded = d.oneHanded, oneHandWidth = d.oneHandWidth, holdDelayMs = d.holdDelayMs,
            spaceLabel = typingLanguage.label, activeProfile = null)
        ThemePage.Typing -> copy(suggestions = d.suggestions, autocorrect = d.autocorrect, correctionMode = d.correctionMode,
            autoCapitalize = d.autoCapitalize, swipe = d.swipe, doubleSpacePeriod = d.doubleSpacePeriod,
            haptics = d.haptics, hapticLevel = d.hapticLevel, keySound = d.keySound, soundVolume = d.soundVolume)
        ThemePage.Extras -> copy(toolbar = d.toolbar, combineStrips = d.combineStrips, toolLabels = d.toolLabels,
            stripHeightDp = d.stripHeightDp, toolClipboard = d.toolClipboard, toolEdit = d.toolEdit,
            toolTranslate = d.toolTranslate, toolSwitch = d.toolSwitch, toolSettings = d.toolSettings,
            translateWifiOnly = d.translateWifiOnly, clipboardExpiry = d.clipboardExpiry, emojiTheme = d.emojiTheme, activeProfile = null)
    }
}
