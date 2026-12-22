package com.alkeyboard

import com.alkeyboard.data.BackgroundStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackgroundReplacementTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun failedSettingsWriteKeepsThePreviousBackground() = runBlocking {
        val old = File(tmp.root, "bg_old.jpg").apply { writeText("old") }
        val next = File(tmp.root, "bg_next.jpg").apply { writeText("next") }
        val store = BackgroundStore(tmp.root)
        try {
            store.commitReplacement(next.name) {
                assertTrue(old.exists())
                throw IOException("Storage is unavailable")
            }
            fail("Expected a storage error")
        } catch (_: IOException) {
            assertTrue(old.exists())
            assertFalse(next.exists())
        }
    }

    @Test
    fun successfulSettingsWriteRemovesOnlyTheOldBackground() = runBlocking {
        val old = File(tmp.root, "bg_old.jpg").apply { writeText("old") }
        val next = File(tmp.root, "bg_next.jpg").apply { writeText("next") }
        val store = BackgroundStore(tmp.root)
        store.commitReplacement(next.name) { name ->
            assertEquals(next.name, name)
            assertTrue(old.exists())
            old.name
        }
        assertFalse(old.exists())
        assertTrue(next.exists())
    }
}
