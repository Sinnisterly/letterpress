package com.alkeyboard

import com.alkeyboard.ui.fonts.FontStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FontArchiveSafetyTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun fixture(name: String): ByteArray = listOf(
        File("src/main/res/font/$name"), File("app/src/main/res/font/$name"),
    ).first { it.isFile }.readBytes()

    @Test
    fun archiveWithTooManyEntriesCannotReplaceAFont() {
        val dir = File(tmp.root, "fonts")
        val store = FontStore(dir) { true }
        val original = fixture("libre_franklin.ttf")
        val replacement = fixture("bodoni_moda.ttf")
        assertTrue(store.install("Same.ttf", original.inputStream()).ok)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("Same.ttf"))
            z.write(replacement)
            z.closeEntry()
            repeat(300) { i ->
                z.putNextEntry(ZipEntry("ignored$i.txt"))
                z.write(1)
                z.closeEntry()
            }
        }
        assertFalse(store.install("too-many.zip", out.toByteArray().inputStream()).ok)
        assertTrue(original.contentEquals(File(dir, "Same.ttf").readBytes()))
    }

    @Test
    fun headerAloneIsNotEnoughToReplaceAnInstalledFont() {
        val dir = File(tmp.root, "fonts")
        val store = FontStore(dir) { true }
        val original = fixture("libre_franklin.ttf")
        assertTrue(store.install("Same.ttf", original.inputStream()).ok)
        val malformed = ByteArray(256).apply { this[1] = 1 }
        assertFalse(store.install("Same.ttf", ByteArrayInputStream(malformed)).ok)
        assertTrue(original.contentEquals(File(dir, "Same.ttf").readBytes()))
    }

    @Test
    fun compressedNonFontEntriesCountTowardsTheExpansionLimit() {
        val dir = File(tmp.root, "fonts")
        val store = FontStore(dir) { true }
        val archive = File(tmp.root, "expanded.zip")
        ZipOutputStream(archive.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("notes.txt"))
            val block = ByteArray(64 * 1024)
            repeat(1100) { z.write(block) }
            z.closeEntry()
            z.putNextEntry(ZipEntry("Safe.ttf"))
            z.write(fixture("libre_franklin.ttf"))
            z.closeEntry()
        }
        archive.inputStream().use { assertFalse(store.install("expanded.zip", it).ok) }
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun platformFontRejectionDoesNotOverwriteExistingFont() {
        val dir = File(tmp.root, "fonts")
        var accepted = true
        val store = FontStore(dir) { accepted }
        val original = fixture("libre_franklin.ttf")
        assertTrue(store.install("Same.ttf", original.inputStream()).ok)
        accepted = false
        assertFalse(store.install("Same.ttf", fixture("bodoni_moda.ttf").inputStream()).ok)
        assertTrue(original.contentEquals(File(dir, "Same.ttf").readBytes()))
    }

}
