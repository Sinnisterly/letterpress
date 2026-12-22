package com.alkeyboard.ime

import android.os.SystemClock
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

/** The few text operations the keyboard needs. The real one wraps an InputConnection. */
interface EditorBridge {
    fun commit(text: String)
    fun deleteBackward()
    fun deleteWordBackward()
    fun moveCursor(steps: Int)
    fun enter()
    fun textBeforeCursor(max: Int): String
    fun textAfterCursor(max: Int): String = ""

    /** Deletes [count] UTF-16 units before the cursor and inserts [text] in their place. */
    fun replaceBefore(count: Int, text: String)

    /** The selected text, or empty when nothing is selected. */
    fun selectedText(): String = ""

    /** The whole field, as far as the app lets us read it. */
    fun fieldText(): String = ""

    /** Captures the source and surrounding text before a translation starts. */
    fun translationInput(): TranslationInput {
        val selected = selectedText()
        return TranslationInput(selected.ifEmpty { fieldText() }, selected.isNotEmpty(), true,
            textBeforeCursor(4000), textAfterCursor(4000))
    }

    /** Replaces the selection, or the whole field when nothing is selected. */
    fun replaceField(text: String) = Unit
    fun replaceTranslation(text: String, expected: TranslationInput? = null): Boolean {
        if (expected != null && translationInput() != expected) return false
        replaceField(text)
        return true
    }
    fun insertTranslation(text: String, expected: TranslationInput? = null): Boolean {
        if (expected != null && translationInput() != expected) return false
        commit(text)
        return true
    }

    fun editAction(action: EditAction) = Unit
}

data class TranslationInput(
    val text: String,
    val selection: Boolean,
    val replaceSafe: Boolean,
    val before: String,
    val after: String,
)

enum class EditAction(val menuId: Int) {
    SelectAll(android.R.id.selectAll),
    Copy(android.R.id.copy),
    Cut(android.R.id.cut),
    Paste(android.R.id.paste),
}

