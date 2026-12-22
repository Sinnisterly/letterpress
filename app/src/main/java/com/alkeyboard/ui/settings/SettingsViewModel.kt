package com.alkeyboard.ui.settings

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alkeyboard.data.BackgroundStore
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.settingsRepository
import com.alkeyboard.ui.fonts.FontDownloader
import com.alkeyboard.ui.fonts.FontStore
import com.alkeyboard.ui.fonts.InstallResult
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val SaveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
private val SaveMutex = Mutex()

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.settingsRepository()
    val fonts = FontStore(File(app.filesDir, "fonts"))
    val backgrounds = BackgroundStore(app.filesDir)
    private val downloader = FontDownloader(fonts)

    private val live = MutableStateFlow<KeyboardSettings?>(null)

    /** What the screen shows. Changes apply here at once and reach the saved copy a moment later. Null for the first few milliseconds. */
    val settings: StateFlow<KeyboardSettings?> = live.asStateFlow()

    /** Changes made on screen that are not saved yet, in order. */
    private val pending = ArrayList<(KeyboardSettings) -> KeyboardSettings>()
    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            repo.settings.collect { saved -> if (pending.isEmpty()) live.value = saved }
        }
    }

    private val _installedFonts = MutableStateFlow(fonts.list())
    val installedFonts: StateFlow<List<String>> = _installedFonts.asStateFlow()

    private val _downloading = MutableStateFlow(false)
    val downloading: StateFlow<Boolean> = _downloading.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    /**
     * Applies a change to the screen right away. Saving waits until changes stop for a moment, so dragging a slider
     * costs one write instead of one per frame. The keyboard follows from the saved copy.
     */
    fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        val current = live.value ?: return
        pending += transform
        live.value = transform(current)
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            saveNow()
        }
    }

    /** Saves anything still waiting. Called when the screen goes away. */
    fun saveNow() {
        if (pending.isEmpty()) return
        val batch = pending.toList()
        pending.clear()
        // Not tied to this screen, so a change made just before closing still lands. One at a time, so an older batch cannot land after a newer one.
        SaveScope.launch {
            SaveMutex.withLock {
                try {
                    repo.update { saved -> batch.fold(saved) { acc, f -> f(acc) } }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _messages.tryEmit("Could not save settings. Please try again.")
                }
            }
        }
    }

    fun setBackground(bitmap: Bitmap) = queueBackgroundChange(bitmap, reset = false)

    fun clearBackground() = queueBackgroundChange(null, reset = false)

    /** Puts settings back to their defaults without removing installed fonts or saved words. */
    fun resetAll() = queueBackgroundChange(null, reset = true)

    private fun queueBackgroundChange(bitmap: Bitmap?, reset: Boolean) {
        saveNow()
        SaveScope.launch {
            SaveMutex.withLock {
                try {
                    val name = bitmap?.let { backgrounds.save(it) }
                    backgrounds.commitReplacement(name) { next ->
                        var previous: String? = null
                        repo.update { saved ->
                            previous = saved.backgroundFile
                            if (reset) saved.resetToDefaults() else saved.copy(backgroundFile = next)
                        }
                        previous
                    }
                    _messages.tryEmit(if (reset) "Settings reset" else if (name != null) "Background saved" else "Background removed")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _messages.tryEmit("Could not save the change. Your previous background is unchanged.")
                }
            }
        }
    }

    fun importFont(name: String, open: () -> InputStream?) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { open()?.use { fonts.install(name, it) } }.getOrNull()
            }
            handleInstall(result)
        }
    }

    fun downloadFont(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, cookies: String?) {
        viewModelScope.launch {
            _downloading.value = true
            val result = downloader.download(url, userAgent, contentDisposition, mimeType, cookies)
            _downloading.value = false
            result.fold(
                onSuccess = { handleInstall(it) },
                onFailure = { _messages.tryEmit(it.message ?: "The download failed.") },
            )
        }
    }

    private suspend fun handleInstall(result: InstallResult?) {
        _installedFonts.value = fonts.list()
        if (result == null || !result.ok) {
            _messages.tryEmit("No usable font found. Choose a .ttf or .otf file, or a zip that contains one.")
            return
        }
        val pick = result.installed.firstOrNull { it.contains("regular", ignoreCase = true) } ?: result.installed.first()
        update { it.copy(fontFile = pick) }
        _messages.tryEmit("Installed and selected ${FontStore.displayName(pick)}")
    }

    fun deleteFont(name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { fonts.delete(name) }
            _installedFonts.value = fonts.list()
            update { if (it.fontFile == name) it.copy(fontFile = null) else it }
        }
    }

    override fun onCleared() = saveNow()

    private companion object {
        const val SAVE_DELAY_MS = 200L
    }
}
