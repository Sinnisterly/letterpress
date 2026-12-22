package com.alkeyboard

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.alkeyboard.data.KeyMap
import com.alkeyboard.data.KeyOverride
import com.alkeyboard.data.TypingLanguage
import com.alkeyboard.data.LearningEvent
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.SettingsRepository
import com.alkeyboard.data.TextEffect
import com.alkeyboard.ime.InputConnectionEditor
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ui.keyboard.KeyboardView
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsPersistenceTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private val cipher = testClipCipher()
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: SettingsRepository
    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(tmp.root, "settings.preferences_pb")
        repo = newRepo()
    }

    @After
    fun tearDown() = runBlocking { scope.coroutineContext[Job]?.cancelAndJoin(); Unit }

    private fun newRepo(): SettingsRepository =
        SettingsRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }), cipher)

    /** Closes the store and opens the same file again, like the keyboard service starting after the app wrote settings. */
    private suspend fun reopen(): SettingsRepository {
        scope.coroutineContext[Job]?.cancelAndJoin()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return newRepo().also { repo = it }
    }

    private fun current() = runBlocking { repo.settings.first() }

    @Test
    fun defaultsMatchTheSpecification() {
        val s = current()
        assertEquals(0xFF1E3A8A.toInt(), s.inputColor)
        assertEquals(0xFFFFFFFF.toInt(), s.actionColor)
        assertEquals(300, s.holdDelayMs)
        assertEquals(KeyMap.Empty, s.keyMap)
    }

    @Test
    fun inputAndActionColorChangesReachTheFlowImmediately() = runBlocking {
        repo.update { it.copy(inputColor = 0xFF112233.toInt()) }
        assertEquals(0xFF112233.toInt(), repo.settings.first().inputColor)
        assertEquals(0xFFFFFFFF.toInt(), repo.settings.first().actionColor)

        repo.update { it.copy(actionColor = 0xFFF6EBD0.toInt()) }
        val s = repo.settings.first()
        assertEquals(0xFF112233.toInt(), s.inputColor)
        assertEquals(0xFFF6EBD0.toInt(), s.actionColor)
    }

    @Test
    fun customKeyMappingsArePersistedAndReloaded() = runBlocking {
        repo.update { it.copy(keyMap = it.keyMap.with("q", KeyOverride(primary = "ß", secondary = "€"))) }
        repo.update { it.copy(keyMap = it.keyMap.with("period", KeyOverride(primary = "!"))) }

        val reloaded = reopen().settings.first()
        val q = reloaded.keyMap.resolve(com.alkeyboard.data.DefaultLayout.byId.getValue("q"))
        assertEquals("ß", q.primary)
        assertEquals("€", q.secondary)
        assertEquals("!", reloaded.keyMap.resolve(com.alkeyboard.data.DefaultLayout.period).primary)
        assertEquals("2", reloaded.keyMap.resolve(com.alkeyboard.data.DefaultLayout.byId.getValue("w")).secondary)
    }

    @Test
    fun otherSettingsRoundTrip() = runBlocking {
        val changed = KeyboardSettings(
            backgroundFile = "bg_1.jpg", dim = 0.4f, blur = 8f, fontFile = "Fancy.ttf", fontScale = 1.2f,
            textEffect = TextEffect.Outline, effectIntensity = 0.8f, heightScale = 1.1f, bottomPaddingDp = 16,
            holdDelayMs = 450, showKeyBackgrounds = true, showSecondary = false, haptics = false, suggestions = true,
        )
        repo.update { changed }
        assertEquals(changed, reopen().settings.first())
    }

    @Test
    fun resettingRestoresDefaultsAndKeepsPinnedClips() = runBlocking {
        repo.update {
            it.copy(
                inputColor = 0xFF000000.toInt(), backgroundFile = "bg.jpg", fontFile = "f.ttf", holdDelayMs = 500,
                keyMap = it.keyMap.with("q", KeyOverride(primary = "ß")), pinnedClips = listOf("keep me"),
            )
        }
        repo.update { it.resetToDefaults() }
        assertEquals(KeyboardSettings(pinnedClips = listOf("keep me")), reopen().settings.first())
    }

    @Test
    fun myWordsAreCleanedDeduplicatedAndSaved() = runBlocking {
        val s = KeyboardSettings().withWord(" Sinnisterly ").withWord("sinnisterly").withWord("y2k").withWord("a").withWord("rock'n'roll")
        assertEquals(listOf("rock'n'roll", "sinnisterly"), s.myWords)
        repo.update { s }
        assertEquals(s.myWords, reopen().settings.first().myWords)
        assertEquals(s.myWords, s.resetToDefaults().myWords)
    }

    @Test
    fun learnedVocabulariesAndLanguagePersistSeparately() = runBlocking {
        repo.update { it.setLearning(true) }
        val epoch = repo.settings.first().learningEpoch
        repo.recordLearning(LearningEvent(epoch, "englishword", 3))
        repo.update { it.withTypingLanguage(TypingLanguage.Spanish) }
        repo.recordLearning(LearningEvent(epoch, "español", 3, TypingLanguage.Spanish))
        repo.recordLearning(LearningEvent(epoch, "staleenglish", 3))
        val spanish = reopen().settings.first()
        assertEquals(TypingLanguage.Spanish, spanish.typingLanguage)
        assertEquals("Español", spanish.spaceLabel)
        assertEquals(mapOf("español" to 3), spanish.activeLearnedWords)
        assertEquals(mapOf("englishword" to 3), spanish.learnedWords)
        val bytes = file.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue(!bytes.contains("englishword") && !bytes.contains("español"))
        repo.update { it.clearLearning() }
        val reset = reopen().settings.first()
        assertTrue(reset.learnedWords.isEmpty())
        assertTrue(reset.learnedSpanishWords.isEmpty())
    }

    @Test
    fun clearingOptionalFilesStoresNull() = runBlocking {
        repo.update { it.copy(backgroundFile = "bg.jpg", fontFile = "f.ttf") }
        repo.update { it.copy(backgroundFile = null, fontFile = null) }
        val s = repo.settings.first()
        assertEquals(null, s.backgroundFile)
        assertEquals(null, s.fontFile)
    }

    @Test
    fun outOfRangeStoredValuesAreClamped() = runBlocking {
        repo.update { it.copy(holdDelayMs = 5000, dim = 3f, heightScale = 0.1f) }
        val s = repo.settings.first()
        assertEquals(KeyboardSettings.MAX_HOLD_MS, s.holdDelayMs)
        assertEquals(KeyboardSettings.MAX_DIM, s.dim)
        assertEquals(KeyboardSettings.MIN_HEIGHT_SCALE, s.heightScale)
    }

    @Test
    fun theLiveKeyboardRedrawsWhenTheKeyMapChanges() {
        val ic = RecordingInputConnection(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val controller = KeyboardController(InputConnectionEditor({ ic }))
        rule.setContent {
            val settings by repo.settings.collectAsState(initial = KeyboardSettings(haptics = false))
            KeyboardView(controller, settings.copy(haptics = false), FontFamily.Default, null, applyNavigationInsets = false)
        }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithTextCount("ß") == 0)

        runBlocking { repo.update { it.copy(keyMap = it.keyMap.with("q", KeyOverride(primary = "ß", secondary = "€"))) } }
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithTextCount("ß") == 1 }
        rule.onNodeWithText("€").assertExists()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
    @Test
    fun appearanceAndFontRevisionSettingsPersist() = runBlocking {
        repo.update { it.copy(adaptiveContrast = true, pressedFeedback = false, animateBackground = false, activeProfile = "Night", fontRevision = 42L) }
        val reloaded = reopen().settings.first()
        assertEquals(true, reloaded.adaptiveContrast)
        assertEquals(false, reloaded.pressedFeedback)
        assertEquals(false, reloaded.animateBackground)
        assertEquals("Night", reloaded.activeProfile)
        assertEquals(42L, reloaded.fontRevision)
    }

    @Test
    fun offlineUtilityPreferencesPersist() = runBlocking {
        repo.update { it.copy(translateSource = "auto", translateTarget = "fr", translateFavorites = listOf("es", "fr"),
            clipboardHistory = true, clipboardExpiry = com.alkeyboard.data.ClipboardExpiry.FifteenMinutes) }
        val restored = reopen().settings.first()
        assertEquals("auto", restored.translateSource)
        assertEquals("fr", restored.translateTarget)
        assertEquals(listOf("es", "fr"), restored.translateFavorites)
        assertTrue(restored.clipboardHistory)
        assertEquals(com.alkeyboard.data.ClipboardExpiry.FifteenMinutes, restored.clipboardExpiry)
    }
}
