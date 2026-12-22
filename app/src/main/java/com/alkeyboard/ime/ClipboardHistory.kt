package com.alkeyboard.ime

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Newest first, no duplicates, bounded in size and lifetime. */
class ClipList(
    private val limit: Int = MAX_CLIPS,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
    retentionMillis: Long = 60 * 60 * 1000L,
) {
    private data class Entry(val text: String, val copiedAt: Long)
    private var entries = emptyList<Entry>()
    private var retention = retentionMillis.coerceAtLeast(1L)
    private val _items = MutableStateFlow<List<String>>(emptyList())
    val items: StateFlow<List<String>> = _items.asStateFlow()

    fun add(text: String) = add(text, 0L)

    internal fun add(text: String, ageMillis: Long) {
        if (ageMillis >= retention || text.isBlank() || text.length > MAX_LENGTH) return
        val now = clock()
        entries = (listOf(Entry(text, now - ageMillis.coerceAtLeast(0L))) + entries.filter { it.text != text && now - it.copiedAt < retention }).take(limit)
        publish()
    }

    fun setRetention(millis: Long) {
        retention = millis.coerceAtLeast(1L)
        prune()
    }

    fun prune() {
        val now = clock()
        entries = entries.filter { now - it.copiedAt < retention }
        publish()
    }

    fun nextExpiryDelay(): Long? = entries.minOfOrNull { it.copiedAt }?.let { (retention - (clock() - it)).coerceAtLeast(1L) }

    fun remove(text: String) {
        entries = entries.filterNot { it.text == text }
        publish()
    }

    fun clear() {
        entries = emptyList()
        publish()
    }

    private fun publish() { _items.value = entries.map { it.text } }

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
    private val list = ClipList(clock = SystemClock::elapsedRealtime)
    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var lastTimestamp: Long? = null
    private var lifetime = 60 * 60 * 1000L
    private val expire = Runnable { list.prune(); scheduleExpiry() }
    val items: StateFlow<List<String>> = list.items

    var enabled: () -> Boolean = { false }
    /** Temporary context restrictions are separate from the history preference. */
    var recording: () -> Boolean = { false }
    private val gate = ClipboardCaptureGate()

    private val listener = ClipboardManager.OnPrimaryClipChangedListener { capture(changed = true) }

    fun start() {
        if (started) return
        started = true
        manager.addPrimaryClipChangedListener(listener)
        capture()
    }

    fun stop() {
        manager.removePrimaryClipChangedListener(listener)
        started = false
        clear()
    }

    fun setRetention(millis: Long) {
        val next = millis.coerceAtLeast(1L)
        if (lifetime == next) return
        lifetime = next
        list.setRetention(lifetime)
        scheduleExpiry()
    }

    private fun scheduleExpiry() {
        handler.removeCallbacks(expire)
        if (started) list.nextExpiryDelay()?.let { handler.postDelayed(expire, it) }
    }

    fun capture(changed: Boolean = false) {
        val historyEnabled = enabled()
        if (!historyEnabled) clear()
        list.prune()
        scheduleExpiry()
        if (!gate.accepts(historyEnabled, recording(), changed)) return
        val clip = try {
            manager.primaryClip
        } catch (_: SecurityException) {
            null
        } ?: return
        val stamp = clip.description.timestamp
        // Opening another editor or reopening the panel is not another copy.
        if (!changed && stamp == lastTimestamp) return
        lastTimestamp = stamp
        if (stamp > 0 && System.currentTimeMillis() - stamp >= lifetime) return
        if (isSensitive(clip.description) || clip.itemCount == 0) return
        val text = clip.getItemAt(0).text?.toString() ?: return
        list.add(text, if (stamp > 0) (System.currentTimeMillis() - stamp).coerceAtLeast(0L) else 0L)
        scheduleExpiry()
    }

    fun remove(text: String) { list.remove(text); scheduleExpiry() }

    fun clear() { list.clear(); scheduleExpiry() }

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
