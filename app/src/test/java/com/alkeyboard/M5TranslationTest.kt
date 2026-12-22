package com.alkeyboard

import com.alkeyboard.ime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class M5TranslationTest {
    private class Backend : TranslationBackend {
        override val codes = setOf("en", "es", "fr", "de", "zh")
        var detected = listOf(LanguageGuess("es", .93f), LanguageGuess("pt", .05f))
        var detectionCount = 0
        var packs = setOf("en", "es")
        val downloads = mutableListOf<Pair<String, Boolean>>()
        var calls = 0
        var failDownload = false
        var failTranslation = false
        var cancelDownload = false
        var emptyOutput = false
        override suspend fun identify(text: String): List<LanguageGuess> {
            detectionCount++
            return detected
        }
        override suspend fun downloaded() = packs
        override suspend fun download(code: String, wifiOnly: Boolean) {
            if (cancelDownload) throw CancellationException("cancel")
            if (failDownload) error("download")
            downloads += code to wifiOnly
            packs += code
        }
        override suspend fun remove(code: String) { packs -= code }
        override suspend fun translate(text: String, from: String, to: String): String {
            calls++
            if (failTranslation) error("translate")
            if (emptyOutput) return " "
            return "$from:$to:$text"
        }
    }

    @Test fun confidentlyDetectedSourceUsesInstalledModelsWithoutDownload() = runBlocking {
        val backend = Backend()
        val result = TranslateEngine(backend).translate("Hola, ¿cómo estás?", AUTO_LANGUAGE, "en", true)
        assertEquals(TranslateResult.Done("es:en:Hola, ¿cómo estás?", "es"), result)
        assertTrue(backend.downloads.isEmpty())
        assertEquals(1, backend.detectionCount)
    }

    @Test fun uncertainOrUnsupportedSourceNeverDownloadsOrTranslates() = runBlocking {
        val backend = Backend()
        backend.detected = listOf(LanguageGuess("es", .52f), LanguageGuess("fr", .46f))
        assertTrue(TranslateEngine(backend).translate("salut", AUTO_LANGUAGE, "en", true) is TranslateResult.Failed)
        backend.detected = listOf(LanguageGuess("und", .99f))
        assertTrue(TranslateEngine(backend).translate("abc", AUTO_LANGUAGE, "en", true) is TranslateResult.Failed)
        assertEquals(0, backend.calls)
        assertTrue(backend.downloads.isEmpty())
    }

    @Test fun manualSourceSkipsDetectionAndDownloadsOnlyMissingPacksWithRequestedPolicy() = runBlocking {
        val backend = Backend()
        val phases = mutableListOf<TranslationPhase>()
        val result = TranslateEngine(backend).translate("Hola", "es", "fr", true) { phases += it }
        assertEquals(TranslateResult.Done("es:fr:Hola", "es"), result)
        assertEquals(listOf("fr" to true), backend.downloads)
        assertEquals(0, backend.detectionCount)
        assertEquals(listOf(TranslationPhase.Downloading("fr"), TranslationPhase.Translating), phases)
    }

    @Test fun sameLanguageAndBlankOrOversizedInputDoNotReachTranslator() = runBlocking {
        val backend = Backend()
        val engine = TranslateEngine(backend)
        assertEquals(TranslateResult.Done("hello", "en"), engine.translate("hello", "en", "en", true))
        assertTrue(engine.translate(" ", "en", "es", true) is TranslateResult.Failed)
        assertTrue(engine.translate("a".repeat(8001), "en", "es", true) is TranslateResult.Failed)
        assertEquals(0, backend.calls)
    }

    @Test fun downloadFailureAndTranslationFailureAreDifferentAndRetryWorks() = runBlocking {
        val backend = Backend()
        val engine = TranslateEngine(backend)
        backend.failDownload = true
        val download = engine.translate("hola", "es", "fr", true) as TranslateResult.Failed
        assertTrue(download.reason.contains("download", ignoreCase = true))
        backend.failDownload = false
        backend.failTranslation = true
        val failure = engine.translate("hola", "es", "fr", true) as TranslateResult.Failed
        assertTrue(failure.reason.contains("translate", ignoreCase = true))
        backend.failTranslation = false
        assertEquals(TranslateResult.Done("es:fr:hola", "es"), engine.translate("hola", "es", "fr", true))
    }

    @Test fun cancellationDoesNotReturnAnOutput() = runBlocking {
        val backend = Backend().apply { cancelDownload = true }
        try {
            TranslateEngine(backend).translate("hola", "es", "fr", true)
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {}
        assertEquals(0, backend.calls)
    }

    @Test fun languagesSearchByNativeEnglishOrLocalizedNameAndFavoritesFirst() {
        val langs = listOf(Lang("fr", "French"), Lang("es", "Spanish"), Lang("de", "German"))
        assertEquals(listOf("es"), filterLanguages(langs, "espanol", emptyList(), emptySet()).map { it.code })
        assertEquals(listOf("de"), filterLanguages(langs, "deutsch", emptyList(), emptySet()).map { it.code })
        assertEquals(listOf("es", "fr", "de"), filterLanguages(langs, "", listOf("es"), setOf("fr")).map { it.code })
    }
    @Test fun packsCanBePreparedWithoutTextAndEnglishCannotBeRemoved() = runBlocking {
        val backend = Backend()
        val engine = TranslateEngine(backend)
        engine.downloadPack("fr", false)
        engine.downloadPack("fr", false)
        assertEquals(listOf("fr" to false), backend.downloads)
        assertTrue("fr" in engine.downloaded())
        engine.deletePack("fr")
        engine.deletePack("en")
        assertEquals(setOf("en", "es"), engine.downloaded())
        assertEquals(0, backend.calls)
        assertEquals(0, backend.detectionCount)
    }
    @Test fun emptyTranslationCannotBecomeAReplaceablePreview() = runBlocking {
        val backend = Backend().apply { emptyOutput = true }
        assertTrue(TranslateEngine(backend).translate("hello", "en", "es", true) is TranslateResult.Failed)
    }
}
