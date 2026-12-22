package com.alkeyboard

import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.ThemeProfileCodec
import com.alkeyboard.data.ThemeProfile
import com.alkeyboard.data.KeyMap
import com.alkeyboard.data.KeyOverride
import com.alkeyboard.data.TypingLanguage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class M4ProfileTest {
    @Test fun themeRoundTripNeverIncludesPersonalTypingOrClipboard() {
        val settings = KeyboardSettings(inputColor = 0xff123456.toInt(), fontScale = 1.3f,
            adaptiveContrast = true, keyMap = KeyMap.Empty.with("q", KeyOverride(primary = "x")),
            myWords = listOf("privateword"), pinnedClips = listOf("secretclip"), learningEnabled = true,
            learnedWords = mapOf("secretword" to 2), typingLanguage = TypingLanguage.Spanish)
        val serialized = ThemeProfileCodec.encode(ThemeProfile("Night", settings))
        assertFalse(serialized.contains("privateword")); assertFalse(serialized.contains("secretclip")); assertFalse(serialized.contains("secretword"))
        val profile = ThemeProfileCodec.decode(serialized)
        val current = KeyboardSettings(myWords = listOf("keepme"), pinnedClips = listOf("keepclip"), learningEnabled = true, learnedWords = mapOf("keepword" to 3))
        val result = profile.applyTo(current)
        assertEquals(settings.inputColor, result.inputColor); assertEquals(settings.fontScale, result.fontScale, .0001f)
        assertEquals(settings.keyMap, result.keyMap); assertTrue(result.adaptiveContrast)
        assertEquals(current.myWords, result.myWords); assertEquals(current.pinnedClips, result.pinnedClips)
        assertEquals(current.learnedWords, result.learnedWords); assertEquals(current.typingLanguage, result.typingLanguage)
    }
    @Test fun invalidVersionAndNonFiniteValuesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { ThemeProfileCodec.decode("{\"version\":99,\"name\":\"Bad\"}") }
        assertThrows(IllegalArgumentException::class.java) { ThemeProfileCodec.decode("{\"version\":1,\"name\":\"Bad\",\"appearance\":{\"fontScale\":\"NaN\"}}") }
    }
    @Test fun profileAcceptsSettingsAtTheirMaximumValues() {
        val max = KeyboardSettings(dim = .8f, fontScale = 1.4f, heightScale = 1.4f, keyFillAlpha = .6f, subTextScale = 1.6f)
        val restored = ThemeProfileCodec.decode(ThemeProfileCodec.encode(ThemeProfile("Max", max))).applyTo(KeyboardSettings())
        assertEquals(max.dim, restored.dim, 0f)
        assertEquals(max.fontScale, restored.fontScale, 0f)
        assertEquals(max.keyFillAlpha, restored.keyFillAlpha, 0f)
    }

    @Test fun utilityPreferencesNeverTravelWithAppearanceProfiles() {
        val theme = KeyboardSettings(translateFavorites = listOf("fr"), translateSource = "fr",
            clipboardExpiry = com.alkeyboard.data.ClipboardExpiry.FifteenMinutes)
        val serialized = ThemeProfileCodec.encode(ThemeProfile("Preview", theme))
        assertFalse(serialized.contains("translateFavorites"))
        assertFalse(serialized.contains("clipboardExpiry"))
        val current = KeyboardSettings(translateFavorites = listOf("es"), translateSource = "auto",
            clipboardExpiry = com.alkeyboard.data.ClipboardExpiry.OneDay)
        val restored = ThemeProfileCodec.decode(serialized).applyTo(current)
        assertEquals(listOf("es"), restored.translateFavorites)
        assertEquals("auto", restored.translateSource)
        assertEquals(com.alkeyboard.data.ClipboardExpiry.OneDay, restored.clipboardExpiry)
    }
}
