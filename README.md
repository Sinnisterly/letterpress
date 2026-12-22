# Letterpress

Letterpress is an Android keyboard with transparent keys that sit over a background image you choose. Each key has a large letter and a small secondary character above it. Press and hold a key to type the small one.

It is built with Kotlin and Jetpack Compose, runs on Android 10 and newer, and was designed for Samsung Galaxy phones. It has been tested on a Galaxy S22 Ultra only.

If you want to donate, you can here (super appreciated but not required!): https://ko-fi.com/loathed

## Showcase

<table>
  <tr>
    <td align="center"><img src="screenshots/keyboard-preview.jpg" width="250" alt="The settings app with a live keyboard preview over a purple and teal background"><br>The settings app, with the keyboard shown live at the top</td>
    <td align="center"><img src="screenshots/emoji.jpg" width="250" alt="The emoji panel drawn over the same background"><br>The emoji panel uses the same background</td>
    <td align="center"><img src="screenshots/translate.jpg" width="250" alt="The Translate panel showing Hi translated to Hola"><br>Translate, which runs on the phone</td>
  </tr>
</table>

The screenshots use a plain generated background and test text. Nothing in them comes from a real person's phone.

## What it does

- Borderless keys over a custom background, with a crop tool, dimming, blur, and picture effects such as vignette, grain, tint and pixelate
- English and Spanish layouts, dedicated number/PIN/phone/date keyboards, symbol layers, an emoji panel, and an optional number row
- Hold a key to type its default alternate, or slide across a tray of configurable alternate characters and accents; hold time is adjustable from 200 to 600 ms
- Shift with double tap for caps lock, backspace that speeds up from letters to words as you hold it, and a space bar you can drag to move the cursor
- Autocorrect with adjustable strength, context-aware suggestions, next-word predictions and swipe typing, all on the phone in English or Spanish
- Optional encrypted personal learning that can be reset or switched off at any time
- My words, a list of names and slang that autocorrect leaves alone and the suggestion bar offers. Add a word in the Typing tab, or press and hold it in the suggestion bar
- A toolbar above the suggestions with clipboard history, translate, select all, copy, cut and paste
- Custom fonts: import a `.ttf` or `.otf` file, or browse DaFont inside the app and install from there
- Text effects (shadow, outline, glow), key colors from a hex field, presets or a color wheel, and one-handed modes
- A settings app with a live keyboard preview and a typing practice mode with sample phrases, and a button at the bottom that puts every setting back to its default

## Setting it up

Android does not let an app turn itself on as a keyboard, so there are two steps: switch Letterpress on in the keyboard list, then choose it as the keyboard you type with. A banner at the top of the settings app walks you through both.

<p align="center"><img src="screenshots/setup.jpg" width="260" alt="The setup banner explaining the two Android messages shown when a keyboard is turned on"></p>

Android shows two messages when you turn on any keyboard. The first says the keyboard may be able to collect what you type. The second says the app cannot start after a reboot until you unlock the phone. Both are standard, and the banner explains them before you see them.

## Install it on a phone (sideloading)

Letterpress is not on the Play Store, so Android treats it as an app from an unknown source. That brings up a few warnings. They are normal, and each one has a way past it. If you are sending the APK to a friend, send this section with it.

1. Get the APK. Download one from the Releases page of this repository, if a release has been published, or build it yourself (see below).
2. Tap the file when the download finishes, or open it from the Files app under Downloads.
3. Android says your phone is not allowed to install unknown apps from this source. Tap Settings, switch on "Allow from this source" for the app you opened the file with (your browser or Files), then press back and tap Install.
4. If Play Protect says the app is blocked or that it has not seen it before, tap More details, then Install anyway. Play Protect only checks apps against Google's list. It has not looked at Letterpress at all, which is why it asks.
5. On Samsung phones, Auto Blocker can stop the install before step 3. It lives under Settings, then Security and privacy. Turn it off, or turn off its option for apps from unauthorized sources, install the app, and switch it back on afterward.
6. When the install finishes, tap Open. A banner at the top of the settings walks you through two steps: turn Letterpress on in the keyboard list, then choose it as your keyboard.

Once the app is installed you can take the unknown-source permission back from your browser or Files app in the phone's app settings.

