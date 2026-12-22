package com.alkeyboard

import androidx.compose.ui.test.click
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.geometry.Offset
import com.alkeyboard.data.TypingLanguage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.up
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import com.alkeyboard.data.KeyMap
import com.alkeyboard.data.KeyOverride
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.ime.InputConnectionEditor
import com.alkeyboard.ime.KeyPreview
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.ShiftState
import com.alkeyboard.ui.keyboard.KeyboardView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LongPressHoldTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var ic: RecordingInputConnection
    private lateinit var controller: KeyboardController

    @Before
    fun setUp() {
        ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        controller = KeyboardController(InputConnectionEditor({ ic }))
        rule.mainClock.autoAdvance = false
    }

    private fun show(settings: KeyboardSettings = KeyboardSettings(haptics = false)) {
        rule.setContent {
            KeyboardView(controller, settings, FontFamily.Default, background = null, applyNavigationInsets = false)
        }
    }

    @Test
    fun holdingQPastTheDelayShowsBubbleAndReleaseInsertsOne() {
        show()
        rule.onNodeWithTag("key-q").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(250)
        assertNull("Bubble must not appear before the delay", controller.state.value.preview)

        rule.mainClock.advanceTimeBy(100)
        assertEquals(KeyPreview("q", "1"), controller.state.value.preview)
        rule.onNodeWithTag("preview-bubble").assertExists()
        assertEquals("", ic.text)

        rule.onNodeWithTag("key-q").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("1", ic.text)
        assertEquals(listOf("1"), ic.commits)
        assertNull(controller.state.value.preview)
        rule.onNodeWithTag("preview-bubble").assertDoesNotExist()
    }

    @Test
    fun releasingBeforeTheDelayTypesTheLetter() {
        show()
        rule.onNodeWithTag("key-q").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(120)
        rule.onNodeWithTag("key-q").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("q", ic.text)
        assertNull(controller.state.value.preview)
    }

    @Test
    fun theHoldDelaySettingIsRespected() {
        show(KeyboardSettings(haptics = false, holdDelayMs = 500))
        rule.onNodeWithTag("key-w").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(400)
        assertNull(controller.state.value.preview)
        rule.mainClock.advanceTimeBy(150)
        assertEquals(KeyPreview("w", "2"), controller.state.value.preview)
        rule.onNodeWithTag("key-w").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("2", ic.text)
    }

    @Test
    fun holdCharacterIsNotAffectedByShift() {
        show()
        controller.tapShift()
        rule.onNodeWithTag("key-e").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(350)
        rule.onNodeWithTag("key-e").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("3", ic.text)
        assertEquals(ShiftState.Once, controller.state.value.shift)
    }

    @Test
    fun slidingAcrossTheTrayInsertsAnAccentInsteadOfTheDefault() {
        show()
        val key = rule.onNodeWithTag("key-e")
        key.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(350)
        rule.onNodeWithTag("hold-choice-1").assertExists()
        val width = key.fetchSemanticsNode().boundsInRoot.width
        key.performTouchInput { moveBy(Offset(width * 1.15f, 0f)); up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("é", ic.text)
        assertNull(controller.state.value.preview)
    }

    @Test
    fun spanishPunctuationHasInvertedMarksOnHold() {
        show(KeyboardSettings(haptics = false, typingLanguage = TypingLanguage.Spanish))
        rule.onNodeWithTag("key-comma").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(350)
        assertEquals(KeyPreview("comma", "¿"), controller.state.value.preview)
        rule.onNodeWithTag("key-comma").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("¿", ic.text)
    }

    @Test
    fun customHoldCharacterIsInserted() {
        val map = KeyMap.Empty.with("q", KeyOverride(secondary = "!"))
        show(KeyboardSettings(haptics = false, keyMap = map))
        rule.onNodeWithTag("key-q").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(350)
        assertEquals(KeyPreview("q", "!"), controller.state.value.preview)
        rule.onNodeWithTag("key-q").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("!", ic.text)
    }

    @Test
    fun keysWithoutAHoldCharacterJustTypeWhenHeld() {
        show()
        rule.onNodeWithTag("key-comma").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(500)
        assertNull(controller.state.value.preview)
        rule.onNodeWithTag("key-comma").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals(",", ic.text)
    }

    @Test
    fun aQuickTapStillTypesAfterAnEarlierHold() {
        show()
        rule.onNodeWithTag("key-q").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(350)
        rule.onNodeWithTag("key-q").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50)
        rule.onNodeWithTag("key-q").performTouchInput { click() }
        rule.mainClock.advanceTimeBy(50)
        assertEquals("1q", ic.text)
    }
}
