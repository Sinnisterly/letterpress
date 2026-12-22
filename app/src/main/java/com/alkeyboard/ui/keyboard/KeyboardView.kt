package com.alkeyboard.ui.keyboard

import android.view.HapticFeedbackConstants
import androidx.core.graphics.scale
import androidx.core.graphics.get
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.alkeyboard.data.DefaultLayout
import com.alkeyboard.data.TypingLanguage
import com.alkeyboard.data.KeyMap
import com.alkeyboard.ime.uniqueLetterPositions
import com.alkeyboard.data.KeySpec
import androidx.compose.ui.graphics.asAndroidBitmap
import com.alkeyboard.data.EmojiTheme
import com.alkeyboard.data.HapticLevel
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.BackgroundMedia
import com.alkeyboard.data.cleanWord
import com.alkeyboard.data.OneHanded
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.Layer
import com.alkeyboard.ime.EditorPresentation
import com.alkeyboard.ime.FieldLayout
import com.alkeyboard.ime.HoldTrayPlacement
import com.alkeyboard.ime.KeyPreview
import androidx.compose.ui.layout.findRootCoordinates
import com.alkeyboard.ime.Pt
import com.alkeyboard.ime.ShiftState
import com.alkeyboard.ime.SwipeTyper
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SymbolRows = mapOf(
    Layer.Symbols1 to listOf("1234567890", "@#\$_&-+()/", "*\"':;!?"),
    Layer.Symbols2 to listOf("~`|•√π÷×<>", "£¢€¥^°={}\\", "%©®™✓[]"),
)

/** Everything a key needs to draw itself and report touches. */
private class KeyEnv(
    val controller: KeyboardController,
    val settings: KeyboardSettings,
    val style: KeyboardStyle,
    val haptic: () -> Unit,
    val scope: kotlinx.coroutines.CoroutineScope,
    val geometry: SwipeGeometry,
    val presentation: EditorPresentation,
    val swipe: SwipeTyper?,
    /** Long press on the space bar, as on Gboard and Samsung Keyboard: switch keyboard or language. */
    val onSwitch: (() -> Unit)?,
    val onChangeLanguage: (() -> Unit)?,
)

/** Key positions are indexed by stable layout IDs, not the characters a remap might replace. */
private class SwipeGeometry {
    private val positions = HashMap<String, Rect>()
    var revision = 0L
        private set
    var origin = Offset.Zero
        set(value) {
            if (field != value) revision++
            field = value
        }

    fun update(id: String, bounds: Rect) {
        if (positions.put(id, bounds) != bounds) revision++
    }

    fun letters(map: KeyMap): Map<Char, Rect> = uniqueLetterPositions(positions) { id ->
        DefaultLayout.byId[id]?.let(map::resolve)?.primary
    }
}

