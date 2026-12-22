package com.alkeyboard

import com.alkeyboard.data.BackgroundStore
import com.alkeyboard.data.DecodedBackground
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.ThemeProfileStore
import com.alkeyboard.ui.fonts.FontStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class M4ThemeArchiveTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun store(path: String, decode: (File) -> DecodedBackground = ::decodeTestBackground) =
        ThemeProfileStore(File(tmp.root, path), BackgroundStore(tmp.root), FontStore(File(tmp.root, "fonts")), decode)

    @Test fun exportedThemeCanBeImportedOnAnotherInstall() = runBlocking {
        val first = store("first")
        val saved = first.save("Quiet", KeyboardSettings(inputColor = 42, fontScale = 1.2f, myWords = listOf("private")))
        val bytes = ByteArrayOutputStream().also { output -> first.export(saved.id) { output } }.toByteArray()
        val second = store("second")
        val imported = second.import { ByteArrayInputStream(bytes) }
        val restored = second.restore(imported.id)
        val current = KeyboardSettings(myWords = listOf("keep"))
        val result = restored.profile.applyTo(current)
        assertEquals("Quiet", imported.name)
        assertEquals(42, result.inputColor)
        assertEquals(1.2f, result.fontScale, .0001f)
        assertEquals(listOf("keep"), result.myWords)
    }

    @Test fun archiveTraversalAndDuplicateEntriesAreNotAccepted() {
        val bytes = ByteArrayOutputStream().also { buffer ->
            ZipOutputStream(buffer).use { zip -> zip.putNextEntry(ZipEntry("../outside")); zip.write("bad".toByteArray()); zip.closeEntry() }
        }.toByteArray()
        assertThrows(Exception::class.java) { store("profiles").import { ByteArrayInputStream(bytes) } }
        assertFalse(File(tmp.root, "outside").exists())
        assertTrue(store("profiles").list().isEmpty())
    }
    @Test fun portableThemeRestoresWallpaperAndInstalledFont() = restoreWallpaperAndFont(::decodeTestBackground)

    @Test fun portableThemeRestoresWallpaperAndInstalledFontFromBufferedSource() = restoreWallpaperAndFont(::decodeBufferedBackground)

    private fun restoreWallpaperAndFont(decode: (File) -> DecodedBackground) = runBlocking {
        val backgrounds = BackgroundStore(tmp.root)
        val bitmap = android.graphics.Bitmap.createBitmap(12, 8, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.MAGENTA)
        val background = backgrounds.save(bitmap)
        val source = File("src/main/res/font/libre_franklin.ttf")
        val fonts = FontStore(File(tmp.root, "fonts"))
        assertTrue(source.inputStream().use { fonts.install("Sample.ttf", it) }.ok)
        val themes = store("media", decode)
        val saved = themes.save("With assets", KeyboardSettings(backgroundFile = background, fontFile = "Sample.ttf"))
        backgrounds.delete(background); assertTrue(fonts.delete("Sample.ttf"))
        val restored = themes.restore(saved.id)
        assertNotNull(restored.background)
        assertNotNull(backgrounds.load(restored.background!!, 12))
        assertArrayEquals(source.readBytes(), fonts.installedFile(restored.font)!!.readBytes())
    }

}
