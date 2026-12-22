package com.alkeyboard.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.KeyboardSettings
import kotlin.math.roundToInt

private val InputPresets = listOf(
    0xFF1E3A8A, 0xFF0B1F4D, 0xFF0F766E, 0xFF7F1D1D, 0xFF3F3F46, 0xFF000000, 0xFFFFFFFF, 0xFFDCE6FF,
).map { it.toInt() }

private val ActionPresets = listOf(
    0xFFFFFFFF, 0xFFDCE6FF, 0xFFF6EBD0, 0xFFFFC8DD, 0xFFBDEFD8, 0xFFFFD27A, 0xFF7FA2FF, 0xFF000000,
).map { it.toInt() }

@Composable
fun LookTab(s: KeyboardSettings, vm: SettingsViewModel, onPickImage: () -> Unit, onRecrop: () -> Unit = {}, onPickAnimation: () -> Unit = onPickImage) {
    Column {
        Section("Background", note = "Choose a photo, GIF or animated WebP. Crop it to fit the keyboard.", help = "Put your own picture behind the keys. Pick a photo, then drag and pinch to choose which part shows. The keys stay see-through, so the picture shows between them.") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton(if (s.backgroundFile == null) "Choose image" else "Change image", onPickImage)
                if (s.backgroundFile != null) QuietButton("Remove", vm::clearBackground)
            }
            val media = remember(s.backgroundFile) { vm.backgrounds.media(s.backgroundFile) }
            QuietButton("Choose animation", onPickAnimation, Modifier.fillMaxWidth().padding(top = 8.dp))
            if (s.backgroundFile != null) QuietButton(if (media == null) "Recrop saved image" else "Recrop", onRecrop, Modifier.fillMaxWidth().padding(top = 8.dp))
            if (media?.animated == true) ToggleRow("Animate background", s.animateBackground, { v -> vm.update { it.copy(animateBackground = v) } },
                description = "Pauses when hidden or battery saver is on. Blur and pixelation use the still preview.")
        }

        Disclosure(
            title = "Picture effects",
            help = "Change how your picture looks without editing the photo. These only affect the keyboard, and Reset effects puts everything back.",
            summary = if (s.backgroundEffectCount == 0) "None on" else "${s.backgroundEffectCount} on",
            modifier = Modifier.padding(horizontal = 20.dp),
        ) { BackgroundEffects(s, vm) }

        Section("Readability", note = "Keep the wallpaper visible while making key labels easier to read.") {
            ToggleRow("Adaptive contrast", s.adaptiveContrast, { value -> vm.update { it.copy(adaptiveContrast = value) } },
                description = "Choose readable label colors for the picture. Your saved colors stay unchanged.")
            ToggleRow("Pressed-key feedback", s.pressedFeedback, { value -> vm.update { it.copy(pressedFeedback = value) } },
                description = "A subtle highlight under each pressed key.")
            QuietButton("Readability preset", { vm.update { it.copy(adaptiveContrast = true, pressedFeedback = true, dim = .25f) } }, Modifier.fillMaxWidth())
        }

        Section("Colors", help = "Choose the color of the letters and of the action keys. Tap a swatch or type a hex code like #1E3A8A.") {
            ColorRow(
                title = "Letters",
                help = "The color of the letter keys, the numbers and the small characters above them. Pick something that stands out from your picture.",
                description = "Letters, numbers and the small hold characters above them.",
                color = s.inputColor,
                presets = InputPresets,
                onColor = { c -> vm.update { it.copy(inputColor = c) } },
            )
            ColorRow(
                title = "Action keys",
                help = "The color of keys that do something instead of typing a letter: shift, backspace, enter and the rest.",
                description = "Shift, backspace, ?123, emoji, comma, period, the space bar label and enter.",
                color = s.actionColor,
                presets = ActionPresets,
                onColor = { c -> vm.update { it.copy(actionColor = c) } },
            )
        }

        Section("Key style", help = "Small touches to how each key looks.") {
            ToggleRow(
                title = "Key backgrounds",
                help = "Draws a faint box around every key. Helpful if letters are hard to find against a busy picture.",
                description = "Draw a faint plate and outline behind every key.",
                checked = s.showKeyBackgrounds,
                onCheckedChange = { v -> vm.update { it.copy(showKeyBackgrounds = v) } },
            )
            ToggleRow(
                title = "Hold characters",
                help = "Shows or hides the small character above each letter. Holding a key still types it either way.",
                description = "Show the small character above each letter.",
                checked = s.showSecondary,
                onCheckedChange = { v -> vm.update { it.copy(showSecondary = v) } },
            )
        }
        KeyShapeOptions(s, vm)
    }
}

