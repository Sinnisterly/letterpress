package com.alkeyboard.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores the cropped keyboard background in filesDir. Each save gets a new name so the UI reloads it. */
class BackgroundStore(private val dir: File) {

    suspend fun save(bitmap: Bitmap, source: File? = null, crop: BackgroundCrop = BackgroundCrop.Full, animated: Boolean = false): String = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val name = "bg_${UUID.randomUUID()}.jpg"
        val temp = File.createTempFile("background-", ".part", dir)
        try {
            temp.outputStream().use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) throw IOException("Could not save the image.")
                output.fd.sync()
            }
            if (source != null) {
                require(crop.valid && source.length() in 1..BackgroundLimits.MAX_SOURCE_BYTES)
                copySource(source.inputStream(), sourceFile(name))
                metaFile(name).writeText(encodeCrop(crop, animated))
            }
            Files.move(temp.toPath(), File(dir, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
            name
        } catch (e: Exception) {
            sourceFile(name).delete()
            metaFile(name).delete()
            throw e
        } finally {
            temp.delete()
        }
    }

    suspend fun load(name: String, maxWidth: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val file = File(dir, name)
        if (!isBackgroundName(name) || !file.isFile) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }

    /** The old file stays in place until settings durably reference the new one. */
    suspend fun commitReplacement(name: String?, commit: suspend (String?) -> String?) {
        require(name == null || isBackgroundName(name))
        val old = try {
            commit(name)
        } catch (e: CancellationException) {
            // The write may have reached disk. Keep both files rather than risk losing the current background.
            throw e
        } catch (e: Exception) {
            delete(name)
            throw e
        }
        if (old != name) delete(old)
    }

    suspend fun delete(name: String?) = withContext(Dispatchers.IO) {
        if (name != null && isBackgroundName(name)) {
            File(dir, name).delete()
            sourceFile(name).delete()
            metaFile(name).delete()
        }
    }

    fun poster(name: String?): File? = name?.takeIf(::isBackgroundName)?.let { File(dir, it).takeIf(File::isFile) }

    private fun sourceFile(name: String) = File(dir, name.removeSuffix(".jpg") + ".source")
    private fun metaFile(name: String) = File(dir, name.removeSuffix(".jpg") + ".json")

    fun media(name: String?): BackgroundMedia? {
        if (name == null || !isBackgroundName(name)) return null
        val source = sourceFile(name)
        val meta = metaFile(name)
        if (!source.isFile || source.length() !in 1..BackgroundLimits.MAX_SOURCE_BYTES || !meta.isFile || meta.length() > 2048) return null
        return runCatching { val (crop, animated) = decodeCrop(meta.readText()); BackgroundMedia(source, crop, animated) }.getOrNull()
    }

    fun recropMedia(name: String?): BackgroundMedia? = media(name) ?: poster(name)?.let { BackgroundMedia(it, BackgroundCrop.Full, false) }

    /** Copy a provider stream into a private temporary file. The caller owns and removes it. */
    fun stageSource(open: () -> InputStream?): File {
        dir.mkdirs()
        val staged = File.createTempFile("wallpaper-import-", ".part", dir)
        try {
            copySource(open() ?: throw IOException("Could not open image."), staged)
            return staged
        } catch (e: Exception) {
            staged.delete()
            throw e
        }
    }

    private fun copySource(input: InputStream, target: File) {
        input.use { stream ->
            target.outputStream().use { out ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > BackgroundLimits.MAX_SOURCE_BYTES) throw IOException("Image exceeds 24 MB.")
                    out.write(buffer, 0, n)
                }
                if (total == 0L) throw IOException("Image is empty.")
                out.fd.sync()
            }
        }
    }

    private fun isBackgroundName(name: String): Boolean =
        name.startsWith("bg_") && name.endsWith(".jpg") && !name.contains('/') && !name.contains('\\')
}