@Composable
fun KeyboardView(
    controller: KeyboardController,
    settings: KeyboardSettings,
    fontFamily: FontFamily,
    background: ImageBitmap?,
    modifier: Modifier = Modifier,
    suggestions: List<String> = emptyList(),
    suggestionIsCurrent: (String) -> Boolean = { true },
    applyNavigationInsets: Boolean = true,
    swipe: SwipeTyper? = null,
    extras: KeyboardExtras? = null,
    backgroundMedia: BackgroundMedia? = null,
    backgroundVisible: Boolean = true,
) {
    val state by controller.state.collectAsState()
    // Use the full display height; the IME window itself is only as tall as the keyboard.
    val displayHeight = LocalConfiguration.current.screenHeightDp
    val density = LocalDensity.current
    val rowScale = if (applyNavigationInsets) compactKeyboardScale(settings.heightScale, displayHeight, settings.keyboardHeightDp(), if (settings.numberRow) 5 else 4) else settings.heightScale
    val compact = rowScale < settings.heightScale
    val bottomPadding = if (compact) minOf(settings.bottomPaddingDp, 8) else settings.bottomPaddingDp
    val stripHeight = if (compact) minOf(settings.stripHeightDp, 34f) else settings.stripHeightDp
    val toolHeight = if (compact) 34f else KeyboardSettings.TOOL_ROW_DP
    val physicalLabelLimit = (56f * rowScale) / (24f * 1.2f + 11f * 1.25f * settings.subTextScale)
    val accessibilityFit = if (density.fontScale > 1f || compact) physicalLabelLimit / (settings.fontScale * density.fontScale) else 1f
    val labelScale = minOf(1f, rowScale / settings.heightScale, accessibilityFit)
    val sourceTones = remember(background, settings.adaptiveContrast) {
        if (settings.adaptiveContrast) backdropTones(background) else null
    }
    val tones = remember(sourceTones, settings.dim, settings.brightness, settings.contrast, settings.invert,
        settings.saturation, settings.hue, settings.sepia, settings.tintColor, settings.tintAmount, settings.bottomShade) {
        sourceTones?.let { (top, bottom) -> filteredTone(top, settings, false) to filteredTone(bottom, settings, true) }
    }
    val style = remember(settings, fontFamily, rowScale, labelScale, tones) {
        KeyboardStyle(settings, fontFamily, rowScale, labelScale,
            input = tones?.let { readableColor(Color(settings.inputColor), it.first) } ?: Color(settings.inputColor),
            action = tones?.let { readableColor(Color(settings.actionColor), it.second) } ?: Color(settings.actionColor))
    }
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val geometry = remember(state.layer, settings.typingLanguage) { SwipeGeometry() }
    val env = remember(controller, settings, style, view, scope, swipe, extras, geometry, state.presentation) {
        KeyEnv(
            controller, settings, style,
            haptic = {
                if (settings.haptics) view.performHapticFeedback(hapticConstant(settings.hapticLevel))
                if (settings.keySound) {
                    (view.context.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager)
                        ?.playSoundEffect(android.media.AudioManager.FX_KEYPRESS_STANDARD, settings.soundVolume)
                }
            },
            scope = scope,
            geometry = geometry,
            presentation = state.presentation,
            swipe = swipe,
            onSwitch = extras?.onSwitchKeyboard,
            onChangeLanguage = extras?.let { actions ->
                { actions.onUpdate { current ->
                    val next = if (current.typingLanguage == TypingLanguage.English) TypingLanguage.Spanish else TypingLanguage.English
                    current.withTypingLanguage(next)
                } }
            },
        )
    }

    var toolsOpen by remember { mutableStateOf(false) }
    // Holding a suggestion adds it to My words.
    val addWord: (String) -> Unit = { word ->
        if (suggestionIsCurrent(word) && !controller.policy.sensitive && cleanWord(word) != null && extras != null) {
            env.haptic()
            extras.onUpdate { it.withWord(word) }
        }
    }
    val panel = state.layer == Layer.Clipboard || state.layer == Layer.Translate
    // Panels take the room of the letter rows and the strip, so the keyboard does not jump when one opens.
    val stripRows = if (settings.combineStrips) (if (settings.hasStrip) stripHeight else 0f) else
        (if (settings.suggestions) stripHeight else 0f) + (if (settings.toolbar) toolHeight else 0f)
    val panelHeight = style.rowHeight * (if (settings.numberRow) 5 else 4) + stripRows.dp
    val handed = when (settings.oneHanded) {
        OneHanded.Off -> Alignment.TopStart
        OneHanded.Left -> Alignment.TopStart
        OneHanded.Right -> Alignment.TopEnd
    }
    val widthFraction = if (settings.oneHanded == OneHanded.Off) 1f else settings.oneHandWidth

    Box(modifier.fillMaxWidth().testTag("keyboard")) {
        KeyboardBackground(settings, background, Modifier.matchParentSize(), backgroundMedia, backgroundVisible)
        Column(
            Modifier
                .align(handed)
                .fillMaxWidth(widthFraction)
                .then(if (applyNavigationInsets) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier)
                .padding(bottom = bottomPadding.dp)
                .padding(start = 3.dp, end = 3.dp, top = 6.dp, bottom = 4.dp),
        ) {
            if (settings.hasStrip && !panel) {
                val tools = settings.toolbar
                val height = stripHeight.dp
                if (settings.combineStrips) {
                    val showTools = tools && (toolsOpen || !settings.suggestions)
                    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
                        if (tools && settings.suggestions) {
                            StripToggle(if (showTools) "Words" else "Tools", style, env.haptic) { toolsOpen = !showTools }
                        }
                        if (showTools) {
                            ToolRow(settings, style, controller, extras, env.haptic)
                        } else {
                            SuggestionStrip(suggestions, style, { word -> if (suggestionIsCurrent(word)) controller.applySuggestion(word) }, addWord, Modifier.weight(1f))
                        }
                    }
                } else {
                    if (tools) {
                        Row(Modifier.fillMaxWidth().height(toolHeight.dp), verticalAlignment = Alignment.CenterVertically) {
                            ToolRow(settings, style, controller, extras, env.haptic)
                        }
                    }
                    if (settings.suggestions) {
                        Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
                            SuggestionStrip(suggestions, style, { word -> if (suggestionIsCurrent(word)) controller.applySuggestion(word) }, addWord, Modifier.weight(1f))
                        }
                    }
                }
            }
            when (state.layer) {
                Layer.Letters -> LetterLayer(env, state.shift, state.preview)
                Layer.Symbols1, Layer.Symbols2 -> SymbolLayer(env, state.layer)
                Layer.Pad -> PadLayer(env)
                Layer.Emoji -> EmojiLayer(env, emojiDark(settings, background))
                Layer.Clipboard -> ClipboardPanel(
                    settings, style, controller, extras?.clipboard, extras?.onUpdate ?: {}, env.haptic,
                    Modifier.fillMaxWidth().height(panelHeight),
                )
                Layer.Translate -> TranslatePanel(
                    settings, style, controller, extras?.translate, extras?.onUpdate ?: {}, env.haptic,
                    Modifier.fillMaxWidth().height(panelHeight),
                )
            }
        }
    }
}

