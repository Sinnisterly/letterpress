package com.alkeyboard.ui.settings

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alkeyboard.data.BackgroundStore
import com.alkeyboard.data.BackgroundCrop
import com.alkeyboard.data.ThemeProfileStore
import com.alkeyboard.data.SavedTheme
import com.alkeyboard.data.ThemeProfile
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.data.settingsRepository
import com.alkeyboard.ui.fonts.FontDownloader
import com.alkeyboard.ui.fonts.FontStore
import com.alkeyboard.ui.fonts.InstallResult
import java.io.File
import java.io.InputStream
import java.nio.file.Files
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
import kotlinx.coroutines.flow.first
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
    private val profileStore = ThemeProfileStore(File(app.filesDir, "themes"), backgrounds, fonts)
    private val _profiles = MutableStateFlow<List<SavedTheme>>(emptyList())
    internal val profiles = _profiles.asStateFlow()
    private val _profileBusy = MutableStateFlow(false)
    val profileBusy = _profileBusy.asStateFlow()
    data class PendingFontImport(val folder: File, val result: InstallResult, val conflicts: List<String>)
    private val _pendingFont = MutableStateFlow<PendingFontImport?>(null)
    val pendingFont = _pendingFont.asStateFlow()

    private val live = MutableStateFlow<KeyboardSettings?>(null)

    /** What the screen shows. Changes apply here at once and reach the saved copy a moment later. Null for the first few milliseconds. */
    val settings: StateFlow<KeyboardSettings?> = live.asStateFlow()

    /** Changes made on screen that are not saved yet, in order. */
    private val pending = ArrayList<(KeyboardSettings) -> KeyboardSettings>()
    private var saveJob: Job? = null

    init {
        viewModelScope.launch { _profiles.value = withContext(Dispatchers.IO) { profileStore.list() } }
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
        val next = transform(current)
        val empty = KeyboardSettings()
        val appearanceChanged = ThemeProfile("Current", current).applyTo(empty, current.backgroundFile, current.fontFile) !=
            ThemeProfile("Current", next).applyTo(empty, next.backgroundFile, next.fontFile)
        pending += { saved -> transform(saved).let { if (appearanceChanged) it.copy(activeProfile = null) else it } }
        live.value = if (appearanceChanged) next.copy(activeProfile = null) else next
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

    fun setBackground(bitmap: Bitmap, source: File? = null, crop: BackgroundCrop = BackgroundCrop.Full, animated: Boolean = false) =
        queueBackgroundChange(bitmap, reset = false, source = source, crop = crop, animated = animated)

    fun clearBackground() = queueBackgroundChange(null, reset = false)

    /** Puts settings back to their defaults without removing installed fonts or saved words. */
    fun resetAll() = queueBackgroundChange(null, reset = true)

    private fun queueBackgroundChange(bitmap: Bitmap?, reset: Boolean, source: File? = null, crop: BackgroundCrop = BackgroundCrop.Full, animated: Boolean = false) {
        saveNow()
        SaveScope.launch {
            SaveMutex.withLock {
                try {
                    val name = bitmap?.let { backgrounds.save(it, source, crop, animated) }
                    backgrounds.commitReplacement(name) { next ->
                        var previous: String? = null
                        repo.update { saved ->
                            previous = saved.backgroundFile
                            if (reset) saved.resetToDefaults() else saved.copy(backgroundFile = next, activeProfile = null)
                        }
                        previous
                    }
                    _messages.tryEmit(if (reset) "Settings reset" else if (name != null) "Background saved" else "Background removed")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _messages.tryEmit("Could not save the change. Your previous background is unchanged.")
                } finally {
                    source?.delete()
                }
            }
        }
    }

    private fun stageFonts(work: suspend (FontStore) -> InstallResult?) {
        if (_downloading.value || _pendingFont.value != null) { _messages.tryEmit("Finish the current font import first."); return }
        _downloading.value = true
        viewModelScope.launch {
            var dir: File? = null
            var retained = false
            try {
                val result = withContext(Dispatchers.IO) {
                    val folder = Files.createTempDirectory(getApplication<Application>().cacheDir.toPath(), "font-review-").toFile()
                    dir = folder
                    work(FontStore(folder))
                }
                val folder = dir
                if (result == null || !result.ok || folder == null) {
                    _messages.tryEmit("No usable font found. Choose a .ttf or .otf file, or a zip that contains one.")
                    return@launch
                }
                val conflicts = result.installed.filter { it in fonts.list() }
                val pending = PendingFontImport(folder, result, conflicts)
                if (conflicts.isNotEmpty()) { _pendingFont.value = pending; retained = true }
                else publishFonts(pending, replace = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _messages.tryEmit(e.message ?: "The font import failed.") }
            finally { if (!retained) dir?.deleteRecursively(); _downloading.value = false }
        }
    }

    fun importFont(name: String, open: () -> InputStream?) = stageFonts { store -> open()?.use { store.install(name, it) } }

    fun downloadFont(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?, cookies: String?) =
        stageFonts { store -> FontDownloader(store).download(url, userAgent, contentDisposition, mimeType, cookies).getOrThrow() }

    fun resolveFontImport(replace: Boolean) {
        val pending = _pendingFont.value ?: return
        _pendingFont.value = null
        if (!replace) { pending.folder.deleteRecursively(); return }
        _downloading.value = true
        viewModelScope.launch {
            try { publishFonts(pending, replace = true) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _messages.tryEmit(e.message ?: "Could not install the font.") }
            finally { pending.folder.deleteRecursively(); _downloading.value = false }
        }
    }

    private suspend fun publishFonts(pending: PendingFontImport, replace: Boolean) {
        val installed = withContext(Dispatchers.IO) {
            pending.result.installed.flatMap { name ->
                File(pending.folder, name).inputStream().use { fonts.install(name, it, replaceExisting = replace && name in pending.conflicts).installed }
            }
        }
        _installedFonts.value = fonts.list()
        if (installed.isEmpty()) { _messages.tryEmit("No fonts were changed."); return }
        val pick = installed.firstOrNull { it.contains("regular", ignoreCase = true) } ?: installed.first()
        update { it.copy(fontFile = pick, fontRevision = it.fontRevision + 1, activeProfile = null) }
        saveNow()
        _messages.tryEmit("Installed and selected ${FontStore.displayName(pick)}")
    }

    fun deleteFont(name: String) {
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) { fonts.delete(name) }
            _installedFonts.value = fonts.list()
            if (!removed) { _messages.tryEmit("Could not remove font."); return@launch }
            update { if (it.fontFile == name) it.copy(fontFile = null, fontRevision = it.fontRevision + 1, activeProfile = null) else it.copy(fontRevision = it.fontRevision + 1) }
            saveNow()
        }
    }

    private fun profileAction(work: suspend () -> Unit) {
        if (_profileBusy.value) return
        _profileBusy.value = true
        saveNow()
        SaveScope.launch {
            try { SaveMutex.withLock { work(); _profiles.value = profileStore.list() } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _messages.tryEmit(e.message ?: "Could not complete the theme operation.") }
            finally { _profileBusy.value = false }
        }
    }

    fun saveProfile(name: String) {
        if (live.value == null) return
        profileAction {
            val saved = profileStore.save(name, repo.settings.first())
            repo.update { it.copy(activeProfile = saved.name) }
            _messages.tryEmit("Saved ${saved.name}")
        }
    }

    fun applyProfile(id: String) = profileAction {
        val restored = profileStore.restore(id)
        try {
            backgrounds.commitReplacement(restored.background) { next ->
                var previous: String? = null
                repo.update { saved -> previous = saved.backgroundFile; restored.profile.applyTo(saved, next, restored.font) }
                previous
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (restored.createdFont) restored.font?.let(fonts::delete)
            throw e
        }
        _installedFonts.value = fonts.list()
        _messages.tryEmit("Applied ${restored.profile.name}")
    }

    fun deleteProfile(id: String) = profileAction {
        val name = profileStore.list().firstOrNull { it.id == id }?.name
        if (!profileStore.delete(id)) throw java.io.IOException("Could not delete profile.")
        repo.update { if (it.activeProfile == name) it.copy(activeProfile = null) else it }
        _messages.tryEmit("Profile removed")
    }

    fun importProfile(open: () -> InputStream?) = profileAction {
        val saved = profileStore.import(open)
        _messages.tryEmit("Imported ${saved.name}. Select it to apply.")
    }

    fun exportProfile(id: String, open: () -> java.io.OutputStream?) = profileAction {
        profileStore.export(id, open)
        _messages.tryEmit("Theme backup saved")
    }

    override fun onCleared() { _pendingFont.value?.folder?.deleteRecursively(); saveNow() }

    private companion object {
        const val SAVE_DELAY_MS = 200L
    }
}
