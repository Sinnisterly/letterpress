package com.alkeyboard.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.disabled
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.ToolLabels
import com.alkeyboard.ime.ClipboardHistory
import com.alkeyboard.ime.EditAction
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.Lang
import com.alkeyboard.ime.Layer
import com.alkeyboard.ime.TranslateEngine
import com.alkeyboard.ime.TranslateResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the toolbar and its panels need from the host. A null piece hides the tool that depends on it. */
class KeyboardExtras(
    val clipboard: ClipboardHistory?,
    val translate: TranslateEngine?,
    val onUpdate: ((KeyboardSettings) -> KeyboardSettings) -> Unit,
    val onSwitchKeyboard: (() -> Unit)? = null,
    val onOpenSettings: (() -> Unit)? = null,
)

private val Scrim = Color.Black.copy(alpha = 0.38f)

private class Tool(val label: String, val icon: ImageVector, val tag: String, val onClick: () -> Unit)

private val ChipPad = 6.dp
private val ChipGap = 6.dp
private val IconSize = 22.dp

/** One chip in the tool row: an icon, a word, or both. [scale] shrinks the word so a full row still fits. */
@Composable
private fun ToolChip(
    tool: Tool,
    mode: ToolLabels,
    scale: Float,
    style: KeyboardStyle,
    haptic: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxHeight()
            .heightIn(min = 40.dp)
            .testTag(tool.tag)
            .semantics { contentDescription = tool.label }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                haptic()
                tool.onClick()
            }
            .padding(horizontal = ChipPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ChipGap, Alignment.CenterHorizontally),
    ) {
        if (mode != ToolLabels.Words) KeyIcon(tool.icon, style, size = IconSize)
        if (mode != ToolLabels.Icons) KeyLabel(tool.label, style.action, style.actionLabelSize * scale, style, weight = FontWeight.Medium)
    }
}

/**
 * The row of tools that takes the place of the suggestions. The tools are spread evenly across the row and never run
 * off it: if the words do not fit, they shrink a little, and if they still do not fit the row falls back to icons.
 */
