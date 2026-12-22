package com.alkeyboard

import android.content.ClipboardManager
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.alkeyboard.data.ClipCipher
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.SettingsRepository
import com.alkeyboard.ime.ClipboardHistory
import com.alkeyboard.ime.InputConnectionEditor
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.TypingPolicy
import com.alkeyboard.ime.WordEngine
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class M1RegressionTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun heldBackspaceStopsWhenTheEditorChanges() = runTest {
        val first = RecordingInputConnection(context)
        val second = RecordingInputConnection(context)
        first.commitText("first", 1)
        second.commitText("second", 1)
        var connection = first
        val controller = KeyboardController(InputConnectionEditor({ connection }))
        val hold = launch { controller.repeatBackspace() }
        runCurrent()
        connection = second
        controller.reset()
        advanceTimeBy(KeyboardController.REPEAT_START_MS + 1)
        runCurrent()
        assertEquals("second", second.text)
        hold.cancel()
    }

    @Test
    fun doubleSpaceDoesNotCarryOverToAnotherField() {
        val first = RecordingInputConnection(context)
        val second = RecordingInputConnection(context)
        first.commitText("one", 1)
        second.commitText("two ", 1)
        var connection = first
        val controller = KeyboardController(InputConnectionEditor({ connection }), clock = { 1000L })
        controller.policy = TypingPolicy(doubleSpacePeriod = true)
        controller.space()
        connection = second
        controller.reset()
        controller.space()
        assertEquals("two  ", second.text)
    }

    @Test
    fun backspaceDeletesAnEntireEmoji() {
        val connection = RecordingInputConnection(context)
        connection.commitText("a\ud83d\ude00", 1)
        KeyboardController(InputConnectionEditor({ connection })).backspace()
        assertEquals("a", connection.text)
    }

    @Test
    fun autocorrectDoesNotChangeTextBeforeAnActiveSelection() {
        val connection = RecordingInputConnection(context)
        connection.commitText("teh selected", 1)
        connection.setSelection(3, 12)
        val controller = KeyboardController(InputConnectionEditor({ connection }), engine = { WordEngine(TestDictionary.dictionary) })
        controller.policy = TypingPolicy(autocorrect = true)
        controller.space()
        assertEquals("teh ", connection.text)
    }

    @Test
    fun autocorrectDoesNotChangeAnUnfinishedWordAtTheCursor() {
        val connection = RecordingInputConnection(context)
        connection.commitText("tehrest", 1)
        connection.setSelection(3, 3)
        val controller = KeyboardController(InputConnectionEditor({ connection }), engine = { WordEngine(TestDictionary.dictionary) })
        controller.policy = TypingPolicy(autocorrect = true)
        controller.space()
        assertEquals("teh rest", connection.text)
    }

    @Test
    fun clipboardHistoryStartsDisabled() {
        assertFalse(KeyboardSettings().clipboardHistory)
    }

    @Test
    fun disablingHistoryDropsPreviouslyCapturedClips() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val history = ClipboardHistory(context)
        history.enabled = { true }
        history.recording = { true }
        setClipboardTextForTest(manager, "sample")
        history.capture()
        assertEquals(listOf("sample"), history.items.value)
        history.enabled = { false }
        history.capture()
        assertEquals(emptyList<String>(), history.items.value)
    }

    @Test
    fun aPrivateFieldDoesNotClearEarlierClipsOrKeepItsOwnClip() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val history = ClipboardHistory(context)
        history.enabled = { true }
        history.recording = { true }
        setClipboardTextForTest(manager, "ordinary")
        history.capture()
        history.recording = { false }
        setClipboardTextForTest(manager, "private")
        history.capture(changed = true)
        history.recording = { true }
        history.capture()
        assertEquals(listOf("ordinary"), history.items.value)
        setClipboardTextForTest(manager, "next")
        history.capture(changed = true)
        assertEquals(listOf("next", "ordinary"), history.items.value)
    }

    @Test
    fun clearingRecentClipsDoesNotRecaptureTheSameSystemClip() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val history = ClipboardHistory(context)
        history.enabled = { true }
        history.recording = { true }
        setClipboardTextForTest(manager, "sample")
        history.capture()
        assertEquals(listOf("sample"), history.items.value)
        history.clear()
        history.capture()
        assertTrue(history.items.value.isEmpty())
        setClipboardTextForTest(manager, "new copy")
        history.capture(changed = true)
        assertEquals(listOf("new copy"), history.items.value)
    }

    @Test
    fun expiredSystemClipIsNotAdmittedWhenTheKeyboardOpens() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val history = ClipboardHistory(context)
        history.enabled = { true }
        history.recording = { true }
        history.setRetention(60_000)
        setClipboardTextForTest(manager, "old", System.currentTimeMillis() - 61_000)
        history.capture()
        assertTrue(history.items.value.isEmpty())
        setClipboardTextForTest(manager, "fresh")
        history.capture(changed = true)
        assertEquals(listOf("fresh"), history.items.value)
    }

    @Test
    fun transientKeyFailureDoesNotErasePreviouslySavedPins() = runBlocking {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        var available = true
        val cipher = ClipCipher { if (available) key else throw GeneralSecurityException("Unavailable") }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val file = File(tmp.root, "pins.preferences_pb")
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val repo = SettingsRepository(store, cipher)
            repo.update { it.copy(pinnedClips = listOf("keep this")) }
            available = false
            repo.update { it.copy(dim = 0.25f) }
            available = true
            assertEquals(listOf("keep this"), repo.settings.first().pinnedClips)
        } finally {
            scope.cancel()
        }
    }
}
