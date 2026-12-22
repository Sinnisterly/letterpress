package com.alkeyboard.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.SavedTheme
import com.alkeyboard.data.ThemeProfileCodec

@Composable
internal fun ProfilesScreen(s: KeyboardSettings, vm: SettingsViewModel, onExport: (String) -> Unit, onImport: () -> Unit) {
    val profiles by vm.profiles.collectAsState()
    val busy by vm.profileBusy.collectAsState()
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<SavedTheme?>(null) }
    Section("Your themes", note = "Save the current wallpaper, font, colors, effects and key layout. Switch between named profiles or export a local backup.") {
        Text(s.activeProfile?.let { "Current: $it" } ?: "Current: Custom appearance", color = Palette.Brass, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Save current theme", { naming = true; name = "" }, Modifier.fillMaxWidth(), enabled = !busy)
        QuietButton("Import theme backup", onImport, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !busy)
    }
    Section("Saved profiles", note = "Backups include wallpaper sources and the selected font, but not clipboard entries, personal words or writing history.") {
        if (profiles.isEmpty()) Text("No saved profiles yet.", color = Palette.Mist)
        profiles.forEach { profile ->
            Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                Text(profile.name, style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton("Apply", { vm.applyProfile(profile.id) }, Modifier.weight(1f), enabled = !busy)
                    QuietButton("Export", { onExport(profile.id) }, Modifier.weight(1f), enabled = !busy)
                    QuietButton("Delete", { deleting = profile }, Modifier.weight(1f), enabled = !busy)
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.height(3.dp))
        }
    }
    if (naming) AlertDialog(onDismissRequest = { naming = false }, containerColor = Palette.Plate,
        title = { Text("Name your theme", color = Palette.Paper) },
        text = { UnderlineField("Profile name", name, { name = it.take(60) }) },
        confirmButton = { LinkButton("Save", { if (ThemeProfileCodec.validName(name.trim())) { vm.saveProfile(name); naming = false } }) },
        dismissButton = { LinkButton("Cancel", { naming = false }) })
    deleting?.let { profile -> AlertDialog(onDismissRequest = { deleting = null }, containerColor = Palette.Plate,
        title = { Text("Delete ${profile.name}?", color = Palette.Paper) },
        text = { Text("This removes the saved profile, not the appearance currently on your keyboard.", color = Palette.Mist) },
        confirmButton = { LinkButton("Delete", { vm.deleteProfile(profile.id); deleting = null }) },
        dismissButton = { LinkButton("Cancel", { deleting = null }) }) }
}