private fun hapticConstant(level: HapticLevel): Int = when (level) {
    HapticLevel.System -> HapticFeedbackConstants.KEYBOARD_TAP
    HapticLevel.Light -> HapticFeedbackConstants.CLOCK_TICK
    HapticLevel.Medium -> HapticFeedbackConstants.CONTEXT_CLICK
    HapticLevel.Strong -> HapticFeedbackConstants.LONG_PRESS
}

/** Pale at the top for the dark blue letters, deep slate at the bottom for the white action row. */
val DefaultBackdrop = Brush.verticalGradient(
    0f to Color(0xFFD9E3F0),
    0.55f to Color(0xFFA7B8CF),
    0.8f to Color(0xFF3C4C66),
    1f to Color(0xFF1F2A3D),
)

@Composable
private fun KeyRow(env: KeyEnv, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(env.style.rowHeight), content = content)
}

@Composable
private fun LetterLayer(env: KeyEnv, shift: ShiftState, preview: KeyPreview?) {
    SwipeLayer(env) { LetterRows(env, shift, preview) }
}

/**
 * Holds the letter rows. When swipe typing is on, a finger that starts on a letter and slides to another key
 * is taken over here: the keys under it are cancelled, a trail is drawn, and on release the path is decoded.
 */
@Composable
private fun SwipeLayer(env: KeyEnv, content: @Composable ColumnScope.() -> Unit) {
    var trail by remember { mutableStateOf<List<Pt>>(emptyList()) }
    val outer = env.style.action.copy(alpha = 0.65f)
    val inner = env.style.input
    Column(
        Modifier
            .onGloballyPositioned { env.geometry.origin = it.positionInRoot() }
            .then(if (env.swipe != null) Modifier.swipeGestures(env) { trail = it } else Modifier)
            .drawWithContent {
                drawContent()
                val pts = trail
                if (pts.size > 1) {
                    val path = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                    }
                    drawPath(path, outer, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, inner, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            },
        content = content,
    )
}

private fun Modifier.swipeGestures(env: KeyEnv, onTrail: (List<Pt>) -> Unit): Modifier = pointerInput(env) {
    val enter = 18.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val session = env.controller.editorSession
        val geometryRevision = env.geometry.revision
        val origin = env.geometry.origin
        val boxes = env.geometry.letters(env.settings.keyMap)
        fun keyAt(position: Offset): Char? = boxes.entries.firstOrNull { it.value.contains(position + origin) }?.key
        val startKey = keyAt(down.position) ?: return@awaitEachGesture
        val path = ArrayList<Pt>()
        fun append(point: Offset, time: Long) {
            if (path.size >= 256) {
                val last = path.last()
                val reduced = path.filterIndexed { index, _ -> index % 2 == 0 }
                path.clear()
                path.addAll(reduced)
                if (path.last() != last) path.add(last)
            }
            path.add(Pt(point.x, point.y, time))
        }
        append(down.position, down.uptimeMillis)
        var swiping = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (session != env.controller.editorSession || geometryRevision != env.geometry.revision ||
                    event.changes.any { it.id != down.id && it.pressed }) break
                if (!change.pressed) {
                    if (swiping) {
                        change.consume()
                        append(change.position, change.uptimeMillis)
                        finishSwipe(env, path, origin, boxes)
                    }
                    break
                }
                append(change.position, change.uptimeMillis)
                if (!swiping) {
                    val moved = (change.position - down.position).getDistance()
                    val left = keyAt(change.position) != startKey
                    if (env.controller.state.value.preview != null) break
                    if (moved > enter && left) swiping = true
                }
                if (swiping) {
                    change.consume()
                    onTrail(path.toList())
                }
            }
        } finally {
            onTrail(emptyList())
        }
    }
}

