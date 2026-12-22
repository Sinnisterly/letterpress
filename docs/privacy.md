---
title: Letterpress Privacy Policy
permalink: /privacy/
---

# Letterpress Privacy Policy

Last updated: December 22, 2026.

Letterpress (Android package `com.alkeyboard`) is an open-source keyboard maintained by Sinnisterly. This policy describes Letterpress itself, including its optional translation and font browsing features.

## Keyboard and local data

Letterpress processes input on the device to insert text into the application you are using and to provide typing assistance. It does not send keystrokes, text from the active field, searches or translation content to a Letterpress server. Letterpress has no account system, advertising SDK or first-party analytics service.

- The English and Spanish dictionaries, suggestions, correction and swipe processing run on the device. Personal writing preferences are optional, off by default, and stored as encrypted, language-specific word preferences rather than a raw typing history. Turning off or clearing learning deletes those preferences. Private fields are excluded.
- Clipboard history is optional and off by default. Recent text copies are kept only in process memory and expire after the selected period, when cleared or when the keyboard stops. Clipboard content marked sensitive and copies from private fields are not retained. Pinned clips are saved only when you explicitly pin them and are encrypted using the Android Keystore. You can unpin individual clips or remove all pins in Extras. Search text is temporary.
- Settings, locally chosen wallpaper and animation files, fonts, added dictionary words and named themes are stored on the device in application-private storage. You can delete installed fonts and themes, remove a wallpaper, change settings and remove added words. Exported themes are deliberately copied to the location you select and contain appearance settings and included media, not your learned writing preferences or clipboard history.
- Letterpress does not ask for contact, microphone, camera, location or broad storage access. File selection uses Android's pickers. It requests internet access for the features described below. Android automatic application backup and device-transfer backup are disabled for Letterpress.

## Translation

Google ML Kit provides optional on-device translation and automatic language identification. Downloaded language packs work without a connection. According to [Google's ML Kit terms](https://developers.google.com/ml-kit/terms), the input and output text are processed on the device and are not sent to Google.

Google's SDK may communicate with Google services to obtain language packs, configuration and diagnostic data. The documented diagnostic categories include device and app details, per-installation identifiers, timing, feature and model events, errors, input/output sizes, and configured or detected languages. Google also documents use of Firebase remote configuration and installation identifiers for Translate. The SDK may initialize even when the Translate toolbar feature is turned off. Google states that the listed SDK diagnostics are sent over HTTPS. See [ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure), [Google's privacy policy](https://policies.google.com/privacy) and the [Firebase disclosure guidance](https://firebase.google.com/docs/android/play-data-disclosure).

Translation is powered by [Google Translate](https://translate.google.com/) on the device. Review any machine-generated translation before relying on it. Google disclaims express and implied warranties concerning the translations, including their accuracy and reliability, fitness for a particular purpose, merchantability and noninfringement. See [Google’s official translation disclaimer](https://docs.cloud.google.com/translate/attribution#disclaimer).

## Optional font browser and external links

When you choose to browse DaFont, Letterpress opens the website in an embedded Android browser over HTTPS and can download fonts you request. That site receives ordinary browsing information such as an IP address, browser information and site cookies, and may load its own external content. Cookie and website storage can remain on the device. Letterpress has no JavaScript bridge that exposes keyboard content or app files to the page. Do not enter private information into the font browser. DaFont and any external links are governed by the destination's own privacy practices.

## Retention, deletion and security

Letterpress does not operate an account database or retain copies of your local content. Encrypted pins and learned word preferences use Android Keystore protection. Settings and installed media remain in app-private storage until removed or the app is uninstalled. Recent clipboard copies expire as described above. Removing all app data through Android settings or uninstalling removes Letterpress's private local data and downloaded models; files you previously exported to other locations must be deleted separately.

Letterpress does not control the retention and deletion of diagnostic information held by Google, or browsing information held by DaFont. Their applicable privacy policies describe their practices.

For privacy questions or to report a problem, use the [Letterpress issue tracker](https://github.com/Sinnisterly/letterpress/issues), or the developer contact on the listing through which you downloaded the app. Please do not post sensitive text, clipboard contents, private screenshots, or other personal information in a public issue.

The [source code](https://github.com/Sinnisterly/letterpress) is available for inspection. If the app's data handling changes, this policy will be updated.
