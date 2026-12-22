package com.alkeyboard.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val Points = listOf(
    "What you type" to "Letterpress does not keep raw typing histories or send what you type off the phone. Optional personal learning saves encrypted word preferences only when enabled. There are no accounts, ads or Letterpress analytics. Optional Translate uses the ML Kit diagnostics described below.",
    "What is saved" to "Your colors, sizes, key changes, background images and locally retained wallpaper sources, installed fonts, named themes and words you add to My words stay on this phone. Uninstalling removes these app files. Theme backups you explicitly export stay in the location you choose and include appearance, mappings, wallpaper and font, not clipboard items or personal writing data.",
    "Network use" to "Internet access is used by the DaFont browser, which loads dafont.com when opened, and the translation library for model downloads and SDK diagnostics. The text you type is not sent to a translation server.",
    "Writing help" to "Autocorrect, suggestions and swipe typing use bundled English and Spanish word and phrase data. Optional personal learning stores encrypted word preferences separately for each typing language, not sentences or swipe paths, on this phone. It is off by default, excludes private fields, and can be reset or turned off to erase learned preferences. The writing helpers are off in password, email and web address fields. No word you type is sent anywhere.",
    "Translate" to "Translate is optional and starts off. Google ML Kit translates and identifies languages on the phone. Auto detection is bundled; translation language packs are about 30 MB each and can be downloaded or removed from the Translate panel. No translated text or input is sent to Google according to its ML Kit terms. Google documents SDK diagnostics, including device and app details, per-installation identifiers, performance, input and output sizes, and identified or selected languages. The library may initialize independently of the Translate panel. The app does not keep translation text or search history. Translation can be less accurate between two non-English languages because ML Kit translates via English.",
    "Clipboard" to "Clipboard history starts off. If enabled, recent copies stay in memory for the selected expiry time (one hour by default), until history is cleared or the keyboard stops. Only manually pinned clips are saved, encrypted with a key held in the Android Keystore. The clipboard search is local and temporary. Clips marked sensitive and clipboard history in password or other private fields are skipped.",
    "Fonts" to "Fonts you download keep their own licenses. Many on DaFont are free for personal use only. The optional in-app browser visits DaFont, which receives normal web requests such as IP address, browser details and any site cookies. The site can load its own external resources. Do not enter private information into the font browser.",
    "Translation accuracy" to "Translations are provided by Google Translate. Google disclaims express and implied warranties for translation accuracy, reliability, merchantability, fitness for a particular purpose and noninfringement. Review translations before using them.",
)

@Composable
fun PrivacyScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var showLicense by remember { mutableStateOf(false) }
    val license by remember {
        mutableStateOf(
            runCatching {
                listOf("bodonimoda-OFL.txt", "librefranklin-OFL.txt", "SymSpell-wordlist-MIT.txt",
                    "English-typing-data.txt", "Spanish-typing-data.txt", "Spanish-frequency-CC-BY-SA-4.0.txt")
                    .joinToString("\n\n") { name ->
                        context.assets.open("licenses/$name").bufferedReader().use { it.readText() }
                    }
            }.getOrDefault(""),
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LinkButton("Back", onClose)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("About", style = MaterialTheme.typography.headlineSmall, color = Palette.Paper)
            Text("Credits", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
            Text("Made by Sinnisterly.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, color = Palette.Mist)
            LinkButton("github.com/Sinnisterly", {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Sinnisterly")))
            })
            Text("Transparency", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
            Text(
                "The full source code is public under the GNU General Public License v3, so anyone can read what Letterpress does. The only permission it asks for is internet access, and there are no Letterpress analytics, ads or accounts. Translate uses Google ML Kit diagnostics as described in Privacy. The repository explains how to check each claim on this page and how to build the app yourself.",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.Mist,
            )
            LinkButton("github.com/Sinnisterly/letterpress", {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Sinnisterly/letterpress")))
            })
            Text("Feedback", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
            Text(
                "Found a bug or have an idea? Open an issue on GitHub. Say which phone and Android version you use, and never paste anything private.",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.Mist,
            )
            LinkButton("Report a problem", {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Sinnisterly/letterpress/issues")))
            })
            Text("Support", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
            Text(
                "Letterpress is free. If you want to donate, you can here. It is super appreciated but not required.",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.Mist,
            )
            LinkButton("ko-fi.com/loathed", {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/loathed")))
            })
            Text("Privacy", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge, color = Palette.Paper)
            LinkButton("Privacy policy", {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Sinnisterly/letterpress/blob/main/docs/privacy.md")))
            })
            LinkButton("Google Translate", {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://translate.google.com/")))
            })
            LinkButton("Google translation terms and disclaimer", {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://docs.cloud.google.com/translate/attribution#disclaimer")))
            })
            Points.forEach { (title, body) ->
                Text(title, Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
                Text(body, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, color = Palette.Mist)
            }
            Text("Fonts and typing data", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium, color = Palette.Paper)
            Text(
                "Bodoni Moda and Libre Franklin use the SIL Open Font License 1.1. English word and phrase data comes from SymSpell (MIT). Spanish vocabulary is adapted from FrequencyWords by Hermit Dave, using OpenSubtitles 2018 (CC BY-SA 4.0). Spanish phrase rankings are a starter list.",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.Mist,
            )
            LinkButton(if (showLicense) "Hide license text" else "Show license text", { showLicense = !showLicense })
            if (showLicense) {
                Text(license, Modifier.padding(top = 8.dp, bottom = 24.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
            }
        }
    }
}
