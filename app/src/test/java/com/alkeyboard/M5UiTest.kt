package com.alkeyboard

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.ime.*
import com.alkeyboard.ui.keyboard.ClipboardPanel
import com.alkeyboard.ui.keyboard.KeyboardStyle
import com.alkeyboard.ui.keyboard.PanelSearchEditor
import com.alkeyboard.ui.keyboard.TranslatePanel
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class M5UiTest {
    @get:Rule val rule = createComposeRule()

    private fun input() = RecordingInputConnection(ApplicationProvider.getApplicationContext())
    private val panel = Modifier.fillMaxWidth().height(320.dp)

    @Test fun clipboardSearchDoesNotTypeIntoTheHostAndClearPinsNeedsConfirmation() {
        val input = input()
        val controller = KeyboardController(InputConnectionEditor({ input }))
        var settings by mutableStateOf(KeyboardSettings(pinnedClips = listOf("coffee", "tea")))
        rule.setContent { ClipboardPanel(settings, KeyboardStyle(settings, FontFamily.Default), controller, null,
            { settings = it(settings) }, {}, panel) }
        rule.onNodeWithTag("clipboard-search").performClick()
        rule.onNodeWithTag("clipboard-search-c").performClick()
        rule.onNodeWithTag("clipboard-search-done").performClick()
        rule.onNodeWithText("coffee").assertExists()
        rule.onNodeWithText("tea").assertDoesNotExist()
        assertEquals("", input.text)
        rule.onNodeWithTag("clipboard-clear-pins").performClick()
        rule.onNodeWithText("Keep pins").performClick()
        assertEquals(listOf("coffee", "tea"), settings.pinnedClips)
        rule.onNodeWithTag("clipboard-clear-pins").performClick()
        rule.onNodeWithTag("clipboard-confirm-clear-pins").performClick()
        assertTrue(settings.pinnedClips.isEmpty())
    }

    @Test fun aFullPinListNeverSilentlyEvictsAnExistingPin() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val clipboard = ClipboardHistory(context).apply { enabled = { true }; recording = { true } }
        val manager = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        setClipboardTextForTest(manager, "new copy")
        clipboard.capture()
        val original = (1..KeyboardSettings.MAX_PINNED).map { "pin $it" }
        var settings by mutableStateOf(KeyboardSettings(clipboardHistory = true, pinnedClips = original))
        val controller = KeyboardController(InputConnectionEditor({ input() }))
        rule.setContent { ClipboardPanel(settings, KeyboardStyle(settings, FontFamily.Default), controller, clipboard,
            { settings = it(settings) }, {}, panel) }
        rule.onNodeWithTag("clipboard-search").performClick()
        rule.onNodeWithTag("clipboard-search-n").performClick()
        rule.onNodeWithTag("clipboard-search-e").performClick()
        rule.onNodeWithTag("clipboard-search-w").performClick()
        rule.onNodeWithTag("clipboard-search-done").performClick()
        rule.onNodeWithText("Pin").performClick()
        rule.onNodeWithText("Saved pins are full. Unpin one to add another.").assertExists()
        assertEquals(original, settings.pinnedClips)
    }

    @Test fun privatePanelDoesNotDisplayPinsOrAllowClearingThem() {
        val controller = KeyboardController(InputConnectionEditor({ input() })).apply { policy = TypingPolicy(sensitive = true) }
        val settings = KeyboardSettings(pinnedClips = listOf("secret"))
        rule.setContent { ClipboardPanel(settings, KeyboardStyle(settings, FontFamily.Default), controller, null, {}, {}, panel) }
        rule.onNodeWithText("secret").assertDoesNotExist()
        rule.onNodeWithTag("clipboard-clear-pins").assertIsNotEnabled()
    }

    private class Backend : TranslationBackend {
        override val codes = setOf("en", "es", "fr")
        var calls = 0
        var pending: CompletableDeferred<String>? = null
        override suspend fun identify(text: String) = listOf(LanguageGuess("en", .99f))
        override suspend fun downloaded() = codes
        override suspend fun download(code: String, wifiOnly: Boolean) = Unit
        override suspend fun remove(code: String) = Unit
        override suspend fun translate(text: String, from: String, to: String): String {
            calls++
            return pending?.await() ?: "hola"
        }
    }

    @Test fun translationRequiresExplicitRequestAndReplaceUsesUnchangedSelection() {
        val input = input()
        input.commitText("hello", 1)
        input.setSelection(0, 5)
        val controller = KeyboardController(InputConnectionEditor({ input }))
        val backend = Backend()
        val engine = TranslateEngine(backend)
        val settings = KeyboardSettings(translateSource = "en", translateTarget = "es")
        rule.setContent { TranslatePanel(settings, KeyboardStyle(settings, FontFamily.Default), controller, engine, {}, {}, panel) }
        rule.runOnIdle { assertEquals(0, backend.calls) }
        rule.onNodeWithContentDescription("Powered by Google Translate").assertDoesNotExist()
        rule.onNodeWithTag("translate-replace").assertIsNotEnabled()
        rule.onNodeWithTag("translate-run").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("hola").assertExists()
        rule.onNodeWithContentDescription("Powered by Google Translate").assertIsDisplayed()
        assertEquals("hello", input.text)
        rule.onNodeWithTag("translate-replace").performClick()
        assertEquals("hola", input.text)
        rule.onNodeWithContentDescription("Powered by Google Translate").assertDoesNotExist()
    }

    @Test fun stoppingTranslationDiscardsLateOutput() {
        val input = input()
        input.commitText("hello", 1)
        val controller = KeyboardController(InputConnectionEditor({ input }))
        val backend = Backend().apply { pending = CompletableDeferred() }
        val settings = KeyboardSettings(translateSource = "en", translateTarget = "es")
        val engine = TranslateEngine(backend)
        rule.setContent { TranslatePanel(settings, KeyboardStyle(settings, FontFamily.Default), controller, engine, {}, {}, panel) }
        rule.onNodeWithTag("translate-run").performClick()
        rule.onNodeWithTag("translate-cancel").performClick()
        rule.runOnIdle { backend.pending?.complete("hola") }
        rule.onNodeWithText("hola").assertDoesNotExist()
        rule.onNodeWithTag("translate-insert").assertIsNotEnabled()
        assertEquals("hello", input.text)
    }

    @Test fun languageSearchAndFavoriteStayInsideThePanel() {
        val input = input()
        val controller = KeyboardController(InputConnectionEditor({ input }))
        val engine = TranslateEngine(Backend())
        var settings by mutableStateOf(KeyboardSettings())
        rule.setContent { TranslatePanel(settings, KeyboardStyle(settings, FontFamily.Default), controller, engine,
            { settings = it(settings) }, {}, panel) }
        rule.onNodeWithTag("lang-to").performClick()
        rule.onNodeWithTag("language-search").performClick()
        rule.onNodeWithTag("language-search-f").performClick()
        rule.onNodeWithTag("language-search-r").performClick()
        rule.onNodeWithTag("language-search-done").performClick()
        rule.onNodeWithTag("language-favorite-fr").performScrollTo().performClick()
        assertEquals(listOf("fr"), settings.translateFavorites)
        rule.onNodeWithTag("language-fr").performClick()
        assertEquals("fr", settings.translateTarget)
        assertEquals("", input.text)
    }
    @Test fun compactSearchKeepsLettersReachable() {
        var query by mutableStateOf("")
        val style = KeyboardStyle(KeyboardSettings(), FontFamily.Default)
        rule.setContent {
            Box(Modifier.width(160.dp)) {
                PanelSearchEditor(query, style, "compact", { query = it }, {}, Modifier.height(240.dp))
            }
        }
        rule.onNodeWithTag("compact-search-q").performClick()
        assertEquals("q", query)
        rule.onNodeWithTag("compact-search-m").performScrollTo().performClick()
        assertEquals("qm", query)
    }
}
