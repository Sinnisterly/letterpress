package com.alkeyboard.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.ThemePage
import com.alkeyboard.data.resetThemePage
import com.alkeyboard.ime.WordEngines

internal enum class StudioPage(val label: String, val reset: ThemePage? = null) {
    Home("Letterpress"), Appearance("Appearance", ThemePage.Appearance), Fonts("Fonts", ThemePage.Fonts),
    Keys("Key layout", ThemePage.KeyLayout), Typing("Typing", ThemePage.Typing), Extras("Extras", ThemePage.Extras),
    Profiles("Theme profiles")
}

@Composable
fun SettingsScreen(
    vm: SettingsViewModel,
    onPickImage: () -> Unit,
    onBrowseFonts: () -> Unit,
    onImportFont: () -> Unit,
    onPrivacy: () -> Unit,
    onRecrop: () -> Unit = {},
    onPickAnimation: () -> Unit = onPickImage,
    onExportProfile: (String) -> Unit = {},
    onImportProfile: () -> Unit = {},
) {
    val s by vm.settings.collectAsState()
    val settings = s ?: return
    var page by rememberSaveable { mutableStateOf(StudioPage.Home) }
    val holder = rememberSaveableStateHolder()
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    BackHandler(page != StudioPage.Home) { page = StudioPage.Home }
    LaunchedEffect(settings.myWords) { WordEngines.myWords = settings.myWords }

    Column(Modifier.fillMaxSize().background(Palette.Ink).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page != StudioPage.Home) LinkButton("‹ Home", { page = StudioPage.Home })
            Text(page.label, Modifier.weight(1f).padding(start = if (page == StudioPage.Home) 0.dp else 8.dp),
                style = if (page == StudioPage.Home) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge, color = Palette.Paper)
            if (page != StudioPage.Home) LinkButton("Done", { page = StudioPage.Home })
        }
        if (page != StudioPage.Home) StudioRule()
        holder.SaveableStateProvider(page.name) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (page == StudioPage.Home) {
                    StudioHome(settings, vm, onPrivacy, onNavigate = { page = it })
                    ResetSection(vm::resetAll)
                } else if (page == StudioPage.Profiles) {
                    ProfilesScreen(settings, vm, onExportProfile, onImportProfile)
                } else {
                    PreviewPane(settings, vm.fonts, vm.backgrounds::load, vm::update, initiallyExpanded = false, backgroundStore = vm.backgrounds)
                    page.reset?.let {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${page.label} settings", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Palette.Mist)
                            LinkButton("Reset section", { confirmReset = true })
                        }
                    }
                    when (page) {
                        StudioPage.Appearance -> LookTab(settings, vm, onPickImage, onRecrop, onPickAnimation)
                        StudioPage.Fonts -> FontsTab(settings, vm, onBrowseFonts, onImportFont)
                        StudioPage.Keys -> KeysTab(settings, vm)
                        StudioPage.Typing -> TypingTab(settings, vm)
                        StudioPage.Extras -> ExtrasTab(settings, vm)
                        else -> Unit
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (confirmReset) {
        AlertDialog(onDismissRequest = { confirmReset = false }, containerColor = Palette.Plate,
            title = { Text("Reset ${page.label.lowercase()}?", color = Palette.Paper) },
            text = { Text("Only this section returns to its defaults. Your installed media, personal words and clipboard data stay.", color = Palette.Mist) },
            confirmButton = { LinkButton("Reset", { page.reset?.let { section -> vm.update { it.resetThemePage(section) } }; confirmReset = false }) },
            dismissButton = { LinkButton("Cancel", { confirmReset = false }) })
    }
}

@Composable
private fun StudioHome(s: KeyboardSettings, vm: SettingsViewModel, onPrivacy: () -> Unit, onNavigate: (StudioPage) -> Unit) {
    SetupBanner(onPrivacy)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("CURRENT PROFILE", style = MaterialTheme.typography.labelMedium, color = Palette.Mist)
                Text(s.activeProfile ?: "Current appearance", style = MaterialTheme.typography.headlineSmall, color = Palette.Paper)
            }
            LinkButton("Profiles", { onNavigate(StudioPage.Profiles) }, Modifier.testTag("studio-profiles"))
        }
    }
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val expandPreview = windowHeight == 0 || with(LocalDensity.current) { windowHeight.toDp() } >= 500.dp
    PreviewPane(s, vm.fonts, vm.backgrounds::load, vm::update, initiallyExpanded = expandPreview, backgroundStore = vm.backgrounds, practiceLabel = "Try keyboard")
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        PrimaryButton("Edit appearance", { onNavigate(StudioPage.Appearance) }, Modifier.fillMaxWidth().testTag("studio-appearance"))
        Spacer(Modifier.height(20.dp))
        Text("MAKE IT YOURS", style = MaterialTheme.typography.labelMedium, color = Palette.Mist)
        StudioRow("Appearance", "Background, contrast and key style", "appearance", { onNavigate(StudioPage.Appearance) })
        StudioRow("Fonts", "Library, imports and text effects", "fonts", { onNavigate(StudioPage.Fonts) })
        StudioRow("Key layout", "Size, position and hold characters", "keys", { onNavigate(StudioPage.Keys) })
        Spacer(Modifier.height(16.dp))
        Text("TYPING & TOOLS", style = MaterialTheme.typography.labelMedium, color = Palette.Mist)
        StudioRow("Typing", "${s.typingLanguage.label} · ${s.correctionMode.name} autocorrect", "typing", { onNavigate(StudioPage.Typing) })
        StudioRow("Extras", "Clipboard, translate and toolbar", "extras", { onNavigate(StudioPage.Extras) })
        StudioRow("Privacy & about", "How Letterpress handles your typing", "privacy", onPrivacy)
    }
}

@Composable
private fun StudioRule() = Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))

@Composable
private fun StudioRow(title: String, summary: String, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("studio-row-$tag").clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = Palette.Brass, modifier = Modifier.padding(start = 12.dp))
    }
    StudioRule()
}

@Composable
private fun ResetSection(onReset: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    Section("Reset", note = "Return all settings to their install defaults.") {
        QuietButton("Reset all settings", { confirm = true }, Modifier.fillMaxWidth())
    }
    if (confirm) {
        AlertDialog(onDismissRequest = { confirm = false }, containerColor = Palette.Plate, shape = RoundedCornerShape(8.dp),
            title = { Text("Reset all settings?", color = Palette.Paper) },
            text = { Text("Appearance, key changes and typing options go back to their defaults. Installed fonts, named profiles, pinned clips and added words stay. Optional learned writing preferences are reset.", color = Palette.Mist) },
            confirmButton = { LinkButton("Reset", { confirm = false; onReset() }) },
            dismissButton = { LinkButton("Cancel", { confirm = false }) })
    }
}
