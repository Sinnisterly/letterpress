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
    "What you type" to "Letterpress does not keep raw typing histories or send what you type off the phone. Optional personal learning saves encrypted word preferences only when enabled. There are no accounts, ads or analytics.",
    "What is saved" to "Your colors, sizes, key changes, background images and locally retained wallpaper sources, installed fonts, named themes and words you add to My words stay on this phone. Uninstalling removes these app files. Theme backups you explicitly export stay in the location you choose and include appearance, mappings, wallpaper and font, not clipboard items or personal writing data.",
    "Network use" to "The app asks for internet access for two reasons: the DaFont browser, which loads dafont.com when you open it, and the language packs for Translate. The keyboard itself never sends what you type anywhere.",
    "Writing help" to "Autocorrect, suggestions and swipe typing use bundled English and Spanish word and phrase data. Optional personal learning stores encrypted word preferences separately for each typing language, not sentences or swipe paths, on this phone. It is off by default, excludes private fields, and can be reset or turned off to erase learned preferences. The writing helpers are off in password, email and web address fields. No word you type is sent anywhere.",
    "Translate" to "Translate is optional and starts off. The text you translate is processed on the phone. The first time you pick a language, Letterpress downloads that language pack (about 30 MB) through Google's ML Kit library. As far as Google documents, ML Kit also sends Google performance and usage information, such as how long a translation took, plus basic device and app details. Google says this does not include the text you translate. We included it anyway because translating in place, without opening another app, saves a lot of steps, and ML Kit is the practical way to do that offline. Letterpress only calls ML Kit when you open the Translate panel. You can remove a language pack from the same panel.",
    "Clipboard" to "Clipboard history starts off. If you turn it on, recent copies stay in memory until you turn it off or the keyboard stops. Only clips you choose to pin are saved on the phone, encrypted with a key kept in the Android Keystore. Clips marked sensitive and clipboard history in password or other private fields are skipped.",
    "Fonts" to "Fonts you download keep their own licenses. Many on DaFont are free for personal use only.",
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
                "The full source code is public under the GNU General Public License v3, so anyone can read what Letterpress does. The only permission it asks for is internet access, and there are no analytics, ads or accounts. The repository explains how to check each claim on this page and how to build the app yourself.",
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
