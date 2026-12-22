package com.alkeyboard.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.AlertDialog
import com.alkeyboard.ui.fonts.filteredFonts
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.TextEffect
import com.alkeyboard.ui.fonts.FontStore
import kotlin.math.roundToInt

@Composable
fun FontsTab(
    s: KeyboardSettings,
    vm: SettingsViewModel,
    onBrowse: () -> Unit,
    onImport: () -> Unit,
) {
    val installed by vm.installedFonts.collectAsState()
    var search by rememberSaveable { mutableStateOf("") }
    var descending by rememberSaveable { mutableStateOf(false) }
    var delete by remember { mutableStateOf<String?>(null) }
    val filtered = remember(installed, search, descending) { filteredFonts(installed, search, descending) }
    Column {
        Section("Font", note = "Applies to the letters and the small hold characters.", help = "Choose the letter style for your keys. Add more by browsing DaFont or importing a .ttf or .otf file from your phone.") {
            UnderlineField("Search installed fonts", search, { search = it.take(80) })
            LinkButton(if (descending) "Sort: Z to A" else "Sort: A to Z", { descending = !descending })
            LazyRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "system") {
                    FontTile("System", FontFamily.Default, selected = s.fontFile == null, reserveDeleteRow = installed.isNotEmpty(), onSelect = {
                        vm.update { it.copy(fontFile = null) }
                    }, onDelete = null)
                }
                items(filtered, key = { it }) { name ->
                    val family = remember(name, s.fontRevision) { vm.fonts.family(name, s.fontRevision) }
                    FontTile(
                        label = FontStore.displayName(name),
                        family = family,
                        selected = s.fontFile == name,
                        onSelect = { vm.update { it.copy(fontFile = name) } },
                        onDelete = { delete = name },
                    )
                }
            }
            if (filtered.isEmpty() && installed.isNotEmpty()) Text("No matching fonts", color = Palette.Mist)
            if (installed.isEmpty()) {
                Text(
                    "No fonts added yet. Browse DaFont or import one from your phone.",
                    Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Mist,
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton("Browse DaFont", onBrowse, Modifier.weight(1f))
                QuietButton("Import .ttf / .otf", onImport, Modifier.weight(1f))
            }
            Text(
                "Many DaFont fonts are free for personal use only. Check the license on each font's page.",
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Mist,
            )
        }

        Section("Size", help = "Make the letters on the keys bigger or smaller.") {
            SliderRow(
                title = "Text size",
                valueText = "${(s.fontScale * 100).roundToInt()}%",
                value = s.fontScale,
                onValueChange = { v -> vm.update { it.copy(fontScale = v) } },
                range = KeyboardSettings.MIN_FONT_SCALE..KeyboardSettings.MAX_FONT_SCALE,
            )
        }

        SmallTextOptions(s, vm)
        Spacer(Modifier.height(36.dp))
        Disclosure(
            title = "Text effects",
            help = "Adds a shadow, outline, glow or 3D look to the letters so they stay readable on busy pictures.",
            summary = if (s.textEffect == TextEffect.Off) "None" else s.textEffect.label,
            modifier = Modifier.padding(horizontal = 20.dp),
        ) { TextEffects(s, vm) }
    }
    delete?.let { name ->
        AlertDialog(onDismissRequest = { delete = null }, containerColor = Palette.Plate,
            title = { Text("Delete ${FontStore.displayName(name)}?", color = Palette.Paper) },
            text = { Text("If this is the active font, the keyboard returns to the system font. Saved profiles keep their own copy.", color = Palette.Mist) },
            confirmButton = { LinkButton("Delete", { vm.deleteFont(name); delete = null }) },
            dismissButton = { LinkButton("Cancel", { delete = null }) })
    }
}

