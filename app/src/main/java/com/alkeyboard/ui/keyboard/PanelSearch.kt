package com.alkeyboard.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Search uses its own keys inside the IME. Nothing typed here reaches the app's editor. */
@Composable
internal fun PanelSearchHeader(query: String, style: KeyboardStyle, tag: String, onOpen: () -> Unit, onClear: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            query.ifEmpty { "Search" },
            Modifier.weight(1f).testTag("$tag-search").clickable(role = Role.Button, onClick = onOpen).padding(10.dp),
            color = style.action, fontFamily = style.fontFamily, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (query.isNotEmpty()) PanelSearchButton("Clear", style, "$tag-search-clear", onClick = onClear)
    }
}

@Composable
internal fun PanelSearchEditor(
    query: String, style: KeyboardStyle, tag: String, onChange: (String) -> Unit, onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var numbers by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = ((maxWidth.value - 12f) / 32f).toInt().coerceIn(3, 10)
        Column(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(query.ifEmpty { "Search…" }, Modifier.weight(1f).padding(6.dp), color = style.action,
                    fontFamily = style.fontFamily, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                PanelSearchButton("Results", style, "$tag-search-done", onClick = onDone)
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                val rows = if (numbers) listOf("1234567890", "@#%&*-+()/", ".,:;!?")
                    else listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
                rows.flatMap { it.chunked(columns) }.forEach { row ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { char ->
                            PanelSearchButton(char.toString(), style, "$tag-search-$char", Modifier.weight(1f)) {
                                if (query.length < 80) onChange(query + char)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    PanelSearchButton(if (numbers) "ABC" else "123", style, "$tag-search-symbols", Modifier.weight(1f)) { numbers = !numbers }
                    PanelSearchButton("Space", style, "$tag-search-space", Modifier.weight(2f)) { if (query.length < 80) onChange(query + " ") }
                    PanelSearchButton("⌫", style, "$tag-search-backspace", Modifier.weight(1f)) { onChange(query.dropLast(1)) }
                }
            }
        }
    }
}

@Composable
private fun PanelSearchButton(label: String, style: KeyboardStyle, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 34.dp).padding(vertical = 1.dp).background(Color.Black.copy(alpha = .28f), RoundedCornerShape(5.dp))
        .testTag(tag).semantics { if (label == "⌫") contentDescription = "Backspace" }
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = style.action, fontFamily = style.fontFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
