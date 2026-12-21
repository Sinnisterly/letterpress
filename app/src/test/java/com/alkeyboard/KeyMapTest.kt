package com.alkeyboard

import com.alkeyboard.data.DefaultLayout
import com.alkeyboard.data.KeyMap
import com.alkeyboard.data.KeyOverride
import com.alkeyboard.data.formatHexColor
import com.alkeyboard.data.parseHexColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Robolectric supplies a working org.json, which plain JVM tests do not have. */
@RunWith(RobolectricTestRunner::class)
class KeyMapTest {
    @Test
    fun defaultLayoutMatchesTheSpecification() {
        val rows = DefaultLayout.rows
        assertEquals("qwertyuiop", rows[0].joinToString("") { it.primary })
        assertEquals("1234567890", rows[0].joinToString("") { it.secondary!! })
        assertEquals("asdfghjkl", rows[1].joinToString("") { it.primary })
        assertEquals("@#&*-+=()", rows[1].joinToString("") { it.secondary!! })
        assertEquals("zxcvbnm", rows[2].joinToString("") { it.primary })
        assertEquals("_$\"':;/", rows[2].joinToString("") { it.secondary!! })
    }

    @Test
    fun jsonRoundTripKeepsOverrides() {
        val map = KeyMap.Empty
            .with("q", KeyOverride(primary = "x", secondary = "!"))
            .with("a", KeyOverride(secondary = ""))
        val back = KeyMap.fromJson(map.toJson())
        assertEquals(map, back)
        assertEquals("x", back.resolve(DefaultLayout.byId.getValue("q")).primary)
        assertNull("An empty hold character means no hold character", back.resolve(DefaultLayout.byId.getValue("a")).secondary)
    }

    @Test
    fun settingAKeyBackToItsDefaultRemovesTheOverride() {
        val map = KeyMap.Empty.with("q", KeyOverride(primary = "x")).with("q", KeyOverride(primary = "q"))
        assertTrue(map.isDefault("q"))
        assertEquals("{}", map.toJson())
    }

    @Test
    fun badJsonFallsBackToTheDefaultLayout() {
        assertEquals(KeyMap.Empty, KeyMap.fromJson("not json"))
        assertEquals(KeyMap.Empty, KeyMap.fromJson(null))
        assertEquals(KeyMap.Empty, KeyMap.fromJson(""))
    }

    @Test
    fun unknownKeysAndInvalidCharactersAreDropped() {
        val json = """{"nope":{"p":"x"},"q":{"p":"too long"},"w":{"s":"7"}}"""
        val map = KeyMap.fromJson(json)
        assertTrue(map.isDefault("q"))
        assertEquals("7", map.resolve(DefaultLayout.byId.getValue("w")).secondary)
        assertEquals(1, map.overrides.size)
    }

    @Test
    fun keyTextMustBeExactlyOneCharacter() {
        assertTrue(KeyMap.isValidKeyText("a"))
        assertTrue(KeyMap.isValidKeyText("€"))
        assertTrue(KeyMap.isValidKeyText("é"))
        assertTrue(KeyMap.isValidKeyText("😀"))
        assertFalse(KeyMap.isValidKeyText(""))
        assertFalse(KeyMap.isValidKeyText(" "))
        assertFalse(KeyMap.isValidKeyText("ab"))
    }

    @Test
    fun hexColorsParseInAllSupportedForms() {
        assertEquals(0xFF1E3A8A.toInt(), parseHexColor("#1E3A8A"))
        assertEquals(0xFF1E3A8A.toInt(), parseHexColor("1e3a8a"))
        assertEquals(0xFFAABBCC.toInt(), parseHexColor("#abc"))
        assertEquals(0x801E3A8A.toInt(), parseHexColor("#801E3A8A"))
        assertEquals(0xFFFFFFFF.toInt(), parseHexColor(" #FFF "))
    }

    @Test
    fun badHexColorsAreRejected() {
        assertNull(parseHexColor(""))
        assertNull(parseHexColor("#"))
        assertNull(parseHexColor("#12"))
        assertNull(parseHexColor("#12345"))
        assertNull(parseHexColor("#GGGGGG"))
        assertNull(parseHexColor("blue"))
    }

    @Test
    fun hexColorsFormatBackToText() {
        assertEquals("#1E3A8A", formatHexColor(0xFF1E3A8A.toInt()))
        assertEquals("#801E3A8A", formatHexColor(0x801E3A8A.toInt()))
    }
}
