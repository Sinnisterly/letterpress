package com.alkeyboard.ime

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val AUTO_LANGUAGE = "auto"

sealed interface TranslateResult {
    data class Done(val text: String, val source: String) : TranslateResult
    data class Failed(val reason: String) : TranslateResult
}

sealed interface TranslationPhase {
    data object Identifying : TranslationPhase
    data class Downloading(val code: String) : TranslationPhase
    data object Translating : TranslationPhase
}

data class Lang(val code: String, val name: String)
internal data class LanguageGuess(val code: String, val confidence: Float)

internal interface TranslationBackend {
    val codes: Set<String>
    suspend fun identify(text: String): List<LanguageGuess>
    suspend fun downloaded(): Set<String>
    suspend fun download(code: String, wifiOnly: Boolean)
    suspend fun remove(code: String)
    suspend fun translate(text: String, from: String, to: String): String
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { if (cont.isActive) cont.resume(it) }
    addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}

private class MlKitBackend : TranslationBackend {
    override val codes by lazy { TranslateLanguage.getAllLanguages().toSet() }

    override suspend fun identify(text: String): List<LanguageGuess> {
        val id = LanguageIdentification.getClient(LanguageIdentificationOptions.Builder().setConfidenceThreshold(.01f).build())
        return try {
            id.identifyPossibleLanguages(text).await().map { LanguageGuess(it.languageTag, it.confidence) }
        } finally { id.close() }
    }

    override suspend fun downloaded(): Set<String> =
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }.toSet() + "en"

    override suspend fun download(code: String, wifiOnly: Boolean) {
        val conditions = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        RemoteModelManager.getInstance().download(TranslateRemoteModel.Builder(code).build(), conditions).await()
    }

    override suspend fun remove(code: String) {
        RemoteModelManager.getInstance().deleteDownloadedModel(TranslateRemoteModel.Builder(code).build()).await()
    }

    override suspend fun translate(text: String, from: String, to: String): String {
        val translator = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
        return try { translator.translate(text).await() } finally { translator.close() }
    }
}

/** A conservative choice: an ambiguous result should ask for a language instead of guessing. */
internal fun detectedSource(guesses: List<LanguageGuess>, supported: Set<String>): String? {
    val ranked = guesses.filter { it.confidence.isFinite() && it.confidence in 0f..1f }.sortedByDescending { it.confidence }
    val best = ranked.firstOrNull() ?: return null
    val code = best.code.lowercase(Locale.ROOT).substringBefore('-')
    if (code !in supported || best.confidence < .65f) return null
    if (best.confidence - (ranked.getOrNull(1)?.confidence ?: 0f) < .15f) return null
    return code
}

/** Translation and language detection run on the phone, with language packs downloaded on request. */
private val modelOperations = Mutex()

class TranslateEngine internal constructor(private val backend: TranslationBackend) {
    constructor() : this(MlKitBackend())

    private val operations = if (backend is MlKitBackend) modelOperations else Mutex()

    fun languages(): List<Lang> = backend.codes.map {
        Lang(it, Locale.forLanguageTag(it).getDisplayName(Locale.getDefault()).replaceFirstChar(Char::titlecase))
    }.sortedBy { it.name }

    suspend fun downloaded(): Set<String> = backend.downloaded() + "en"

    suspend fun downloadPack(code: String, wifiOnly: Boolean): Unit = operations.withLock {
        require(code in backend.codes)
        if (code != "en" && code !in backend.downloaded()) backend.download(code, wifiOnly)
    }

    suspend fun deletePack(code: String): Unit = operations.withLock {
        require(code in backend.codes)
        if (code != "en") backend.remove(code)
    }

    suspend fun translate(
        text: String, from: String, to: String, wifiOnly: Boolean,
        onPhase: (TranslationPhase) -> Unit = {},
    ): TranslateResult = operations.withLock {
        if (text.isBlank()) return@withLock TranslateResult.Failed("Nothing to translate. Type or select some text first.")
        if (text.length > 8000) return@withLock TranslateResult.Failed("Select a smaller section of text to translate (up to 8,000 characters).")
        if (to !in backend.codes || (from != AUTO_LANGUAGE && from !in backend.codes)) {
            return@withLock TranslateResult.Failed("Choose a supported source and target language.")
        }
        var phase: TranslationPhase = TranslationPhase.Identifying
        try {
            val source = if (from == AUTO_LANGUAGE) {
                onPhase(phase)
                detectedSource(backend.identify(text), backend.codes)
                    ?: return@withLock TranslateResult.Failed("Couldn't identify the language confidently. Choose the source language and try again.")
            } else from
            if (source == to) return@withLock TranslateResult.Done(text, source)
            // Mark the phase before checking storage so a model status error is not reported as a detection failure.
            phase = TranslationPhase.Downloading(source)
            val ready = downloaded()
            for (code in listOf(source, to).distinct().filterNot { it in ready }) {
                phase = TranslationPhase.Downloading(code)
                onPhase(phase)
                backend.download(code, wifiOnly)
            }
            phase = TranslationPhase.Translating
            onPhase(phase)
            val result = backend.translate(text, source, to)
            if (result.isBlank()) TranslateResult.Failed("The translator returned no text. Try again or select a shorter section.")
            else TranslateResult.Done(result, source)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            TranslateResult.Failed(when (phase) {
                TranslationPhase.Identifying -> "Couldn't identify the language. Choose it manually and try again."
                is TranslationPhase.Downloading -> if (wifiOnly) "Couldn't download the language pack. Connect to Wi-Fi, or allow mobile data in Extras, then retry."
                    else "Couldn't download the language pack. Check your connection and retry."
                TranslationPhase.Translating -> "Couldn't translate this text. Try again, or select a shorter section."
            })
        }
    }
}
