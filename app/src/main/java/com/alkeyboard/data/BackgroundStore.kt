package com.alkeyboard.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores the cropped keyboard background in filesDir. Each save gets a new name so the UI reloads it. */
class BackgroundStore(private val dir: File) {

    suspend fun save(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val name = "bg_${System.currentTimeMillis()}.jpg"
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        name
    }

    suspend fun load(name: String, maxWidth: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val file = File(dir, name)
        if (name.contains('/') || name.contains('\\') || !file.isFile) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }

    suspend fun delete(name: String?) = withContext(Dispatchers.IO) {
        if (name != null && !name.contains('/') && !name.contains('\\')) File(dir, name).delete()
    }
}
