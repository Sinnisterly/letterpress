# Letterpress

Letterpress is an Android keyboard with transparent keys that sit over a background image you choose. Each key has a large letter and a small secondary character above it. Press and hold a key to type the small one.

It is built with Kotlin and Jetpack Compose, runs on Android 10 and newer, and was designed for Samsung Galaxy phones. It has been tested on a Galaxy S22 Ultra only.

If you want to donate, you can here (super appreciated but not required!): https://ko-fi.com/loathed

## What it does

- Borderless keys over a custom background, with a crop tool, dimming, blur, and picture effects such as vignette, grain, tint and pixelate
- A QWERTY layout with number and symbol layers, an emoji panel, and an optional number row
- Hold a key to type the small character, with a hold time you can set from 200 to 600 ms
- Shift with double tap for caps lock, backspace that speeds up from letters to words as you hold it, and a space bar you can drag to move the cursor
- Autocorrect, word suggestions and swipe typing, all on the phone, English only
- A toolbar above the suggestions with clipboard history, translate, select all, copy, cut and paste
- Custom fonts: import a `.ttf` or `.otf` file, or browse DaFont inside the app and install from there
- Text effects (shadow, outline, glow), key colors from a hex field, presets or a color wheel, and one-handed modes
- A settings app with a live preview of the keyboard at the top

## Install it on a phone (sideloading)

Letterpress is not on the Play Store. To install a build:

1. Get the APK. Either download one from the Releases page of this repository, if a release has been published, or build it yourself (see below).
2. Open the APK on your phone. Android asks you to allow installs from the app you opened it with (your browser or Files). Allow it for this install.
3. Play Protect may warn that the app comes from an unknown developer. That is expected for any app that did not come from the Play Store. You can read the source here before you decide.
4. Open Letterpress. A banner at the top of the settings walks you through two steps: turn Letterpress on in the keyboard list, then choose it as your keyboard.

Android shows a warning when you turn on any keyboard that says it may be able to collect everything you type. It appears for every keyboard, Samsung's included. The banner explains both messages before you see them.

You can also install over USB or Wi-Fi debugging:

```
adb install -r app-debug.apk
```

Android does not let an app switch itself on as a keyboard, so the two steps cannot be skipped.

## Build it yourself

You need:

- JDK 17 or newer. The one bundled with Android Studio works.
- The Android SDK, with the platform the build asks for (API 37). Android Studio offers to install what is missing, and Gradle names anything it cannot find.
- No other tools. The Gradle wrapper downloads Gradle itself.

Clone the repository, then from its folder:

```
./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat` in place of `./gradlew`. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug builds are signed with the standard Android debug key, so they install without any setup.

Other useful tasks:

```
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleRelease
```

The release build uses R8 to shrink and obfuscate the code, and it only builds for arm64 phones, which keeps the APK near 21 MB (ML Kit's translation library ships native code for every architecture and is most of the size).

### Signing a release build

A release build is only installable once it is signed. Create your own key and point the build at it. Make a file named `keystore.properties` in the repository root:

```
storeFile=release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

Both `keystore.properties` and any `.jks` file are in `.gitignore`. Never commit them. If the file is missing, the release build still compiles but produces an unsigned APK.

To install a release build next to a debug build for testing, add `-PidSuffix=.test`.

## How to check what Letterpress does

The source is public so you do not have to take the privacy claims on trust. Here is where to look.

- Permissions are in `app/src/main/AndroidManifest.xml`. The only one is `INTERNET`, used by the DaFont browser and by the download of Translate language packs.
- Backups are off (`allowBackup="false"`) and the extraction rules exclude everything.
- Nothing you type is logged, saved or sent. The only logging call in the app is in `TranslateEngine.kt`, and it records an error type, never text.
- The dependency list is in `gradle/libs.versions.toml`. Apart from ML Kit (next point), there is no analytics, advertising or crash reporting library.
- Translate is optional and off by default. It uses Google's ML Kit, which runs the translation on the phone. As far as Google documents, ML Kit also reports performance and usage figures to Google. The About screen in the app says this in full.
- The DaFont browser only opens dafont.com over HTTPS and only downloads from DaFont hosts.
- Pinned clipboard clips are encrypted with a key held in the Android Keystore before they are saved. The clipboard list and Translate do nothing in password fields.
- Autocorrect and suggestions use a word list stored in `app/src/main/assets`, and nothing you type leaves the phone.

If you find a claim here that the code does not support, please open an issue.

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

- No analytics, tracking, advertising or crash reporting. Nothing typed on the keyboard may be stored, logged or sent anywhere.
- New permissions need a strong reason, and the README and the About screen must be updated at the same time.
- Keep user-facing text in plain American English.

Unit tests run under Robolectric on API 36. The Android Keystore does not exist there, so tests that touch encryption pass in their own key (see `testClipCipher()` in the test sources).

## Credits

Made by Sinnisterly (https://github.com/Sinnisterly).

- The interface uses Bodoni Moda and Libre Franklin under the SIL Open Font License 1.1.
- The word list is the SymSpell English frequency list (MIT license), built from Google Books Ngram data and SCOWL. Its license text is in `app/src/main/assets/licenses`.
- Translation uses Google's ML Kit.
- Fonts downloaded from DaFont keep their own licenses, and many are free for personal use only.