@Composable
internal fun RowScope.ToolRow(
    settings: KeyboardSettings,
    style: KeyboardStyle,
    controller: KeyboardController,
    extras: KeyboardExtras?,
    haptic: () -> Unit,
) {
    val tools = buildList {
        if (settings.toolClipboard) add(Tool("Clipboard", KeyIcons.Clipboard, "tool-clipboard") { controller.showLayer(Layer.Clipboard) })
        if (settings.toolTranslate) add(Tool("Translate", KeyIcons.Translate, "tool-translate") { controller.showLayer(Layer.Translate) })
        if (settings.toolEdit) {
            add(Tool("Select all", KeyIcons.SelectAll, "tool-select") { controller.editAction(EditAction.SelectAll) })
            add(Tool("Copy", KeyIcons.Copy, "tool-copy") { controller.editAction(EditAction.Copy) })
            add(Tool("Cut", KeyIcons.Cut, "tool-cut") { controller.editAction(EditAction.Cut) })
            add(Tool("Paste", KeyIcons.Paste, "tool-paste") { controller.editAction(EditAction.Paste) })
        }
        extras?.onSwitchKeyboard?.takeIf { settings.toolSwitch }?.let { add(Tool("Switch keyboard", KeyIcons.Keyboard, "tool-switch", it)) }
        extras?.onOpenSettings?.takeIf { settings.toolSettings }?.let { add(Tool("Settings", KeyIcons.Settings, "tool-settings", it)) }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().testTag("tool-row")) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val wanted = settings.toolLabels
        val labelStyle = TextStyle(fontFamily = style.fontFamily, fontSize = style.actionLabelSize, fontWeight = FontWeight.Medium)
        val widths = remember(tools.map { it.label }, labelStyle, density, measurer) {
            tools.map { with(density) { measurer.measure(it.label, labelStyle, maxLines = 1).size.width.toDp() } }
        }
        fun needed(mode: ToolLabels, scale: Float): Dp = tools.indices.fold(0.dp) { sum, i ->
            val icon = if (mode != ToolLabels.Words) IconSize else 0.dp
            val word = if (mode != ToolLabels.Icons) widths[i] * scale else 0.dp
            val gap = if (mode == ToolLabels.Both) ChipGap else 0.dp
            sum + icon + word + gap + ChipPad * 2 + (if (i > 0 && mode != ToolLabels.Icons) 1.dp else 0.dp)
        }
        // Try what was asked for, then the same with smaller words, then words alone, and last of all icons alone.
        val attempts = buildList {
            if (wanted != ToolLabels.Icons) {
                listOf(1f, 0.85f, 0.7f).forEach { add(wanted to it) }
                if (wanted == ToolLabels.Both) listOf(1f, 0.85f, 0.7f, 0.6f).forEach { add(ToolLabels.Words to it) }
                else add(wanted to 0.6f)
            }
        }
        val (mode, scale) = attempts.firstOrNull { (m, sc) -> needed(m, sc) <= maxWidth } ?: (ToolLabels.Icons to 1f)
        val capacity = if (needed(ToolLabels.Icons, 1f) <= maxWidth) tools.size else toolbarCapacity(maxWidth.value, tools.size)
        var overflow by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
            tools.take(capacity).forEachIndexed { i, tool ->
                if (i > 0 && mode != ToolLabels.Icons) Divider(style)
                ToolChip(tool, if (capacity < tools.size) ToolLabels.Icons else mode, scale, style, haptic)
            }
            if (capacity < tools.size) {
                Box {
                    Box(Modifier.widthIn(min = 28.dp, max = 34.dp).fillMaxHeight().testTag("tool-overflow")
                        .semantics { contentDescription = "More keyboard tools" }
                        .clickable(role = Role.Button) { haptic(); overflow = true }, contentAlignment = Alignment.Center) {
                        KeyLabel("···", style.action, style.actionLabelSize, style, weight = FontWeight.Bold)
                    }
                    DropdownMenu(expanded = overflow, onDismissRequest = { overflow = false }, containerColor = Color(0xff1f2126), properties = PopupProperties(focusable = false)) {
                        tools.drop(capacity).forEach { tool ->
                            DropdownMenuItem(text = { Text(tool.label, color = Color(0xffefece6)) },
                                modifier = Modifier.testTag("tool-overflow-${tool.tag.removePrefix("tool-")}"),
                                onClick = { overflow = false; haptic(); tool.onClick() })
                        }
                    }
                }
            }
        }
    }
}

/** A thin vertical line between neighbors in a row of words. */
@Composable
private fun Divider(style: KeyboardStyle) {
    Box(Modifier.width(1.dp).height(18.dp).background(style.action.copy(alpha = 0.3f)))
}

/** The small button at the left that swaps between suggestions and tools. */
@Composable
internal fun StripToggle(label: String, style: KeyboardStyle, haptic: () -> Unit, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxHeight()
            .testTag("strip-toggle")
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                haptic()
                onClick()
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { KeyLabel(label, style.input, style.actionLabelSize, style, weight = FontWeight.SemiBold) }
}

@Composable
private fun RowScope.BarKey(
    label: String,
    weight: Float,
    style: KeyboardStyle,
    haptic: () -> Unit,
    tag: String,
    enabled: Boolean = true,
    onTap: () -> Unit,
) {
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .padding(2.dp)
            .testTag(tag)
            .semantics {
                role = Role.Button; contentDescription = label
                if (enabled) onClick { haptic(); onTap(); true } else disabled()
            }
            .keyGestures(pressedFeedback = enabled && style.settings.pressedFeedback, onPress = { if (enabled) haptic() }, onRelease = { inside -> if (inside && enabled) onTap() }),
        contentAlignment = Alignment.Center,
    ) { KeyLabel(label, style.action.copy(alpha = if (enabled) 1f else 0.35f), style.actionLabelSize, style, weight = FontWeight.Medium) }
}

/** A short vertical line between buttons in a bottom bar. */
@Composable
private fun RowScope.BarDivider(style: KeyboardStyle) {
    Box(Modifier.align(Alignment.CenterVertically).width(1.dp).height(20.dp).background(style.action.copy(alpha = 0.3f)))
}

@Composable
private fun Hint(text: String, style: KeyboardStyle) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = style.action.copy(alpha = 0.85f), fontFamily = style.fontFamily, fontSize = 15.sp)
    }
}