@Composable
private fun FontTile(
    label: String,
    family: FontFamily,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?,
    reserveDeleteRow: Boolean = true,
) {
    val shape = RoundedCornerShape(4.dp)
    val size = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Column(Modifier.width((112 * size).dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = (84 * size).dp)
                .background(Palette.Plate, shape)
                .border(if (selected) 2.dp else 1.dp, if (selected) Palette.Brass else Palette.Rule, shape)
                .semantics { this.selected = selected; contentDescription = "Font $label" }
                .clickable(role = Role.RadioButton, onClick = onSelect),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Aa 123\nHello!",
                style = TextStyle(fontFamily = family, fontSize = 21.sp, color = Palette.Paper, textAlign = TextAlign.Center),
            )
        }
        Text(
            label,
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) Palette.Paper else Palette.Mist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onDelete != null) {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = ButtonDefaults.TextButtonContentPadding,
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Alert),
            ) { Text("Delete", style = MaterialTheme.typography.labelMedium) }
        } else if (reserveDeleteRow) {
            Box(Modifier.heightIn(min = 48.dp))
        }
    }
}

@Composable
private fun TextEffects(s: KeyboardSettings, vm: SettingsViewModel) {
    fun pct(v: Float) = "${(v * 100).roundToInt()}%"
    ChipChoice(
        options = TextEffect.entries.map { it to it.label },
        selected = s.textEffect,
        onSelect = { v -> vm.update { it.copy(textEffect = v) } },
    )
    if (s.textEffect == TextEffect.Off) return
    SliderRow("Strength", pct(s.effectIntensity), s.effectIntensity, { v -> vm.update { it.copy(effectIntensity = v) } }, 0f..1f, help = "How strong the effect looks.")
    ToggleRow(
        title = "Match the letters",
        help = "On: the effect picks a color that contrasts with your letters. Off: you choose the effect color yourself.",
        description = "Dark behind light letters, light behind dark ones.",
        checked = s.effectAuto,
        onCheckedChange = { v -> vm.update { it.copy(effectAuto = v) } },
    )
    if (!s.effectAuto && s.textEffect != TextEffect.Emboss) {
        ColorRow(
            title = "Effect color",
            help = "The color of the shadow, outline, glow or side.",
            description = "The shadow, outline, glow or side color.",
            color = s.effectColor,
            presets = EffectPresets,
            onColor = { c -> vm.update { it.copy(effectColor = c) } },
        )
    }
    when (s.textEffect) {
        TextEffect.Shadow -> {
            SliderRow("Blur", "${s.effectBlur.roundToInt()} dp", s.effectBlur, { v -> vm.update { it.copy(effectBlur = v) } }, 0f..16f, help = "How soft the edge of the shadow is.")
            SliderRow("Distance", "${s.effectDistance.roundToInt()} dp", s.effectDistance, { v -> vm.update { it.copy(effectDistance = v) } }, 0f..8f, help = "How far the shadow sits from the letter.")
            SliderRow("Direction", "${s.effectAngle.roundToInt()}\u00B0", s.effectAngle, { v -> vm.update { it.copy(effectAngle = v) } }, 0f..360f, help = "Which way the effect points. 90 degrees is straight down.")
        }
        TextEffect.Outline -> {
            SliderRow("Thickness", "%.1f dp".format(s.outlineWidth), s.outlineWidth, { v -> vm.update { it.copy(outlineWidth = v) } }, 0.5f..6f, help = "How wide the outline is.")
        }
        TextEffect.Glow -> {
            SliderRow("Radius", "${s.effectBlur.roundToInt()} dp", s.effectBlur, { v -> vm.update { it.copy(effectBlur = v) } }, 1f..16f, help = "How far the glow spreads.")
        }
        TextEffect.Extrude, TextEffect.Emboss -> {
            SliderRow("Depth", "${s.effectDistance.roundToInt()} dp", s.effectDistance, { v -> vm.update { it.copy(effectDistance = v) } }, 0f..8f, help = "How thick the 3D edge looks.")
            SliderRow("Direction", "${s.effectAngle.roundToInt()}\u00B0", s.effectAngle, { v -> vm.update { it.copy(effectAngle = v) } }, 0f..360f, help = "Which way the effect points. 90 degrees is straight down.")
        }
        TextEffect.Off -> Unit
    }
}

private val EffectPresets = listOf(
    0xFF000000, 0xFFFFFFFF, 0xFF1E3A8A, 0xFFD43B6F, 0xFFFFD27A, 0xFF3BD48A, 0xFF00E5FF, 0xFFFF7A3B,
).map { it.toInt() }