To update, install the new APK over the old one. Your settings, background and fonts stay. Android only accepts the update when both APKs were signed with the same key. If it says the app was not installed, uninstall the old copy first. Uninstalling deletes your settings, background and fonts, so take a note of anything you want to set up again.

You can also install over USB or Wi-Fi debugging:

```
adb install -r app-debug.apk
```

## Make it yours

The Studio home shows your current theme and a live, collapsible keyboard preview. Open Appearance, Fonts, Key layout, Typing or Extras to edit the settings. Each editor has a section reset, and the practice keyboard is still available.

Choose an image, GIF or animated WebP from your phone, then drag or zoom it inside a frame the shape of the keyboard. Recrop the locally retained source without selecting it again. Dimming, blur, vignette, grain, tint and pixelate update the preview; adaptive contrast and pressed-key feedback are optional.

Animated images are limited to 8 MB, 1280 pixels per side and one megapixel. The first frame is retained as a still fallback. Playback stops when the keyboard is hidden, battery saver is on, animation is disabled, or blur/pixelation is active. Animation runs independently of typing and must still be checked on real devices for smoothness and battery impact.

<table>
  <tr>
    <td align="center"><img src="screenshots/background-crop.jpg" width="250" alt="The crop screen with a frame the shape of the keyboard"><br>Crop a background to the keyboard</td>
    <td align="center"><img src="screenshots/extras.jpg" width="250" alt="The older Extras screen with toggles for Translate, select all, copy, cut and paste"><br>Switch the toolbar buttons on or off</td>
  </tr>
</table>

Letter and key colors take a hex value, a preset or the color wheel. Fonts come from a `.ttf` or `.otf` file, or from DaFont through the browser built into the app. The tool bar above the suggestions can show icons, words or both, and you can fold it into the suggestion row if you want the space back. Narrow toolbars expose remaining actions in the overflow menu.

Save named theme profiles and export or import local `.zip` backups containing appearance and key mappings, the selected font and wallpaper source. These backups do not contain clipboard history, pinned clips, personal words, learned word preferences or translation settings. Importing a backup does not apply it until selected. Font replacement requires confirmation, and the font library supports searching and sorting.

## Build it yourself

You need:

- JDK 21 (the version used by CI).
- The Android SDK, platform 37.1 and Build Tools 36.0.0. Android Studio offers to install what is missing, and Gradle names anything it cannot find.
- No other tools. The Gradle wrapper downloads Gradle itself.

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

## How to check what Letterpress does

The source is public so you do not have to take the privacy claims on trust. Here is where to look.

- Permissions are in `app/src/main/AndroidManifest.xml`. The app declares `INTERNET` for the DaFont browser and Translate language packs; ML Kit also uses network access for its documented diagnostics.
- Backups are off (`allowBackup="false"`) and the extraction rules exclude everything.
- Raw typing history, translation text and search queries are not logged, stored or sent by Letterpress. My words and opt-in encrypted writing preferences remain on the phone.
- The dependency list is in `gradle/libs.versions.toml`. Apart from ML Kit (next point), there is no analytics, advertising or crash reporting library.
- Translate is optional and off by default. It uses Google's ML Kit, which runs the translation on the phone. Source language detection is bundled and runs on the phone. Uncertain detections require manual selection. Google documents diagnostic data, including device and app details, performance, and configured or detected languages, but not the input or translation output. See [ML Kit privacy](https://developers.google.com/ml-kit/terms) and [data disclosures](https://developers.google.com/ml-kit/android-data-disclosure).
- DaFont browser navigation is restricted to HTTPS DaFont hosts and the font downloader validates its destination. The website itself may load external resources and use cookies.
- Clipboard history is off by default for new installations. Turn it on in Extras to keep recent copies in memory for 15 minutes, one hour (default), or 24 hours. Search locally, clear recent copies, or confirm removal of saved pins. Turning history off clears recent copies. Pinned clips are encrypted with a key held in the Android Keystore before they are saved. Sensitive clips are skipped, and the clipboard list and Translate are hidden or disabled in password and other private fields.
- Autocorrect, suggestions and swipe use bundled English and Spanish word and phrase data in `app/src/main/assets`. Optional personal learning is off by default, stores bounded encrypted word preferences separately per language (not raw text or swipe paths), excludes private fields, and is erased when reset or switched off. Nothing you type leaves the phone.