@Composable
fun ClipboardPanel(
    settings: KeyboardSettings,
    style: KeyboardStyle,
    controller: KeyboardController,
    clipboard: ClipboardHistory?,
    onUpdate: ((KeyboardSettings) -> KeyboardSettings) -> Unit,
    haptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recent by (clipboard?.items ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<String>()) }).collectAsState()
    val pinned = settings.pinnedClips
    val rows = pinned.map { it to true } + (if (settings.clipboardHistory) recent else emptyList()).filterNot { it in pinned }.map { it to false }
    Column(modifier.testTag("clipboard-panel").background(Scrim)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                controller.policy.sensitive -> Hint("The clipboard list is hidden in private fields.", style)
                !settings.clipboardHistory && pinned.isEmpty() ->
                    Hint("Clipboard history is off. Turn it on in the Extras tab of Letterpress.", style)
                rows.isEmpty() -> Hint("Text you copy shows up here. Pin a clip to keep it.", style)
                else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(rows, key = { (text, isPinned) -> "$isPinned:$text" }) { (text, isPinned) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { haptic(); controller.typeLiteral(text) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                color = style.action,
                                fontFamily = style.fontFamily,
                                fontSize = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            RowLink(if (isPinned) "Unpin" else "Pin", style) {
                                haptic()
                                onUpdate { s ->
                                    s.copy(
                                        pinnedClips = if (isPinned) s.pinnedClips - text
                                        else (listOf(text) + s.pinnedClips).take(KeyboardSettings.MAX_PINNED),
                                    )
                                }
                            }
                            if (!isPinned) RowLink("Delete", style) { haptic(); clipboard?.remove(text) }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(style.rowHeight)) {
            BarKey("ABC", 1.5f, style, haptic, "key-abc") { controller.showLayer(Layer.Letters) }
            BarDivider(style)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(5f))
            BarDivider(style)
            BarKey("Clear", 1.5f, style, haptic, "clipboard-clear") { clipboard?.clear() }
        }
    }
}

