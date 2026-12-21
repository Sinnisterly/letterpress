package com.alkeyboard.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.alkeyboard.ime.WordEngines

private enum class Tab(val label: String) { Look("Look"), Fonts("Fonts"), Typing("Typing"), Keys("Keys"), Extras("Extras") }

@Composable
fun SettingsScreen(
    vm: SettingsViewModel,
    onPickImage: () -> Unit,
    onBrowseFonts: () -> Unit,
    onImportFont: () -> Unit,
    onPrivacy: () -> Unit,
) {
    val settings by vm.settings.collectAsState()
    val s = settings
    var tab by rememberSaveable { mutableStateOf(Tab.Look) }

    Column(Modifier.fillMaxSize().background(Palette.Ink).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Letterpress", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, color = Palette.Paper)
        }
        if (s == null) return@Column

        LaunchedEffect(s.myWords) { WordEngines.myWords = s.myWords }
        PreviewPane(s, vm.fonts, vm.backgrounds::load, onUpdate = vm::update)
        Spacer(Modifier.height(6.dp))
        TabBar(tab) { tab = it }

        key(tab) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                SetupBanner(onPrivacy)
                when (tab) {
                    Tab.Look -> LookTab(s, vm, onPickImage)
                    Tab.Fonts -> FontsTab(s, vm, onBrowseFonts, onImportFont)
                    Tab.Typing -> TypingTab(s, vm)
                    Tab.Keys -> KeysTab(s, vm)
                    Tab.Extras -> ExtrasTab(s, vm)
                }
                ResetSection(vm::resetAll)
                Spacer(Modifier.height(8.dp))
                Text(
                    "About Letterpress",
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onPrivacy).padding(horizontal = 20.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Mist,
                )
                Spacer(Modifier.height(16.dp))
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun ResetSection(onReset: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Section(
        "Reset",
        note = "If the colors or effects leave the keys hard to read, this puts every setting back the way it was on install.",
    ) {
        QuietButton("Reset all settings", { confirm = true }, Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(32.dp))
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = Palette.Plate,
            shape = RoundedCornerShape(8.dp),
            title = { Text("Reset all settings?", style = MaterialTheme.typography.titleLarge, color = Palette.Paper) },
            text = {
                Text(
                    "Colors, background, effects, key changes and typing options go back to their defaults. Your installed fonts, pinned clips and saved words stay.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Mist,
                )
            },
            confirmButton = { LinkButton("Reset", { confirm = false; onReset() }) },
            dismissButton = { LinkButton("Cancel", { confirm = false }) },
        )
    }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
        Row(Modifier.fillMaxWidth()) {
            Tab.entries.forEach { t ->
                val isSelected = t == selected
                Box(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .background(if (isSelected) Palette.Plate else Color.Transparent)
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(t) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) Palette.Paper else Palette.Mist,
                    )
                    if (isSelected) {
                        Box(
                            Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Palette.Brass),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    }
}