private fun finishSwipe(env: KeyEnv, path: List<Pt>, origin: Offset, boxes: Map<Char, Rect>) {
    val typer = env.swipe ?: return
    if (boxes.isEmpty()) return
    val centers = boxes.mapValues { Pt(it.value.center.x, it.value.center.y) }
    val keyWidth = boxes.values.map { it.width }.sorted()[boxes.size / 2]
    typer.finish(env.scope, path.map { Pt(it.x + origin.x, it.y + origin.y, it.timeMillis) }, centers, keyWidth)
}

@Composable
private fun ColumnScope.LetterRows(env: KeyEnv, shift: ShiftState, preview: KeyPreview?) {
    val map = env.settings.keyMap
    val spanish = env.settings.typingLanguage == TypingLanguage.Spanish
    val rows = (if (spanish) DefaultLayout.spanishRows else DefaultLayout.rows).map { row -> row.map(map::resolve) }
    if (env.settings.numberRow) {
        KeyRow(env) { "1234567890".forEach { SymbolKey(env, it.toString(), 1f) } }
    }
    KeyRow(env) { rows[0].forEach { LetterKey(env, it, 1f, shift, preview?.takeIf { held -> held.keyId == it.id }, bubbleAbove = false) } }
    KeyRow(env) {
        if (rows[1].size == 9) Spacer(Modifier.weight(0.5f))
        rows[1].forEach { LetterKey(env, it, 1f, shift, preview?.takeIf { held -> held.keyId == it.id }) }
        if (rows[1].size == 9) Spacer(Modifier.weight(0.5f))
    }
    KeyRow(env) {
        ShiftKey(env, shift, 1.5f)
        rows[2].forEach { LetterKey(env, it, 1f, shift, preview?.takeIf { held -> held.keyId == it.id }) }
        BackspaceKey(env, 1.5f)
    }
    BottomRow(
        env,
        leftLabel = "?123",
        onLeft = { env.controller.showLayer(Layer.Symbols1) },
        comma = {
            when (env.presentation.layout) {
                FieldLayout.Email -> SymbolKey(env, "@", 1f, env.style.action)
                FieldLayout.Url -> SymbolKey(env, "/", 1f, env.style.action)
                else -> LetterKey(env, map.resolve(if (spanish) DefaultLayout.spanishComma else DefaultLayout.comma), 1f, shift, preview?.takeIf { it.keyId == DefaultLayout.comma.id }, labelColor = env.style.action, reserveSecondary = spanish)
            }
        },
        period = { LetterKey(env, map.resolve(if (spanish) DefaultLayout.spanishPeriod else DefaultLayout.period), 1f, shift, preview?.takeIf { it.keyId == DefaultLayout.period.id }, labelColor = env.style.action, reserveSecondary = spanish) },
    )
}

@Composable
private fun SymbolLayer(env: KeyEnv, layer: Layer) {
    val rows = SymbolRows.getValue(layer)
    KeyRow(env) { rows[0].forEach { SymbolKey(env, it.toString(), 1f) } }
    KeyRow(env) { rows[1].forEach { SymbolKey(env, it.toString(), 1f) } }
    KeyRow(env) {
        TapKey(env, 1.5f, "key-page", onTap = env.controller::toggleSymbolPage) {
            KeyLabel(if (layer == Layer.Symbols1) "=\\<" else "?123", env.style.action, env.style.actionLabelSize, env.style)
        }
        rows[2].forEach { SymbolKey(env, it.toString(), 1f) }
        BackspaceKey(env, 1.5f)
    }
    BottomRow(
        env,
        leftLabel = "ABC",
        onLeft = { env.controller.showLayer(Layer.Letters) },
        comma = { SymbolKey(env, ",", 1f, env.style.action) },
        period = { SymbolKey(env, ".", 1f, env.style.action) },
    )
}

@Composable
private fun EmojiLayer(env: KeyEnv, dark: Boolean) {
    EmojiPanel(
        style = env.style,
        dark = dark,
        onEmoji = env.controller::typeLiteral,
        onBackToLetters = { env.controller.showLayer(Layer.Letters) },
        backspace = { BackspaceKey(env, 1.5f) },
        keyHaptic = env.haptic,
        modifier = Modifier.fillMaxWidth().height(env.style.rowHeight * 6),
        barHeight = env.style.rowHeight,
    )
}

