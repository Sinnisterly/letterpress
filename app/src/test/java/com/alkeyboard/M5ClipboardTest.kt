package com.alkeyboard

import com.alkeyboard.ime.ClipList
import com.alkeyboard.ime.clipboardRows
import org.junit.Assert.*
import org.junit.Test

class M5ClipboardTest {
    @Test fun recentClipsExpireWithoutRefreshingOthers() {
        var now = 100L
        val list = ClipList(limit = 3, clock = { now }, retentionMillis = 50L)
        list.add("old")
        now = 130
        list.add("new")
        now = 150
        list.prune()
        assertEquals(listOf("new"), list.items.value)
        now = 180
        list.prune()
        assertTrue(list.items.value.isEmpty())
    }

    @Test fun freshCopyRefreshesOnlyThatClipAndShorterRetentionPrunesImmediately() {
        var now = 100L
        val list = ClipList(clock = { now }, retentionMillis = 100L)
        list.add("one")
        now += 10
        list.add("two")
        now += 30
        list.add("one")
        list.setRetention(25L)
        assertEquals(listOf("one"), list.items.value)
    }

    @Test fun searchFiltersPinsAndHistoryWithoutDuplicatingPinsOrShowingDisabledHistory() {
        val pins = listOf("Mi café", "other")
        val recent = listOf("Mi café", "CAFE order", "three")
        assertEquals(listOf("Mi café" to true, "CAFE order" to false), clipboardRows(pins, recent, true, "cafe"))
        assertEquals(listOf("Mi café" to true), clipboardRows(pins, recent, false, "cafe"))
    }
}