class InputConnectionEditor(
    private val connection: () -> InputConnection?,
    private val enterAction: () -> Int = { EditorInfo.IME_ACTION_NONE },
) : EditorBridge {

    override fun commit(text: String) {
        connection()?.commitText(text, 1)
    }

    override fun deleteBackward() {
        val ic = connection() ?: return
        if (hasSelection(ic)) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(256, 0)?.toString()
        if (before.isNullOrEmpty()) {
            ic.sendKey(KeyEvent.KEYCODE_DEL)
            return
        }
        val boundaries = android.icu.text.BreakIterator.getCharacterInstance().apply { setText(before) }
        val start = boundaries.preceding(before.length).coerceAtLeast(0)
        if (!ic.deleteSurroundingText(before.length - start, 0)) ic.sendKey(KeyEvent.KEYCODE_DEL)
    }

    override fun deleteWordBackward() {
        val ic = connection() ?: return
        if (hasSelection(ic)) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(WORD_LOOKBACK, 0)?.toString().orEmpty()
        if (before.isEmpty()) {
            ic.sendKey(KeyEvent.KEYCODE_DEL)
            return
        }
        var i = before.length
        while (i > 0 && before[i - 1].isWhitespace()) i--
        while (i > 0 && !before[i - 1].isWhitespace()) i--
        ic.deleteSurroundingText(before.length - i, 0)
    }

    override fun moveCursor(steps: Int) {
        val ic = connection() ?: return
        val code = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(kotlin.math.abs(steps)) { ic.sendKey(code) }
    }

    override fun enter() {
        val ic = connection() ?: return
        val action = enterAction()
        if (action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            if (!ic.commitText("\n", 1)) ic.sendKey(KeyEvent.KEYCODE_ENTER)
        } else {
            ic.performEditorAction(action)
        }
    }

    override fun textBeforeCursor(max: Int): String =
        connection()?.getTextBeforeCursor(max, 0)?.toString().orEmpty()

    override fun textAfterCursor(max: Int): String =
        connection()?.getTextAfterCursor(max, 0)?.toString().orEmpty()

    override fun replaceBefore(count: Int, text: String) {
        val ic = connection() ?: return
        ic.beginBatchEdit()
        try {
            if (count == 0 || ic.deleteSurroundingText(count, 0)) ic.commitText(text, 1)
        } finally {
            ic.endBatchEdit()
        }
    }

    override fun selectedText(): String = connection()?.getSelectedText(0)?.toString().orEmpty()

    override fun fieldText(): String {
        val ic = connection() ?: return ""
        return (ic.getTextBeforeCursor(FIELD_LIMIT, 0) ?: "").toString() + (ic.getTextAfterCursor(FIELD_LIMIT, 0) ?: "")
    }

    override fun translationInput(): TranslationInput {
        val ic = connection() ?: return TranslationInput("", false, false, "", "")
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val before = ic.getTextBeforeCursor(FIELD_LIMIT, 0)?.toString()
        val after = ic.getTextAfterCursor(FIELD_LIMIT, 0)?.toString()
        if (selected.isNotEmpty()) {
            return TranslationInput(selected, true, true, before.orEmpty(), after.orEmpty())
        }
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        val text = before.orEmpty() + after.orEmpty()
        val complete = before != null && after != null && before.length < FIELD_LIMIT && after.length < FIELD_LIMIT &&
            extracted != null && extracted.startOffset == 0 && extracted.partialStartOffset < 0 &&
            extracted.selectionStart == extracted.selectionEnd && extracted.text?.toString() == text
        return TranslationInput(text, false, complete, before.orEmpty(), after.orEmpty())
    }

    override fun replaceField(text: String) { replaceTranslation(text) }

    override fun insertTranslation(text: String, expected: TranslationInput?): Boolean {
        val ic = connection() ?: return false
        val input = translationInput()
        if (expected != null && input != expected) return false
        if (!input.selection) return ic.commitText(text, 1)
        // commitText replaces a selection. To insert instead, locate and collapse the verified selection.
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return false
        val field = extracted.text?.toString() ?: return false
        val start = minOf(extracted.selectionStart, extracted.selectionEnd)
        val end = maxOf(extracted.selectionStart, extracted.selectionEnd)
        if (extracted.startOffset < 0 || start < 0 || end > field.length || start == end ||
            field.substring(start, end) != input.text || extracted.startOffset > Int.MAX_VALUE - end) return false
        val from = extracted.startOffset + start
        val to = extracted.startOffset + end
        ic.beginBatchEdit()
        return try {
            if (!ic.setSelection(to, to)) return false
            if (ic.getSelectedText(0).isNullOrEmpty() &&
                ic.getTextBeforeCursor(minOf(input.text.length, FIELD_LIMIT), 0)?.toString() == input.text.takeLast(FIELD_LIMIT) &&
                ic.commitText(text, 1)) true
            else { ic.setSelection(from, to); false }
        } finally { ic.endBatchEdit() }
    }

    override fun replaceTranslation(text: String, expected: TranslationInput?): Boolean {
        val ic = connection() ?: return false
        val input = translationInput()
        if (!input.replaceSafe || (expected != null && expected != input)) return false
        ic.beginBatchEdit()
        return try {
            if (input.selection) return ic.commitText(text, 1)
            // Select the full source before committing. A rejected commit must not erase the original.
            if (!ic.setSelection(0, input.text.length)) return false
            val selected = ic.getSelectedText(0)?.toString()
            if (selected == input.text && ic.commitText(text, 1)) true else {
                ic.setSelection(input.before.length, input.before.length)
                false
            }
        } finally {
            ic.endBatchEdit()
        }
    }

    override fun editAction(action: EditAction) {
        connection()?.performContextMenuAction(action.menuId)
    }

    private fun hasSelection(ic: InputConnection) = !ic.getSelectedText(0).isNullOrEmpty()

    private fun InputConnection.sendKey(code: Int) {
        val now = SystemClock.uptimeMillis()
        val flags = KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
        sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags))
        sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags))
    }

    private companion object {
        const val WORD_LOOKBACK = 64
        const val FIELD_LIMIT = 4000
    }
}

/** The action the Enter key should perform for this field, or IME_ACTION_NONE for a plain newline. */
fun effectiveEnterAction(info: EditorInfo?): Int {
    if (info == null) return EditorInfo.IME_ACTION_NONE
    if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return EditorInfo.IME_ACTION_NONE
    return info.actionId.takeIf { info.actionLabel != null } ?: (info.imeOptions and EditorInfo.IME_MASK_ACTION)
}
