package com.alkeyboard.ui.fonts

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.alkeyboard.ui.settings.LinkButton
import com.alkeyboard.ui.settings.Palette

private const val START_URL = "https://www.dafont.com"

/** True only for dafont.com and its subdomains, so the in-app browser cannot be steered to other sites. */
fun isDaFontHost(host: String?): Boolean = host != null && (host == "dafont.com" || host.endsWith(".dafont.com"))

/**
 * DaFont inside the app. Zip, .ttf and .otf downloads are intercepted and handed to [onDownload],
 * which installs the font. The page gets no access to the app: no JavaScript bridge, no file access.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DaFontBrowser(
    downloading: Boolean,
    onDownload: (url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, cookies: String?) -> Unit,
    onClose: () -> Unit,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }

    BackHandler {
        val view = webView
        if (view != null && canGoBack) view.goBack() else onClose()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            LinkButton("Back", onClose)
            Text(
                if (downloading) "Installing font" else "DaFont",
                Modifier.weight(1f).padding(start = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                color = Palette.Paper,
            )
            if (!downloading) {
                Text(
                    "Tap a Download button to install",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Mist,
                )
            }
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.safeBrowsingEnabled = true
                    // DaFont has no mobile layout, so fit its wide page to the screen and allow pinch zoom.
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val uri = request.url
                            return !(uri.scheme == "https" && isDaFontHost(uri.host))
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                        if (isFontDownload(url, contentDisposition, mimeType)) {
                            onDownload(url, userAgent, contentDisposition, mimeType, CookieManager.getInstance().getCookie(url))
                        }
                    }
                    loadUrl(START_URL)
                    webView = this
                }
            },
            onRelease = { view ->
                view.stopLoading()
                view.destroy()
                webView = null
            },
        )
    }
}
