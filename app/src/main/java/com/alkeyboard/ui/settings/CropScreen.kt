package com.alkeyboard.ui.settings

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.graphics.createBitmap
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.BackgroundCrop
import com.alkeyboard.data.BackgroundMedia
import com.alkeyboard.data.BackgroundStore
import com.alkeyboard.data.DecodedBackground
import com.alkeyboard.data.decodeBackground
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private sealed interface CropLoad {
    data object Loading : CropLoad
    data class Failure(val reason: String) : CropLoad
    data class Ready(val file: File, val decoded: DecodedBackground) : CropLoad
}

/** The source stays local so the crop can be adjusted later, including for animation. */
@Composable
fun CropScreen(
    uri: Uri?,
    store: BackgroundStore,
    previous: BackgroundMedia? = null,
    aspect: Float,
    onDone: (Bitmap, File, BackgroundCrop, Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val displayWidthPx = LocalWindowInfo.current.containerSize.width
    var retry by remember { mutableIntStateOf(0) }
    var load by remember(uri, previous, retry) { mutableStateOf<CropLoad>(CropLoad.Loading) }
    var handedOff by remember { mutableStateOf(false) }
    LaunchedEffect(uri, previous, retry) {
        var staged: File? = null
        var ready = false
        try {
            val result = withContext(Dispatchers.IO) {
                val file = store.stageSource { previous?.source?.inputStream() ?: uri?.let(context.contentResolver::openInputStream) }
                staged = file
                CropLoad.Ready(file, decodeBackground(file))
            }
            load = result
            ready = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            load = CropLoad.Failure(e.message?.take(180) ?: "This image could not be decoded.")
        } finally {
            if (!ready) staged?.delete()
        }
    }
    val ready = load as? CropLoad.Ready
    DisposableEffect(ready) { onDispose { if (ready != null && !handedOff) ready.file.delete() } }

    Column(Modifier.fillMaxSize().background(Palette.Ink).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(if (previous == null) "Crop background" else "Adjust crop", style = MaterialTheme.typography.headlineSmall, color = Palette.Paper)
            Text("Drag to move or pinch to zoom. The frame shows the keyboard area.", style = MaterialTheme.typography.bodyMedium, color = Palette.Mist)
        }
        when (val result = load) {
            CropLoad.Loading -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Loading image", color = Palette.Mist) }
                QuietButton("Cancel", onCancel, Modifier.fillMaxWidth().padding(20.dp))
            }
            is CropLoad.Failure -> {
                Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.Center) {
                    Text("Image could not be opened", style = MaterialTheme.typography.titleLarge, color = Palette.Paper)
                    Spacer(Modifier.height(8.dp))
                    Text(result.reason, color = Palette.Mist, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton("Try again", { retry++ }, Modifier.fillMaxWidth())
                    QuietButton("Cancel", onCancel, Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
            is CropLoad.Ready -> {
                val bmp = result.decoded.bitmap
                if (result.decoded.animated) Text("Animated image · first-frame crop preview", Modifier.padding(horizontal = 20.dp), color = Palette.Brass)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val density = LocalDensity.current
                    val boundedAspect = aspect.coerceIn(.5f, 8f)
                    val maxW = (maxWidth - 40.dp).coerceAtLeast(1.dp)
                    val maxH = (maxHeight - 110.dp).coerceAtLeast(1.dp)
                    val frameW = if (maxW / boundedAspect <= maxH) maxW else maxH * boundedAspect
                    val frameH = frameW / boundedAspect
                    val fw = with(density) { frameW.toPx() }; val fh = with(density) { frameH.toPx() }
                    val minScale = max(fw / bmp.width, fh / bmp.height)
                    val initial = previous?.crop ?: BackgroundCrop.Full
                    val initialScale = max(minScale, max(fw / (bmp.width * initial.width), fh / (bmp.height * initial.height))).coerceAtMost(minScale * MAX_ZOOM)
                    var scale by remember(bmp, fw, fh) { mutableFloatStateOf(initialScale) }
                    var ox by remember(bmp, fw, fh) { mutableFloatStateOf((fw / 2 - (initial.left + initial.width / 2) * bmp.width * initialScale).coerceIn(min(0f, fw - bmp.width * initialScale), 0f)) }
                    var oy by remember(bmp, fw, fh) { mutableFloatStateOf((fh / 2 - (initial.top + initial.height / 2) * bmp.height * initialScale).coerceIn(min(0f, fh - bmp.height * initialScale), 0f)) }
                    val image = remember(bmp) { bmp.asImageBitmap() }
                    fun clamp() {
                        ox = ox.coerceIn(min(0f, fw - bmp.width * scale), 0f)
                        oy = oy.coerceIn(min(0f, fh - bmp.height * scale), 0f)
                    }
                    fun zoom(factor: Float) {
                        val next = (scale * factor).coerceIn(minScale, minScale * MAX_ZOOM)
                        val applied = next / scale
                        ox = fw / 2 - (fw / 2 - ox) * applied
                        oy = fh / 2 - (fh / 2 - oy) * applied
                        scale = next; clamp()
                    }
                    fun centerFit() { scale = minScale; ox = (fw - bmp.width * scale) / 2; oy = (fh - bmp.height * scale) / 2; clamp() }
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                        Canvas(Modifier.size(frameW, frameH).cropMarks().clipToBounds().pointerInput(bmp, fw, fh) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(minScale, minScale * MAX_ZOOM)
                                val applied = next / scale
                                ox = centroid.x - (centroid.x - ox) * applied + pan.x
                                oy = centroid.y - (centroid.y - oy) * applied + pan.y
                                scale = next; clamp()
                            }
                        }) { withTransform({ translate(ox, oy); scale(scale, scale, Offset.Zero) }) { drawImage(image) } }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            LinkButton("Fit", { centerFit() })
                            LinkButton("Reset", { scale = initialScale; ox = fw / 2 - (initial.left + initial.width / 2) * bmp.width * scale; oy = fh / 2 - (initial.top + initial.height / 2) * bmp.height * scale; clamp() })
                            LinkButton("−", { zoom(1f / 1.2f) })
                            LinkButton("+", { zoom(1.2f) })
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            QuietButton("Cancel", onCancel, Modifier.weight(1f))
                            PrimaryButton("Use this crop", {
                                val crop = BackgroundCrop.fromFrame(bmp.width, bmp.height, scale, ox, oy, fw, fh)
                                val outW = max(displayWidthPx, fw.toInt()).coerceIn(1, min(1440, (1440 * boundedAspect).toInt()))
                                val poster = cut(bmp, scale, ox, oy, fw, outW, boundedAspect)
                                handedOff = true
                                onDone(poster, result.file, crop, result.decoded.animated)
                            }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private fun cut(src: Bitmap, scale: Float, ox: Float, oy: Float, frameW: Float, outW: Int, aspect: Float): Bitmap {
    val outH = (outW / aspect).toInt().coerceIn(1, 1440)
    val out = createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val k = outW / frameW
    val matrix = Matrix().apply { setScale(scale * k, scale * k); postTranslate(ox * k, oy * k) }
    android.graphics.Canvas(out).drawBitmap(src, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

private const val MAX_ZOOM = 6f
