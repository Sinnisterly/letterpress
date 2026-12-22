package com.alkeyboard.ui.keyboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.withClip
import com.alkeyboard.data.BackgroundLimits
import com.alkeyboard.data.BackgroundMedia
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.animationAllowed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Native drawable invalidates this view only. No frame changes the Compose keyboard state. */
@Composable
internal fun AnimatedWallpaper(media: BackgroundMedia?, settings: KeyboardSettings, visible: Boolean) {
    if (media?.animated != true) return
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) { saving = power?.isPowerSaveMode == true }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val allowed = animationAllowed(settings.animateBackground, visible, saving, settings.blur > 0f || settings.pixelate > 0f)
    if (!allowed) return
    val drawable by produceState<AnimatedImageDrawable?>(null, media.source) {
        value = withContext(Dispatchers.IO) {
            try {
                if (media.source.length() !in 1..BackgroundLimits.MAX_ANIMATION_BYTES) return@withContext null
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(media.source)) { _, info, _ ->
                    require(info.isAnimated && BackgroundLimits.acceptsAnimation(info.size.width, info.size.height, media.source.length()))
                } as? AnimatedImageDrawable
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }
    drawable?.let { animation ->
        AndroidView(factory = { WallpaperView(it) }, modifier = Modifier.fillMaxSize(),
            update = { view -> view.show(animation, media) }, onRelease = { it.clear() })
    }
}

private class WallpaperView(context: Context) : View(context) {
    private var animation: AnimatedImageDrawable? = null
    private var media: BackgroundMedia? = null

    fun show(next: AnimatedImageDrawable, source: BackgroundMedia) {
        if (animation !== next) {
            clear()
            animation = next
            next.callback = this
            next.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        }
        media = source
        layoutDrawable()
        syncPlayback()
        invalidate()
    }

    fun clear() {
        animation?.let { it.stop(); it.callback = null; unscheduleDrawable(it) }
        animation = null
        media = null
    }

    override fun verifyDrawable(who: Drawable) = who === animation || super.verifyDrawable(who)
    override fun onAttachedToWindow() { super.onAttachedToWindow(); syncPlayback() }
    override fun onDetachedFromWindow() { animation?.stop(); super.onDetachedFromWindow() }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); syncPlayback() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); syncPlayback() }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); layoutDrawable() }

    private fun syncPlayback() {
        val d = animation ?: return
        if (isAttachedToWindow && isShown && windowVisibility == VISIBLE) {
            if (!d.isRunning) d.start()
        } else if (d.isRunning) d.stop()
    }

    private fun layoutDrawable() {
        val d = animation ?: return
        val crop = media?.crop ?: return
        if (width <= 0 || height <= 0 || d.intrinsicWidth <= 0 || d.intrinsicHeight <= 0) return
        val sourceW = d.intrinsicWidth.toFloat(); val sourceH = d.intrinsicHeight.toFloat()
        val scale = max(width / (sourceW * crop.width), height / (sourceH * crop.height))
        val left = width / 2f - (crop.left + crop.width / 2f) * sourceW * scale
        val top = height / 2f - (crop.top + crop.height / 2f) * sourceH * scale
        d.setBounds(left.roundToInt(), top.roundToInt(), (left + sourceW * scale).roundToInt(), (top + sourceH * scale).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.withClip(0, 0, width, height) { animation?.draw(this) }
    }
}
