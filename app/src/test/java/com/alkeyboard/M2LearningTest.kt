package com.alkeyboard

import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.LearningEvent
import com.alkeyboard.data.MAX_LEARNED_WORDS
import com.alkeyboard.data.SettingsRepository
import com.alkeyboard.data.ClipCipher
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
class M2LearningTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun learningIsOptInAndResetRejectsQueuedEvents() {
        val original = KeyboardSettings()
        assertFalse(original.learningEnabled)
        assertEquals(original, original.learn(LearningEvent(0, "word", 1)))
        val enabled = original.setLearning(true)
        val event = LearningEvent(enabled.learningEpoch, "Zorblax", 3)
        val learned = enabled.learn(event)
        assertEquals(mapOf("zorblax" to 3), learned.learnedWords)
        val reset = learned.clearLearning()
        assertTrue(reset.learningEnabled)
        assertTrue(reset.learnedWords.isEmpty())
        assertEquals(reset, reset.learn(event))
        val disabled = learned.setLearning(false)
        assertFalse(disabled.learningEnabled)
        assertTrue(disabled.learnedWords.isEmpty())
        assertEquals(disabled, disabled.learn(event))
    }

    @Test
    fun personalVocabularyIsBoundedAndRejectsNonWords() {
        var state = KeyboardSettings().setLearning(true)
        for (i in 0..MAX_LEARNED_WORDS + 20) {
            val word = "term" + (i / 26 / 26 + 97).toChar() + (i / 26 % 26 + 97).toChar() + (i % 26 + 97).toChar()
            state = state.learn(LearningEvent(state.learningEpoch, word, 1))
        }
        assertEquals(MAX_LEARNED_WORDS, state.learnedWords.size)
        assertEquals(state, state.learn(LearningEvent(state.learningEpoch, "abc123", 1)))
        assertEquals(state, state.learn(LearningEvent(state.learningEpoch, "two words", 1)))
        assertEquals(state, state.learn(LearningEvent(state.learningEpoch, "''''", 1)))
    }

    @Test
    fun personalVocabularyIsEncryptedAndClearedOnOptOut() = runBlocking {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = ClipCipher { key }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val file = File(tmp.root, "learning.preferences_pb")
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val repo = SettingsRepository(store, cipher)
            repo.update { it.setLearning(true) }
            repo.recordLearning(LearningEvent(repo.settings.first().learningEpoch, "zorblax", 3))
            assertEquals(mapOf("zorblax" to 3), repo.settings.first().learnedWords)
            assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("zorblax"))
            repo.update { it.setLearning(false) }
            assertTrue(repo.settings.first().learnedWords.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun transientKeyFailureDoesNotReplaceLearnedWordsAndResetStillWorks() = runBlocking {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        var available = true
        val cipher = ClipCipher { if (available) key else throw IOException("Key unavailable") }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val file = File(tmp.root, "temporary-key.preferences_pb")
            val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }), cipher)
            repo.update { it.setLearning(true) }
            val epoch = repo.settings.first().learningEpoch
            repo.recordLearning(LearningEvent(epoch, "firstword", 3))
            available = false
            try {
                repo.recordLearning(LearningEvent(epoch, "otherword", 3))
                fail("Unavailable keys must not overwrite learned data")
            } catch (_: IOException) {
                // Expected.
            }
            available = true
            assertEquals(mapOf("firstword" to 3), repo.settings.first().learnedWords)
            available = false
            repo.update { it.clearLearning() }
            available = true
            repo.recordLearning(LearningEvent(epoch, "otherword", 3))
            assertTrue(repo.settings.first().learnedWords.isEmpty())
        } finally {
            scope.cancel()
        }
    }
}