@Composable
private fun BottomRow(
    env: KeyEnv,
    leftLabel: String,
    onLeft: () -> Unit,
    comma: @Composable RowScope.() -> Unit,
    period: @Composable RowScope.() -> Unit,
) {
    KeyRow(env) {
        TapKey(env, 1.5f, "key-layer", onTap = onLeft) {
            KeyLabel(leftLabel, env.style.action, env.style.actionLabelSize, env.style, weight = FontWeight.Medium)
        }
        if (env.presentation.layout == FieldLayout.Email || env.presentation.layout == FieldLayout.Url) {
            TapKey(env, 1f, "key-domain", onTap = { env.controller.typeLiteral(".com") }) {
                KeyLabel(".com", env.style.action, env.style.actionLabelSize * 0.8f, env.style)
            }
        } else {
            TapKey(env, 1f, "key-emoji", onTap = { env.controller.showLayer(Layer.Emoji) }, onHold = env.onChangeLanguage) {
                KeyIcon(KeyIcons.Emoji, env.style)
            }
        }
        comma()
        SpaceKey(env, 3.5f)
        period()
        EnterKey(env, 2f)
    }
}

@Composable
private fun PadLayer(env: KeyEnv) {
    val extra = env.presentation.layout.extraKeys
    @Composable
    fun RowScope.PadExtra(index: Int) {
        val text = extra.getOrNull(index)
        if (text == null) Spacer(Modifier.weight(1f)) else SymbolKey(env, text, 1f, env.style.action)
    }
    KeyRow(env) {
        "123".forEach { SymbolKey(env, it.toString(), 1f) }
        BackspaceKey(env, 1f)
    }
    KeyRow(env) {
        "456".forEach { SymbolKey(env, it.toString(), 1f) }
        PadExtra(0)
    }
    KeyRow(env) {
        "789".forEach { SymbolKey(env, it.toString(), 1f) }
        PadExtra(1)
    }
    KeyRow(env) {
        PadExtra(2)
        SymbolKey(env, "0", 1f)
        PadExtra(3)
        EnterKey(env, 1f)
    }
}

@Composable
private fun RowScope.EnterKey(env: KeyEnv, weight: Float) {
    TapKey(env, weight, "key-enter", onTap = env.controller::enter) {
        val action = env.presentation.enterLabel
        if (action == null) KeyIcon(KeyIcons.Enter, env.style, size = 28.dp)
        else KeyLabel(action, env.style.action, env.style.actionLabelSize, env.style, weight = FontWeight.Medium)
    }
}

private fun Modifier.keyChrome(env: KeyEnv): Modifier {
    val base = padding(2.dp)
    return if (env.settings.showKeyBackgrounds) {
        val shape = RoundedCornerShape(env.settings.keyRadiusDp.dp)
        base.background(Color.Black.copy(alpha = env.settings.keyFillAlpha), shape).border(1.dp, Color.White.copy(alpha = 0.28f), shape)
    } else {
        base
    }
}

/** A key that acts once, when the finger lifts. */
@Composable
private fun RowScope.TapKey(
    env: KeyEnv,
    weight: Float,
    tag: String,
    onTap: () -> Unit,
    onHold: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val session = remember { LongArray(1) }
    val holdJob = remember { arrayOfNulls<Job>(1) }
    val held = remember { BooleanArray(1) }
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = when (tag) {
                    "key-emoji" -> "Emoji"
                    "key-layer" -> "Change keyboard layer"
                    "key-page" -> "More symbols"
                    "key-shift" -> "Shift"
                    "key-enter" -> env.presentation.enterLabel ?: "Enter"
                    "key-domain" -> ".com"
                    else -> tag.removePrefix("key-sym-")
                }
                onClick { env.haptic(); onTap(); true }
                if (onHold != null) onLongClick(label = "Switch typing language") { env.haptic(); onHold(); true }
            }
            .keyGestures(pressedFeedback = env.settings.pressedFeedback,
                onPress = {
                    session[0] = env.controller.editorSession
                    held[0] = false
                    env.haptic()
                    if (onHold != null) holdJob[0] = env.scope.launch {
                        delay(SPACE_HOLD_MS)
                        if (session[0] == env.controller.editorSession) {
                            held[0] = true
                            onHold()
                        }
                    }
                },
                onRelease = { inside ->
                    holdJob[0]?.cancel()
                    if (inside && !held[0] && session[0] == env.controller.editorSession) onTap()
                },
                onCancel = { holdJob[0]?.cancel() },
            )
            .then(Modifier.keyChrome(env)),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun RowScope.SymbolKey(env: KeyEnv, text: String, weight: Float, color: Color = env.style.input) {
    TapKey(env, weight, "key-sym-$text", onTap = { env.controller.typeLiteral(text) }) {
        KeyLabel(text, color, env.style.primarySize, env.style)
    }
}

@Composable
private fun RowScope.ShiftKey(env: KeyEnv, shift: ShiftState, weight: Float) {
    TapKey(env, weight, "key-shift", onTap = env.controller::tapShift) {
        val icon = when (shift) {
            ShiftState.Off -> KeyIcons.ShiftOff
            ShiftState.Once -> KeyIcons.ShiftOnce
            ShiftState.Caps -> KeyIcons.ShiftCaps
        }
        KeyIcon(icon, env.style)
    }
}

