package com.alkeyboard

import androidx.compose.ui.graphics.Color
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.KeyMap
import com.alkeyboard.data.KeyOverride
import com.alkeyboard.data.TypingLanguage
import com.alkeyboard.data.ThemePage
import com.alkeyboard.data.resetThemePage
import com.alkeyboard.ui.keyboard.compactKeyboardScale
import com.alkeyboard.ui.keyboard.toolbarCapacity
import com.alkeyboard.ui.keyboard.readableColor
import org.junit.Assert.*
import org.junit.Test

class M4AppearanceTest {
    @Test fun appearanceResetLeavesLanguageAndLearningUntouched() {
        val original = KeyboardSettings(inputColor = 123, actionColor = 456, dim = .2f, adaptiveContrast = true,
            fontScale = 1.2f, typingLanguage = TypingLanguage.Spanish, myWords = listOf("friend"), learningEnabled = true,
            learnedWords = mapOf("friend" to 3), pinnedClips = listOf("private"))
        val result = original.resetThemePage(ThemePage.Appearance)
        assertEquals(KeyboardSettings().inputColor, result.inputColor)
        assertEquals(0f, result.dim, 0f)
        assertFalse(result.adaptiveContrast)
        assertEquals(original.fontScale, result.fontScale, 0f)
        assertEquals(original.typingLanguage, result.typingLanguage)
        assertEquals(original.learnedWords, result.learnedWords)
        assertEquals(original.myWords, result.myWords)
        assertEquals(original.pinnedClips, result.pinnedClips)
    }
    @Test fun compactLayoutOnlyReducesHeightWhenNeeded() {
        assertEquals(1f, compactKeyboardScale(1f, 800, 280f), 0f)
        val reduced = compactKeyboardScale(1.3f, 340, 360f)
        assertTrue(reduced in .5f..1f)
    }
    @Test fun toolbarReservesRoomForOverflow() {
        assertEquals(8, toolbarCapacity(400f, 8))
        assertEquals(3, toolbarCapacity(150f, 8))
        assertEquals(0, toolbarCapacity(30f, 8))
    }
    @Test fun adaptiveContrastKeepsReadableColorsAndChangesPoorOnes() {
        assertEquals(Color.Black, readableColor(Color.Black, Color.White))
        assertEquals(Color.Black, readableColor(Color.White, Color.White))
        assertEquals(Color.White, readableColor(Color.Black, Color.Black))
    }
}
