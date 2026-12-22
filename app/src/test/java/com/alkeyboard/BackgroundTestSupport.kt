package com.alkeyboard

import android.graphics.ImageDecoder
import com.alkeyboard.data.DecodedBackground
import com.alkeyboard.data.decodeBackground
import java.io.File
import java.nio.ByteBuffer

// Robolectric's LayoutLib cannot duplicate native file descriptors on Windows.
// Decode the same bytes there, without changing how Android opens image files.
internal fun decodeTestBackground(file: File): DecodedBackground =
    if (System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)) {
        decodeBufferedBackground(file)
    } else {
        decodeBackground(file)
    }

internal fun decodeBufferedBackground(file: File): DecodedBackground =
    decodeBackground(file) { source -> ImageDecoder.createSource(ByteBuffer.wrap(source.readBytes())) }
