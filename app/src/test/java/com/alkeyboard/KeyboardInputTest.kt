package com.alkeyboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.up
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.TypingLanguage
import com.alkeyboard.ime.EditorPresentation
import com.alkeyboard.ime.FieldLayout
import com.alkeyboard.ime.TypingPolicy
import androidx.compose.ui.test.onNodeWithText
import com.alkeyboard.ime.InputConnectionEditor
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.Layer
import com.alkeyboard.ime.ShiftState
import com.alkeyboard.ime.SwipeTyper
import com.alkeyboard.ime.WordEngine
import com.alkeyboard.ui.keyboard.KeyboardView
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardInputTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var ic: RecordingInputConnection
    private lateinit var controller: KeyboardController
    private var now = 0L

    @Before
    fun setUp() {
        ic = RecordingInputConnection(ApplicationProvider.getApplicationContext())
        controller = KeyboardController(InputConnectionEditor({ ic }), clock = { now })
    }

    private fun show(settings: KeyboardSettings = KeyboardSettings(haptics = false)) {
        rule.setContent {
            KeyboardView(controller, settings, FontFamily.Default, background = null, applyNavigationInsets = false)
        }
    }

    private fun tap(tag: String) {
        rule.onNodeWithTag(tag).performTouchInput { click() }
        rule.waitForIdle()
    }

    @Test
    fun tappingLettersCommitsThemInOrder() {
        show()
        listOf("key-q", "key-w", "key-e").forEach(::tap)
        assertEquals("qwe", ic.text)
        assertEquals(listOf("q", "w", "e"), ic.commits)
    }

    @Test
    fun overlappingThumbTapsStayIndependentWithSwipeEnabled() {
        val engine = WordEngine(TestDictionary.dictionary)
        controller = KeyboardController(InputConnectionEditor({ ic }), engine = { engine })
        val swipe = SwipeTyper(controller) { engine }
        rule.setContent {
            KeyboardView(controller, KeyboardSettings(haptics = false), FontFamily.Default, background = null,
                applyNavigationInsets = false, swipe = swipe)
        }
        val root = rule.onRoot()
        val origin = root.fetchSemanticsNode().boundsInRoot.topLeft
        val q = rule.onNodeWithTag("key-q").fetchSemanticsNode().boundsInRoot.center - origin
        val w = rule.onNodeWithTag("key-w").fetchSemanticsNode().boundsInRoot.center - origin
        root.performTouchInput {
            down(0, q)
            down(1, w)
            up(0)
            up(1)
        }
        rule.waitForIdle()
        assertEquals("qw", ic.text)
        assertEquals(listOf("q", "w"), ic.commits)
    }

    @Test
    fun pinPadOnlyOffersDigitsBackspaceAndTheRequestedAction() {
        controller.reset(Layer.Pad, EditorPresentation(FieldLayout.Pin, "Done"))
        show()
        tap("key-sym-1")
        tap("key-sym-2")
        tap("key-backspace")
        tap("key-sym-0")
        assertEquals("10", ic.text)
        rule.onNodeWithTag("key-sym-.").assertDoesNotExist()
        rule.onNodeWithTag("key-q").assertDoesNotExist()
        rule.onNodeWithText("Done").assertExists()
        controller.showLayer(Layer.Letters)
        assertEquals(Layer.Pad, controller.state.value.layer)
    }

    @Test
    fun spanishLayoutIncludesEnyeAsItsOwnKey() {
        show(KeyboardSettings(haptics = false, typingLanguage = TypingLanguage.Spanish))
        tap("key-ñ")
        assertEquals("ñ", ic.text)
    }

    @Test
    fun wordCapitalizationFollowsTheFieldRequest() {
        controller.policy = TypingPolicy(capitalizeWords = true)
        controller.reset()
        show()
        tap("key-a")
        tap("key-b")
        tap("key-space")
        tap("key-c")
        assertEquals("Ab C", ic.text)
    }

    @Test
    fun emailFieldHasQuickAtDomainAndEnterAction() {
        controller.reset(Layer.Letters, EditorPresentation(FieldLayout.Email, "Next"))
        show()
        tap("key-a")
        tap("key-sym-@")
        tap("key-b")
        tap("key-domain")
        assertEquals("a@b.com", ic.text)
        rule.onNodeWithText("Next").assertExists()
    }

    @Test
    fun shiftCapitalizesOneLetterThenReleases() {
        show()
        tap("key-shift")
        assertEquals(ShiftState.Once, controller.state.value.shift)
        tap("key-a")
        tap("key-b")
        assertEquals("Ab", ic.text)
        assertEquals(ShiftState.Off, controller.state.value.shift)
    }

    @Test
    fun doubleTapShiftLocksCapsUntilTappedAgain() {
        show()
        now = 1_000
        tap("key-shift")
        now = 1_150
        tap("key-shift")
        assertEquals(ShiftState.Caps, controller.state.value.shift)
        tap("key-a")
        tap("key-b")
        assertEquals("AB", ic.text)
        assertEquals(ShiftState.Caps, controller.state.value.shift)
        tap("key-shift")
        assertEquals(ShiftState.Off, controller.state.value.shift)
        tap("key-c")
        assertEquals("ABc", ic.text)
    }

    @Test
    fun slowSecondShiftTapTurnsShiftOffInsteadOfLockingCaps() {
        show()
        now = 1_000
        tap("key-shift")
        now = 1_600
        tap("key-shift")
        assertEquals(ShiftState.Off, controller.state.value.shift)
        tap("key-a")
        assertEquals("a", ic.text)
    }

    @Test
    fun backspaceTapDeletesExactlyOneCharacter() {
        show()
        tap("key-a")
        tap("key-b")
        tap("key-backspace")
        assertEquals("a", ic.text)
    }

    @Test
    fun holdingBackspaceKeepsDeleting() {
        show()
        rule.mainClock.autoAdvance = false
        "hello world".forEach { controller.typeLiteral(it.toString()) }
        rule.onNodeWithTag("key-backspace").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(KeyboardController.REPEAT_START_MS + 4 * KeyboardController.CHAR_REPEAT_MS + 10)
        rule.onNodeWithTag("key-backspace").performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        val remaining = ic.text.length
        assert(remaining <= 11 - 4) { "Expected at least 4 characters deleted by holding, text was '${ic.text}'" }
        assert(remaining > 0)
    }

    @Test
    fun symbolsKeyOpensSymbolsAndAbcReturns() {
        show()
        tap("key-layer")
        assertEquals(Layer.Symbols1, controller.state.value.layer)
        tap("key-sym-1")
        tap("key-page")
        assertEquals(Layer.Symbols2, controller.state.value.layer)
        tap("key-sym-~")
        tap("key-page")
        assertEquals(Layer.Symbols1, controller.state.value.layer)
        tap("key-layer")
        assertEquals(Layer.Letters, controller.state.value.layer)
        tap("key-a")
        assertEquals("1~a", ic.text)
    }

    @Test
    fun spaceAndEnterCommitExpectedCharacters() {
        show()
        tap("key-a")
        tap("key-space")
        tap("key-enter")
        assertEquals("a \n", ic.text)
    }

    @Test
    fun draggingSpacebarMovesCursorWithoutTypingASpace() {
        show()
        listOf("key-a", "key-b", "key-c").forEach(::tap)
        rule.onNodeWithTag("key-space").performTouchInput {
            down(center)
            moveBy(Offset(-24f * 2 - 4f, 0f))
            up()
        }
        rule.waitForIdle()
        assertEquals("abc", ic.text)
        assertEquals(1, ic.cursor)
    }

    @Test
    fun emojiKeyOpensPanelAndAbcClosesIt() {
        show()
        tap("key-emoji")
        assertEquals(Layer.Emoji, controller.state.value.layer)
        rule.onNodeWithTag("emoji-panel").assertExists()
        tap("key-abc")
        assertEquals(Layer.Letters, controller.state.value.layer)
    }

    // The controller itself, in virtual time, so timing rules are exact.

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun backspaceRepeatSwitchesFromCharactersToWords() = runTest {
        "alpha beta gamma delta epsilon".forEach { controller.typeLiteral(it.toString()) }
        val job = launch { controller.repeatBackspace() }
        advanceTimeBy(KeyboardController.REPEAT_START_MS)
        runCurrent()
        // The first repeat deletes one character.
        assertEquals("alpha beta gamma delta epsilo", ic.text)
        // Keep going until the character phase is over: 12 characters in total.
        advanceTimeBy(KeyboardController.CHAR_REPEAT_MS * 11)
        runCurrent()
        assertEquals(30 - 12, ic.text.length)
        assertEquals("alpha beta gamma d", ic.text)
        // After that, each repeat removes a whole word (or the rest of the current one) instead of one character.
        advanceTimeBy(KeyboardController.WORD_REPEAT_MS)
        runCurrent()
        assertEquals("alpha beta gamma ", ic.text)
        advanceTimeBy(KeyboardController.WORD_REPEAT_MS)
        runCurrent()
        assertEquals("alpha beta ", ic.text)
        job.cancel()
    }

    @Test
    fun editorActionKeysUseTheFieldsImeAction() {
        var action = android.view.inputmethod.EditorInfo.IME_ACTION_NONE
        val performed = mutableListOf<Int>()
        val connection = object : android.view.inputmethod.BaseInputConnection(
            android.view.View(ApplicationProvider.getApplicationContext()),
            true,
        ) {
            override fun performEditorAction(editorAction: Int): Boolean {
                performed += editorAction
                return true
            }
        }
        val c = KeyboardController(InputConnectionEditor({ connection }, { action }))
        action = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        c.enter()
        assertEquals(listOf(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH), performed)
    }
}
