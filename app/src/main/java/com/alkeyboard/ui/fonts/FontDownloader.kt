package com.alkeyboard.ui.fonts

import android.webkit.URLUtil
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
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
        runCatching {
            val target = URL(url)
            require(target.protocol == "https" && isDaFontHost(target.host)) { "Only secure downloads from DaFont are allowed." }
            val conn = target.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = TIMEOUT_MS
                conn.readTimeout = TIMEOUT_MS
                conn.instanceFollowRedirects = true
                userAgent?.let { conn.setRequestProperty("User-Agent", it) }
                cookies?.let { conn.setRequestProperty("Cookie", it) }
                conn.setRequestProperty("Referer", "https://www.dafont.com/")
                if (conn.responseCode !in 200..299) throw IOException("The server answered ${conn.responseCode}.")
                if (conn.url.protocol != "https" || !isDaFontHost(conn.url.host)) throw IOException("The download was redirected away from DaFont.")
                if (conn.contentLengthLong > FontStore.MAX_FONT_BYTES * 2) throw IOException("That file is too large.")
                val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                store.install(fixExtension(name, mimeType), conn.inputStream)
            } finally {
                conn.disconnect()
            }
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
    }
}

/** True for downloads the font browser should intercept. */
fun isFontDownload(url: String, contentDisposition: String?, mimeType: String?): Boolean {
    val name = URLUtil.guessFileName(url, contentDisposition, mimeType).lowercase()
    val mime = mimeType?.lowercase().orEmpty()
    return name.endsWith(".zip") || FontStore.isFontName(name) ||
        mime.contains("zip") || mime.contains("font") || mime == "application/octet-stream"
}
