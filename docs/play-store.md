# Google Play preparation checklist

Checked against the linked official guidance on December 22, 2026. Recheck each requirement in Play Console at submission; this guide is preparation, not approval or a completed legal assessment.

## Before starting

- Choose the account type and complete Google Play developer identity/device verification. For a new personal developer account created after November 13, 2023, Google currently requires at least 12 testers opted into a closed test continuously for 14 days before applying for production access. [Testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465). Recruit testers and collect real feedback; do not use fake testers.
- Decide on Play App Signing and preserve the existing `com.alkeyboard` release certificate relationship if GitHub users should be able to upgrade. Read [Android app signing](https://developer.android.com/studio/publish/app-signing), then [release steps](release.md).
- For GitHub-only and other direct distributions, verify current [Android developer verification requirements](https://developer.android.com/developer-verification). Registration enforcement began in selected regions in September 2026 and is expanding. Register the package with its existing signing certificate through the appropriate console; do not rotate the key to register.
- Confirm the current target API. As of August 31, 2026 new Android phone apps and updates require API 36 or newer. Letterpress currently targets API 37 and compiles against 37.1. [Target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878).
- Upload a properly signed Android App Bundle for a new Play listing, not the GitHub APK. Verify 16 KB native segment and packaging alignment ([Android guide](https://developer.android.com/guide/practices/page-sizes)). The release gate checks structure; actual 16 KB device testing is still required.
- Confirm distribution and licensing rights for bundled fonts, dictionaries and phrase data, and review the permissive or share-alike notices already bundled in the app. Review GPL-3.0 distribution obligations and the separate Google ML Kit terms for the binary, and publish the corresponding source for the exact Git tag and applicable notices. If uncertain about the licensing combination, get appropriate legal advice rather than declaring it resolved.

## Privacy and Data safety

This repository includes a [privacy policy](privacy.md) and an in-app privacy section. Publish the policy as a public, accessible, non-editable webpage. One approach is to open Settings > Pages in GitHub, choose Deploy from a branch, select `main` and `/docs`, save, wait for deployment, then verify `https://sinnisterly.github.io/letterpress/privacy/` loads without login or geographic restriction. That URL is only a proposed location until Pages is actually enabled. Provide a support/privately reachable privacy contact in the listing and policy and confirm developer identity matches the listing. Add the active policy URL in Play Console App content. [Privacy requirements](https://support.google.com/googleplay/android-developer/answer/9859455).

**Do not select "No data collected" without accounting for SDKs.** The typing, clipboard history, backgrounds, personal writing preferences and text translation are processed on the phone. Letterpress has no account system, first-party analytics SDK or advertising SDK. Translation models and bundled language identification use Google ML Kit. Google documents diagnostic collection and Firebase installations/configuration even though text and translations stay on device.

Draft Data safety worksheet (confirm actual Play form categories and versions before submission):

| Area | Working assessment |
| --- | --- |
| Typed/selected text, translation output, clipboard and local settings | Local processing/storage; Letterpress does not transmit this content. User-selected local theme exports do not upload to a Letterpress service. |
| App information and performance | Google SDK diagnostics may include app versions, device/OS details, latency, feature/model events and error codes. Review Data safety's diagnostics and other performance categories. |
| Device/other identifiers | Bundled ML Kit and Firebase Installations document installation identifiers. Review the relevant data type and purpose. |
| App activity/configuration | Identified or configured languages, feature events and input/output sizes are documented by ML Kit. Review the app activity/configuration categories and purposes, distinguishing metadata from text content. |
| Encryption | Google documents HTTPS for transmitted SDK diagnostics. Check DaFont/provider transport and SDK disclosures before answering the whole-app question. Local sensitive pins and learned preferences use Android Keystore-backed encryption. |
| Shared data | Review the Play definition of data sharing and any applicable service-provider exceptions. Do not treat every off-device SDK transfer as automatically exempt; Google says it does not transfer its listed SDK data to third parties. |
| Optional versus required | Typing works offline, Translate is off by default, but SDK initialization/diagnostics can occur independently. Review actual SDK behavior, not just the feature toggle. |
| Font browser | DaFont is a user-opened third-party website embedded in the app. Disclose browsing data in the privacy policy and assess the WebView/open-web exception under the Play rules; check site's resources and downloader separately. |
| Deletion | No app accounts or Letterpress server data. App storage can be cleared or uninstalled; local pins, history, learning and themes have removal controls. Do not claim control of Google/DaFont diagnostic records. |

Official references: [Play Data safety](https://support.google.com/googleplay/android-developer/answer/10787469), [ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure), [ML Kit privacy terms](https://developers.google.com/ml-kit/terms), [Firebase Android disclosure](https://firebase.google.com/docs/android/play-data-disclosure), [Play User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311).

Complete content rating, target audience, ads declaration (review website ads in the optional DaFont browser; no Letterpress advertising SDK), app access (no login, include reviewer steps below), and any declarations shown in the actual console. Confirm DaFont's terms permit embedding/download behavior; no account or external-site approval has been sought.

### Translation attribution before public release

The ML Kit [on-device translation terms](https://developers.google.com/ml-kit/language/translation/translation-terms) reference applicable Google Cloud Translation [branding and attribution requirements](https://cloud.google.com/translate/attribution). Letterpress shows the original full-color powered-by badge next to results, labels the translation action, and includes a warranty disclaimer and a link to the official disclaimer in the privacy screen. Review badge readability on the phone and confirm the current wording and placement requirements before publication. The Google mark remains subject to Google’s terms; see [asset provenance](google-translate-attribution.md).

## Store listing draft

**App name:** Letterpress

**Short description:** A customizable Android keyboard with offline typing and personal themes.

**Long description:**

Make your keyboard your own. Letterpress is an open-source Android keyboard made for phones, with custom fonts, photos and animated backgrounds, adjustable key layouts, and a live preview.

- Type in English or Spanish with suggestions, correction, swiping and adjustable long-press characters.
- Choose your colors, fonts, key shapes and backgrounds. Save and share appearance presets as local theme backups.
- Use clipboard search and optional expiring history, saved pins, editing shortcuts and offline translation from Google Translate after downloading language packs.
- Keyboard typing runs locally. Personal learning and clipboard history are optional. No Letterpress accounts or first-party advertising or analytics SDK.

Enable Letterpress in Android's input method settings, then select it as your keyboard. Android shows its standard keyboard data-access warning because a keyboard needs access to the text field where you type.

Optional network features include loading the DaFont website and downloading translation packs; Google ML Kit also documents diagnostic data. See the privacy policy for details. Translation is powered by Google Translate (https://cloud.google.com/translate) using on-device models.

**Reviewer instructions:** Launch the app, tap enable keyboard, enable Letterpress in Android settings and use the chooser to select it. Open the practice preview in the Letterpress app to test typing. In Extras, turn on Translate and open its toolbar panel to download a language pack. No login is required.

**Assets:** Capture current 1.1.0 screenshots on the S22 Ultra (Studio home, appearance, typing, hold tray, translation, clipboard). Do not reuse screenshots from the previous layout without checking them. Check Play Console's current icon, feature graphic, screenshot and store listing asset specs before uploading. Prepare a support email and confirm the public privacy URL.

After internal/closed testing, review Android vitals, crash reports and real feedback. Do not publish publicly until you intentionally decide to do so.