@Composable
private fun RowScope.BackspaceKey(env: KeyEnv, weight: Float) {
    val job = remember { arrayOfNulls<Job>(1) }
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .testTag("key-backspace")
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Backspace"; onClick { env.haptic(); env.controller.backspace(); true } }
            .keyGestures(pressedFeedback = env.settings.pressedFeedback,
                onPress = {
                    env.haptic()
                    val session = env.controller.editorSession
                    env.controller.backspace()
                    job[0] = env.scope.launch { env.controller.repeatBackspace(session) }
                },
                onRelease = { job[0]?.cancel() },
                onCancel = { job[0]?.cancel() },
            )
            .then(Modifier.keyChrome(env)),
        contentAlignment = Alignment.Center,
    ) { KeyIcon(KeyIcons.Backspace, env.style) }
}

@Composable
private fun RowScope.SpaceKey(env: KeyEnv, weight: Float) {
    val stepPx = with(LocalDensity.current) { 24.dp.toPx() }
    val session = remember { LongArray(1) }
    val travel = remember { FloatArray(1) }
    val dragged = remember { BooleanArray(1) }
    val held = remember { BooleanArray(1) }
    val holdJob = remember { arrayOfNulls<Job>(1) }
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .testTag("key-space")
            .semantics(mergeDescendants = true) {
                role = Role.Button; contentDescription = "Space"
                onClick { env.haptic(); env.controller.space(); true }
                env.onSwitch?.let { switch -> onLongClick(label = "Switch keyboard") { switch(); true } }
            }
            .keyGestures(pressedFeedback = env.settings.pressedFeedback,
                onPress = {
                    env.haptic()
                    session[0] = env.controller.editorSession
                    travel[0] = 0f
                    dragged[0] = false
                    held[0] = false
                    holdJob[0] = env.scope.launch {
                        delay(SPACE_HOLD_MS)
                        if (session[0] == env.controller.editorSession && !dragged[0] && env.onSwitch != null) {
                            held[0] = true
                            env.onSwitch.invoke()
                        }
                    }
                },
                onDragX = { dx ->
                    if (session[0] == env.controller.editorSession) {
                        travel[0] += dx
                        val steps = (travel[0] / stepPx).toInt()
                        if (steps != 0) {
                            dragged[0] = true
                            holdJob[0]?.cancel()
                            travel[0] -= steps * stepPx
                            env.controller.dragCursor(steps)
                        }
                    }
                },
                onRelease = { inside ->
                    holdJob[0]?.cancel()
                    if (inside && session[0] == env.controller.editorSession && !dragged[0] && !held[0]) env.controller.space()
                },
                onCancel = { holdJob[0]?.cancel() },
            )
            .then(Modifier.keyChrome(env)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            // The language sits above "Space" the way a hold character sits above a letter.
            Box(Modifier.height(with(LocalDensity.current) { (env.style.spaceLabelSize.toPx() * 1.25f).toDp() })) {
                if (env.settings.spaceLabel.isNotBlank()) {
                    KeyLabel(env.settings.spaceLabel, env.style.action.copy(alpha = 0.75f), env.style.spaceLabelSize, env.style, weight = FontWeight.Light)
                }
            }
            KeyLabel("Space", env.style.action, env.style.actionLabelSize, env.style, weight = FontWeight.Medium)
        }
    }
}

private const val SPACE_HOLD_MS = 500L

