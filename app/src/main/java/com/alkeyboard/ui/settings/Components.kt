package com.alkeyboard.ui.settings

import androidx.compose.foundation.BorderStroke
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.math.cos
import kotlin.math.atan2
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.formatHexColor
import com.alkeyboard.data.parseHexColor

private val ControlShape = RoundedCornerShape(2.dp)

/** A small "?" that opens a plain-language explanation of one setting. */
@Composable
fun HelpDot(title: String, body: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(
        modifier
            .size(40.dp)
            .clickable(role = Role.Button, onClickLabel = "Explain $title") { open = true }
            .semantics { contentDescription = "What is $title?" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(20.dp).border(1.dp, Palette.Mist.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("?", style = MaterialTheme.typography.labelMedium, color = Palette.Mist) }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = Palette.Plate,
            shape = RoundedCornerShape(8.dp),
            title = { Text(title, style = MaterialTheme.typography.titleLarge, color = Palette.Paper) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.Mist) },
            confirmButton = { LinkButton("Got it", { open = false }) },
        )
    }
}

/** A setting's name with its optional "?" right after it. */
@Composable
fun TitleLine(
    title: String,
    help: String?,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f, fill = false), style = style, color = color)
        if (help != null) HelpDot(title, help)
    }
}

/** A titled group of controls. Groups are separated by space and a hairline, not by boxes. */
@Composable
fun Section(
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    help: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
        Spacer(Modifier.height(14.dp))
        TitleLine(title, help, MaterialTheme.typography.titleLarge, Palette.Paper)
        if (note != null) {
            Spacer(Modifier.height(6.dp))
            Text(note, style = MaterialTheme.typography.bodyMedium, color = Palette.Mist)
        }
        Spacer(Modifier.height(if (note != null) 16.dp else 8.dp))
        content()
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = ControlShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Palette.Brass,
            contentColor = Palette.Ink,
            disabledContainerColor = Palette.Rule,
            disabledContentColor = Palette.Mist,
        ),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = ControlShape,
        border = BorderStroke(1.dp, if (enabled) Palette.Mist.copy(alpha = 0.5f) else Palette.Rule),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Paper, disabledContentColor = Palette.Mist),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = Palette.Paper),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Label on the left, current value on the right in figures of equal width, slider underneath. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderRow(
    title: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 0,
    help: String? = null,
) {
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TitleLine(
                title,
                help,
                MaterialTheme.typography.bodyLarge,
                if (enabled) Palette.Paper else Palette.Mist,
                Modifier.weight(1f),
            )
            Text(
                valueText,
                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                color = Palette.Mist,
            )
        }
        val sliderState = remember(range, steps) { SliderState(value, steps, range) }
        LaunchedEffect(value) { if (sliderState.value != value) sliderState.value = value }
        Slider(
            state = sliderState,
            onValueChange = onValueChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = "$title, $valueText" },
            thumb = { KeyThumb(enabled) },
            track = { KeyTrack(it.value, range, enabled) },
        )
    }
}

/** The thumb is a narrow brass block, like a single sort of type. */
@Composable
private fun KeyThumb(enabled: Boolean) {
    val face = if (enabled) Palette.Brass else Palette.Rule
    Box(
        Modifier
            .size(width = 8.dp, height = 26.dp)
            .background(face, RoundedCornerShape(1.dp)),
    )
}

