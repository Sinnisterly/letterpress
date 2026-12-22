package com.alkeyboard.ui.fonts

import android.webkit.URLUtil
import java.io.IOException
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Downloads a font or zip the DaFont page offered, then hands it to [FontStore]. */
class FontDownloader(private val store: FontStore) {

    suspend fun download(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        cookies: String?,
    ): Result<InstallResult> = withContext(Dispatchers.IO) {
        try {
            Result.success(fetch(url, userAgent, contentDisposition, mimeType, cookies))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetch(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        cookies: String?,
    ): InstallResult {
        val original = requireDaFontUrl(URL(url))
        var target = original
        repeat(MAX_REDIRECTS + 1) { hop ->
            val conn = target.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = TIMEOUT_MS
                conn.readTimeout = TIMEOUT_MS
                conn.instanceFollowRedirects = false
                userAgent?.let { conn.setRequestProperty("User-Agent", it) }
                if (target.host.equals(original.host, ignoreCase = true)) {
                    cookies?.let { conn.setRequestProperty("Cookie", it) }
                }
                conn.setRequestProperty("Referer", "https://www.dafont.com/")
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    if (hop == MAX_REDIRECTS) throw IOException("Too many download redirects.")
                    target = daFontRedirect(target, conn.getHeaderField("Location"))
                    return@repeat
                }
                if (code !in 200..299) throw IOException("The server answered $code.")
                if (conn.contentLengthLong > FontStore.MAX_DOWNLOAD_BYTES) throw IOException("That file is too large.")
                val name = URLUtil.guessFileName(target.toString(), conn.getHeaderField("Content-Disposition") ?: contentDisposition, mimeType)
                return conn.inputStream.use { stream ->
                    store.install(fixExtension(name, mimeType), DownloadLimit(stream))
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Too many download redirects.")
    }

    private class DownloadLimit(input: InputStream) : FilterInputStream(input) {
        private var remaining = FontStore.MAX_DOWNLOAD_BYTES

        override fun read(): Int = super.read().also { if (it >= 0) consume(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = super.read(b, off, minOf(len.toLong(), remaining + 1).toInt())
            if (count > 0) consume(count)
            return count
        }

        private fun consume(count: Int) {
            remaining -= count
            if (remaining < 0) throw IOException("That file is too large.")
        }
    }

    private fun fixExtension(name: String, mimeType: String?): String {
        val lower = name.lowercase()
        if (lower.endsWith(".zip") || FontStore.isFontName(lower)) return name
        return if (mimeType?.contains("zip", ignoreCase = true) == true || lower.endsWith(".bin")) {
            name.substringBeforeLast('.') + ".zip"
        } else {
            name
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000
        const val MAX_REDIRECTS = 5
    }
}

/** True for downloads the font browser should intercept. */
fun isFontDownload(url: String, contentDisposition: String?, mimeType: String?): Boolean {
    val name = URLUtil.guessFileName(url, contentDisposition, mimeType).lowercase()
    val mime = mimeType?.lowercase().orEmpty()
    return name.endsWith(".zip") || FontStore.isFontName(name) ||
        mime.contains("zip") || mime.contains("font") || mime == "application/octet-stream"
}
