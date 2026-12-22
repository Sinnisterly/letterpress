package com.alkeyboard.ui.fonts

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipInputStream

data class InstallResult(val installed: List<String>, val rejected: Int) {
    val ok get() = installed.isNotEmpty()
}

private fun platformCanLoadFont(file: File): Boolean = try {
    val buffer = file.inputStream().use { input ->
        val channel = input.channel
        val size = channel.size()
        require(size in 1L..FontStore.MAX_FONT_BYTES)
        val data = java.nio.ByteBuffer.allocateDirect(size.toInt())
        while (data.hasRemaining()) {
            check(channel.read(data) > 0)
        }
        data.flip()
        data
    }
    val font = android.graphics.fonts.Font.Builder(buffer).build()
    val family = android.graphics.fonts.FontFamily.Builder(font).build()
    Typeface.CustomFallbackBuilder(family).build()
    true
} catch (_: Exception) {
    false
}

/** Keeps installed fonts in [dir] (normally filesDir/fonts) and turns them into Compose font families. */
class FontStore(private val dir: File, private val canLoadFont: (File) -> Boolean = ::platformCanLoadFont) {

    private val cache = object : LinkedHashMap<String, FontFamily>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FontFamily>?): Boolean = size > 64
    }

    /** Installed font file names, sorted by display name. */
    fun list(): List<String> =
        dir.listFiles { f -> f.isFile && isFontName(f.name) }?.map { it.name }?.sortedBy { it.lowercase() }.orEmpty()

    /**
     * Installs a .zip, .ttf or .otf from [input]. Zips are unpacked and only valid font files are kept.
     * Nothing else is ever written, and entry paths are ignored so an archive cannot escape [dir].
     */
    @Synchronized
    fun install(fileName: String, input: InputStream, replaceExisting: Boolean = true): InstallResult {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".zip") -> installZip(input, replaceExisting)
            isFontName(lower) -> installSingle(fileName, input, replaceExisting)
            else -> InstallResult(emptyList(), 1)
        }
    }

    private fun installSingle(fileName: String, input: InputStream, replaceExisting: Boolean): InstallResult {
        val saved = saveFont(dir, fileName, input, replaceExisting)
        return if (saved != null) InstallResult(listOf(saved), 0) else InstallResult(emptyList(), 1)
    }

    private fun installZip(input: InputStream, replaceExisting: Boolean): InstallResult {
        val staged = linkedSetOf<String>()
        var rejected = 0
        dir.mkdirs()
        val staging = try {
            Files.createTempDirectory(dir.toPath(), "font-import-").toFile()
        } catch (_: IOException) {
            return InstallResult(emptyList(), 1)
        }
        try {
            ZipInputStream(input.buffered()).use { zip ->
                val budget = ArchiveBudget(zip)
                var inspected = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++inspected > MAX_ZIP_ENTRIES) throw ArchiveLimitException()
                    val base = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    if (!entry.isDirectory && !base.startsWith(".") && isFontName(base)) {
                        val saved = saveFont(staging, base, budget)
                        if (saved != null) staged += saved else rejected++
                    }
                    // Count skipped entries too, including the remainder of a rejected font.
                    budget.drain()
                }
            }
            val installed = ArrayList<String>()
            for (name in staged) {
                if (moveIntoPlace(File(staging, name), File(dir, name), replaceExisting)) installed += name else rejected++
            }
            return InstallResult(installed, rejected)
        } catch (_: IOException) {
            return InstallResult(emptyList(), rejected + 1)
        } catch (_: IllegalArgumentException) {
            return InstallResult(emptyList(), rejected + 1)
        } finally {
            staging.deleteRecursively()
        }
    }

    private class ArchiveLimitException : IOException("Font archive is too large")

    private class ArchiveBudget(private val zip: ZipInputStream) : InputStream() {
        private var remaining = MAX_ARCHIVE_BYTES

        override fun read(): Int = zip.read().also { if (it >= 0) spend(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = zip.read(b, off, minOf(len.toLong(), remaining + 1).toInt())
            if (count > 0) spend(count)
            return count
        }

        private fun spend(count: Int) {
            remaining -= count
            if (remaining < 0) throw ArchiveLimitException()
        }

        fun drain() {
            val buffer = ByteArray(16 * 1024)
            while (read(buffer) != -1) { /* Discard the rest of this entry. */ }
        }
    }

    /** Reads a capped file, validates its table directory and replaces the old font atomically. */
    private fun saveFont(targetDir: File, rawName: String, input: InputStream, replaceExisting: Boolean = true): String? {
        val name = sanitize(rawName)
        if (!isFontName(name) || (!replaceExisting && File(targetDir, name).exists())) return null
        targetDir.mkdirs()
        val tmp = try { File.createTempFile("font-", ".part", targetDir) } catch (_: IOException) { return null }
        try {
            val head = ByteArray(4)
            val read = readHeader(input, head)
            if (read < 4 || !hasFontHeader(head)) return null
            tmp.outputStream().use { out ->
                out.write(head)
                copyCapped(input, out, MAX_FONT_BYTES - read)
            }
            if (!validFontTables(tmp) || !canLoadFont(tmp)) return null
            return if (moveIntoPlace(tmp, File(targetDir, name), replaceExisting)) name else null
        } catch (e: ArchiveLimitException) {
            throw e
        } catch (_: IOException) {
            return null
        } finally {
            tmp.delete()
        }
    }

    private fun moveIntoPlace(source: File, target: File, replaceExisting: Boolean = true): Boolean = try {
        if (!replaceExisting && target.exists()) throw IOException("Font already installed")
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        true
    } catch (_: IOException) {
        false
    }

    /** A signature alone is not a font. Verify every table reference stays inside the file. */
    private fun validFontTables(file: File): Boolean = try {
        RandomAccessFile(file, "r").use { font ->
            val length = font.length()
            fun uint() = font.readInt().toLong() and 0xffffffffL
            fun validDirectory(offset: Long): Boolean {
                if (offset < 0 || offset > length - 12) return false
                font.seek(offset)
                val format = font.readInt()
                if (format !in setOf(0x00010000, 0x74727565, 0x4f54544f)) return false
                val count = font.readUnsignedShort()
                if (count == 0 || offset + 12L + count * 16L > length) return false
                font.seek(offset + 12)
                val tags = HashSet<Int>()
                repeat(count) {
                    val tag = font.readInt()
                    if (!tags.add(tag)) return false
                    font.readInt() // Checksum
                    val tableOffset = uint()
                    val tableLength = uint()
                    if (tableOffset > length || tableLength > length - tableOffset) return false
                }
                return 0x68656164 in tags && 0x6d617870 in tags && 0x636d6170 in tags // head, maxp, cmap
            }
            if (font.readInt() != 0x74746366) {
                validDirectory(0)
            } else {
                font.readInt() // Collection version
                val count = uint()
                if (count !in 1..1024 || 12L + count * 4L > length) false else {
                    val offsets = List(count.toInt()) { uint() }
                    offsets.all(::validDirectory)
                }
            }
        }
    } catch (_: IOException) {
        false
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

    @Synchronized
    fun delete(fileName: String): Boolean {
        val file = fileFor(fileName) ?: return false
        val removed = file.delete()
        if (removed) cache.keys.removeAll { it.startsWith("$fileName:") }
        return removed
    }

    /**
     * The font family for an installed file, or the system default when [fileName] is null,
     * missing or damaged. A bad font file must never break the keyboard.
     */
    @Synchronized
    fun family(fileName: String?, revision: Long = 0): FontFamily {
        if (fileName == null) return FontFamily.Default
        val file = fileFor(fileName) ?: return FontFamily.Default
        // The timestamp is part of the key so a font reinstalled by the settings app reloads in the keyboard.
        val key = "$fileName:${file.lastModified()}:${file.length()}:$revision"
        cache[key]?.let { return it }
        val family = try {
            if (!file.isFile || !fileHasHeader(file)) FontFamily.Default else FontFamily(Typeface.createFromFile(file))
        } catch (_: Exception) {
            FontFamily.Default
        }
        cache.keys.removeAll { it.startsWith("$fileName:") }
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

    fun installedFile(fileName: String?): File? = fileName?.let(::fileFor)?.takeIf(File::isFile)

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
        const val MAX_ARCHIVE_BYTES = 64L * 1024 * 1024
        const val MAX_DOWNLOAD_BYTES = MAX_FONT_BYTES * 2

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

internal fun filteredFonts(names: List<String>, query: String, descending: Boolean): List<String> {
    val sorted = names.filter { FontStore.displayName(it).contains(query.trim(), ignoreCase = true) }
        .sortedBy { FontStore.displayName(it).lowercase(java.util.Locale.ROOT) }
    return if (descending) sorted.reversed() else sorted
}
