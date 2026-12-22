package com.alkeyboard

import androidx.compose.ui.text.font.FontFamily
import com.alkeyboard.ui.fonts.FontStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FontInstallerTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var fontsDir: File
    private lateinit var store: FontStore

    @Before
    fun setUp() {
        fontsDir = File(tmp.root, "files/fonts")
        store = FontStore(fontsDir)
    }

    private fun fontBytes(name: String = "libre_franklin.ttf"): ByteArray = listOf(
        File("src/main/res/font/$name"), File("app/src/main/res/font/$name"),
    ).first { it.isFile }.readBytes()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, data) ->
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun extractsFontsFromAZipIntoTheFontsFolder() {
        val archive = zip(
            "Fancy/Fancy-Regular.ttf" to fontBytes(),
            "Fancy/Fancy-Bold.otf" to fontBytes("bodoni_moda.ttf"),
            "Fancy/readme.txt" to "hello".toByteArray(),
        )
        val result = store.install("fancy.zip", ByteArrayInputStream(archive))

        assertTrue(result.ok)
        assertEquals(listOf("Fancy-Regular.ttf", "Fancy-Bold.otf").sorted(), result.installed.sorted())
        assertEquals(0, result.rejected)
        assertTrue(File(fontsDir, "Fancy-Regular.ttf").isFile)
        assertTrue(File(fontsDir, "Fancy-Bold.otf").isFile)
        assertFalse("Non-font files must not be saved", File(fontsDir, "readme.txt").exists())
        assertEquals(listOf("Fancy-Bold.otf", "Fancy-Regular.ttf"), store.list())
    }

    @Test
    fun savedFileIsAnExactCopy() {
        val data = fontBytes()
        store.install("Copy.ttf", ByteArrayInputStream(data))
        assertTrue(data.contentEquals(File(fontsDir, "Copy.ttf").readBytes()))
    }

    @Test
    fun installsASingleTtfAndOtfFile() {
        assertTrue(store.install("One.ttf", ByteArrayInputStream(fontBytes())).ok)
        assertTrue(store.install("Two.otf", ByteArrayInputStream(fontBytes("bodoni_moda.ttf"))).ok)
        assertEquals(listOf("One.ttf", "Two.otf"), store.list())
    }

    @Test
    fun rejectsFilesWithoutAFontHeader() {
        val fake = "this is not a font".toByteArray()
        val result = store.install("Fake.ttf", ByteArrayInputStream(fake))
        assertFalse(result.ok)
        assertEquals(1, result.rejected)
        assertEquals(emptyList<String>(), store.list())
        assertFalse(File(fontsDir, "Fake.ttf.part").exists())
    }

    @Test
    fun zipKeepsGoodFontsAndCountsBadOnes() {
        val archive = zip("Good.ttf" to fontBytes(), "Bad.ttf" to "nope".toByteArray())
        val result = store.install("mixed.zip", ByteArrayInputStream(archive))
        assertEquals(listOf("Good.ttf"), result.installed)
        assertEquals(1, result.rejected)
    }

    @Test
    fun zipEntriesCannotEscapeTheFontsFolder() {
        val archive = zip("../../evil.ttf" to fontBytes(), "..\\..\\evil2.ttf" to fontBytes(), ".hidden.ttf" to fontBytes())
        val result = store.install("evil.zip", ByteArrayInputStream(archive))
        assertEquals(listOf("evil.ttf", "evil2.ttf"), result.installed.sorted())
        assertFalse(File(tmp.root, "evil.ttf").exists())
        assertFalse(File(tmp.root, "files/evil.ttf").exists())
        assertTrue(File(fontsDir, "evil.ttf").isFile)
        assertFalse(File(fontsDir, ".hidden.ttf").exists())
    }

    @Test
    fun aZipWithNoFontsInstallsNothing() {
        val result = store.install("docs.zip", ByteArrayInputStream(zip("notes.txt" to "x".toByteArray())))
        assertFalse(result.ok)
    }

    @Test
    fun aCorruptZipDoesNotCrash() {
        val result = store.install("broken.zip", ByteArrayInputStream("PK garbage".toByteArray()))
        assertFalse(result.ok)
    }

    @Test
    fun unsupportedExtensionsAreRefused() {
        val result = store.install("font.exe", ByteArrayInputStream(fontBytes()))
        assertFalse(result.ok)
        assertFalse(fontsDir.exists() && fontsDir.listFiles().orEmpty().isNotEmpty())
    }

    @Test
    fun oversizedFontsAreRefused() {
        val tooBig = object : java.io.InputStream() {
            private var sent = 0L
            override fun read(): Int = -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (sent == 0L) {
                    b[off] = 0; b[off + 1] = 1; b[off + 2] = 0; b[off + 3] = 0
                    sent = 4
                    return 4
                }
                if (sent > FontStore.MAX_FONT_BYTES + 1024) return -1
                java.util.Arrays.fill(b, off, off + len, 7)
                sent += len
                return len
            }
        }
        val result = store.install("Huge.ttf", tooBig)
        assertFalse(result.ok)
        assertFalse(File(fontsDir, "Huge.ttf").exists())
    }

    @Test
    fun missingOrCorruptFontsFallBackToTheDefaultFamily() {
        fontsDir.mkdirs()
        File(fontsDir, "Corrupt.ttf").writeBytes("garbage, not a font".toByteArray())

        assertSame(FontFamily.Default, store.family(null))
        assertSame(FontFamily.Default, store.family("DoesNotExist.ttf"))
        assertSame(FontFamily.Default, store.family("Corrupt.ttf"))
        assertSame(FontFamily.Default, store.family("../Corrupt.ttf"))
        assertSame(FontFamily.Default, store.family("notafont.txt"))
    }

    @Test
    fun anInstalledFontLoadsWithoutThrowing() {
        store.install("Ok.ttf", ByteArrayInputStream(fontBytes()))
        assertNotNull(store.family("Ok.ttf"))
    }

    @Test
    fun deleteRemovesTheFileAndRefusesOtherPaths() {
        store.install("Gone.ttf", ByteArrayInputStream(fontBytes()))
        val outside = File(tmp.root, "files/outside.ttf").also { it.writeBytes(fontBytes()) }

        assertTrue(store.delete("Gone.ttf"))
        assertEquals(emptyList<String>(), store.list())
        assertFalse(store.delete("../outside.ttf"))
        assertTrue(outside.exists())
    }

    @Test
    fun installingTheSameNameReplacesTheFont() {
        store.install("Same.ttf", ByteArrayInputStream(fontBytes()))
        val replacement = fontBytes("bodoni_moda.ttf")
        store.install("Same.ttf", ByteArrayInputStream(replacement))
        assertTrue(replacement.contentEquals(File(fontsDir, "Same.ttf").readBytes()))
        assertEquals(listOf("Same.ttf"), store.list())
    }

    @Test
    fun displayNamesAreReadable() {
        assertEquals("Some Font Regular", FontStore.displayName("Some_Font-Regular.ttf"))
    }
}
