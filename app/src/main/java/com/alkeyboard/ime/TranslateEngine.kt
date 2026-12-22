package com.alkeyboard.ime

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

sealed interface TranslateResult {
    data class Done(val text: String) : TranslateResult
    data class Failed(val reason: String) : TranslateResult
}

/** A language the translator knows, with its ML Kit code and a name in the phone's own language. */
data class Lang(val code: String, val name: String)

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}

/**
 * On-device translation through ML Kit. The text is translated on the phone. A language pack of about 30 MB is
 * downloaded the first time a language is used, which is the only network use besides the font browser.
 */
class TranslateEngine {
    private var translator: Translator? = null
    private var pair: Pair<String, String>? = null

    fun languages(): List<Lang> = TranslateLanguage.getAllLanguages()
        .map { Lang(it, Locale.forLanguageTag(it).getDisplayName(Locale.getDefault()).replaceFirstChar(Char::titlecase)) }
        .sortedBy { it.name }

    /** Language codes whose packs are already on the phone. English is built in. */
    suspend fun downloaded(): Set<String> = try {
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }.toSet() + TranslateLanguage.ENGLISH
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        setOf(TranslateLanguage.ENGLISH)
    }

    suspend fun translate(text: String, from: String, to: String, wifiOnly: Boolean): TranslateResult {
        if (text.isBlank()) return TranslateResult.Failed("Nothing to translate yet. Type or select some text first.")
        if (from == to) return TranslateResult.Done(text)
        return try {
            val t = translatorFor(from, to)
            val conditions = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
            t.downloadModelIfNeeded(conditions).await()
            TranslateResult.Done(t.translate(text).await())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the error is logged, never the text being translated.
            android.util.Log.w("Translate", "Translation failed: ${e.javaClass.simpleName}")
            TranslateResult.Failed(
                if (wifiOnly) {
                    "Could not download the language pack. Connect to Wi-Fi, or allow mobile data in Extras settings."
                } else {
                    "Could not download the language pack. Check your connection and try again."
                },
            )
        }
    }

    suspend fun deletePack(code: String) {
        if (code == TranslateLanguage.ENGLISH) return
        // The open translator keeps its pack in use, so release it first or the delete does nothing.
        if (pair?.first == code || pair?.second == code) close()
        RemoteModelManager.getInstance().deleteDownloadedModel(TranslateRemoteModel.Builder(code).build()).await()
    }

    private fun translatorFor(from: String, to: String): Translator {
        if (pair == from to to) return translator!!
        close()
        val options = TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build()
        pair = from to to
        return Translation.getClient(options).also { translator = it }
    }

    fun close() {
        translator?.close()
        translator = null
        pair = null
    }
}
