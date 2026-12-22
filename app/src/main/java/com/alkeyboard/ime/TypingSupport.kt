package com.alkeyboard.ime

import android.content.Context
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Loads the bundled word list once for the whole app and hands it out when it is ready. */
object WordEngines {
    private var loading: Deferred<WordEngine>? = null

    /** The user's own words. They reach the engine as soon as it has loaded. */
    @Volatile
    var myWords: List<String> = emptyList()

    @Synchronized
    fun start(context: Context) {
        if (loading != null) return
        val app = context.applicationContext
        loading = CoroutineScope(Dispatchers.Default).async {
            val dictionary = try {
                app.assets.open("words_en.txt").use { original ->
                    app.assets.open("words_en_extra.txt").use { extra -> WordDictionary.parse(original, extra) }
                }
            } catch (_: IOException) {
                app.assets.open("words_en.txt").use { WordDictionary.parse(it) }
            }
            val phrases = try {
                app.assets.open("bigrams_en.txt").use { BigramModel.parse(it, dictionary) }
            } catch (_: IOException) {
                BigramModel.Empty
            }
            WordEngine(dictionary, phrases)
        }
    }

    private var applied: List<String>? = null

    /** The engine, or null while the list is still loading (or if it failed to load). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val ready: WordEngine?
        @Synchronized get() {
            val d = loading ?: return null
            if (!d.isCompleted || d.getCompletionExceptionOrNull() != null) return null
            return d.getCompleted().also { if (applied !== myWords) { it.setMyWords(myWords); applied = myWords } }
        }
}

/** Keeps the suggestion strip's words up to date without doing the lookup on the UI thread. */
class SuggestionModel(
    private val controller: KeyboardController,
    private val scope: CoroutineScope,
    private val enabled: () -> Boolean,
) {
    private val _items = MutableStateFlow<List<String>>(emptyList())
    val items: StateFlow<List<String>> = _items.asStateFlow()
    private var job: Job? = null
    private var publishedRevision = -1L

    fun canSelect(word: String): Boolean = enabled() && publishedRevision == controller.editRevision && word in _items.value

    fun refresh() {
        job?.cancel()
        if (!enabled()) {
            clear()
            return
        }
        clear()
        val revision = controller.editRevision
        val lookup = controller.suggestionLookup()
        job = scope.launch {
            delay(DEBOUNCE_MS)
            val result = withContext(Dispatchers.Default) { lookup() }
            if (revision == controller.editRevision && enabled()) {
                publishedRevision = revision
                _items.value = result
            }
        }
    }

    fun clear() {
        publishedRevision = -1L
        job?.cancel()
        if (_items.value.isNotEmpty()) _items.value = emptyList()
    }

    private companion object {
        const val DEBOUNCE_MS = 40L
    }
}

/** Decodes a finished swipe off the UI thread and types the result. */
class SwipeTyper(
    private val controller: KeyboardController,
    private val engine: () -> WordEngine?,
) {
    private var decoder: SwipeDecoder? = null
    private var decoderFor: WordEngine? = null
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
        job = null
    }

    fun finish(scope: CoroutineScope, path: List<Pt>, keys: Map<Char, Pt>, keyWidth: Float) {
        val e = engine() ?: return
        if (decoderFor !== e) {
            decoder = SwipeDecoder(e.dictionary)
            decoderFor = e
        }
        val d = decoder ?: return
        val revision = controller.editRevision
        val context = controller.swipeContext()
        cancel()
        job = scope.launch {
            val words = withContext(Dispatchers.Default) {
                d.decode(path, keys, keyWidth, limit = 4, extraWords = e.personalSwipeWords(context)) {
                    e.contextBoost(it, context)
                }.map(e::personalDisplay)
            }
            if (revision == controller.editRevision && words.isNotEmpty()) controller.commitSwipe(words)
        }
    }
}
