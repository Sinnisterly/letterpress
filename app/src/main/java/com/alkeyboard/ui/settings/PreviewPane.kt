package com.alkeyboard.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.alkeyboard.ime.practiceScore
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import com.alkeyboard.data.BackgroundStore
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.TypingLanguage
import com.alkeyboard.ime.ClipboardHistory
import com.alkeyboard.ime.EditorBridge
import com.alkeyboard.ime.TranslateEngine
import com.alkeyboard.ui.keyboard.KeyboardExtras
import com.alkeyboard.ime.KeyboardController
import com.alkeyboard.ime.SuggestionModel
import com.alkeyboard.ime.SwipeTyper
import com.alkeyboard.ime.TypingPolicy
import com.alkeyboard.ime.WordEngines
import com.alkeyboard.ui.fonts.FontStore
import com.alkeyboard.ui.keyboard.KeyboardView
import androidx.compose.ui.text.font.FontFamily

/** A tiny text buffer the preview keyboard types into, so the settings screen needs no real text field. */
class PreviewEditor : EditorBridge {
    var text by mutableStateOf("")
        private set
    var cursor by mutableIntStateOf(0)
        private set

    override fun commit(text: String) {
        this.text = this.text.substring(0, cursor) + text + this.text.substring(cursor)
        cursor += text.length
    }

    override fun deleteBackward() {
        if (cursor == 0) return
        val cut = if (cursor >= 2 && Character.isLowSurrogate(text[cursor - 1])) 2 else 1
        text = text.removeRange(cursor - cut, cursor)
        cursor -= cut
    }

    override fun deleteWordBackward() {
        var i = cursor
        while (i > 0 && text[i - 1].isWhitespace()) i--
        while (i > 0 && !text[i - 1].isWhitespace()) i--
        text = text.removeRange(i, cursor)
        cursor = i
    }

    override fun moveCursor(steps: Int) {
        cursor = (cursor + steps).coerceIn(0, text.length)
    }

    override fun enter() = Unit

    override fun textBeforeCursor(max: Int): String = text.substring((cursor - max).coerceAtLeast(0), cursor)
    override fun textAfterCursor(max: Int): String = text.substring(cursor, (cursor + max).coerceAtMost(text.length))

    override fun replaceBefore(count: Int, text: String) {
        val start = (cursor - count).coerceAtLeast(0)
        this.text = this.text.removeRange(start, cursor)
        cursor = start
        commit(text)
    }

    override fun fieldText(): String = text

    override fun replaceField(text: String) {
        this.text = text
        cursor = text.length
    }

    fun clear() {
        text = ""
        cursor = 0
    }
}