If you find a claim here that the code does not support, please open an issue.

See the [Letterpress privacy policy](docs/privacy.md). The About screen in the app also describes these practices, with links to this repository and the license texts. Translation is powered by [Google Translate](https://translate.google.com/) through its on-device library. See [Google’s translation attribution guidance](https://cloud.google.com/translate/attribution) and [badge provenance](docs/google-translate-attribution.md).

<p align="center"><img src="screenshots/about.jpg" width="260" alt="The About screen showing credits, the Transparency section and the Support section"></p>

## Questions

### Why does Android warn me when I turn the keyboard on?

Android shows the same message for every keyboard you add, because any keyboard can see what you type. It is not a finding about Letterpress. The app asks only for internet access, which the DaFont browser and the Translate language packs need. The section above lists where in the code to check that.

### What is the difference between a signed and an unsigned APK?

Android will not install an APK that has no signature. The release build now refuses to run without signing credentials. An unsigned APK cannot be installed.

A signature is also how Android decides whether an update comes from the same place as the app you already have. An update signed with a different key is rejected, so nobody else can push a replacement over your install. If you install a copy you signed yourself and later want the one from the Releases page, uninstall first, and note that doing so clears your settings.

Debug builds are signed automatically with a throwaway debug key that the Android tools create on the machine that builds them. They install fine and are the easy choice if you build the app yourself, but the key is not kept secret, so they are not meant for handing out. A release APK that someone has signed with their own private key is the right file to hand to other people.

### Does it work on phones that are not Samsung?

It does not use any Samsung software, and it needs Android 10 or newer. I have only tested it on a Galaxy S22 Ultra, so treat other phones as untested.

### How do I go back to my old keyboard?

Tap the keyboard switch button on the toolbar, or the keyboard icon that Android shows in the navigation bar while you type. You can also choose a default again in the phone's settings. On Samsung phones that is under General management, then Keyboard list and default keyboard.

### Which languages does it support?

English and Spanish typing packs are bundled and work without a network connection. Spanish has its own ñ key, punctuation, accents, vocabulary and a starter phrase model. Select the pack in Typing settings or hold the emoji key to switch. The regular spacebar hold still opens the system keyboard picker. Translate handles many other languages separately, with searchable language lists, favorites, manual or automatic source selection, explicit downloads and preview before inserting or replacing. Language packs are about 30 MB each. Stopping a request stops waiting; ML Kit does not expose cancellation of a model download already handed to its downloader. See [ML Kit translation](https://developers.google.com/ml-kit/language/translation) for the model and quality limitations, and [translation validation](docs/translation-validation.md) for the engine comparison and device checklist. Spanish spelling and swipe behavior should be tested with native speakers before claiming the same accuracy as English.

## Project layout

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

## Contributing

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

## License

Letterpress is free software under the GNU General Public License, version 3. The full text is in the `LICENSE` file. You can use, change and share it, as long as anything you distribute stays under the same license and comes with its source.

Some parts keep their own licenses. The fonts and the word list are listed under Credits. Google's ML Kit, which Translate uses, is a separate library under Google's terms and is not covered by the GPL.

## Credits

Made by Sinnisterly (https://github.com/Sinnisterly).

- The interface uses Bodoni Moda and Libre Franklin under the SIL Open Font License 1.1.
- The word and phrase lists are derived from SymSpell English frequency data (MIT license). The original list is retained; the supplemental datasets and their pinned source revision are documented in `app/src/main/assets/licenses/English-typing-data.txt` alongside the license.
- Spanish vocabulary is adapted from [FrequencyWords](https://github.com/hermitdave/FrequencyWords) by Hermit Dave (OpenSubtitles 2018, CC BY-SA 4.0). The pinned source, changes and license are in `app/src/main/assets/licenses/Spanish-typing-data.txt`. Spanish phrase rankings are a small starter list.
- Translation uses Google's ML Kit.
- Fonts downloaded from DaFont keep their own licenses, and many are free for personal use only.
