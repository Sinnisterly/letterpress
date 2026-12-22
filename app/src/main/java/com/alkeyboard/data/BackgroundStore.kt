package com.alkeyboard.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores the cropped keyboard background in filesDir. Each save gets a new name so the UI reloads it. */
class BackgroundStore(private val dir: File) {

    suspend fun save(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val name = "bg_${UUID.randomUUID()}.jpg"
        val temp = File.createTempFile("background-", ".part", dir)
        try {
            temp.outputStream().use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) throw IOException("Could not save the image.")
                output.fd.sync()
            }
            Files.move(temp.toPath(), File(dir, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
            name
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
        if (name != null && isBackgroundName(name)) File(dir, name).delete()
    }

    private fun isBackgroundName(name: String): Boolean =
        name.startsWith("bg_") && name.endsWith(".jpg") && !name.contains('/') && !name.contains('\\')
}