@Composable
private fun RowLink(label: String, style: KeyboardStyle, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, color = style.input, fontFamily = style.fontFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun TranslatePanel(
    settings: KeyboardSettings,
    style: KeyboardStyle,
    controller: KeyboardController,
    engine: TranslateEngine?,
    onUpdate: ((KeyboardSettings) -> KeyboardSettings) -> Unit,
    haptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf("") }
    var output by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = source, false = target
    var ready by remember { mutableStateOf(setOf("en")) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var translationJob by remember { mutableStateOf<Job?>(null) }
    var replaceAllowed by remember { mutableStateOf(false) }
    val langs = remember(engine) { engine?.languages().orEmpty() }
    LaunchedEffect(engine, picking) { if (engine != null) ready = engine.downloaded() }

    fun run() {
        val e = engine ?: return
        translationJob?.cancel()
        source = controller.textToTranslate()
        replaceAllowed = false
        output = null
        message = null
        busy = true
        // A language that is not on the phone yet takes a while the first time, so say why.
        downloading = listOf(settings.translateSource, settings.translateTarget).firstOrNull { it !in ready }
        val requestText = source
        translationJob = scope.launch {
            when (val r = e.translate(requestText, settings.translateSource, settings.translateTarget, settings.translateWifiOnly)) {
                is TranslateResult.Done -> {
                    if (controller.canApplyTranslation()) {
                        output = r.text
                        replaceAllowed = controller.canApplyTranslation(replace = true)
                    } else {
                        message = "The text changed. Translate again to use the current text."
                    }
                }
                is TranslateResult.Failed -> message = r.reason
            }
            busy = false
            downloading = null
            ready = e.downloaded()
        }
    }
    LaunchedEffect(settings.translateSource, settings.translateTarget) { run() }

    fun nameOf(code: String) = langs.firstOrNull { it.code == code }?.name ?: code

    Column(modifier.testTag("translate-panel").background(Scrim)) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LangChip("${nameOf(settings.translateSource)} \u25BE", style, haptic, "lang-from", 1f, outlined = true) { picking = if (picking == true) null else true }
            LangChip("\u21C4", style, haptic, "lang-swap", 0.45f) {
                onUpdate { it.copy(translateSource = it.translateTarget, translateTarget = it.translateSource) }
            }
            LangChip("${nameOf(settings.translateTarget)} \u25BE", style, haptic, "lang-to", 1f, outlined = true) { picking = if (picking == false) null else false }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
            val choosing = picking
            if (choosing != null) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (choosing) "Translate from" else "Translate to",
                            modifier = Modifier.weight(1f),
                            color = style.action,
                            fontFamily = style.fontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        RowLink("Cancel", style) { picking = null }
                    }
                    LanguageList(
                        langs, ready, style, engine, haptic, Modifier.weight(1f),
                        onRemoved = { scope.launch { engine?.let { ready = it.downloaded() } } },
                    ) { code ->
                        onUpdate { if (choosing) it.copy(translateSource = code) else it.copy(translateTarget = code) }
                        picking = null
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    if (source.isNotBlank()) {
                        Text(source, color = style.action.copy(alpha = 0.6f), fontFamily = style.fontFamily, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    val shown = when {
                        busy && downloading != null ->
                            "Downloading the ${nameOf(downloading!!)} language pack (about 30 MB). This only happens once."
                        busy -> "Translating\u2026"
                        message != null -> message!!
                        output != null -> output!!
                        else -> "Type or select some text in the app, then tap Translate."
                    }
                    Text(
                        shown,
                        modifier = Modifier.padding(top = 8.dp).testTag("translate-output"),
                        color = style.action,
                        fontFamily = style.fontFamily,
                        fontSize = 17.sp,
                    )
                    if (output != null && !busy) {
                        Text(
                            if (replaceAllowed) "Insert adds it at the cursor. Replace swaps the selected or complete text."
                            else "Only Insert is available because the complete field could not be read.",
                            modifier = Modifier.padding(top = 10.dp),
                            color = style.action.copy(alpha = 0.55f),
                            fontFamily = style.fontFamily,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(style.rowHeight)) {
            val hasOutput = output != null && !busy
            BarKey("ABC", 1.0f, style, haptic, "key-abc") { controller.showLayer(Layer.Letters) }
            BarDivider(style)
            BarKey("Translate", 2.7f, style, haptic, "translate-run") { run() }
            BarDivider(style)
            BarKey("Insert", 1.9f, style, haptic, "translate-insert", enabled = hasOutput) {
                output?.let { if (!controller.insertTranslation(it)) { output = null; message = "Could not insert the translation. Translate the current text again." } }
            }
            BarDivider(style)
            BarKey("Replace", 2.3f, style, haptic, "translate-replace", enabled = hasOutput && replaceAllowed) {
                output?.let { if (!controller.replaceField(it)) { output = null; message = "Could not replace the text. Try selecting it and translating again." } }
            }
        }
    }
}

@Composable
private fun RowScope.LangChip(
    label: String,
    style: KeyboardStyle,
    haptic: () -> Unit,
    tag: String,
    weight: Float,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .weight(weight)
            .padding(horizontal = 4.dp, vertical = 5.dp)
            .fillMaxHeight()
            .then(if (outlined) Modifier.border(1.dp, style.input.copy(alpha = 0.55f), RoundedCornerShape(8.dp)) else Modifier)
            .testTag(tag)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { haptic(); onClick() },
        contentAlignment = Alignment.Center,
    ) { KeyLabel(label, style.input, style.actionLabelSize, style, weight = FontWeight.SemiBold) }
}

@Composable
private fun LanguageList(
    langs: List<Lang>,
    ready: Set<String>,
    style: KeyboardStyle,
    engine: TranslateEngine?,
    haptic: () -> Unit,
    modifier: Modifier = Modifier,
    onRemoved: () -> Unit = {},
    onPick: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    LazyColumn(modifier.fillMaxSize().testTag("language-list")) {
        items(langs, key = { it.code }) { lang ->
            val here = lang.code in ready
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    lang.name,
                    modifier = Modifier.weight(1f).clickable { haptic(); onPick(lang.code) }.padding(vertical = 12.dp),
                    color = style.action,
                    fontFamily = style.fontFamily,
                    fontSize = 16.sp,
                )
                Text(
                    if (here) "On phone" else "30 MB download",
                    color = style.action.copy(alpha = 0.6f),
                    fontFamily = style.fontFamily,
                    fontSize = 12.sp,
                )
                if (here && lang.code != "en") {
                    RowLink("Remove", style) { scope.launch { engine?.deletePack(lang.code); onRemoved() } }
                }
            }
        }
    }
}