/** A thin bar of lead, filled with brass up to the current value. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyTrack(value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean) {
    val span = range.endInclusive - range.start
    val fraction = if (span <= 0f) 0f else ((value - range.start) / span).coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().height(26.dp)) {
        // The thumb's centre travels from half its width in, so the bar is inset the same amount.
        val inset = 4.dp.toPx()
        val left = inset
        val width = size.width - 2 * inset
        val mid = size.height / 2
        val bar = 4.dp.toPx()
        drawRect(Palette.Rule, Offset(left, mid - bar / 2), androidx.compose.ui.geometry.Size(width, bar))
        drawRect(
            if (enabled) Palette.Brass else Palette.Mist.copy(alpha = 0.4f),
            Offset(left, mid - bar / 2),
            androidx.compose.ui.geometry.Size(width * fraction, bar),
        )
    }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    help: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            TitleLine(title, help, MaterialTheme.typography.bodyLarge, Palette.Paper)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
            }
        }
        Spacer(Modifier.width(16.dp))
        SlugSwitch(checked)
    }
}

/** A square-cornered switch: an outlined channel and a block that slides from one end to the other. */
@Composable
private fun SlugSwitch(checked: Boolean) {
    val line = if (checked) Palette.Brass else Palette.Mist.copy(alpha = 0.6f)
    Box(
        Modifier
            .size(width = 52.dp, height = 28.dp)
            .border(1.5.dp, line, ControlShape)
            .background(if (checked) Palette.Brass.copy(alpha = 0.18f) else Color.Transparent, ControlShape)
            .padding(3.dp),
    ) {
        val bias by animateFloatAsState(if (checked) 1f else -1f, label = "switch")
        Box(
            Modifier
                .align(BiasAlignment(bias, 0f))
                .size(width = 20.dp, height = 20.dp)
                .background(if (checked) Palette.Brass else Palette.Mist, RoundedCornerShape(1.dp)),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().padding(top = 12.dp)) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size, ControlShape),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = Palette.Brass,
                    activeContentColor = Palette.Ink,
                    activeBorderColor = Palette.Brass,
                    inactiveContainerColor = Palette.Ink,
                    inactiveContentColor = Palette.Paper,
                    inactiveBorderColor = Palette.Rule,
                ),
                icon = {},
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(label, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/**
 * A color control: a swatch of the current color, an editable hex code, and a row of presets.
 * The hex field only applies a value once it parses, so half-typed codes never reach the keyboard.
 */
@Composable
fun ColorRow(
    title: String,
    description: String,
    color: Int,
    presets: List<Int>,
    onColor: (Int) -> Unit,
    modifier: Modifier = Modifier,
    help: String? = null,
) {
    var text by remember { mutableStateOf(formatHexColor(color)) }
    var wheelOpen by remember { mutableStateOf(false) }
    val valid = parseHexColor(text) != null
    LaunchedEffect(color) { if (parseHexColor(text) != color) text = formatHexColor(color) }

    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        TitleLine(title, help, MaterialTheme.typography.bodyLarge, Palette.Paper)
        Text(description, style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(Color(color), ControlShape)
                    .border(1.dp, Palette.Mist.copy(alpha = 0.5f), ControlShape),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.width(132.dp)) {
                BasicTextField(
                    value = text,
                    onValueChange = { raw ->
                        val cleaned = raw.take(9)
                        text = cleaned
                        parseHexColor(cleaned)?.let(onColor)
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = Franklin,
                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                        color = if (valid) Palette.Paper else Palette.Alert,
                        fontFeatureSettings = "tnum",
                    ),
                    cursorBrush = SolidColor(Palette.Brass),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(top = 10.dp)
                        .semantics { contentDescription = "$title hex code" },
                )
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (valid) Palette.Mist else Palette.Alert))
            }
            if (!valid) {
                Spacer(Modifier.width(12.dp))
                Text("Use 3, 6 or 8 hex digits", style = MaterialTheme.typography.bodySmall, color = Palette.Alert)
            }
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            presets.forEach { preset ->
                val selected = preset == color
                Box(
                    Modifier
                        .size(48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                        ) { onColor(preset) }
                        .semantics { contentDescription = "Use ${formatHexColor(preset)}" }
                        .padding(4.dp)
                        .background(Color(preset), ControlShape)
                        .border(
                            if (selected) 2.dp else 1.dp,
                            if (selected) Palette.Brass else Palette.Mist.copy(alpha = 0.4f),
                            ControlShape,
                        ),
                )
            }
            val custom = presets.none { it == color }
            Box(
                Modifier
                    .size(48.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { wheelOpen = true }
                    .semantics { contentDescription = "Pick a custom color on a color wheel" }
                    .padding(4.dp)
                    .background(Brush.sweepGradient(WheelColors), ControlShape)
                    .border(if (custom) 2.dp else 1.dp, if (custom) Palette.Brass else Palette.Mist.copy(alpha = 0.4f), ControlShape),
            )
        }
    }
    if (wheelOpen) ColorWheelDialog(color, onColor) { wheelOpen = false }
}

private val WheelColors = (0..12).map { Color.hsv(it * 30f % 360f, 1f, 1f) }

