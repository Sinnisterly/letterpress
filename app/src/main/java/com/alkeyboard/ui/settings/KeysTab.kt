package com.alkeyboard.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.DefaultLayout
import com.alkeyboard.data.KeyMap
import com.alkeyboard.data.KeyOverride
import com.alkeyboard.data.KeySpec
import com.alkeyboard.data.KeyboardSettings
import java.util.Locale

@Composable
fun KeysTab(s: KeyboardSettings, vm: SettingsViewModel) {
    var editing by remember { mutableStateOf<KeySpec?>(null) }
    val map = s.keyMap

    Column {
        Section(
            "Customize keys",
            help = "Change what any key types. Tap a key, then set its main character and the one you get by holding it.",
            note = "Tap a key to change its main character, or the one you get by holding it.",
        ) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DefaultLayout.rows.forEachIndexed { index, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (index == 1) Spacer(Modifier.weight(0.5f))
                        row.forEach { spec -> KeyTile(map.resolve(spec), !map.isDefault(spec.id)) { editing = spec } }
                        if (index == 1) Spacer(Modifier.weight(0.5f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Spacer(Modifier.weight(3f))
                    listOf(DefaultLayout.comma, DefaultLayout.period).forEach { spec ->
                        KeyTile(map.resolve(spec), !map.isDefault(spec.id)) { editing = spec }
                    }
                    Spacer(Modifier.weight(5f))
                }
            }
            Text(
                "Comma and period are the two keys beside the space bar.",
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Mist,
            )
            if (map.overrides.isNotEmpty()) {
                QuietButton("Reset all keys", { vm.update { it.copy(keyMap = KeyMap.Empty) } }, Modifier.padding(top = 16.dp))
            }
        }
    }

    editing?.let { spec ->
        KeyEditDialog(
            spec = spec,
            current = map.resolve(spec),
            onDismiss = { editing = null },
            onSave = { override ->
                vm.update { it.copy(keyMap = it.keyMap.with(spec.id, override)) }
                editing = null
            },
        )
    }
}

@Composable
private fun RowScope.KeyTile(spec: KeySpec, changed: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        Modifier
            .weight(1f)
            .height(56.dp)
            .background(Palette.Plate, shape)
            .semantics {
                contentDescription = "Key ${spec.primary}, hold ${spec.secondary ?: "nothing"}" + if (changed) ", changed" else ""
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                spec.secondary.orEmpty().ifEmpty { " " },
                style = MaterialTheme.typography.labelMedium,
                color = Palette.Mist,
                maxLines = 1,
            )
            Text(
                spec.primary.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.titleMedium,
                color = if (changed) Palette.Brass else Palette.Paper,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun KeyEditDialog(
    spec: KeySpec,
    current: KeySpec,
    onDismiss: () -> Unit,
    onSave: (KeyOverride) -> Unit,
) {
    val hasHold = spec.id != DefaultLayout.comma.id && spec.id != DefaultLayout.period.id
    var main by remember { mutableStateOf(current.primary) }
    var hold by remember { mutableStateOf(current.secondary.orEmpty()) }
    val mainOk = KeyMap.isValidKeyText(main)
    val holdOk = hold.isEmpty() || KeyMap.isValidKeyText(hold)
    val defaultText = buildString {
        append(spec.primary.uppercase(Locale.ROOT))
        if (hasHold && spec.secondary != null) append(" and ${spec.secondary}")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Plate,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Edit key", style = MaterialTheme.typography.titleLarge, color = Palette.Paper) },
        text = {
            Column {
                Text("Default: $defaultText", style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
                UnderlineField(
                    label = "Main character",
                    value = main,
                    onValue = { main = it.take(8) },
                    error = if (mainOk) null else "Enter exactly one character",
                )
                if (hasHold) {
                    UnderlineField(
                        label = "Hold character",
                        value = hold,
                        onValue = { hold = it.take(8) },
                        error = if (holdOk) null else "Enter one character, or leave empty for none",
                    )
                }
            }
        },
        confirmButton = {
            LinkButton("Save", onClick = {
                if (mainOk && holdOk) onSave(KeyOverride(primary = main, secondary = if (hasHold) hold else null))
            })
        },
        dismissButton = {
            Row {
                LinkButton("Reset key", onClick = { onSave(KeyOverride()) })
                Spacer(Modifier.width(4.dp))
                LinkButton("Cancel", onClick = onDismiss)
            }
        },
    )
}
