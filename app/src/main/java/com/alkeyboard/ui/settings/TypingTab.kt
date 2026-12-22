package com.alkeyboard.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.HapticLevel
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.TypingLanguage
import com.alkeyboard.data.cleanWord
import com.alkeyboard.ime.CorrectionMode
import androidx.compose.material3.AlertDialog
import kotlin.math.roundToInt

@Composable
fun TypingTab(s: KeyboardSettings, vm: SettingsViewModel) {
    Column {
        Section("Size and position", help = "Make the keyboard taller or shorter, and lift it off the bottom edge of the screen.") {
            SliderRow(
                title = "Keyboard height",
                help = "Taller keys are easier to hit. Shorter keys leave more of the screen visible.",
                valueText = "${(s.heightScale * 100).roundToInt()}%",
                value = s.heightScale,
                onValueChange = { v -> vm.update { it.copy(heightScale = v) } },
                range = KeyboardSettings.MIN_HEIGHT_SCALE..KeyboardSettings.MAX_HEIGHT_SCALE,
            )
            SliderRow(
                title = "Space above the gesture bar",
                help = "Extra gap under the keys, so your thumb does not touch the Android gesture bar by accident.",
                valueText = "${s.bottomPaddingDp} dp",
                value = s.bottomPaddingDp.toFloat(),
                onValueChange = { v -> vm.update { it.copy(bottomPaddingDp = v.roundToInt()) } },
                range = 0f..KeyboardSettings.MAX_BOTTOM_PADDING_DP.toFloat(),
                steps = KeyboardSettings.MAX_BOTTOM_PADDING_DP / 2 - 1,
            )
        }

        Section("Hold to insert", note = "Hold a key and release for its default alternate, or slide to choose another.", help = "The small label shows the default hold character. Some keys offer a tray of additional characters and accents when held. Release without sliding to insert the default.") {
            SliderRow(
                title = "Hold time",
                help = "How long you press before the small character is typed. Shorter is faster. Longer avoids accidents.",
                valueText = "${s.holdDelayMs} ms",
                value = s.holdDelayMs.toFloat(),
                onValueChange = { v -> vm.update { it.copy(holdDelayMs = (v / 10f).roundToInt() * 10) } },
                range = KeyboardSettings.MIN_HOLD_MS.toFloat()..KeyboardSettings.MAX_HOLD_MS.toFloat(),
            )
        }

        Section("Typing language", note = "English and Spanish are bundled and work offline. Hold the emoji key to switch languages without leaving the keyboard.") {
            ChoiceRow(
                options = TypingLanguage.entries.map { it to it.label },
                selected = s.typingLanguage,
                onSelect = { language ->
                    vm.update { it.withTypingLanguage(language) }
                    vm.saveNow()
                },
            )
        }

        Section(
            "Writing help",
            help = "Tools that fix and speed up your typing. Everything runs on your phone and nothing you type is sent anywhere.",
            note = "Runs on this phone using the selected language pack. Off in password, email and web address fields.",
        ) {
            ToggleRow(
                title = "Swipe to type",
                help = "Drag your finger across the letters without lifting. Letterpress guesses the word when you let go.",
                description = "Slide across the letters and lift. The other likely words appear in the bar.",
                checked = s.swipe,
                onCheckedChange = { v -> vm.update { it.copy(swipe = v) } },
            )
            ToggleRow(
                title = "Autocorrect",
                help = "Swaps a clear typo for the word you probably meant when you press space. Press backspace right away to undo it.",
                description = "Fixes clear typos when you press space or punctuation. Backspace right after undoes it.",
                checked = s.autocorrect,
                onCheckedChange = { v -> vm.update { it.copy(autocorrect = v) } },
            )
            if (s.autocorrect) {
                Text("Correction strength", modifier = Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(
                    options = CorrectionMode.entries.map { it to it.label },
                    selected = s.correctionMode,
                    onSelect = { mode -> vm.update { it.copy(correctionMode = mode) } },
                )
            }
            ToggleRow(
                title = "Suggestion bar",
                help = "Shows three word choices above the keys. Tap one to use it.",
                description = "Three word choices above the keys.",
                checked = s.suggestions,
                onCheckedChange = { v -> vm.update { it.copy(suggestions = v) } },
            )
            if (s.suggestions) {
                SliderRow(
                    "Suggestion bar height", "${s.stripHeightDp.roundToInt()} dp", s.stripHeightDp,
                    { v -> vm.update { it.copy(stripHeightDp = v) } },
                    KeyboardSettings.MIN_STRIP_DP..KeyboardSettings.MAX_STRIP_DP,
                    help = "Make the word row taller for easier tapping, or thinner to save space.",
                )
            }
            ToggleRow(
                title = "Double space types a period",
                help = "Two quick spaces after a word turn into a period and a space.",
                description = "Two quick spaces after a word end the sentence.",
                checked = s.doubleSpacePeriod,
                onCheckedChange = { v -> vm.update { it.copy(doubleSpacePeriod = v) } },
            )
            ToggleRow(
                title = "Capital at the start of a sentence",
                help = "Starts each new sentence with a capital letter for you.",
                checked = s.autoCapitalize,
                onCheckedChange = { v -> vm.update { it.copy(autoCapitalize = v) } },
            )
        }

        Section("Personal learning", note = "Optional. Saves encrypted word preferences from your typing and choices on this phone only. No raw sentences or swipe paths are saved.") {
            ToggleRow(
                title = "Learn from typing",
                help = "Learns frequently typed words, corrections you undo, and suggestions or swipe alternatives you choose. Private fields are excluded. Turning this off removes learned preferences.",
                checked = s.learningEnabled,
                onCheckedChange = { enabled ->
                    vm.update { it.setLearning(enabled) }
                    vm.saveNow()
                },
            )
            if (s.learningEnabled) {
                var confirm by remember { mutableStateOf(false) }
                QuietButton("Reset learned words", { confirm = true })
                if (confirm) AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Reset learned words?") },
                    text = { Text("Learned preferences will be deleted. Your manually added words and other settings will stay.") },
                    confirmButton = {
                        LinkButton("Reset", {
                            vm.update { it.clearLearning() }
                            vm.saveNow()
                            confirm = false
                        })
                    },
                    dismissButton = { LinkButton("Cancel", { confirm = false }) },
                )
            }
        }

        MyWordsSection(s, vm)

        Section("Feedback", help = "How the keyboard feels and sounds when you tap.") {
            ToggleRow(
                title = "Vibrate on key press",
                help = "A small buzz on every key press. You can pick how strong below.",
                checked = s.haptics,
                onCheckedChange = { v -> vm.update { it.copy(haptics = v) } },
            )
            if (s.haptics) {
                ChoiceRow(
                    options = HapticLevel.entries.map { it to it.label },
                    selected = s.hapticLevel,
                    onSelect = { v -> vm.update { it.copy(hapticLevel = v) } },
                )
            }
            ToggleRow(
                title = "Key click sound",
                help = "A soft tick when you press a key. It follows Android's touch sound setting.",
                description = "Uses the system key click, so Touch sounds must be on in Android's sound settings.",
                checked = s.keySound,
                onCheckedChange = { v -> vm.update { it.copy(keySound = v) } },
            )
            if (s.keySound) {
                SliderRow(
                    "Click volume", "${(s.soundVolume * 100).roundToInt()}%", s.soundVolume,
                    { v -> vm.update { it.copy(soundVolume = v) } }, 0f..1f,
                    help = "How loud the key click is.",
                )
            }
        }
    }
}