@Composable
private fun RowScope.LetterKey(
    env: KeyEnv,
    spec: KeySpec,
    weight: Float,
    shift: ShiftState,
    preview: KeyPreview?,
    bubbleAbove: Boolean = true,
    labelColor: Color = env.style.input,
    reserveSecondary: Boolean = true,
) {
    val holdJob = remember { arrayOfNulls<Job>(1) }
    val session = remember { LongArray(1) }
    var keyBounds by remember { mutableStateOf(Rect.Zero) }
    var rootWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val choices = spec.holdChoices
    val tray = HoldTrayPlacement.create(keyBounds.left, keyBounds.right, rootWidth.toFloat(),
        choices.size, maxOf(keyBounds.width, with(density) { 36.dp.toPx() }))
    val dragThreshold = with(density) { 8.dp.toPx() }
    val slop = with(density) { 12.dp.toPx() }
    fun pick(position: Offset, down: Offset): Boolean {
        if (!env.controller.hasHold(spec.id) || choices.size < 2) return false
        if ((position - down).getDistance() < dragThreshold) return true
        val selected = tray.choiceAt(keyBounds.left + position.x)
        if (selected != null && position.y in -keyBounds.height * 1.5f..keyBounds.height + slop) {
            env.controller.selectHold(spec.id, selected)
            return true
        }
        return false
    }
    val style = env.style
    val label = if (shift != ShiftState.Off) spec.primary.uppercase(Locale.ROOT) else spec.primary
    val showSecondary = env.settings.showSecondary && choices.isNotEmpty()

    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .zIndex(if (preview != null) 1f else 0f)
            .testTag("key-${spec.id}")
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { env.haptic(); env.controller.typePrimary(spec.primary); true }
                choices.firstOrNull()?.let { choice -> onLongClick(label = "Insert $choice") { env.controller.typeLiteral(choice); true } }
                customActions = choices.drop(1).map { choice ->
                    CustomAccessibilityAction("Insert $choice") {
                        if (choice.any(Char::isLetter) && shift != ShiftState.Off) env.controller.typePrimary(choice)
                        else env.controller.typeLiteral(choice)
                        true
                    }
                }
            }
            .onGloballyPositioned { c ->
                keyBounds = c.boundsInRoot()
                rootWidth = c.findRootCoordinates().size.width
                env.geometry.update(spec.id, keyBounds)
            }
            .keyGestures(pressedFeedback = env.settings.pressedFeedback,
                onPress = {
                    env.haptic()
                    session[0] = env.controller.editorSession
                    holdJob[0] = env.scope.launch {
                        env.controller.beginHold(spec.id, choices, env.settings.holdDelayMs.toLong(), session[0])
                    }
                },
                onMove = { position, down ->
                    if (session[0] == env.controller.editorSession) pick(position, down)
                },
                onReleaseAt = { position, down, inside ->
                    holdJob[0]?.cancel()
                    if (session[0] == env.controller.editorSession) {
                        val held = env.controller.hasHold(spec.id)
                        val moved = (position - down).getDistance() >= dragThreshold
                        val allowed = if (held && choices.size > 1 && moved) pick(position, down) else inside
                        if (allowed) env.controller.endHold(spec.id, spec.primary) else env.controller.cancelHold(spec.id)
                    }
                },
                onCancel = {
                    holdJob[0]?.cancel()
                    env.controller.cancelHold(spec.id)
                },
            )
            .then(Modifier.keyChrome(env)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (env.settings.showSecondary && reserveSecondary) {
                // Thin, dimmer and shifted right of center, as on the reference keyboard.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .wrapContentWidth(BiasAlignment.Horizontal(0.4f))
                        .height(with(LocalDensity.current) { (style.secondarySize.toPx() * 1.25f).toDp() }),
                ) {
                    if (showSecondary) {
                        KeyLabel(choices.firstOrNull().orEmpty(), style.input.copy(alpha = 0.75f), style.secondarySize, style, weight = FontWeight.Light)
                    }
                }
            }
            KeyLabel(label, labelColor, style.primarySize, style, weight = FontWeight.Medium)
        }
        if (preview != null && choices.isNotEmpty()) {
            if (choices.size == 1) PreviewBubble(preview.text, env, keyBounds.width.toInt(), bubbleAbove)
            else HoldTray(choices, preview.text, tray, keyBounds.left, env, bubbleAbove, shift)
        }
    }
}

/** An overflow tray drawn in the same pointer session as the held key. */
@Composable
private fun HoldTray(
    choices: List<String>,
    selected: String,
    placement: HoldTrayPlacement,
    keyLeft: Float,
    env: KeyEnv,
    above: Boolean,
    shift: ShiftState,
) {
    val style = env.style
    val density = LocalDensity.current
    val fill = if (style.input.luminance() < 0.5f) Color(0xFFF4F7FB) else Color(0xFF111827)
    val shape = RoundedCornerShape(10.dp)
    val trayWidth = with(density) { placement.width.toDp() }
    Row(
        Modifier
            .layout { measurable, constraints ->
                val p = measurable.measure(Constraints())
                layout(constraints.maxWidth, 0) {
                    p.place((placement.left - keyLeft).toInt(), if (above) -p.height - 2.dp.roundToPx() else -4.dp.roundToPx())
                }
            }
            .width(trayWidth)
            .height(style.rowHeight)
            .shadow(6.dp, shape)
            .background(fill, shape)
            .testTag("preview-bubble"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        placement.order.forEach { index ->
            val text = choices[index]
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(if (text == selected) style.input.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(6.dp))
                    .testTag("hold-choice-$index"),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    if (index > 0 && shift != ShiftState.Off && text.any(Char::isLetter)) text.uppercase(Locale.ROOT) else text,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = style.fontFamily, fontSize = style.primarySize, fontWeight = FontWeight.Medium,
                        color = style.input,
                    ),
                )
            }
        }
    }
}