@Composable
private fun BackgroundEffects(s: KeyboardSettings, vm: SettingsViewModel) {
    fun pct(v: Float) = "${(v * 100).roundToInt()}%"
    SliderRow("Dim", pct(s.dim), s.dim, { v -> vm.update { it.copy(dim = v) } }, 0f..KeyboardSettings.MAX_DIM, help = "Darkens the picture so the letters are easier to read.")
    val blurWorks = Build.VERSION.SDK_INT >= 31
    SliderRow(
        "Blur", if (blurWorks) "${s.blur.roundToInt()}" else "Needs Android 12", s.blur,
        { v -> vm.update { it.copy(blur = v) } }, 0f..KeyboardSettings.MAX_BLUR, enabled = blurWorks,
        help = "Softens the picture so it does not compete with the letters. Needs Android 12 or newer.",
    )
    SliderRow("Vignette", pct(s.vignette), s.vignette, { v -> vm.update { it.copy(vignette = v) } }, 0f..1f, help = "Darkens the edges and corners and keeps the middle bright. At 100% the corners go fully black.")
    if (s.vignette > 0f) {
        SliderRow(
            "Vignette size", pct(s.vignetteSize), s.vignetteSize, { v -> vm.update { it.copy(vignetteSize = v) } }, 0f..1f,
            help = "How much of the picture stays clear. Low values darken in close, like a spotlight. High values darken only the corners.",
        )
    }
    SliderRow("Shade at the bottom", pct(s.bottomShade), s.bottomShade, { v -> vm.update { it.copy(bottomShade = v) } }, 0f..1f, help = "Adds a dark fade along the bottom so the space bar and bottom row stand out.")
    SliderRow(
        "Color", if (s.saturation == 0f) "Black and white" else pct(s.saturation), s.saturation,
        { v -> vm.update { it.copy(saturation = v) } }, 0f..2f,
        help = "Slide left for black and white. Slide right for stronger colors.",
    )
    SliderRow(
        "Brightness", "%+d".format((s.brightness * 100).roundToInt()), s.brightness,
        { v -> vm.update { it.copy(brightness = v) } }, -0.5f..0.5f,
        help = "Makes the whole picture lighter or darker.",
    )
    SliderRow("Contrast", pct(s.contrast), s.contrast, { v -> vm.update { it.copy(contrast = v) } }, 0.5f..1.5f, help = "Pushes the light and dark parts of the picture further apart, or closer together.")
    SliderRow("Hue shift", "${s.hue.roundToInt()}\u00B0", s.hue, { v -> vm.update { it.copy(hue = v) } }, 0f..360f, help = "Turns every color around the color wheel. Try it to change a blue picture to green or red.")
    SliderRow("Sepia", pct(s.sepia), s.sepia, { v -> vm.update { it.copy(sepia = v) } }, 0f..1f, help = "Gives the picture a warm, old photo look.")
    SliderRow("Tint", pct(s.tintAmount), s.tintAmount, { v -> vm.update { it.copy(tintAmount = v) } }, 0f..1f, help = "Washes one color over the whole picture. Choose the color below once Tint is above zero.")
    if (s.tintAmount > 0f) {
        ColorRow(
            title = "Tint color",
            help = "The color that gets washed over the picture.",
            description = "Washed over the picture.",
            color = s.tintColor,
            presets = TintPresets,
            onColor = { c -> vm.update { it.copy(tintColor = c) } },
        )
    }
    SliderRow("Film grain", pct(s.grain), s.grain, { v -> vm.update { it.copy(grain = v) } }, 0f..1f, help = "Adds fine speckles, like an old photo.")
    SliderRow("Pixelate", pct(s.pixelate), s.pixelate, { v -> vm.update { it.copy(pixelate = v) } }, 0f..1f, help = "Turns the picture into big blocky squares. Blur is skipped while this is on.")
    ToggleRow(
        title = "Invert colors",
        help = "Swaps every color for its opposite, like a photo negative.",
        checked = s.invert,
        onCheckedChange = { v -> vm.update { it.copy(invert = v) } },
    )
    if (s.backgroundEffectCount > 0) {
        QuietButton("Reset effects", { vm.update { it.withoutBackgroundEffects() } }, Modifier.padding(top = 8.dp))
    }
}

private val TintPresets = listOf(
    0xFF3B6FD4, 0xFFD43B6F, 0xFF3BD48A, 0xFFD4A33B, 0xFF8A3BD4, 0xFF2B2B2B, 0xFFFFFFFF, 0xFFFF7A3B,
).map { it.toInt() }