@Composable
private fun MyWordsSection(s: KeyboardSettings, vm: SettingsViewModel) {
    var draft by remember { mutableStateOf("") }
    val clean = cleanWord(draft)
    val full = s.myWords.size >= KeyboardSettings.MAX_MY_WORDS
    Section(
        "My words",
        note = "Names, slang and anything else you do not want changed. These words are never autocorrected and show up as suggestions. You can also press and hold a word in the suggestion bar to add it.",
        help = "The list stays on this phone. Nothing you type is added to it unless you add it yourself.",
    ) {
        UnderlineField(
            label = "Add a word",
            value = draft,
            onValue = { draft = it },
            error = if (draft.isNotBlank() && clean == null) "Use 2 to ${KeyboardSettings.MAX_WORD_LENGTH} letters or apostrophes." else null,
        )
        QuietButton(
            "Add",
            { val word = draft; draft = ""; vm.update { it.withWord(word) } },
            Modifier.padding(top = 12.dp),
            enabled = clean != null && !full,
        )
        s.myWords.forEach { word ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(word, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = Palette.Paper)
                LinkButton(
                    "Remove",
                    { vm.update { it.copy(myWords = it.myWords - word) } },
                    Modifier.semantics { contentDescription = "Remove $word" },
                )
            }
        }
    }
}