/** The enlarged hold character, shown above the key (or over it on the top row, where there is no room). */
@Composable
private fun PreviewBubble(text: String, env: KeyEnv, keyWidthPx: Int, above: Boolean) {
    val density = LocalDensity.current
    val style = env.style
    val bubbleWidth = with(density) { keyWidthPx.toDp() } + 10.dp
    val fill = if (style.input.luminance() < 0.5f) Color(0xFFF4F7FB) else Color(0xFF111827)
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .layout { measurable, constraints ->
                val p = measurable.measure(Constraints())
                layout(constraints.maxWidth, 0) {
                    val x = (constraints.maxWidth - p.width) / 2
                    val y = if (above) -p.height - 2.dp.roundToPx() else -4.dp.roundToPx()
                    p.place(x, y)
                }
            }
            .width(bubbleWidth)
            .height(style.rowHeight * 1.05f)
            .shadow(6.dp, shape)
            .background(fill, shape)
            .testTag("preview-bubble"),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text(
            text,
            style = androidx.compose.ui.text.TextStyle(
                fontFamily = style.fontFamily,
                fontSize = style.primarySize * 1.3f,
                fontWeight = FontWeight.Medium,
                color = style.input,
            ),
        )
    }
}

@Composable
private fun SuggestionStrip(
    suggestions: List<String>,
    style: KeyboardStyle,
    onPick: (String) -> Unit,
    onHold: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxHeight().testTag("suggestion-strip"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val slots = suggestions.take(3)
        repeat(3) { i ->
            val word = slots.getOrNull(i)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (word != null) {
                            Modifier.combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onLongClick = { onHold(word) },
                                onClick = { onPick(word) },
                            )
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (word != null) KeyLabel(word, style.action, style.actionLabelSize, style, weight = FontWeight.Medium)
            }
            if (i < 2) {
                Box(Modifier.width(1.dp).height(18.dp).background(style.action.copy(alpha = 0.3f)))
            }
        }
    }
}

/** Emoji glyphs are colorful, but the picker's tabs and headings need a theme that reads on the picture behind them. */
@Composable
private fun emojiDark(settings: KeyboardSettings, image: ImageBitmap?): Boolean {
    when (settings.emojiTheme) {
        EmojiTheme.Dark -> return true
        EmojiTheme.Light -> return false
        EmojiTheme.Auto -> Unit
    }
    return remember(image, settings.dim, settings.brightness, settings.contrast, settings.invert) {
        if (image == null) {
            true
        } else {
            var lum = averageLuminance(image)
            if (settings.invert) lum = 1f - lum
            lum = ((lum - 0.5f) * settings.contrast + 0.5f + settings.brightness) * (1f - settings.dim)
            lum < 0.5f
        }
    }
}

private fun averageLuminance(image: ImageBitmap): Float = try {
    val small = image.asAndroidBitmap().scale(16, 16, true)
    var sum = 0f
    for (y in 0 until 16) for (x in 0 until 16) sum += Color(small[x, y]).luminance()
    sum / 256f
} catch (_: Exception) {
    0.2f
}

/** A tiny sample per wallpaper, split into letters and bottom action areas. Never samples animated frames. */
private fun backdropTones(image: ImageBitmap?): Pair<Color, Color> {
    if (image == null) return Color(0xffb8c8df) to Color(0xff35455f)
    return try {
        val small = image.asAndroidBitmap().scale(16, 16, true)
        fun tone(start: Int, end: Int): Color {
            var r = 0f; var g = 0f; var b = 0f
            for (y in start until end) for (x in 0 until 16) {
                val c = Color(small[x, y]); r += c.red; g += c.green; b += c.blue
            }
            val count = ((end - start) * 16).toFloat()
            return Color(r / count, g / count, b / count)
        }
        tone(0, 12) to tone(12, 16)
    } catch (_: Exception) { Color.Gray to Color.DarkGray }
}

private fun filteredTone(color: Color, settings: KeyboardSettings, bottom: Boolean): Color {
    val matrix = backgroundMatrix(settings)
    val amount = (1f - settings.dim) * if (bottom) (1f - settings.bottomShade * .6f) else 1f
    fun component(index: Int, value: Float): Float {
        val c = matrix?.let { (it[index] * color.red + it[index + 1] * color.green + it[index + 2] * color.blue + it[index + 3] * color.alpha + it[index + 4] / 255f) } ?: value
        return (c.coerceIn(0f, 1f) * amount).coerceIn(0f, 1f)
    }
    return Color(component(0, color.red), component(5, color.green), component(10, color.blue))
}
