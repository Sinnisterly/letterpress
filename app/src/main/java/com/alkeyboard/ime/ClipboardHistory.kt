package com.alkeyboard.ime

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Pure list logic, split out so it can be tested without Android. Newest first, no duplicates, capped. */
class ClipList(private val limit: Int = MAX_CLIPS) {
    private val _items = MutableStateFlow<List<String>>(emptyList())
    val items: StateFlow<List<String>> = _items.asStateFlow()

    fun add(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || clean.length > MAX_LENGTH) return
        _items.value = (listOf(text) + _items.value.filterNot { it == text }).take(limit)
    }

    fun remove(text: String) {
        _items.value = _items.value.filterNot { it == text }
    }

    fun clear() {
        _items.value = emptyList()
    }

    companion object {
        const val MAX_CLIPS = 30
        const val MAX_LENGTH = 2000
    }
}

/** Private fields suppress the current clipboard until a fresh ordinary copy arrives. */
internal class ClipboardCaptureGate {
    private var blockedUntilChange = false

    fun accepts(enabled: Boolean, permitted: Boolean, changed: Boolean): Boolean {
        if (!permitted) blockedUntilChange = true
        if (!enabled || !permitted) return false
        if (changed) blockedUntilChange = false
        return !blockedUntilChange
    }
}

/**
 * Remembers what was copied while the keyboard process is alive. Nothing is written to disk: only clips the user
 * pins are saved, through settings. Clips the source marks as sensitive (password managers do) are never kept.
 */
class ClipboardHistory(context: Context) {
    private val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val list = ClipList()
    val items: StateFlow<List<String>> = list.items

    var enabled: () -> Boolean = { false }
    /** Temporary context restrictions are separate from the history preference. */
    var recording: () -> Boolean = { false }
    private val gate = ClipboardCaptureGate()

    private val listener = ClipboardManager.OnPrimaryClipChangedListener { capture(changed = true) }

    fun start() {
        manager.addPrimaryClipChangedListener(listener)
        capture()
    }

    fun stop() {
        manager.removePrimaryClipChangedListener(listener)
    }

    fun capture(changed: Boolean = false) {
        val historyEnabled = enabled()
        if (!historyEnabled) list.clear()
        if (!gate.accepts(historyEnabled, recording(), changed)) return
        val clip = try {
            manager.primaryClip
        } catch (_: SecurityException) {
            null
        } ?: return
        if (isSensitive(clip.description) || clip.itemCount == 0) return
        val text = clip.getItemAt(0).text?.toString() ?: return
        list.add(text)
    }

    fun remove(text: String) = list.remove(text)

    fun clear() = list.clear()

    private fun isSensitive(d: ClipDescription): Boolean {
        val extras = d.extras ?: return false
        return extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) ||
            (Build.VERSION.SDK_INT < 33 && extras.getBoolean("android.content.extra.IS_SENSITIVE", false))
    }

    /** Puts [text] on the system clipboard, for copying a pinned clip somewhere else. */
    fun copy(text: String) {
        manager.setPrimaryClip(ClipData.newPlainText("Letterpress", text))
    }
}
