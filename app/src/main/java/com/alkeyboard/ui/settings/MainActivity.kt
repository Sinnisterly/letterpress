package com.alkeyboard.ui.settings

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.alkeyboard.data.KeyboardSettings
import com.alkeyboard.ui.fonts.DaFontBrowser
import kotlinx.coroutines.launch

private enum class Screen { Main, Browser, Privacy }

private val FontMimeTypes = arrayOf(
    "font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf",
    "application/vnd.ms-opentype", "application/zip", "application/octet-stream",
)

class MainActivity : ComponentActivity() {
    private val vm: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        lifecycleScope.launch {
            vm.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() }
        }
        setContent { AlTheme { AppRoot(vm) } }
    }

    override fun onStop() {
        vm.saveNow()
        super.onStop()
    }
}

@Composable
private fun AppRoot(vm: SettingsViewModel) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.Main) }
    var cropUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val settings by vm.settings.collectAsState()
    val downloading by vm.downloading.collectAsState()

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cropUri = uri
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = displayName(context, uri) ?: "font.ttf"
            vm.importFont(name) { context.contentResolver.openInputStream(uri) }
        }
    }

    val crop = cropUri
    when {
        crop != null -> {
            BackHandler { cropUri = null }
            val aspect = (context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density) /
                (settings ?: KeyboardSettings()).keyboardHeightDp()
            CropScreen(
                uri = crop,
                aspect = aspect,
                onCancel = { cropUri = null },
                onDone = { bitmap ->
                    vm.setBackground(bitmap)
                    cropUri = null
                },
            )
        }

        screen == Screen.Browser -> DaFontBrowser(
            downloading = downloading,
            onDownload = vm::downloadFont,
            onClose = { screen = Screen.Main },
        )

        screen == Screen.Privacy -> PrivacyScreen(onClose = { screen = Screen.Main })

        else -> SettingsScreen(
            vm = vm,
            onPickImage = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onBrowseFonts = { screen = Screen.Browser },
            onImportFont = { pickFont.launch(FontMimeTypes) },
            onPrivacy = { screen = Screen.Privacy },
        )
    }
}

private fun displayName(context: android.content.Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
