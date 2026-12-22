package com.alkeyboard.ime

import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Layer { Letters, Symbols1, Symbols2, Emoji, Clipboard, Translate }

enum class ShiftState { Off, Once, Caps }

data class KeyPreview(val keyId: String, val text: String)

data class KeyboardState(
    val layer: Layer = Layer.Letters,
    val shift: ShiftState = ShiftState.Off,
    val preview: KeyPreview? = null,
)

/** Which typing helpers apply to the field that has focus. The host sets this from settings and the field type. */
data class TypingPolicy(
    val autocorrect: Boolean = false,
    val autoCapitalize: Boolean = false,
    val doubleSpacePeriod: Boolean = false,
    /** A password field has focus: the clipboard list is hidden and nothing from the field is read for translation. */
    val sensitive: Boolean = false,
)

/**
 * All keyboard behavior that does not depend on drawing: shift states, layers,
 * hold-to-insert, backspace repeat, autocorrect and swiped words. The IME and the in-app preview share it.
 */
class KeyboardController(
    private val editor: EditorBridge,
    private val clock: () -> Long = System::currentTimeMillis,
    private val engine: () -> WordEngine? = { null },
) {
    private val _state = MutableStateFlow(KeyboardState())
    val state: StateFlow<KeyboardState> = _state.asStateFlow()

    /** Called after any change to the text, so suggestions can refresh. */
    var onTextChanged: (() -> Unit)? = null

    var policy = TypingPolicy()

    var editorSession: Long = 0
        private set
    var editRevision: Long = 0
        private set

    private var lastShiftTapAt = NEVER
    private var lastSpaceAt = NEVER

    /** The last automatic correction, kept so Backspace right after it can restore what was typed. */
    private var lastFix: Fix? = null

    /** A word the user restored after a correction. It is not corrected again. */
    private var keepWord: String? = null

    /** The word placed by the last swipe and the other words it could have been. */
    private var swipeWord: String? = null
    private var swipeAlternatives: List<String> = emptyList()

    private var autoShifted = false
    private var lastCursorContext: CursorContext? = null
    private var translation: Pair<Long, TranslationInput>? = null
    private data class CursorContext(val before: String, val selected: String, val after: String)

    private fun cursorContext(): CursorContext? = if (policy.sensitive) null else
        CursorContext(editor.textBeforeCursor(WORD_LOOKBACK), editor.selectedText(), editor.textAfterCursor(WORD_LOOKBACK))

    fun selectionChanged() {
        val context = cursorContext()
        if (context == null || context != lastCursorContext) {
            editRevision++
            lastSpaceAt = NEVER
            keepWord = null
            forgetEdits()
        }
        lastCursorContext = context
        refreshAutoShift()
        onTextChanged?.invoke()
    }

    private data class Fix(val original: String, val replacement: String, val trigger: String)

    fun reset(layer: Layer = Layer.Letters) {
        editorSession++
        editRevision++
        translation = null
        _state.value = KeyboardState(layer = layer)
        lastShiftTapAt = NEVER
        lastSpaceAt = NEVER
        keepWord = null
        autoShifted = false
        forgetEdits()
        lastCursorContext = cursorContext()
        refreshAutoShift()
    }

    /** Types a key's main character. Shift applies on the letter layer and releases after one letter. */
    fun typePrimary(text: String) {
        val s = _state.value
        val out = if (s.layer == Layer.Letters && s.shift != ShiftState.Off) text.uppercase(Locale.ROOT) else text
        if (text.length == 1 && text[0] in WORD_ENDERS && applyCorrection(out)) {
            edited()
            return
        }
        forgetEdits()
        if (text.any(Char::isLetter)) keepWord = null
        editor.commit(out)
        if (s.shift == ShiftState.Once && text.any(Char::isLetter)) {
            autoShifted = false
            _state.update { it.copy(shift = ShiftState.Off) }
        }
        edited()
    }

    /** Types text exactly as given. Used for hold characters, symbols, emoji and suggestions. */
    fun typeLiteral(text: String) {
        if (text.length == 1 && text[0] in WORD_ENDERS && applyCorrection(text)) {
            edited()
            return
        }
        forgetEdits()
        editor.commit(text)
        edited()
    }

    fun space() {
        val now = clock()
        if (policy.doubleSpacePeriod && now - lastSpaceAt <= DOUBLE_SPACE_MS) {
            val before = editor.textBeforeCursor(2)
            if (before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                lastSpaceAt = NEVER
                forgetEdits()
                editor.replaceBefore(1, ". ")
                edited()
                return
            }
        }
        lastSpaceAt = now
        if (applyCorrection(" ")) edited() else typeLiteral(" ")
    }

    fun editAction(action: EditAction) {
        forgetEdits()
        editor.editAction(action)
        edited()
    }

    fun selectedText(): String = if (policy.sensitive) "" else editor.selectedText()

    /** Captures the selection, or the readable part of the field, for a single translation request. */
    fun textToTranslate(): String {
        translation = null
        if (policy.sensitive) return ""
        val input = editor.translationInput()
        translation = editRevision to input
        return input.text
    }

    fun canApplyTranslation(replace: Boolean = false): Boolean {
        val (revision, input) = translation ?: return false
        return !policy.sensitive && revision == editRevision && input.text.isNotBlank() &&
            (!replace || input.replaceSafe) && editor.translationInput() == input
    }

    fun insertTranslation(text: String): Boolean {
        if (!canApplyTranslation()) return false
        forgetEdits()
        if (!editor.insertTranslation(text, translation?.second)) return false
        edited()
        return true
    }

    fun replaceField(text: String): Boolean {
        if (!canApplyTranslation(replace = true)) return false
        forgetEdits()
        if (!editor.replaceTranslation(text, translation?.second)) return false
        edited()
        return true
    }

    fun enter() {
        applyCorrection("", andThen = false)
        forgetEdits()
        editor.enter()
        edited()
    }

    fun backspace() {
        val fix = lastFix
        if (fix != null) {
            val placed = fix.replacement + fix.trigger
            if (editor.textBeforeCursor(placed.length) == placed) {
                editor.replaceBefore(placed.length, fix.original)
                forgetEdits()
                keepWord = fix.original
                edited()
                return
            }
        }
        forgetEdits()
        editor.deleteBackward()
        edited()
    }

    /**
     * Runs while the backspace key is held: waits, then deletes characters at a steady rate
     * and switches to whole words after [CHARS_BEFORE_WORDS] characters. Cancel it on release.
     */
    suspend fun repeatBackspace(session: Long = editorSession) {
        delay(REPEAT_START_MS)
        if (session != editorSession) return
        forgetEdits()
        var count = 0
        while (session == editorSession) {
            if (count < CHARS_BEFORE_WORDS) editor.deleteBackward() else editor.deleteWordBackward()
            edited()
            count++
            delay(if (count < CHARS_BEFORE_WORDS) CHAR_REPEAT_MS else WORD_REPEAT_MS)
        }
    }

    fun dragCursor(steps: Int) {
        if (steps != 0) {
            editRevision++
            lastSpaceAt = NEVER
            forgetEdits()
            editor.moveCursor(steps)
            lastCursorContext = cursorContext()
            refreshAutoShift()
            onTextChanged?.invoke()
        }
    }

    fun tapShift() {
        val now = clock()
        val s = _state.value.shift
        val next = when {
            s == ShiftState.Caps -> ShiftState.Off
            s == ShiftState.Once && now - lastShiftTapAt <= DOUBLE_TAP_MS -> ShiftState.Caps
            s == ShiftState.Once -> ShiftState.Off
            else -> ShiftState.Once
        }
        lastShiftTapAt = now
        autoShifted = false
        _state.update { it.copy(shift = next) }
    }

    fun showLayer(layer: Layer) {
        editRevision++
        translation = null
        _state.update { it.copy(layer = layer, preview = null) }
    }

    fun toggleSymbolPage() {
        val next = if (_state.value.layer == Layer.Symbols1) Layer.Symbols2 else Layer.Symbols1
        showLayer(next)
    }

    /** Waits for the hold delay, then shows the preview bubble. Does nothing for keys without a hold character. */
    suspend fun beginHold(keyId: String, secondary: String?, delayMs: Long, session: Long = editorSession) {
        if (secondary == null) return
        delay(delayMs)
        if (session != editorSession) return
        _state.update { it.copy(preview = KeyPreview(keyId, secondary)) }
    }

    /** On release: inserts the hold character if the bubble was showing, otherwise the main character. */
    fun endHold(keyId: String, primary: String) {
        val p = _state.value.preview
        _state.update { it.copy(preview = null) }
        if (p != null && p.keyId == keyId) typeLiteral(p.text) else typePrimary(primary)
    }

    fun cancelHold() {
        if (_state.value.preview != null) _state.update { it.copy(preview = null) }
    }

    /** The word being typed, for suggestions. Empty when the cursor is not at the end of a word. */
    fun currentWord(): String = if (editor.selectedText().isNotEmpty() || insideWord()) "" else wordAtEnd(editor.textBeforeCursor(WORD_LOOKBACK))

    private fun insideWord(): Boolean = editor.textAfterCursor(1).firstOrNull()?.let { it.isLetter() || it == '\'' } == true

    /** What the suggestion strip should show right now. */
    fun suggestions(): List<String> = suggestionLookup().invoke()

    internal fun suggestionLookup(): () -> List<String> {
        val alts = swipeAlternatives
        if (swipeWord != null && alts.isNotEmpty()) return { alts }
        val e = engine() ?: return { emptyList() }
        val word = currentWord()
        return { e.suggest(word) }
    }

    /** Puts [suggestion] in place of the word being typed, or in place of the last swiped word. */
    fun applySuggestion(suggestion: String) {
        if (policy.sensitive || editor.selectedText().isNotEmpty() || insideWord()) return
        val swiped = swipeWord
        if (swiped != null) {
            val placed = "$swiped "
            if (editor.textBeforeCursor(placed.length) == placed) {
                editor.replaceBefore(placed.length, "$suggestion ")
                forgetEdits()
                edited()
                return
            }
        }
        val word = currentWord()
        forgetEdits()
        editor.replaceBefore(word.length, "$suggestion ")
        edited()
    }

    /**
     * Inserts a swiped word and a trailing space. [words] is best first; the rest are kept for the
     * suggestion strip in case the best guess was wrong.
     */
    fun commitSwipe(words: List<String>) {
        val best = words.firstOrNull() ?: return
        val shift = _state.value.shift
        val cased = when (shift) {
            ShiftState.Caps -> best.uppercase(Locale.ROOT)
            ShiftState.Once -> best.replaceFirstChar { it.uppercase(Locale.ROOT) }
            ShiftState.Off -> best
        }
        val before = editor.textBeforeCursor(2)
        val needSpace = before.isNotEmpty() && !before.last().isWhitespace() && before.last() !in OPENERS
        forgetEdits()
        keepWord = null
        editor.commit((if (needSpace) " " else "") + cased + " ")
        if (shift == ShiftState.Once) {
            autoShifted = false
            _state.update { it.copy(shift = ShiftState.Off) }
        }
        swipeWord = cased
        swipeAlternatives = words.drop(1).map { w ->
            when (shift) {
                ShiftState.Caps -> w.uppercase(Locale.ROOT)
                ShiftState.Once -> w.replaceFirstChar { it.uppercase(Locale.ROOT) }
                ShiftState.Off -> w
            }
        }
        edited(keepSwipe = true)
    }

    /**
     * Replaces the word before the cursor with its correction and then types [trigger] (the space or
     * punctuation that ended the word). Returns true when it did, so the caller must not type the trigger again.
     */
    private fun applyCorrection(trigger: String, andThen: Boolean = true): Boolean {
        if (!policy.autocorrect || policy.sensitive || _state.value.layer == Layer.Emoji ||
            editor.selectedText().isNotEmpty() || insideWord()
        ) return false
        val e = engine() ?: return false
        val before = editor.textBeforeCursor(WORD_LOOKBACK)
        val word = wordAtEnd(before)
        if (word.isEmpty()) return false
        if (word == keepWord) {
            keepWord = null
            return false
        }
        val charBefore = before.getOrNull(before.length - word.length - 1)
        if (charBefore != null && charBefore in NOT_PROSE) return false
        val capitalized = word.length > 1 && word[0].isUpperCase()
        if (capitalized && !startsSentence(before.dropLast(word.length)) && word.lowercase(Locale.ROOT) !in WordEngine.CONTRACTIONS) {
            return false
        }
        val fix = e.correct(word) ?: return false
        if (fix == word) return false
        editor.replaceBefore(word.length, fix + trigger)
        forgetEdits()
        lastFix = if (andThen) Fix(word, fix, trigger) else null
        return true
    }

    private fun forgetEdits() {
        lastFix = null
        swipeWord = null
        swipeAlternatives = emptyList()
    }

    private fun edited(keepSwipe: Boolean = false) {
        editRevision++
        translation = null
        lastCursorContext = cursorContext()
        if (!keepSwipe) {
            swipeWord = null
            swipeAlternatives = emptyList()
        }
        refreshAutoShift()
        onTextChanged?.invoke()
    }

    /** Turns shift on at the start of a sentence, and off again if the cursor moved away from one. */
    fun refreshAutoShift() {
        if (!policy.autoCapitalize || _state.value.layer != Layer.Letters) return
        val shift = _state.value.shift
        val atStart = startsSentence(editor.textBeforeCursor(SENTENCE_LOOKBACK))
        when {
            atStart && shift == ShiftState.Off -> {
                autoShifted = true
                _state.update { it.copy(shift = ShiftState.Once) }
            }

            !atStart && autoShifted && shift == ShiftState.Once -> {
                autoShifted = false
                _state.update { it.copy(shift = ShiftState.Off) }
            }
        }
    }

    private fun wordAtEnd(before: String): String {
        val start = before.indexOfLast { !(it.isLetter() || it == '\'') } + 1
        return before.substring(start)
    }

    /** True at the start of the text, after a new line, or after sentence punctuation and a space. */
    private fun startsSentence(before: String): Boolean {
        if (before.isEmpty()) return true
        if (before.last() == '\n') return true
        val trimmed = before.trimEnd(' ')
        return trimmed.length < before.length && trimmed.isNotEmpty() && trimmed.last() in ".!?" || trimmed.isEmpty()
    }

    companion object {
        const val DOUBLE_TAP_MS = 300L
        const val DOUBLE_SPACE_MS = 800L
        const val REPEAT_START_MS = 400L
        const val CHAR_REPEAT_MS = 50L
        const val WORD_REPEAT_MS = 120L
        const val CHARS_BEFORE_WORDS = 12
        private const val WORD_LOOKBACK = 40
        private const val SENTENCE_LOOKBACK = 6
        private const val WORD_ENDERS = ".,!?;:"
        private const val NOT_PROSE = "@#/\\._-:+="
        private const val OPENERS = "([{\"'\u201C-/"
        private const val NEVER = Long.MIN_VALUE / 2
    }
}
