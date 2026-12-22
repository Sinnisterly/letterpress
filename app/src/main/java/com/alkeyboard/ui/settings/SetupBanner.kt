package com.alkeyboard.ui.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

enum class ImeStatus { NotEnabled, NotSelected, Ready }

fun imeStatus(context: Context): ImeStatus {
    val imm = context.getSystemService(InputMethodManager::class.java)
    val enabled = imm?.enabledInputMethodList?.any { it.packageName == context.packageName } == true
    if (!enabled) return ImeStatus.NotEnabled
    val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
    return if (current.startsWith(context.packageName + "/")) ImeStatus.Ready else ImeStatus.NotSelected
}

/**
 * Shown until the keyboard is both enabled and selected. Android does not let an app turn on a keyboard by itself,
 * so this walks through the two system screens and moves on as soon as each step is done.
 */
@Composable
fun SetupBanner(onPrivacy: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    var startedEnable by rememberSaveable { mutableStateOf(false) }
    var wasPending by remember { mutableStateOf(false) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val status = remember(tick) { imeStatus(context) }
    fun showPicker() { context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() }

    // The keyboard picker is a dialog, so no resume event fires when it closes. Look again every second until done.
    LaunchedEffect(status) {
        if (status == ImeStatus.Ready) return@LaunchedEffect
        wasPending = true
        while (true) { delay(1000); tick++ }
    }
    // Back from the keyboard list with Letterpress switched on: open the picker without making them hunt for it.
    LaunchedEffect(status) {
        if (status == ImeStatus.NotSelected && startedEnable) {
            startedEnable = false
            delay(400)
            showPicker()
        }
    }

    if (status == ImeStatus.Ready) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("● Ready to type", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Palette.Brass)
            LinkButton("Keyboard picker", { showPicker() })
        }
        if (wasPending) {
            var visible by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) { delay(4000); visible = false; wasPending = false }
            if (visible) {
                Text(
                    "Letterpress is your keyboard. Tap any text box to try it.",
                    Modifier.fillMaxWidth().background(Palette.Plate).padding(horizontal = 20.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Paper,
                )
            }
        }
        return
    }

    val notEnabled = status == ImeStatus.NotEnabled
    Column(Modifier.fillMaxWidth().background(Palette.Plate).padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (notEnabled) "Step 1 of 2: turn Letterpress on" else "Step 2 of 2: make it your keyboard",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = Palette.Paper,
            )
            HelpDot(
                "Setting up the keyboard",
                "Android keeps keyboards behind two safety steps because a keyboard sees what you type. " +
                    "An app cannot skip them, so Letterpress opens each screen for you. " +
                    "Android shows a standard warning when you turn on any keyboard, and it is explained on this screen before you see it. " +
                    "You can switch back to your old keyboard at any time.",
            )
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (notEnabled) "1. Enable keyboard" else "✓ Keyboard enabled", Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = Palette.Brass)
            Text("2. Select Letterpress", style = MaterialTheme.typography.labelMedium, color = if (notEnabled) Palette.Mist else Palette.Brass)
        }
        Text(
            if (notEnabled) {
                "Tap the button. Android opens its keyboard list. Switch Letterpress on, then tap OK on the warning."
            } else {
                "Almost done. Tap the button, then pick the entry that says Letterpress under its name. It may be listed as English (US)."
            },
            Modifier.padding(end = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Mist,
        )
        if (notEnabled) WarningPreview(onPrivacy)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            if (notEnabled) "Turn on Letterpress" else "Choose Letterpress",
            {
                if (notEnabled) {
                    startedEnable = true
                    context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    showPicker()
                }
            },
            Modifier.fillMaxWidth().padding(end = 8.dp),
        )
    }
}

/** Android's warning when enabling a keyboard sounds alarming, so say what it means before anyone sees it. */
@Composable
private fun WarningPreview(onPrivacy: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(top = 6.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Android will show two standard warnings first.", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Palette.Paper)
            LinkButton(if (open) "Hide" else "What they mean", { open = !open })
        }
        if (!open) return@Column
        Bullet("\u201CThis input method may be able to collect all the text you type.\u201D", 0)
        Bullet("Android shows this for every keyboard you add, including Samsung's, because any keyboard can see what you type.", 1)
        Bullet("It is a standard warning. It is not a finding about Letterpress.", 1)
        Bullet("Letterpress keeps what you type on your phone. It asks for internet access only to browse DaFont fonts and to download Translate language packs.", 1)
        Bullet("\u201CAfter a reboot, this app can\u2019t start until you unlock your phone.\u201D", 0)
        Bullet("After a restart, your phone uses its own keyboard until you unlock it.", 1)
        Bullet("Then Letterpress takes over.", 1)
        QuietButton("How Letterpress handles your typing", onPrivacy, Modifier.padding(top = 6.dp))
    }
}

/** One line of a two-level list: a solid dot for the message, a hollow dot for each point under it. */
@Composable
private fun Bullet(text: String, level: Int) {
    Row(Modifier.padding(start = if (level == 0) 0.dp else 20.dp), verticalAlignment = Alignment.Top) {
        Canvas(Modifier.padding(top = 8.dp, end = 10.dp).size(6.dp)) {
            if (level == 0) drawCircle(Palette.Brass) else drawCircle(Palette.Mist, style = Stroke(1.2.dp.toPx()))
        }
        Text(
            text,
            style = if (level == 0) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            color = if (level == 0) Palette.Paper else Palette.Mist,
        )
    }
}
