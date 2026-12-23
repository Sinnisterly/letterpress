# Letterpress

A free, open-source Android keyboard you can make your own. Put your favorite photo or GIF behind transparent keys, change the fonts and colors, and type with suggestions, swipe gestures and optional personal learning.

**[Download Letterpress for Android](https://github.com/Sinnisterly/letterpress/releases/latest)**

Android 10 or newer · ARM64 phones · Tested on a Galaxy S22 Ultra

<p align="center">
  <img src="screenshots/keyboard-preview.jpg" width="145" alt="Letterpress keyboard preview with a purple and teal background">
  <img src="screenshots/emoji.jpg" width="145" alt="The emoji panel over the same background">
</p>

Example screens from an earlier build. Background and text are samples; the current Studio settings layout is different.

<a name="install-it-on-a-phone-sideloading"></a>

## Install on your phone

1. Download the `.apk` from the [latest release](https://github.com/Sinnisterly/letterpress/releases/latest), not the source ZIP or checksum.
2. Tap the APK. If asked, allow installation from your browser or Files app, then tap **Install**.
3. Open Letterpress and follow its setup banner to enable and select the keyboard.

**Updating?** Install the new official APK over the existing app. If an update fails, do not uninstall first. Removing Letterpress deletes local settings and other saved data.

If your phone blocks installation for security reasons, leave protections on and [report the warning](https://github.com/Sinnisterly/letterpress/issues).

## Make it yours

- Photos, animated backgrounds, custom fonts, colors, key layouts and saved themes.
- English and Spanish typing, adjustable autocorrect, predictions, swiping and hold-to-insert characters.
- Clipboard tools, editing shortcuts and on-device translation after downloading language packs.

Typing assistance runs on your phone. Personal learning and clipboard history are optional. Google ML Kit may send documented diagnostics; see the [privacy policy](docs/privacy.md).

## More about Letterpress

<details>
<summary><b>All features, customization and screenshots</b></summary>

### What it does

- Borderless keys over a custom background, with a crop tool, dimming, blur, and picture effects such as vignette, grain, tint and pixelate
- English and Spanish layouts, dedicated number/PIN/phone/date keyboards, symbol layers, an emoji panel, and an optional number row
- Hold a key to type its default alternate, or slide across a tray of configurable alternate characters and accents; hold time is adjustable from 200 to 600 ms
- Shift with double tap for caps lock, backspace that speeds up from letters to words as you hold it, and a space bar you can drag to move the cursor
- Autocorrect with adjustable strength, context-aware suggestions, next-word predictions and swipe typing, all on the phone in English or Spanish
- Optional encrypted personal learning that can be reset or switched off at any time
- My words, a list of names and slang that autocorrect leaves alone and the suggestion bar offers. Add a word in the Typing editor, or press and hold it in the suggestion bar
- A toolbar above the suggestions with clipboard history, translate, select all, copy, cut and paste
- Custom fonts: import a `.ttf` or `.otf` file, or browse DaFont inside the app and install from there
- Text effects (shadow, outline, glow), key colors from a hex field, presets or a color wheel, and one-handed modes
- A settings app with a live keyboard preview, typing practice with sample phrases, section resets and a full reset

### Studio and themes

The Studio home shows your current theme and a live, collapsible keyboard preview. Open Appearance, Fonts, Key layout, Typing or Extras to edit the settings. Each editor has a section reset, and the practice keyboard is still available.

Choose an image, GIF or animated WebP from your phone, then drag or zoom it inside a frame the shape of the keyboard. Recrop the locally retained source without selecting it again. Dimming, blur, vignette, grain, tint and pixelate update the preview; adaptive contrast and pressed-key feedback are optional.

Animated images are limited to 8 MB, 1280 pixels per side and one megapixel. The first frame is retained as a still fallback. Playback stops when the keyboard is hidden, battery saver is on, animation is disabled, or blur/pixelation is active. Animation runs independently of typing and must still be checked on real devices for smoothness and battery impact.

<p align="center">
  <img src="screenshots/background-crop.jpg" width="145" alt="The crop screen with a frame the shape of the keyboard">
  <img src="screenshots/extras.jpg" width="145" alt="The older Extras screen with toolbar toggles">
</p>

Letter and key colors take a hex value, a preset or the color wheel. Fonts come from a `.ttf` or `.otf` file, or from DaFont through the browser built into the app. The tool bar above the suggestions can show icons, words or both, and you can fold it into the suggestion row if you want the space back. Narrow toolbars expose remaining actions in the overflow menu.

Save named theme profiles and export or import local `.zip` backups containing appearance and key mappings, the selected font and wallpaper source. These backups do not contain clipboard history, pinned clips, personal words, learned word preferences or translation settings. Importing a backup does not apply it until selected. Font replacement requires confirmation, and the font library supports searching and sorting.

<p align="center">
  <img src="screenshots/translate.jpg" width="145" alt="Translate example showing Hi translated to Hola">
</p>

### Which languages does it support?

English and Spanish typing packs are bundled and work without a network connection. Spanish has its own ñ key, punctuation, accents, vocabulary and a starter phrase model. Select the pack in Typing settings or hold the emoji key to switch. The regular spacebar hold still opens the system keyboard picker. Translate handles many other languages separately, with searchable language lists, favorites, manual or automatic source selection, explicit downloads and preview before inserting or replacing. Language packs are about 30 MB each. Stopping a request stops waiting; ML Kit does not expose cancellation of a model download already handed to its downloader. See [ML Kit translation](https://developers.google.com/ml-kit/language/translation) for the model and quality limitations, and [translation validation](docs/translation-validation.md) for the engine comparison and device checklist. Spanish spelling and swipe behavior should be tested with native speakers before claiming the same accuracy as English.

</details>

<details>
<summary><b>Installation help, updates and common questions</b></summary>

### Install and enable the keyboard

Letterpress is distributed through GitHub Releases, not Google Play. The phone may ask for permission to install apps from the browser or file manager. You can revoke that source permission afterward. Only install from the official release page or a build you made yourself. If [Play Protect](https://support.google.com/android/answer/2812853) or [Samsung Auto Blocker](https://www.samsung.com/us/support/answer/ANS10003636/) reports a security block, leave the protection in place and report the exact prompt to the maintainer.

Android does not let an app turn itself on as a keyboard. The setup banner explains the two steps: enable Letterpress in the keyboard list and select it as your default keyboard.

<p align="center"><img src="screenshots/setup.jpg" width="240" alt="The setup banner explaining Android's keyboard messages"></p>

Android may show standard messages when you enable a keyboard: a keyboard can access what you type, and it may not be available until you unlock the phone after reboot. Read the messages before accepting.

### Updates and signing

Install official updates over the existing official version. Android requires the same app ID, a compatible signing certificate and an accepted version code. If the installer refuses an update, keep the existing copy installed, check its version and download source, and report the exact error.

A self-built or debug APK signed with a different key cannot update an official install in place. Before deliberately switching between incompatible builds, export any themes you want to keep. Uninstalling erases all app-local data; theme backups do not preserve clipboard pins, personal words, learned preferences or translation settings.

An unsigned APK cannot be installed. Debug builds are signed automatically with the Android debug key for local development. The official GitHub releases use a release signing key. See [Android's update rules](https://developer.android.com/google/play/app-updates) and the [release guide](docs/release.md).

For local development over USB or Wi-Fi debugging, you can install a compatible debug APK with:

```sh
adb install -r app-debug.apk
```

### Does it work on phones that are not Samsung?

It does not use Samsung-specific software. It requires Android 10 or newer and an ARM64 device. The Galaxy S22 Ultra is the phone tested so far; other phones are untested.

### How do I switch back to my old keyboard?

Tap the keyboard switch button, or the keyboard icon in Android's navigation bar while typing. You can also choose a default in your phone's settings. On Samsung phones that is under General management, then Keyboard list and default keyboard.

</details>

<details>
<summary><b>Privacy, permissions and how to check the source</b></summary>

The source is public so you do not have to take the privacy claims on trust. Here is where to look.

- Permissions are in `app/src/main/AndroidManifest.xml`. The app declares `INTERNET` for the DaFont browser and Translate language packs; ML Kit also uses network access for its documented diagnostics.
- Backups are off (`allowBackup="false"`) and the extraction rules exclude everything.
- Raw typing history, translation text and search queries are not logged, stored or sent by Letterpress. My words and opt-in encrypted writing preferences remain on the phone.
- The dependency list is in `gradle/libs.versions.toml`. Apart from ML Kit (next point), there is no analytics, advertising or crash reporting library.
- Translate is optional and off by default. It uses Google's ML Kit, which runs the translation on the phone. Source language detection is bundled and runs on the phone. Uncertain detections require manual selection. Google documents diagnostic data, including device and app details, performance, and configured or detected languages, but not the input or translation output. See [ML Kit privacy](https://developers.google.com/ml-kit/terms) and [data disclosures](https://developers.google.com/ml-kit/android-data-disclosure).
- DaFont browser navigation is restricted to HTTPS DaFont hosts and the font downloader validates its destination. The website itself may load external resources and use cookies.
- Clipboard history is off by default for new installations. Turn it on in Extras to keep recent copies in memory for 15 minutes, one hour (default), or 24 hours. Search locally, clear recent copies, or confirm removal of saved pins. Turning history off clears recent copies. Pinned clips are encrypted with a key held in the Android Keystore before they are saved. Sensitive clips are skipped, and the clipboard list and Translate are hidden or disabled in password and other private fields.
- Autocorrect, suggestions and swipe use bundled English and Spanish word and phrase data in `app/src/main/assets`. Optional personal learning is off by default, stores bounded encrypted word preferences separately per language (not raw text or swipe paths), excludes private fields, and is erased when reset or switched off. Typing assistance processes your text on the phone.

If you find a claim here that the code does not support, please open an issue.

See the [Letterpress privacy policy](docs/privacy.md). The About screen in the app also describes these practices, with links to this repository and the license texts. Translation is powered by [Google Translate](https://translate.google.com/) through its on-device library. See [Google’s translation attribution guidance](https://cloud.google.com/translate/attribution) and [badge provenance](docs/google-translate-attribution.md).

<p align="center"><img src="screenshots/about.jpg" width="260" alt="The About screen showing credits, the Transparency section and the Support section"></p>

</details>

<details>
<summary><b>Build, test and release the app</b></summary>

Letterpress is built with Kotlin and Jetpack Compose.

You need:

- JDK 21 (the version used by CI).
- The Android SDK, platform 37.1 and Build Tools 36.0.0. Android Studio offers to install what is missing, and Gradle names anything it cannot find.
- The Gradle wrapper downloads Gradle itself. Release verification also requires Python 3.10 or newer.

Clone the repository, then from its folder:

```
./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat` in place of `./gradlew`. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug builds are signed with the standard Android debug key, so they install without any setup.

For an on-device typing check, open the settings preview and tap **Practice**. Use the supplied phrases with taps and swipes, choose alternatives when needed, and tap Check to count word errors. The practice text stays in the preview and does not train personal learning. Also try the real keyboard in a regular text field with your normal background and text effects enabled; the JVM timing tests cannot measure phone input latency or battery use.

Other useful tasks:

```
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleRelease
```

The release build uses R8 to shrink and obfuscate the code, and targets arm64 phones. Its size depends mostly on the bundled ML Kit native libraries. Release tasks require signing credentials rather than silently producing an unsigned build. Debug builds don't need a release key.

### Signing and releasing

The version is defined in `version.properties`. Keep the existing key that signed v1.0.0 if you want an in-place update. Set an ignored `keystore.properties` or the four release signing environment variables.

See the [release guide](docs/release.md) for Windows/Linux commands, signer and package verification, SHA-256 checksums, signed APKs, Android App Bundles and optional manual GitHub Actions builds. For a separate R8 smoke test, a release build can use `-PidSuffix=.r8check` with a test key, but must never be distributed as the real app. The [Play Console checklist](docs/play-store.md) and [device validation checklist](docs/device-validation.md) cover the remaining release steps.

</details>

<details>
<summary><b>Project layout and contributing</b></summary>

### Project layout

```
app/src/main/java/com/alkeyboard/
  data/       settings, saved key layout, background image storage, clip encryption
  ime/        the keyboard service, the input controller, word engine, swipe decoder, translate, clipboard
  ui/keyboard/ the keyboard drawing code, effects, tool panels, emoji panel
  ui/settings/ the settings app: tabs, live preview, setup banner, crop screen, About
  ui/fonts/   font import, the DaFont browser and the font downloader
app/src/test/ unit and UI tests (JUnit 4, Robolectric, Compose UI test)
```

The keyboard logic is a plain Kotlin class (`KeyboardController`) that talks to an `EditorBridge`. The real keyboard and the settings preview use the same controller and drawing code, and the tests drive it with a fake text field.

### Contributing

Bug reports, ideas and pull requests are welcome.

1. Open an issue first for anything larger than a small fix, so we can agree on the approach.
2. Fork the repository and make a branch.
3. Keep the change small and focused. Match the style of the surrounding code.
4. Add or update a test when you change behavior. Run `./gradlew :app:testDebugUnitTest :app:lintDebug` and make sure both pass.
5. Open a pull request that says what changed and why. If it changes how the keyboard looks, include a screenshot.

Some rules that protect the people who use the app:

- No analytics, tracking, advertising or crash reporting. Do not store raw typing histories or swipe paths, log typed text, or send anything typed off the device. Optional personal learning must remain off by default, limited to encrypted word preferences and excluded from private fields.
- New permissions need a strong reason, and the README and the About screen must be updated at the same time.
- Keep user-facing text in plain American English.

Unit tests run under Robolectric on API 36. The Android Keystore does not exist there, so tests that touch encryption pass in their own key (see `testClipCipher()` in the test sources).

</details>

<details>
<summary><b>License and credits</b></summary>

### License

Letterpress is free software under the GNU General Public License, version 3. The full text is in the `LICENSE` file. You can use, change and share it, as long as anything you distribute stays under the same license and comes with its source.

Some parts keep their own licenses. The fonts and the word list are listed under Credits. Google's ML Kit, which Translate uses, is a separate library under Google's terms and is not covered by the GPL.

Google's attribution graphic also remains subject to [Google's branding terms](docs/google-translate-attribution.md).

### Credits

Made by Sinnisterly (https://github.com/Sinnisterly).

- The interface uses Bodoni Moda and Libre Franklin under the SIL Open Font License 1.1.
- The word and phrase lists are derived from SymSpell English frequency data (MIT license). The original list is retained; the supplemental datasets and their pinned source revision are documented in `app/src/main/assets/licenses/English-typing-data.txt` alongside the license.
- Spanish vocabulary is adapted from [FrequencyWords](https://github.com/hermitdave/FrequencyWords) by Hermit Dave (OpenSubtitles 2018, CC BY-SA 4.0). The pinned source, changes and license are in `app/src/main/assets/licenses/Spanish-typing-data.txt`. Spanish phrase rankings are a small starter list.
- Translation uses Google's ML Kit.
- Fonts downloaded from DaFont keep their own licenses, and many are free for personal use only.

</details>

[Report a bug or suggest a feature](https://github.com/Sinnisterly/letterpress/issues) · [Support the project](https://ko-fi.com/loathed) · [Changelog](CHANGELOG.md) · [License](LICENSE)
