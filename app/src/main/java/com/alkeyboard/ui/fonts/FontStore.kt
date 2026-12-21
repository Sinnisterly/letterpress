package com.alkeyboard.ui.fonts

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

data class InstallResult(val installed: List<String>, val rejected: Int) {
    val ok get() = installed.isNotEmpty()
}

/** Keeps installed fonts in [dir] (normally filesDir/fonts) and turns them into Compose font families. */
class FontStore(private val dir: File) {

    private val cache = HashMap<String, FontFamily>()

    /** Installed font file names, sorted by display name. */
    fun list(): List<String> =
        dir.listFiles { f -> f.isFile && isFontName(f.name) }?.map { it.name }?.sortedBy { it.lowercase() }.orEmpty()

    /**
     * Installs a .zip, .ttf or .otf from [input]. Zips are unpacked and only valid font files are kept.
     * Nothing else is ever written, and entry paths are ignored so an archive cannot escape [dir].
     */
    fun install(fileName: String, input: InputStream): InstallResult {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".zip") -> installZip(input)
            isFontName(lower) -> installSingle(fileName, input)
            else -> InstallResult(emptyList(), 1)
        }
    }

    private fun installSingle(fileName: String, input: InputStream): InstallResult {
        val saved = saveFont(fileName, input)
        return if (saved != null) InstallResult(listOf(saved), 0) else InstallResult(emptyList(), 1)
    }

    private fun installZip(input: InputStream): InstallResult {
        val installed = ArrayList<String>()
        var rejected = 0
        try {
            ZipInputStream(input.buffered()).use { zip ->
                var inspected = 0
                while (inspected < MAX_ZIP_ENTRIES) {
                    val entry = zip.nextEntry ?: break
                    inspected++
                    if (entry.isDirectory) continue
                    val base = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    if (base.startsWith(".") || !isFontName(base)) continue
                    val saved = saveFont(base, zip)
                    if (saved != null) installed += saved else rejected++
                }
            }
        } catch (_: IOException) {
            rejected++
        } catch (_: IllegalArgumentException) {
            rejected++
        }
        return InstallResult(installed, rejected)
    }

    /** Reads up to the size cap, checks the file header, then moves it into place. Returns the stored name or null. */
    private fun saveFont(rawName: String, input: InputStream): String? {
        val name = sanitize(rawName)
        if (!isFontName(name)) return null
        dir.mkdirs()
        val tmp = File(dir, "$name.part")
        try {
            val head = ByteArray(4)
            val read = readHeader(input, head)
            if (read < 4 || !hasFontHeader(head)) return null
            var total = read.toLong()
            tmp.outputStream().use { out ->
                out.write(head)
                total += copyCapped(input, out, MAX_FONT_BYTES - total)
            }
            if (total > MAX_FONT_BYTES) return null
            val target = File(dir, name)
            if (target.exists() && !target.delete()) return null
            if (!tmp.renameTo(target)) return null
            return name
        } catch (_: IOException) {
            return null
        } finally {
            tmp.delete()
        }
    }

    private fun copyCapped(input: InputStream, out: OutputStream, limit: Long): Long {
        val buf = ByteArray(16 * 1024)
        var copied = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) return copied
            copied += n
            if (copied > limit) throw IOException("Font file is too large")
            out.write(buf, 0, n)
        }
    }

    fun delete(fileName: String): Boolean {
        val file = fileFor(fileName) ?: return false
        return file.delete()
    }

    /**
     * The font family for an installed file, or the system default when [fileName] is null,
     * missing or damaged. A bad font file must never break the keyboard.
     */
    fun family(fileName: String?): FontFamily {
        if (fileName == null) return FontFamily.Default
        val file = fileFor(fileName) ?: return FontFamily.Default
        // The timestamp is part of the key so a font reinstalled by the settings app reloads in the keyboard.
        val key = "$fileName:${file.lastModified()}"
        cache[key]?.let { return it }
        val family = try {
            if (!file.isFile || !fileHasHeader(file)) FontFamily.Default else FontFamily(Typeface.createFromFile(file))
        } catch (_: Exception) {
            FontFamily.Default
        }
        cache[key] = family
        return family
    }

    /** Resolves to a file inside [dir], or null if the name tries to point somewhere else. */
    /** Reads up to head.size bytes. InputStream.readNBytes needs API 33, so this loops. */
    private fun readHeader(input: InputStream, head: ByteArray): Int {
        var n = 0
        while (n < head.size) {
            val r = input.read(head, n, head.size - n)
            if (r < 0) break
            n += r
        }
        return n
    }

    private fun fileFor(fileName: String): File? {
        if (fileName.contains('/') || fileName.contains('\\') || !isFontName(fileName)) return null
        return File(dir, fileName)
    }

    private fun fileHasHeader(file: File): Boolean = try {
        file.inputStream().use { s ->
            val head = ByteArray(4)
            readHeader(s, head) == 4 && hasFontHeader(head)
        }
    } catch (_: IOException) {
        false
    }

    companion object {
        const val MAX_FONT_BYTES = 20L * 1024 * 1024
        const val MAX_ZIP_ENTRIES = 300

        fun isFontName(name: String): Boolean {
            val l = name.lowercase()
            return l.endsWith(".ttf") || l.endsWith(".otf")
        }

        /** TrueType (0x00010000, "true"), OpenType/CFF ("OTTO") and collections ("ttcf"). */
        fun hasFontHeader(b: ByteArray): Boolean {
            if (b.size < 4) return false
            val v = ((b[0].toInt() and 0xFF) shl 24) or ((b[1].toInt() and 0xFF) shl 16) or
                ((b[2].toInt() and 0xFF) shl 8) or (b[3].toInt() and 0xFF)
            return v == 0x00010000 || v == 0x4F54544F || v == 0x74727565 || v == 0x74746366
        }

        private fun sanitize(name: String): String =
            name.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^A-Za-z0-9._ -]"), "_").take(80)

        /** "SomeFont-Regular.ttf" becomes "SomeFont Regular". */
        fun displayName(fileName: String): String =
            fileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
    }
}
