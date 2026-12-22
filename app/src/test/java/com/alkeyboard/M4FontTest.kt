package com.alkeyboard

import com.alkeyboard.ui.fonts.FontStore
import com.alkeyboard.ui.fonts.filteredFonts
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class M4FontTest {
    @get:Rule val tmp = TemporaryFolder()
    @Test fun noReplacementWithoutPermission() {
        val first = File("src/main/res/font/libre_franklin.ttf").readBytes()
        val second = File("src/main/res/font/bodoni_moda.ttf").readBytes()
        val store = FontStore(tmp.root) { true }
        assertTrue(store.install("sample.ttf", ByteArrayInputStream(first)).ok)
        assertFalse(store.install("sample.ttf", ByteArrayInputStream(second), replaceExisting = false).ok)
        assertArrayEquals(first, File(tmp.root, "sample.ttf").readBytes())
        assertTrue(store.install("sample.ttf", ByteArrayInputStream(second), replaceExisting = true).ok)
        assertArrayEquals(second, File(tmp.root, "sample.ttf").readBytes())
    }
    @Test fun searchUsesDisplayNamesAndSortCanReverse() {
        val all = listOf("Zebra.ttf", "My_Font-Regular.otf", "Another.ttf")
        assertEquals(listOf("My_Font-Regular.otf"), filteredFonts(all, "my font", false))
        assertEquals(listOf("Zebra.ttf", "My_Font-Regular.otf", "Another.ttf"), filteredFonts(all, "", true))
    }
}