/** A hue and saturation wheel with a brightness slider. Changes apply as you drag, so the keyboard preview follows. */
@Composable
private fun ColorWheelDialog(initial: Int, onColor: (Int) -> Unit, onDismiss: () -> Unit) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    val alpha = remember { android.graphics.Color.alpha(initial) }
    fun push() = onColor(android.graphics.Color.HSVToColor(alpha, floatArrayOf(hue, sat, value)))
    fun pick(p: Offset, size: IntSize) {
        val dx = p.x - size.width / 2f
        val dy = p.y - size.height / 2f
        hue = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360.0) % 360.0).toFloat()
        sat = (hypot(dx, dy) / (size.width / 2f)).coerceIn(0f, 1f)
        push()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Plate,
        shape = RoundedCornerShape(8.dp),
        title = { Text("Custom color", style = MaterialTheme.typography.titleLarge, color = Palette.Paper) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(
                    Modifier
                        .size(240.dp)
                        .semantics { contentDescription = "Color wheel. Drag to choose a hue and how vivid it is." }
                        .pointerInput(Unit) { detectTapGestures { pick(it, size) } }
                        .pointerInput(Unit) { detectDragGestures(onDragStart = { pick(it, size) }) { change, _ -> pick(change.position, size) } },
                ) {
                    val r = size.minDimension / 2f
                    drawCircle(Brush.sweepGradient(WheelColors), r)
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = r), r)
                    drawCircle(Color.Black.copy(alpha = 1f - value), r)
                    val a = Math.toRadians(hue.toDouble())
                    val marker = Offset(center.x + (cos(a) * sat * r).toFloat(), center.y + (sin(a) * sat * r).toFloat())
                    drawCircle(Color.White, 10.dp.toPx(), marker, style = Stroke(2.dp.toPx()))
                    drawCircle(Color.Black, 12.dp.toPx(), marker, style = Stroke(1.dp.toPx()))
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Dark", style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
                    Slider(
                        value = value,
                        onValueChange = { value = it; push() },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = "Brightness" },
                        colors = SliderDefaults.colors(thumbColor = Palette.Brass, activeTrackColor = Palette.Brass, inactiveTrackColor = Palette.Rule),
                    )
                    Text("Bright", style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
                }
            }
        },
        confirmButton = { LinkButton("Done", onDismiss) },
    )
}

/** Draws print-style corner marks just outside its content, to frame the live keyboard and the crop area. */
fun Modifier.cropMarks(color: Color = Palette.Mist, length: Dp = 12.dp, gap: Dp = 6.dp): Modifier =
    drawBehind {
        val l = length.toPx()
        val g = gap.toPx()
        val w = 1.5.dp.toPx()
        val x0 = -g
        val y0 = -g
        val x1 = size.width + g
        val y1 = size.height + g
        fun line(a: Offset, b: Offset) = drawLine(color, a, b, w)
        line(Offset(x0, y0), Offset(x0 + l, y0)); line(Offset(x0, y0), Offset(x0, y0 + l))
        line(Offset(x1, y0), Offset(x1 - l, y0)); line(Offset(x1, y0), Offset(x1, y0 + l))
        line(Offset(x0, y1), Offset(x0 + l, y1)); line(Offset(x0, y1), Offset(x0, y1 - l))
        line(Offset(x1, y1), Offset(x1 - l, y1)); line(Offset(x1, y1), Offset(x1, y1 - l))
    }


/** A single-line text field drawn as plain text over a rule, matching the hex field. */
@Composable
fun UnderlineField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = Franklin,
                fontSize = MaterialTheme.typography.titleMedium.fontSize,
                color = if (error == null) Palette.Paper else Palette.Alert,
            ),
            cursorBrush = SolidColor(Palette.Brass),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(top = 10.dp)
                .semantics { contentDescription = label },
        )
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (error == null) Palette.Mist else Palette.Alert))
        if (error != null) {
            Text(error, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Alert)
        }
    }
}


/** A collapsible group. The header shows a one-line summary so closed groups still say what is set. */
@Composable
fun Disclosure(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    startOpen: Boolean = false,
    help: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                TitleLine(title, help, MaterialTheme.typography.bodyLarge, Palette.Paper)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
            }
            Canvas(Modifier.size(24.dp).rotate(turn)) {
                val w = 2.dp.toPx()
                val c = Palette.Mist
                drawLine(c, Offset(size.width * 0.25f, size.height * 0.4f), Offset(size.width * 0.5f, size.height * 0.65f), w, StrokeCap.Round)
                drawLine(c, Offset(size.width * 0.5f, size.height * 0.65f), Offset(size.width * 0.75f, size.height * 0.4f), w, StrokeCap.Round)
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), content = content)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    }
}

/** One-of-many choice shown as wrapping chips, for lists too long for a segmented row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipChoice(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .background(if (on) Palette.Brass.copy(alpha = 0.16f) else Color.Transparent, ControlShape)
                    .border(1.5.dp, if (on) Palette.Brass else Palette.Mist.copy(alpha = 0.4f), ControlShape)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(value) })
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.Paper else Palette.Mist)
            }
        }
    }
}