/** The live keyboard, pinned above the settings. It uses the same controller and drawing code as the real keyboard. */
@Composable
fun PreviewPane(
    settings: KeyboardSettings,
    fonts: FontStore,
    backgroundLoader: suspend (String, Int) -> ImageBitmap?,
    onUpdate: ((KeyboardSettings) -> KeyboardSettings) -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = true,
    backgroundStore: BackgroundStore? = null,
    practiceLabel: String = "Practice",
) {
    val editor = remember { PreviewEditor() }
    val context = LocalContext.current
    val typingLanguage by rememberUpdatedState(settings.typingLanguage)
    val controller = remember { KeyboardController(editor, engine = { WordEngines.ready(typingLanguage) }) }
    val scope = rememberCoroutineScope()
    val suggestionsEnabled by rememberUpdatedState(settings.suggestions)
    val suggestionModel = remember { SuggestionModel(controller, scope) { suggestionsEnabled } }
    LaunchedEffect(settings.suggestions) { suggestionModel.refresh() }
    val swipeTyper = remember { SwipeTyper(controller) { WordEngines.ready(typingLanguage) } }
    LaunchedEffect(settings.typingLanguage) {
        WordEngines.start(context, settings.typingLanguage)
        swipeTyper.cancel()
        controller.languageChanged()
        suggestionModel.clear()
        suggestionModel.refresh()
    }
    val clipboard = remember { ClipboardHistory(context) }
    val historyEnabled by rememberUpdatedState(settings.clipboardHistory)
    val translate = remember { TranslateEngine() }
    DisposableEffect(Unit) {
        clipboard.enabled = { historyEnabled }
        clipboard.recording = { true }
        clipboard.start()
        onDispose {
            clipboard.stop()
        }
    }
    LaunchedEffect(settings.clipboardHistory, settings.clipboardExpiry) {
        clipboard.setRetention(settings.clipboardExpiry.millis)
        if (settings.clipboardHistory) clipboard.capture() else clipboard.clear()
    }
    val extras = remember(onUpdate) { KeyboardExtras(clipboard, translate, onUpdate) }
    SideEffect {
        controller.policy = TypingPolicy(
            autocorrect = settings.autocorrect,
            correctionMode = settings.correctionMode,
            language = settings.typingLanguage,
            autoCapitalize = settings.autoCapitalize,
            doubleSpacePeriod = settings.doubleSpacePeriod,
        )
        controller.onTextChanged = suggestionModel::refresh
    }
    val words by suggestionModel.items.collectAsState()
    var showKeys by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var practicing by remember { mutableStateOf(false) }
    var practiceIndex by remember(settings.typingLanguage) { mutableIntStateOf(0) }
    var practiceResult by remember(settings.typingLanguage) { mutableStateOf<String?>(null) }
    val practicePhrases = if (settings.typingLanguage == TypingLanguage.Spanish) SpanishPracticePhrases else PracticePhrases
    fun resetPractice() {
        swipeTyper.cancel()
        editor.clear()
        controller.reset()
        suggestionModel.clear()
        practiceResult = null
    }
    val family: FontFamily = remember(settings.fontFile, settings.fontRevision) { fonts.family(settings.fontFile, settings.fontRevision) }
    val width = LocalWindowInfo.current.containerSize.width.coerceAtLeast(320)
    val background by produceState<ImageBitmap?>(null, settings.backgroundFile, width) {
        value = settings.backgroundFile?.let { backgroundLoader(it, width) }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = tapeText(editor),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .background(Palette.Plate, RoundedCornerShape(2.dp))
                    .border(1.dp, Palette.Rule, RoundedCornerShape(2.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.Paper,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
            Text(
                if (showKeys) "Collapse" else "Expand",
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { showKeys = !showKeys }
                    .padding(start = 16.dp)
                    .padding(vertical = 14.dp),
                style = MaterialTheme.typography.labelLarge,
                color = Palette.Mist,
            )
            Text(
                if (practicing) "Exit" else practiceLabel,
                modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) {
                    practicing = !practicing
                    if (practicing) showKeys = true
                    resetPractice()
                }.padding(start = 12.dp, top = 14.dp, bottom = 14.dp),
                style = MaterialTheme.typography.labelLarge,
                color = Palette.Mist,
            )
        }
        if (practicing) {
            val target = practicePhrases[practiceIndex]
            Text("Try typing or swiping this phrase:", style = MaterialTheme.typography.labelLarge, color = Palette.Mist)
            Text(target, style = MaterialTheme.typography.bodyLarge, color = Palette.Paper)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinkButton("Check", {
                    val result = practiceScore(target, editor.text)
                    practiceResult = "${result.errors} word errors out of ${result.expectedWords} words"
                })
                LinkButton("Next phrase", {
                    practiceIndex = (practiceIndex + 1) % practicePhrases.size
                    resetPractice()
                })
            }
            practiceResult?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = Palette.Brass) }
        }
        Spacer(Modifier.height(8.dp))
        if (showKeys) {
            Box(Modifier.fillMaxWidth()) {
                KeyboardView(
                    controller = controller,
                    settings = settings,
                    fontFamily = family,
                    background = background,
                    applyNavigationInsets = false,
                    suggestions = words,
                    suggestionIsCurrent = suggestionModel::canSelect,
                    swipe = if (settings.swipe) swipeTyper else null,
                    extras = extras,
                    backgroundMedia = remember(settings.backgroundFile) { backgroundStore?.media(settings.backgroundFile) },
                )
            }
        }
    }
}

private fun tapeText(editor: PreviewEditor): AnnotatedString = buildAnnotatedString {
    if (editor.text.isEmpty()) {
        withStyle(SpanStyle(color = Palette.Mist)) { append("Type on the keys below to see it here") }
    } else {
        append(editor.text.substring(0, editor.cursor))
        withStyle(SpanStyle(color = Palette.Brass)) { append("|") }
        append(editor.text.substring(editor.cursor))
    }
}



private val PracticePhrases = listOf(
    "Good morning, how are you?",
    "I want to go to the store.",
    "It's too late to go.",
    "See you tomorrow, my friend.",
    "Thank you for the help.",
    "I would love to try something different.",
    "The keyboard should feel fast and accurate.",
)


private val SpanishPracticePhrases = listOf(
    "Buenos días, ¿cómo estás?",
    "Muchas gracias por tu ayuda.",
    "Hasta mañana, nos vemos.",
    "Estoy bien, ¿y tú?",
    "Me gusta escribir en español.",
    "¿Dónde está mi teléfono?",
    "Feliz cumpleaños, mi amigo.",
)
