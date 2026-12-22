package com.alkeyboard

import com.alkeyboard.ime.ClipboardCaptureGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardCaptureGateTest {
    @Test
    fun privateClipRemainsBlockedUntilANewOrdinaryCopy() {
        val gate = ClipboardCaptureGate()
        assertTrue(gate.accepts(enabled = true, permitted = true, changed = false))
        assertFalse(gate.accepts(enabled = true, permitted = false, changed = true))
        assertFalse(gate.accepts(enabled = true, permitted = true, changed = false))
        assertFalse(gate.accepts(enabled = true, permitted = true, changed = false))
        assertTrue(gate.accepts(enabled = true, permitted = true, changed = true))
    }

    @Test
    fun disabledHistoryCannotCaptureEvenOnClipboardChange() {
        val gate = ClipboardCaptureGate()
        assertFalse(gate.accepts(enabled = false, permitted = true, changed = true))
        assertTrue(gate.accepts(enabled = true, permitted = true, changed = false))
    }
}
