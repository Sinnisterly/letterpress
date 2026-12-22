package com.alkeyboard.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.EmojiTheme
import com.alkeyboard.data.ClipboardExpiry
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.OneHanded
import com.alkeyboard.data.ToolLabels
import kotlin.math.roundToInt

@Composable
fun ExtrasTab(s: KeyboardSettings, vm: SettingsViewModel) {
    var confirmPins by remember { mutableStateOf(false) }
    if (confirmPins) AlertDialog(
        onDismissRequest = { confirmPins = false },
        containerColor = Palette.Plate,
        title = { Text("Remove all saved pins?", color = Palette.Paper) },
        text = { Text("Recent copies are not affected. This cannot be undone.", color = Palette.Mist) },
        confirmButton = { LinkButton("Remove pins", { vm.update { it.copy(pinnedClips = emptyList()) }; confirmPins = false }) },
        dismissButton = { LinkButton("Cancel", { confirmPins = false }) },
    )
    Column {
        Section(
            "Toolbar",
            help = "A row of shortcuts above the suggestion bar, like clipboard and translate. Pick which ones you want below.",
            note = "A row of tools above the suggestion bar.",
        ) {
            ToggleRow("Show toolbar", s.toolbar, { v -> vm.update { it.copy(toolbar = v) } }, help = "Turns the whole row of tools on or off.")
            if (s.toolbar && s.suggestions) {
                ToggleRow(
                    title = "Share one row with suggestions",
                    help = "Saves height by putting tools and word choices in one row. A Tools button swaps between them.",
                    description = "Saves height. A Tools button swaps the row between tools and word choices.",
                    checked = s.combineStrips,
                    onCheckedChange = { v -> vm.update { it.copy(combineStrips = v) } },
                )
            }
            if (s.toolbar) {
                TitleLine(
                    "Tool buttons show",
                    "Choose whether the toolbar buttons show a small picture, a word, or both.",
                    MaterialTheme.typography.bodyLarge,
                    Palette.Paper,
                    Modifier.padding(top = 16.dp),
                )
                ChoiceRow(
                    options = ToolLabels.entries.map { it to it.label },
                    selected = s.toolLabels,
                    onSelect = { v -> vm.update { it.copy(toolLabels = v) } },
                )
                ToggleRow("Clipboard", s.toolClipboard, { v -> vm.update { it.copy(toolClipboard = v) } }, help = "Opens a list of things you copied recently. Tap one to type it, or pin it to keep it.")
                ToggleRow("Translate", s.toolTranslate, { v -> vm.update { it.copy(toolTranslate = v) } }, help = "Translates what you typed, right on the keyboard. The first time you use a language it downloads a small pack.")
                ToggleRow(
                    "Select all, copy, cut, paste",
                    s.toolEdit,
                    { v -> vm.update { it.copy(toolEdit = v) } },
                    help = "Four buttons for editing text without long pressing the field.",
                )
                ToggleRow("Switch keyboard", s.toolSwitch, { v -> vm.update { it.copy(toolSwitch = v) } }, help = "Jumps to another keyboard on your phone, like Samsung or Gboard.")
                ToggleRow("Letterpress settings", s.toolSettings, { v -> vm.update { it.copy(toolSettings = v) } }, help = "Opens this app from the keyboard, so you can change a setting while typing.")
            }
        }

        Disclosure(
            title = "Clipboard",
            help = "Opens a list of things you copied recently. Tap one to type it, or pin it to keep it.",
            summary = if (s.clipboardHistory) "History on, ${s.pinnedClips.size} pinned" else "History off, ${s.pinnedClips.size} pinned",
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            ToggleRow(
                title = "Remember what I copy",
                help = "Keeps recent copies for the Clipboard tool. It starts off, and your recent copies expire after the selected time, or disappear when you turn it off or the keyboard restarts. Sensitive clips and private fields are excluded.",
                description = "Recent copies stay in memory only. Sensitive clips and password or other private fields are skipped.",
                checked = s.clipboardHistory,
                onCheckedChange = { v -> vm.update { it.copy(clipboardHistory = v) } },
            )
            if (s.clipboardHistory) {
                TitleLine("Recent copies expire after", "Pins do not expire.", MaterialTheme.typography.bodyLarge, Palette.Paper,
                    Modifier.padding(top = 12.dp))
                ChoiceRow(ClipboardExpiry.entries.map { it to it.label }, s.clipboardExpiry,
                    { v -> vm.update { it.copy(clipboardExpiry = v) } })
            }
            if (s.pinnedClips.isNotEmpty()) {
                QuietButton("Remove all pins", { confirmPins = true }, Modifier.padding(top = 8.dp))
            }
        }

        Disclosure(
            title = "Translate",
            help = "Translates what you typed, right on the keyboard. The first time you use a language it downloads a small pack.",
            summary = if (s.translateWifiOnly) "Language packs over Wi-Fi only" else "Language packs on any connection",
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            ToggleRow(
                title = "Download language packs on Wi-Fi only",
                help = "Translate needs a one-time download of about 30 MB per language. Keep this on to avoid using mobile data.",
                description = "Language packs are about 30 MB each. Search, favorite, download or remove them from the Translate panel.",
                checked = s.translateWifiOnly,
                onCheckedChange = { v -> vm.update { it.copy(translateWifiOnly = v) } },
            )
            Text("Auto detects the source language on your phone. Choose a language manually if it is uncertain. Translation needs downloaded packs, but never a cloud translation service.", Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
        }

        Section("Emoji panel", note = "Auto picks light or dark tabs from your background picture.", help = "Chooses light or dark colors for the emoji panel. Auto picks whichever reads better on your picture.") {
            ChoiceRow(
                options = EmojiTheme.entries.map { it to it.label },
                selected = s.emojiTheme,
                onSelect = { v -> vm.update { it.copy(emojiTheme = v) } },
            )
        }
    }
}

@Composable
internal fun KeyLayoutOptions(s: KeyboardSettings, vm: SettingsViewModel) {
    Section("Layout", help = "Rearrange the keyboard to suit how you hold your phone.") {
        ToggleRow("Number row", s.numberRow, { v -> vm.update { it.copy(numberRow = v) } }, description = "Digits above the letters.", help = "Adds a row of digits above the letters.")
        TitleLine(
            "One-handed mode",
            "Shrinks the keyboard and moves it to one side, so your thumb can reach every key. Choose Left or Right.",
            MaterialTheme.typography.bodyLarge,
            Palette.Paper,
            Modifier.padding(top = 16.dp),
        )
        ChoiceRow(
            options = OneHanded.entries.map { it to it.label },
            selected = s.oneHanded,
            onSelect = { v -> vm.update { it.copy(oneHanded = v) } },
        )
        if (s.oneHanded != OneHanded.Off) {
            SliderRow(
                "One-handed width",
                "${(s.oneHandWidth * 100).roundToInt()}%",
                s.oneHandWidth,
                { v -> vm.update { it.copy(oneHandWidth = v) } },
                0.6f..0.95f,
                help = "How narrow the keyboard gets in one-handed mode.",
            )
        }
        UnderlineField(
            label = "Language name above Space",
            value = s.spaceLabel,
            onValue = { v -> vm.update { it.copy(spaceLabel = v.take(KeyboardSettings.MAX_SPACE_LABEL)) } },
        )
    }

}

@Composable
internal fun SmallTextOptions(s: KeyboardSettings, vm: SettingsViewModel) {
    Section(
        "Small text",
        note = "The small characters on the keys.",
        help = "Controls the size of the small text. Hold characters are the little symbols above each letter. The language name sits above Space.",
    ) {
        SliderRow(
            "Hold characters", "${(s.subTextScale * 100).roundToInt()}%", s.subTextScale,
            { v -> vm.update { it.copy(subTextScale = v) } }, KeyboardSettings.MIN_SUB_TEXT..KeyboardSettings.MAX_SUB_TEXT,
            help = "Size of the little symbols above each letter.",
        )
        SliderRow(
            "Language name on Space", "${(s.spaceLabelScale * 100).roundToInt()}%", s.spaceLabelScale,
            { v -> vm.update { it.copy(spaceLabelScale = v) } }, KeyboardSettings.MIN_SUB_TEXT..KeyboardSettings.MAX_SUB_TEXT,
            help = "Size of the language name above Space. Clear the Language name box above to hide it.",
        )
    }

}

@Composable
internal fun KeyShapeOptions(s: KeyboardSettings, vm: SettingsViewModel) {
    Section("Key shape", note = "Applies when key backgrounds are on, under Appearance.", help = "Change how rounded the key backgrounds are and how dark they look.") {
        SliderRow(
            "Corner radius", "${s.keyRadiusDp.roundToInt()} dp", s.keyRadiusDp,
            { v -> vm.update { it.copy(keyRadiusDp = v) } }, 0f..20f, enabled = s.showKeyBackgrounds,
            help = "Larger numbers give rounder keys. Needs Key backgrounds on under Appearance.",
        )
        SliderRow(
            "Plate darkness", "${(s.keyFillAlpha * 100).roundToInt()}%", s.keyFillAlpha,
            { v -> vm.update { it.copy(keyFillAlpha = v) } }, 0f..0.6f, enabled = s.showKeyBackgrounds,
            help = "How dark the box behind each key is. Needs Key backgrounds on under Appearance.",
        )
    }

}
