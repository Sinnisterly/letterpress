package com.alkeyboard.ui.keyboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.res.painterResource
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
import com.alkeyboard.R
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.ToolLabels
import com.alkeyboard.ime.ClipboardHistory
import com.alkeyboard.ime.EditAction
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.Lang
import com.alkeyboard.ime.Layer
import com.alkeyboard.ime.TranslateEngine
import com.alkeyboard.ime.TranslateResult
import com.alkeyboard.ime.TranslationPhase
import com.alkeyboard.ime.AUTO_LANGUAGE
import com.alkeyboard.ime.clipboardRows
import com.alkeyboard.ime.filterLanguages
import kotlinx.coroutines.CancellationException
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
    labelScale: Float = 1f,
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
    ) { KeyLabel(label, style.action.copy(alpha = if (enabled) 1f else 0.35f), style.actionLabelSize * labelScale, style, weight = FontWeight.Medium) }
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
    val empty = remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<String>()) }
    val recent by (clipboard?.items ?: empty).collectAsState()
    val pinned = settings.pinnedClips
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var confirmPins by remember { mutableStateOf(false) }
    var clipboardNotice by remember { mutableStateOf<String?>(null) }
    val hidden = controller.policy.sensitive
    LaunchedEffect(hidden) {
        if (hidden) { query = ""; searching = false; confirmPins = false; clipboardNotice = null }
        else clipboard?.capture()
    }
    val rows = remember(pinned, recent, settings.clipboardHistory, query) {
        clipboardRows(pinned, recent, settings.clipboardHistory, query)
    }
    Column(modifier.testTag("clipboard-panel").background(Scrim)) {
        if (!hidden && !confirmPins && !searching && (pinned.isNotEmpty() || settings.clipboardHistory)) {
            PanelSearchHeader(query, style, "clipboard", { searching = true }, { query = "" })
            clipboardNotice?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = style.action, fontSize = 12.sp) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                hidden -> Hint("The clipboard list is hidden in private fields.", style)
                confirmPins -> Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
                    Text("Remove all saved pins?", color = style.action, fontFamily = style.fontFamily, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Recent copies are not affected. This cannot be undone.", color = style.action, fontFamily = style.fontFamily, fontSize = 13.sp)
                    Row {
                        RowLink("Keep pins", style) { confirmPins = false }
                        RowLink("Remove pins", style, tag = "clipboard-confirm-clear-pins") {
                            if (!controller.policy.sensitive) onUpdate { it.copy(pinnedClips = emptyList()) }
                            clipboardNotice = null
                            confirmPins = false
                        }
                    }
                }
                searching -> PanelSearchEditor(query, style, "clipboard", { query = it }, { searching = false }, Modifier.fillMaxSize())
                !settings.clipboardHistory && pinned.isEmpty() ->
                    Hint("Clipboard history is off. Turn it on in Extras in Letterpress.", style)
                rows.isEmpty() -> Hint(if (query.isNotBlank()) "No matching clips." else "Text you copy shows up here. Pin a clip to keep it.", style)
                else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(rows, key = { (text, isPinned) -> "$isPinned:$text" }) { (text, isPinned) ->
                        Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .3f), RoundedCornerShape(8.dp))
                            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text, modifier = Modifier.weight(1f).clickable {
                                if (!controller.policy.sensitive) { haptic(); controller.typeLiteral(text) }
                            }.padding(horizontal = 12.dp, vertical = 10.dp),
                                color = style.action, fontFamily = style.fontFamily, fontSize = 15.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            RowLink(if (isPinned) "Unpin" else "Pin", style) {
                                if (!controller.policy.sensitive) {
                                    haptic()
                                    if (!isPinned && pinned.size >= KeyboardSettings.MAX_PINNED) {
                                        clipboardNotice = "Saved pins are full. Unpin one to add another."
                                    } else {
                                        clipboardNotice = null
                                        onUpdate { s -> s.copy(pinnedClips = if (isPinned) s.pinnedClips - text
                                            else if (s.pinnedClips.size >= KeyboardSettings.MAX_PINNED || text in s.pinnedClips) s.pinnedClips
                                            else listOf(text) + s.pinnedClips) }
                                    }
                                }
                            }
                            if (!isPinned) RowLink("Delete", style) { if (!controller.policy.sensitive) clipboard?.remove(text) }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(style.rowHeight)) {
            BarKey("ABC", 1.3f, style, haptic, "key-abc") { controller.showLayer(Layer.Letters) }
            BarDivider(style)
            BarKey("Clear recent", 2.7f, style, haptic, "clipboard-clear", enabled = !hidden && recent.isNotEmpty()) { clipboard?.clear() }
            BarDivider(style)
            BarKey("Clear pins", 2.4f, style, haptic, "clipboard-clear-pins", enabled = !hidden && pinned.isNotEmpty()) {
                searching = false
                confirmPins = true
            }
        }
    }
}

