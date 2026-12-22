package com.alkeyboard.ui.fonts

import java.io.IOException
import java.net.URL
import java.util.Locale

/** Only the official host and its subdomains are allowed for browsing and font downloads. */
fun isDaFontHost(host: String?): Boolean {
    val name = host?.lowercase(Locale.ROOT) ?: return false
    return name == "dafont.com" || name.endsWith(".dafont.com")
}

internal fun requireDaFontUrl(url: URL): URL {
    if (url.protocol != "https" || !isDaFontHost(url.host) || url.userInfo != null ||
        (url.port != -1 && url.port != 443)
    ) throw IOException("Only secure downloads from DaFont are allowed.")
    return url
}

internal fun daFontRedirect(current: URL, location: String?): URL {
    if (location.isNullOrBlank()) throw IOException("The download redirect did not include a destination.")
    return requireDaFontUrl(URL(current, location))
}
