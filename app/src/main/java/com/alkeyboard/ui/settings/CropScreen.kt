package com.alkeyboard.ui.settings

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pan and zoom an image inside a frame shaped like the keyboard, then cut out exactly what the frame shows.
 * [aspect] is width divided by height of the keyboard.
 */
@Composable
fun CropScreen(uri: Uri, aspect: Float, onDone: (Bitmap) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val source by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSampleSize(max(1, max(info.size.width, info.size.height) / MAX_SOURCE_EDGE))
                }
            }.getOrNull()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("Crop background", style = MaterialTheme.typography.headlineSmall, color = Palette.Paper)
            Spacer(Modifier.height(4.dp))
            Text(
                "Drag to move and pinch to zoom. The frame is the keyboard.",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Mist,
            )
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val bmp = source
            val density = LocalDensity.current
            val maxW = maxWidth - 48.dp
            val maxH = maxHeight - 32.dp
            val frameW = if (maxW / aspect <= maxH) maxW else maxH * aspect
            val frameH = frameW / aspect
            if (bmp == null) {
                Text("Loading image", style = MaterialTheme.typography.bodyMedium, color = Palette.Mist)
            } else {
                val fw = with(density) { frameW.toPx() }
                val fh = with(density) { frameH.toPx() }
                val minScale = max(fw / bmp.width, fh / bmp.height)
                var scale by remember(bmp, fw, fh) { mutableFloatStateOf(minScale) }
                var ox by remember(bmp, fw, fh) { mutableFloatStateOf((fw - bmp.width * minScale) / 2f) }
                var oy by remember(bmp, fw, fh) { mutableFloatStateOf((fh - bmp.height * minScale) / 2f) }
                val image = remember(bmp) { bmp.asImageBitmap() }

                fun clamp() {
                    ox = ox.coerceIn(fw - bmp.width * scale, 0f)
                    oy = oy.coerceIn(fh - bmp.height * scale, 0f)
                }

                Canvas(
                    Modifier
                        .size(frameW, frameH)
                        .cropMarks()
                        .clipToBounds()
                        .pointerInput(bmp, fw, fh) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(minScale, minScale * MAX_ZOOM)
                                val applied = next / scale
                                ox = centroid.x - (centroid.x - ox) * applied + pan.x
                                oy = centroid.y - (centroid.y - oy) * applied + pan.y
                                scale = next
                                clamp()
                            }
                        },
                ) {
                    withTransform({
                        translate(ox, oy)
                        scale(scale, scale, Offset.Zero)
                    }) { drawImage(image) }
                }

                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuietButton("Cancel", onCancel, Modifier.weight(1f))
                    PrimaryButton("Use this crop", {
                        onDone(cut(bmp, scale, ox, oy, fw, context.resources.displayMetrics.widthPixels, aspect))
                    }, Modifier.weight(1f))
                }
            }
        }
        if (source == null) {
            Box(Modifier.padding(20.dp)) { QuietButton("Cancel", onCancel, Modifier.fillMaxWidth()) }
        }
    }
}

/** Renders the framed region at screen width so the keyboard shows it without scaling up. */
private fun cut(src: Bitmap, scale: Float, ox: Float, oy: Float, frameW: Float, outW: Int, aspect: Float): Bitmap {
    val outH = (outW / aspect).toInt().coerceAtLeast(1)
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val k = outW / frameW
    val m = Matrix().apply {
        setScale(scale * k, scale * k)
        postTranslate(ox * k, oy * k)
    }
    android.graphics.Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

private const val MAX_SOURCE_EDGE = 2400
private const val MAX_ZOOM = 6f
