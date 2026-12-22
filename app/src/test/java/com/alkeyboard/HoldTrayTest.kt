package com.alkeyboard

import com.alkeyboard.data.DefaultLayout
import com.alkeyboard.data.KeyMap
import com.alkeyboard.data.KeyOverride
import com.alkeyboard.ime.HoldTrayPlacement
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.InputConnectionEditor
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HoldTrayTest {
    @Test
    fun legacySecondaryRemainsTheFirstChoiceAndDisabledHoldStaysDisabled() {
        val map = KeyMap.fromJson("""{"e":{"s":"!"},"a":{"s":""}}""")
        assertEquals("!", map.resolve(DefaultLayout.byId.getValue("e")).holdChoices.first())
        assertTrue(map.resolve(DefaultLayout.byId.getValue("a")).holdChoices.isEmpty())
        assertEquals(map, KeyMap.fromJson(map.toJson()))
    }

    @Test
    fun customAlternatesRoundTripAndPreserveOrder() {
        val map = KeyMap.Empty.with("e", KeyOverride(secondary = "3", alternates = listOf("é", "è", "é", "ê")))
        val restored = KeyMap.fromJson(map.toJson())
        assertEquals(listOf("3", "é", "è", "ê"), restored.resolve(DefaultLayout.byId.getValue("e")).holdChoices)
    }

    @Test
    fun trayClampsToScreenAndKeepsDefaultNearTheKey() {
        val left = HoldTrayPlacement.create(5f, 35f, 360f, 7, 38f)
        assertTrue(left.left >= 0f)
        val right = HoldTrayPlacement.create(326f, 356f, 360f, 7, 38f)
        assertTrue(right.left + right.width <= 360f)
        assertEquals(0, right.choiceAt(341f))
        assertTrue(right.choiceAt(right.left + 1) != 0)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun releasingWithoutSlidingKeepsDefaultAndSlidingChoosesAnAlternative() = runTest {
        val ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        val controller = KeyboardController(InputConnectionEditor({ ic }))
        launch { controller.beginHold("e", listOf("3", "é", "è"), 300) }
        runCurrent()
        advanceTimeBy(301)
        runCurrent()
        controller.endHold("e", "e")
        assertEquals("3", ic.text)
        launch { controller.beginHold("e", listOf("3", "é", "è"), 300) }
        runCurrent()
        advanceTimeBy(301)
        runCurrent()
        controller.selectHold("e", 2)
        assertEquals("è", controller.state.value.preview?.text)
        controller.endHold("e", "e")
        assertEquals("3è", ic.text)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun shiftedAccentUsesUppercaseWhileDefaultHoldRemainsLiteral() = runTest {
        val ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        val controller = KeyboardController(InputConnectionEditor({ ic }))
        controller.tapShift()
        launch { controller.beginHold("e", listOf("3", "é"), 300) }
        runCurrent()
        advanceTimeBy(301)
        runCurrent()
        controller.selectHold("e", 1)
        controller.endHold("e", "e")
        assertEquals("É", ic.text)
    }
}