@Composable
private fun RowLink(label: String, style: KeyboardStyle, enabled: Boolean = true,
    description: String? = null, tag: String? = null, onClick: () -> Unit) {
    Box(Modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .semantics { if (description != null) contentDescription = description }
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, color = style.action.copy(alpha = if (enabled) 1f else .4f), fontFamily = style.fontFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
    var output by remember { mutableStateOf<TranslateResult.Done?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var phase by remember { mutableStateOf<TranslationPhase?>(null) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var installedOnly by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf<Set<String>?>(null) }
    var packError by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var generation by remember { mutableStateOf(0) }
    var replaceAllowed by remember { mutableStateOf(false) }
    val hidden = controller.policy.sensitive
    val langs = remember(engine) { engine?.languages().orEmpty() }

    fun nameOf(code: String) = if (code == AUTO_LANGUAGE) "Auto" else langs.firstOrNull { it.code == code }?.name ?: code

    suspend fun refresh() {
        val e = engine ?: return
        try {
            ready = e.downloaded()
            packError = null
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { ready = null; packError = "Couldn't check downloaded packs. Try Refresh." }
    }

    fun stop(showMessage: Boolean = true) {
        val downloading = phase is TranslationPhase.Downloading
        val removing = busy && picking != null && phase == null
        generation++
        controller.cancelTranslation()
        job?.cancel()
        job = null
        busy = false
        phase = null
        source = ""
        output = null
        replaceAllowed = false
        if (showMessage) message = when {
            downloading -> "Stopped waiting. A language pack download may finish in the background; refresh packs later."
            removing -> "Stopped waiting. The pack removal may finish in the background; refresh packs later."
            else -> "Translation stopped. Tap Translate to try again."
        }
    }

    LaunchedEffect(engine, hidden) { if (!hidden) refresh() }
    LaunchedEffect(settings.translateSource, settings.translateTarget, settings.translateWifiOnly, hidden) {
        stop(false)
        message = null
        if (hidden) { picking = null; searching = false; query = "" }
    }

    fun run() {
        val e = engine ?: return
        if (controller.policy.sensitive || busy) return
        stop(false)
        message = null
        picking = null
        searching = false
        source = controller.textToTranslate()
        val requestText = source
        if (requestText.isBlank()) { message = "Type or select some text first."; return }
        val request = generation
        busy = true
        phase = if (settings.translateSource == AUTO_LANGUAGE) TranslationPhase.Identifying else TranslationPhase.Translating
        job = scope.launch {
            try {
                when (val result = e.translate(requestText, settings.translateSource, settings.translateTarget, settings.translateWifiOnly) {
                    if (request == generation) phase = it
                }) {
                    is TranslateResult.Done -> if (request == generation) {
                        if (controller.canApplyTranslation()) {
                            output = result
                            replaceAllowed = controller.canApplyTranslation(replace = true)
                        } else {
                            source = ""
                            message = "The text changed. Translate again to use the current text."
                        }
                    }
                    is TranslateResult.Failed -> if (request == generation) message = result.reason
                }
                if (request == generation) refresh()
            } finally {
                if (request == generation) { busy = false; phase = null }
            }
        }
    }

    fun managePack(code: String, remove: Boolean) {
        val e = engine ?: return
        if (busy || controller.policy.sensitive) return
        stop(false)
        val request = generation
        busy = true
        phase = if (remove) null else TranslationPhase.Downloading(code)
        message = if (remove) "Removing ${nameOf(code)}…" else "Downloading ${nameOf(code)} (about 30 MB)…"
        job = scope.launch {
            try {
                if (remove) e.deletePack(code) else e.downloadPack(code, settings.translateWifiOnly)
                if (request == generation) message = if (remove) "Pack removed." else "Pack ready to use offline."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (request == generation) message = if (remove) "Couldn't remove the pack. Try again."
                    else if (settings.translateWifiOnly) "Couldn't download the pack. Connect to Wi-Fi, then retry."
                    else "Couldn't download the pack. Check your connection, then retry."
            } finally {
                if (request == generation) { busy = false; phase = null }
            }
            if (request == generation) refresh()
        }
    }

    fun openPicker(from: Boolean) {
        if (busy || hidden) return
        picking = if (picking == from) null else from
        searching = false
        query = ""
        installedOnly = false
    }

    Column(modifier.testTag("translate-panel").background(Scrim)) {
        if (!hidden && picking == null) {
            Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                LangChip("${nameOf(settings.translateSource)} ▾", style, haptic, "lang-from", 1f, outlined = true, enabled = !busy) { openPicker(true) }
                val swapSource = if (settings.translateSource == AUTO_LANGUAGE) output?.source else settings.translateSource
                LangChip("⇄", style, haptic, "lang-swap", .4f, enabled = !busy && swapSource != null) {
                    if (swapSource != null) onUpdate { it.copy(translateSource = it.translateTarget, translateTarget = swapSource) }
                }
                LangChip("${nameOf(settings.translateTarget)} ▾", style, haptic, "lang-to", 1f, outlined = true, enabled = !busy) { openPicker(false) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)) {
            val choosing = picking
            when {
                hidden -> Hint("Translation is unavailable in private fields.", style)
                choosing != null && searching -> PanelSearchEditor(query, style, "language", { query = it }, { searching = false }, Modifier.fillMaxSize())
                choosing != null -> Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (choosing) "Source" else "Target", Modifier.weight(1f), color = style.action,
                            fontFamily = style.fontFamily, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        RowLink(if (installedOnly) "All" else "On phone", style, !busy) { installedOnly = !installedOnly }
                        RowLink("Refresh", style, !busy) { scope.launch { refresh() } }
                        RowLink("Back", style, !busy) { picking = null; message = null }
                    }
                    if (message != null || packError != null) Text(message ?: packError.orEmpty(), color = style.action, fontSize = 12.sp, maxLines = 2)
                    PanelSearchHeader(query, style, "language", { if (!busy) searching = true }, { query = "" })
                    val filtered = remember(langs, query, settings.translateFavorites, ready, installedOnly) {
                        filterLanguages(langs.filter { !installedOnly || it.code in ready.orEmpty() }, query,
                            settings.translateFavorites, ready.orEmpty())
                    }
                    LanguageList(filtered, ready, settings.translateFavorites, choosing && query.isBlank() && !installedOnly, style,
                        busy, Modifier.weight(1f), onFavorite = { code ->
                            onUpdate { s -> s.copy(translateFavorites = if (code in s.translateFavorites) s.translateFavorites - code
                                else (listOf(code) + s.translateFavorites).take(12)) }
                        }, onPack = ::managePack) { code ->
                        stop(false)
                        message = null
                        onUpdate { if (choosing) it.copy(translateSource = code) else it.copy(translateTarget = code) }
                        picking = null
                    }
                }
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                    if (source.isNotBlank()) Text(source, color = style.action.copy(alpha = .7f), fontFamily = style.fontFamily,
                        fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val shown = when {
                        busy -> when (val current = phase) {
                            TranslationPhase.Identifying -> "Identifying language…"
                            is TranslationPhase.Downloading -> "Downloading ${nameOf(current.code)} (about 30 MB)…"
                            else -> "Translating…"
                        }
                        message != null -> message!!
                        output != null -> output!!.text
                        else -> "Type or select text, then tap Translate with Google. Text stays on your phone."
                    }
                    if (output != null && !busy) Text("${nameOf(output!!.source)} → ${nameOf(settings.translateTarget)}",
                        color = style.action.copy(alpha = .7f), fontFamily = style.fontFamily, fontSize = 12.sp)
                    if (output != null && !busy) {
                        Box(Modifier.padding(top = 5.dp).background(Color.White, RoundedCornerShape(4.dp)).padding(5.dp)) {
                            Image(
                                painter = painterResource(R.drawable.google_translate_attribution),
                                contentDescription = "Powered by Google Translate",
                                modifier = Modifier.widthIn(max = 176.dp).fillMaxWidth().aspectRatio(11f),
                            )
                        }
                    }
                    Text(shown, modifier = Modifier.padding(top = 5.dp).testTag("translate-output"), color = style.action,
                        fontFamily = style.fontFamily, fontSize = 16.sp)
                    if (output != null && !busy) {
                        Text("Review before inserting or replacing.",
                            Modifier.padding(top = 6.dp), color = style.action.copy(alpha = .7f), fontSize = 11.sp)
                        Text(if (replaceAllowed) "Insert adds after the selection or at the cursor. Replace uses the unchanged source."
                            else "Only Insert is available because the complete field could not be read.",
                            Modifier.padding(top = 4.dp), color = style.action.copy(alpha = .7f), fontSize = 11.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(style.rowHeight)) {
            val hasOutput = output != null && !busy && picking == null && !hidden
            BarKey("ABC", 1f, style, haptic, "key-abc") { stop(false); controller.showLayer(Layer.Letters) }
            BarDivider(style)
            if (busy) {
                BarKey("Stop", 2.7f, style, haptic, "translate-cancel") { stop() }
            } else {
                BarKey("Translate with Google", 3.1f, style, haptic, "translate-run",
                    enabled = !hidden && picking == null && engine != null, labelScale = .68f) { run() }
            }
            BarDivider(style)
            BarKey("Insert", 1.9f, style, haptic, "translate-insert", enabled = hasOutput) {
                output?.let {
                    val ok = controller.insertTranslation(it.text)
                    stop(false)
                    message = if (ok) "Translation inserted." else "Could not insert safely. Try moving the cursor or translating again."
                }
            }
            BarDivider(style)
            BarKey("Replace", 2.3f, style, haptic, "translate-replace", enabled = hasOutput && replaceAllowed) {
                output?.let {
                    val ok = controller.replaceField(it.text)
                    stop(false)
                    message = if (ok) "Text replaced." else "Could not replace safely. Select the text and translate again."
                }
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
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(Modifier.weight(weight).padding(horizontal = 3.dp, vertical = 4.dp).fillMaxHeight()
        .then(if (outlined) Modifier.border(1.dp, style.action.copy(alpha = .55f), RoundedCornerShape(8.dp)) else Modifier)
        .testTag(tag).semantics { contentDescription = label }.clickable(enabled = enabled, role = Role.Button) { haptic(); onClick() },
        contentAlignment = Alignment.Center) {
        Text(label, color = style.action.copy(alpha = if (enabled) 1f else .4f), fontSize = style.actionLabelSize,
            fontFamily = style.fontFamily, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LanguageList(
    langs: List<Lang>,
    ready: Set<String>?,
    favorites: List<String>,
    includeAuto: Boolean,
    style: KeyboardStyle,
    busy: Boolean,
    modifier: Modifier = Modifier,
    onFavorite: (String) -> Unit,
    onPack: (String, Boolean) -> Unit,
    onPick: (String) -> Unit,
) {
    LazyColumn(modifier.fillMaxSize().testTag("language-list")) {
        if (includeAuto) item {
            RowLink("Auto detect", style, !busy) { onPick(AUTO_LANGUAGE) }
        }
        if (langs.isEmpty() && !includeAuto) item {
            Text("No matching languages.", Modifier.padding(8.dp), color = style.action, fontSize = 14.sp)
        }
        items(langs, key = { it.code }) { lang ->
            val here = ready?.contains(lang.code)
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).background(Color.Black.copy(alpha = .2f), RoundedCornerShape(6.dp))) {
                Text(lang.name, Modifier.fillMaxWidth().testTag("language-${lang.code}").clickable(enabled = !busy, role = Role.Button) { onPick(lang.code) }
                    .padding(horizontal = 10.dp, vertical = 8.dp), color = style.action, fontFamily = style.fontFamily, fontSize = 15.sp)
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(when (here) { true -> "On phone"; false -> "About 30 MB"; null -> "Status unknown" },
                        Modifier.weight(1f), color = style.action.copy(alpha = .7f), fontSize = 11.sp)
                    RowLink(if (lang.code in favorites) "★" else "☆", style, !busy,
                        description = if (lang.code in favorites) "Remove ${lang.name} from favorites" else "Add ${lang.name} to favorites",
                        tag = "language-favorite-${lang.code}") { onFavorite(lang.code) }
                    if (lang.code != "en" && here != null) RowLink(if (here) "Remove" else "Download", style, !busy, tag = "language-pack-${lang.code}") { onPack(lang.code, here) }
                }
            }
        }
    }
}
