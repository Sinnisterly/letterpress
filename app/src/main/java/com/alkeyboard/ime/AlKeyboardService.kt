package com.alkeyboard.ime

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodSubtype
import com.alkeyboard.data.TypingLanguage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.alkeyboard.data.BackgroundStore
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.settingsRepository
import com.alkeyboard.ui.fonts.FontStore
import com.alkeyboard.ui.keyboard.KeyboardExtras
import com.alkeyboard.ui.keyboard.KeyboardView
import com.alkeyboard.ui.settings.MainActivity
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The keyboard. An InputMethodService is not an Activity, so it has to supply the lifecycle,
 * view-model and saved-state owners that Compose looks for on the window.
 */
class AlKeyboardService : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var settings: StateFlow<KeyboardSettings>
    private lateinit var displaySettings: StateFlow<KeyboardSettings>
    private var learningSaveWarning = false
    private lateinit var fonts: FontStore
    private lateinit var backgrounds: BackgroundStore
    private var editorInfo: EditorInfo? = null
    private lateinit var repo: com.alkeyboard.data.SettingsRepository
    private val clipboard by lazy { ClipboardHistory(this) }
    private val translate = TranslateEngine()
    private var privateField = false
    private var inputViewActive = false
    private val wallpaperVisible = MutableStateFlow(false)

    /** True when the focused field is ordinary prose: not a password, email, address or number field. */
    private val proseField = MutableStateFlow(false)

    private val controller = KeyboardController(
        editor = InputConnectionEditor(
            connection = { currentInputConnection.takeIf { inputViewActive } },
            enterAction = { effectiveEnterAction(editorInfo) },
        ),
        engine = { WordEngines.ready(if (::settings.isInitialized) settings.value.typingLanguage else TypingLanguage.English) },
    )
    private val suggestionModel = SuggestionModel(controller, scope) {
        inputViewActive && settings.value.suggestions && proseField.value
    }
    private val swipeTyper = SwipeTyper(controller) { WordEngines.ready(settings.value.typingLanguage) }

    override fun onCreate() {
        super.onCreate()
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        fonts = FontStore(File(filesDir, "fonts"))
        backgrounds = BackgroundStore(filesDir)
        repo = settingsRepository()
        settings = repo.settings.stateIn(scope, SharingStarted.Eagerly, KeyboardSettings())
        displaySettings = settings.map { it.copy(learnedWords = emptyMap(), learnedSpanishWords = emptyMap()) }
            .stateIn(scope, SharingStarted.Eagerly, KeyboardSettings())
        WordEngines.start(this)
        clipboard.enabled = { settings.value.clipboardHistory }
        clipboard.recording = { !privateField }
        clipboard.start()
        controller.onTextChanged = suggestionModel::refresh
        controller.onLearn = { event ->
            scope.launch {
                try {
                    repo.recordLearning(event)
                    learningSaveWarning = false
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (!learningSaveWarning) {
                        learningSaveWarning = true
                        android.widget.Toast.makeText(this@AlKeyboardService, "Could not save writing preferences.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        scope.launch {
            var previousLanguage = TypingLanguage.English
            settings.collect {
                WordEngines.myWords = it.myWords
                WordEngines.start(this@AlKeyboardService, it.typingLanguage)
                val changedLanguage = it.typingLanguage != previousLanguage
                if (changedLanguage) {
                    swipeTyper.cancel()
                    WordEngines.clearLookupCaches()
                    previousLanguage = it.typingLanguage
                }
                clipboard.setRetention(it.clipboardExpiry.millis)
                if (!it.clipboardHistory) clipboard.clear()
                updatePolicy()
                if (changedLanguage) controller.languageChanged()
                suggestionModel.refresh()
            }
        }
    }

    @Suppress("DEPRECATION") // Still needed below API 35, where the system does not draw the bar for us.
    override fun onCreateInputView(): View {
        val win = window.window
        if (win != null) {
            WindowCompat.setDecorFitsSystemWindows(win, false)
            win.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) win.isNavigationBarContrastEnforced = false
            val decor = win.decorView
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }
        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AlKeyboardService)
            setViewTreeViewModelStoreOwner(this@AlKeyboardService)
            setViewTreeSavedStateRegistryOwner(this@AlKeyboardService)
            setContent { KeyboardRoot() }
        }
    }

    @Composable
    private fun KeyboardRoot() {
        val current by displaySettings.collectAsState()
        val family = remember(current.fontFile, current.fontRevision) { fonts.family(current.fontFile, current.fontRevision) }
        val width = resources.displayMetrics.widthPixels
        val background by produceState<ImageBitmap?>(null, current.backgroundFile) {
            value = current.backgroundFile?.let { backgrounds.load(it, width) }
        }
        val media = remember(current.backgroundFile) { backgrounds.media(current.backgroundFile) }
        val animationVisible by wallpaperVisible.collectAsState()
        val words by suggestionModel.items.collectAsState()
        val prose by proseField.collectAsState()
        KeyboardView(
            controller = controller,
            settings = if (prose) current else current.copy(suggestions = false),
            fontFamily = family,
            background = background,
            suggestions = words,
            suggestionIsCurrent = suggestionModel::canSelect,
            swipe = if (current.swipe && prose) swipeTyper else null,
            extras = extras,
            backgroundMedia = media,
            backgroundVisible = animationVisible,
        )
    }

    private val extras by lazy {
        KeyboardExtras(
            clipboard = clipboard,
            translate = translate,
            onUpdate = { change ->
                scope.launch {
                    try {
                        repo.update(change)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(this@AlKeyboardService, "Could not save this change.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSwitchKeyboard = {
                (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showInputMethodPicker()
            },
            onOpenSettings = {
                startActivity(
                    android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                requestHideSelf(0)
            },
        )
    }

    /** The keyboard is a full-width panel. Fullscreen "extract" mode would hide the app's own field. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    @Suppress("DEPRECATION")
    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        if (!::repo.isInitialized || newSubtype == null) return
        val tag = newSubtype.languageTag.ifBlank { newSubtype.locale.replace('_', '-') }
        val language = TypingLanguage.fromTag(tag.substringBefore('-'))
        scope.launch {
            try {
                repo.update { it.withTypingLanguage(language) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                android.widget.Toast.makeText(this@AlKeyboardService, "Could not change typing language.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        endEditorSession()
        editorInfo = info
        privateField = isPrivateField(info)
        if (privateField) clipboard.capture()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        inputViewActive = true
        wallpaperVisible.value = true
        editorInfo = info
        privateField = isPrivateField(info)
        proseField.value = isProseField(info) && !privateField &&
            ((info?.inputType ?: 0) and EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0)
        clipboard.capture()
        updatePolicy()
        val presentation = editorPresentation(info)
        controller.reset(presentation.homeLayer, presentation)
        suggestionModel.clear()
        suggestionModel.refresh()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        endEditorSession()
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (inputViewActive && (oldSelStart != newSelStart || oldSelEnd != newSelEnd)) {
            controller.selectionChanged()
        }
    }

    override fun onFinishInput() {
        endEditorSession()
        super.onFinishInput()
    }

    private fun endEditorSession() {
        inputViewActive = false
        wallpaperVisible.value = false
        proseField.value = false
        swipeTyper.cancel()
        suggestionModel.clear()
        WordEngines.clearLookupCaches()
        controller.reset()
    }

    override fun onDestroy() {
        // The base class hides the window here, which calls onFinishInputView, so it must run before DESTROYED is set.
        super.onDestroy()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        clipboard.stop()
        scope.cancel()
    }

    private fun isPrivateField(info: EditorInfo?): Boolean = isPasswordField(info) ||
        ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)

    private fun isPasswordField(info: EditorInfo?): Boolean {
        val type = info?.inputType ?: return false
        val cls = type and EditorInfo.TYPE_MASK_CLASS
        val variation = type and EditorInfo.TYPE_MASK_VARIATION
        return (cls == EditorInfo.TYPE_CLASS_TEXT &&
            (variation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (cls == EditorInfo.TYPE_CLASS_NUMBER && variation == EditorInfo.TYPE_NUMBER_VARIATION_PASSWORD)
    }

    private fun isProseField(info: EditorInfo?): Boolean {
        val type = info?.inputType ?: return false
        if ((type and EditorInfo.TYPE_MASK_CLASS) != EditorInfo.TYPE_CLASS_TEXT) return false
        return when (type and EditorInfo.TYPE_MASK_VARIATION) {
            EditorInfo.TYPE_TEXT_VARIATION_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            EditorInfo.TYPE_TEXT_VARIATION_URI,
            EditorInfo.TYPE_TEXT_VARIATION_FILTER,
            -> false

            else -> true
        }
    }

    /** Autocorrect needs a prose field that has not opted out of suggestions. Capitals follow the field's own request. */
    private fun updatePolicy() {
        val s = settings.value
        val type = editorInfo?.inputType ?: 0
        val prose = proseField.value
        val noSuggestions = type and EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        controller.policy = TypingPolicy(
            autocorrect = s.autocorrect && prose && !noSuggestions,
            autoCapitalize = s.autoCapitalize && prose && type and EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES != 0,
            capitalizeWords = s.autoCapitalize && prose && type and EditorInfo.TYPE_TEXT_FLAG_CAP_WORDS != 0,
            capitalizeCharacters = s.autoCapitalize && prose && type and EditorInfo.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0,
            doubleSpacePeriod = s.doubleSpacePeriod && prose,
            sensitive = privateField,
            correctionMode = s.correctionMode,
            language = s.typingLanguage,
            learningEpoch = s.learningEpoch.takeIf { s.learningEnabled && prose && !noSuggestions && !privateField && inputViewActive },
            learnedWords = if (s.learningEnabled && prose && !noSuggestions && !privateField) s.activeLearnedWords else emptyMap(),
        )
        controller.refreshAutoShift()
    }
}
