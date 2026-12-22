package com.alkeyboard

import com.alkeyboard.ui.fonts.daFontRedirect
import java.io.IOException
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DaFontDownloadPolicyTest {
    private val start = URL("https://www.dafont.com/font.zip")

    @Test
    fun secureRelativeRedirectIsAllowed() {
        assertEquals("https://www.dafont.com/files/font.zip", daFontRedirect(start, "/files/font.zip").toString())
    }

    @Test
    fun redirectToAnotherHostIsRejectedBeforeItCanBeFollowed() {
        assertThrows(IOException::class.java) { daFontRedirect(start, "https://example.com/font.zip") }
    }

    @Test
    fun downgradeAndNonDefaultPortsAreRejected() {
        assertThrows(IOException::class.java) { daFontRedirect(start, "http://www.dafont.com/font.zip") }
        assertThrows(IOException::class.java) { daFontRedirect(start, "https://www.dafont.com:8443/font.zip") }
    }
}
