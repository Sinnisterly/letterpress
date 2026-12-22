package com.alkeyboard.data

import com.alkeyboard.ui.fonts.FontStore
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SavedTheme(val id: String, val name: String)
internal data class RestoredTheme(val profile: ThemeProfile, val background: String?, val font: String?, val createdFont: Boolean)

/** Each named theme is a portable local archive. Only fixed, bounded entries are accepted. */
internal class ThemeProfileStore(
    private val dir: File,
    private val backgrounds: BackgroundStore,
    private val fonts: FontStore,
    private val decodeImage: (File) -> DecodedBackground = ::decodeBackground,
) {
    fun list(): List<SavedTheme> = dir.listFiles().orEmpty().mapNotNull { file ->
        val id = file.name.removeSuffix(".zip")
        if (!file.isFile || !validId(id) || file.length() !in 1..MAX_BUNDLE_BYTES) return@mapNotNull null
        runCatching { SavedTheme(id, readManifest(file).name) }.getOrNull()
    }.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }

    private fun file(id: String): File {
        require(validId(id))
        return File(dir, "$id.zip")
    }

    private fun validId(id: String) = id.matches(Regex("[a-f0-9-]{36}"))

    fun save(name: String, settings: KeyboardSettings): SavedTheme {
        val clean = name.trim()
        require(ThemeProfileCodec.validName(clean)) { "Enter a name between 1 and 60 characters." }
        require(list().none { it.name.equals(clean, true) }) { "A profile with this name already exists." }
        val poster = backgrounds.poster(settings.backgroundFile)
        val media = backgrounds.media(settings.backgroundFile)
        val font = fonts.installedFile(settings.fontFile)
        val profile = ThemeProfile(clean, settings, font?.name, poster != null, media != null && poster != null)
        return writeBundle { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST)); zip.write(ThemeProfileCodec.encode(profile).toByteArray(Charsets.UTF_8)); zip.closeEntry()
            if (poster != null) zip.addFile(POSTER, poster, POSTER_BYTES)
            if (media != null && poster != null) {
                zip.addFile(SOURCE, media.source, BackgroundLimits.MAX_SOURCE_BYTES)
                zip.putNextEntry(ZipEntry(CROP)); zip.write(encodeCrop(media.crop, media.animated).toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            if (font != null) zip.addFile(FONT, font, FontStore.MAX_FONT_BYTES)
        }
    }

    fun import(open: () -> InputStream?): SavedTheme = writeBundle { zip ->
        dir.mkdirs()
        val stage = Files.createTempDirectory(dir.toPath(), "theme-import-").toFile()
        try {
            val archive = File(stage, "incoming.zip")
            (open() ?: throw IOException("Could not open theme archive.")).use { input -> archive.outputStream().use { copyBounded(input, it, MAX_BUNDLE_BYTES) } }
            val expanded = File(stage, "files").apply { mkdirs() }
            val profile = unpack(archive, expanded)
            validateAssets(profile, expanded)
            require(list().none { it.name.equals(profile.name, true) }) { "A profile named ${profile.name} already exists. Delete it or rename the original profile before importing." }
            for (entry in ENTRY_LIMITS.keys) File(expanded, entry).takeIf(File::isFile)?.let { zip.addFile(entry, it, ENTRY_LIMITS.getValue(entry)) }
        } finally { stage.deleteRecursively() }
    }

    fun export(id: String, open: () -> OutputStream?) {
        val source = file(id)
        require(source.isFile)
        (open() ?: throw IOException("Could not create backup file.")).use { out -> source.inputStream().use { copyBounded(it, out, MAX_BUNDLE_BYTES) } }
    }

    fun delete(id: String): Boolean = file(id).delete()

    suspend fun restore(id: String): RestoredTheme = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val step = Files.createTempDirectory(dir.toPath(), "theme-restore-").toFile()
        var background: String? = null
        var installed: String? = null
        var createdFont = false
        try {
            val profile = unpack(file(id), step)
            validateAssets(profile, step)
            if (profile.hasBackground) {
                val poster = decodeImage(File(step, POSTER)).bitmap
                val crop = if (profile.hasSource) decodeCrop(File(step, CROP).readText()) else BackgroundCrop.Full to false
                try { background = backgrounds.save(poster, File(step, SOURCE).takeIf(File::isFile), crop.first, crop.second) }
                finally { poster.recycle() }
            }
            if (profile.fontName != null) {
                val source = File(step, FONT)
                val hash = sha(source)
                val extension = profile.fontName.substringAfterLast('.').lowercase(java.util.Locale.ROOT)
                val stem = profile.fontName.substringBeforeLast('.').take(42)
                val name = "$stem-${hash.take(16)}.$extension"
                val existing = fonts.installedFile(name)
                if (existing != null) require(sha(existing) == hash) { "A different font with the backup name is installed." }
                else {
                    val result = source.inputStream().use { fonts.install(name, it, replaceExisting = false) }
                    require(result.ok) { "Could not restore font" }
                    createdFont = true
                }
                installed = name
            }
            RestoredTheme(profile, background, installed, createdFont)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            backgrounds.delete(background)
            if (createdFont) installed?.let(fonts::delete)
            throw e
        } finally { step.deleteRecursively() }
    }

    private fun writeBundle(write: (ZipOutputStream) -> Unit): SavedTheme {
        dir.mkdirs()
        require(list().size < MAX_PROFILES) { "Remove an old profile before adding another." }
        val id = UUID.randomUUID().toString()
        val pending = File.createTempFile("theme-", ".part", dir)
        try {
            ZipOutputStream(pending.outputStream().buffered()).use(write)
            require(pending.length() in 1..MAX_BUNDLE_BYTES) { "Theme backup exceeds 64 MB." }
            val size = dir.listFiles().orEmpty().filter { it.name.endsWith(".zip") }.sumOf { it.length() }
            require(size + pending.length() <= MAX_TOTAL_BYTES) { "Theme storage is full. Remove an old profile first." }
            val profile = readManifest(pending)
            Files.move(pending.toPath(), file(id).toPath(), StandardCopyOption.ATOMIC_MOVE)
            return SavedTheme(id, profile.name)
        } finally { pending.delete() }
    }

    private fun readManifest(archive: File): ThemeProfile {
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            var count = 0
            // Bundles written by this app always start with the manifest.
            while (true) {
                val entry = zip.nextEntry ?: throw IOException("Theme manifest is missing.")
                if (++count > ENTRY_LIMITS.size || entry.name != MANIFEST) throw IOException("Theme manifest must be first.")
                val out = java.io.ByteArrayOutputStream()
                copyBounded(zip, out, ThemeProfileCodec.MAX_MANIFEST_BYTES.toLong())
                return ThemeProfileCodec.decode(out.toString(Charsets.UTF_8.name()))
            }
        }
    }

    private fun unpack(archive: File, destination: File): ThemeProfile {
        require(archive.isFile && archive.length() in 1..MAX_BUNDLE_BYTES) { "Theme archive is empty or too large." }
        val seen = mutableSetOf<String>()
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val limit = ENTRY_LIMITS[entry.name] ?: throw IOException("Unexpected theme archive entry.")
                require(!entry.isDirectory && seen.add(entry.name)) { "Invalid or duplicate theme archive entry." }
                File(destination, entry.name).outputStream().use { copyBounded(zip, it, limit) }
                zip.closeEntry()
            }
        }
        val profile = ThemeProfileCodec.decode(File(destination, MANIFEST).readText())
        val expected = buildSet { add(MANIFEST); if (profile.hasBackground) add(POSTER); if (profile.hasSource) { add(SOURCE); add(CROP) }; if (profile.fontName != null) add(FONT) }
        require(seen == expected) { "Theme archive is incomplete." }
        return profile
    }

    private fun validateAssets(profile: ThemeProfile, destination: File) {
        if (profile.hasBackground) {
            val poster = decodeImage(File(destination, POSTER))
            try { require(!poster.animated) { "Invalid background poster." } } finally { poster.bitmap.recycle() }
        }
        if (profile.hasSource) {
            val (_, animated) = decodeCrop(File(destination, CROP).readText())
            val source = decodeImage(File(destination, SOURCE))
            try { require(source.animated == animated) { "Invalid background animation metadata." } } finally { source.bitmap.recycle() }
        }
        if (profile.fontName != null) {
            val folder = File(destination, "font-check")
            val check = File(destination, FONT).inputStream().use { FontStore(folder).install(profile.fontName, it) }
            require(check.ok) { "Theme contains a damaged font." }
        }
    }

    private fun ZipOutputStream.addFile(name: String, source: File, limit: Long) {
        putNextEntry(ZipEntry(name)); source.inputStream().use { copyBounded(it, this, limit) }; closeEntry()
    }

    private fun sha(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> val buf = ByteArray(16384); while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf, 0, n) } }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun copyBounded(input: InputStream, out: OutputStream, limit: Long) {
        val buf = ByteArray(16384); var count = 0L
        while (true) { val n = input.read(buf); if (n < 0) break; count += n; if (count > limit) throw IOException("Theme archive entry is too large."); out.write(buf, 0, n) }
    }

    companion object {
        private const val MANIFEST = "theme.json"
        private const val POSTER = "poster.jpg"
        private const val SOURCE = "source.bin"
        private const val CROP = "crop.json"
        private const val FONT = "font.bin"
        private const val MAX_PROFILES = 24
        private const val MAX_BUNDLE_BYTES = 64L * 1024 * 1024
        private const val MAX_TOTAL_BYTES = 192L * 1024 * 1024
        private const val POSTER_BYTES = 12L * 1024 * 1024
        private val ENTRY_LIMITS = linkedMapOf(MANIFEST to ThemeProfileCodec.MAX_MANIFEST_BYTES.toLong(), POSTER to POSTER_BYTES,
            SOURCE to BackgroundLimits.MAX_SOURCE_BYTES, CROP to 2048L, FONT to FontStore.MAX_FONT_BYTES)
    }
}
