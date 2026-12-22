# Release guide

The current public release is [v1.0.0](https://github.com/Sinnisterly/letterpress/releases/tag/v1.0.0). The next version is 1.1.0, versionCode 2. The only source of the build version is `version.properties`. Before each later release, increment the version code and update the version name. Never reuse a version code on Play or overwrite an existing public release.

## Keep the existing Android identity

The package must stay `com.alkeyboard`. Version 1.0.0's published APK was inspected after verifying the hash published alongside it. It has versionCode 1, minSdk 29, targetSdk 37, arm64-v8a and one verified signing certificate.

The public SHA-256 certificate fingerprint is pinned in `release/github-signing-cert.sha256`. It is **not** a secret. Never import a newly generated signing key just because an existing release key is unavailable. Android rejects updates signed with an unrelated key, and uninstalling would erase local app settings.

For Google Play, choose the signing setup before the first upload. If you want installations from the GitHub APK to upgrade seamlessly to the Play version, the app signing certificate must be compatible with that existing APK. Enrolling a new app with your existing app-signing key is one option; an upload key can be different from the signing key that Play uses to distribute the app. Consult [Android's app signing guide](https://developer.android.com/studio/publish/app-signing). Do not provide your private key or password to anyone in chat.

## Local first (recommended for the existing GitHub signing key)

Use JDK 21, Android SDK platform 37.1 and Build Tools 36.0.0, and Python 3.10 or later. Keep the existing signing key and store it securely outside source control. Back it up in a safe place. The repository-local ignored `keystore.properties` remains supported:

```properties
storeFile=C:/private/your-existing-release.jks
storePassword=your-store-password
keyAlias=your-existing-key-alias
keyPassword=your-key-password
```

Use the values for the key that signed v1.0.0, not the literal examples. Prefer forward slashes in Windows properties file paths. You can also provide all four environment variables (`LETTERPRESS_STORE_FILE`, `LETTERPRESS_STORE_PASSWORD`, `LETTERPRESS_KEY_ALIAS`, `LETTERPRESS_KEY_PASSWORD`) to the Gradle process instead. Environment settings take precedence as an entire set; do not mix partial credentials with the local file. Missing or incomplete credentials fail release tasks; debug builds do not need a release key.

Never add a keystore, passwords or environment secrets to Git. Verify the certificate first if you are unsure which key was used:

```powershell
keytool -list -v -keystore "C:\private\your-existing-release.jks" -alias "your-existing-key-alias"
```

Compare SHA-256 with the public pin. Do not share the private key. Build and verify in separate steps from the repository root (PowerShell):

```powershell
python -m unittest discover -s scripts -p "test_*.py"
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
.\gradlew.bat --no-build-cache --no-configuration-cache :app:assembleRelease
python scripts/verify_release.py github --input app/build/outputs/apk/release/app-release.apk --out dist/github --sdk "$env:LOCALAPPDATA\Android\Sdk" --expected-version 1.1.0
```

If Android Studio uses another SDK path, pass that path to `--sdk`. Linux/macOS use `./gradlew` and `python3`, with `ANDROID_HOME` set or `--sdk` supplied. Run unit tests independently of lint and release builds to avoid contention in timing tests.

The verifier checks the exact app ID, version code/name, minimum/target API, non-debug status, signature, existing certificate, ARM64 ELF segment alignment and 16 KB ZIP alignment. The output files are `dist/github/letterpress-v1.1.0.apk` and `dist/github/letterpress-v1.1.0.apk.sha256`. Reusing an output directory with identical filenames is refused so an earlier verified release cannot be overwritten by accident.

For a Play upload, build with the designated upload key and use the AAB instead. Obtain bundletool 1.18.3 from its [official release](https://github.com/google/bundletool/releases/tag/1.18.3). Verify the JAR SHA-256 before use: `a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29`.

```powershell
.\gradlew.bat --no-build-cache --no-configuration-cache :app:bundleRelease
python scripts/verify_release.py play --input app/build/outputs/bundle/release/app-release.aab --out dist/play --bundletool "$env:USERPROFILE\Downloads\bundletool-all-1.18.3.jar" --certificate YOUR_UPLOAD_CERT_SHA256 --expected-version 1.1.0
```

`--certificate` is your expected **public** upload certificate fingerprint from `keytool -list -v`, not your password. Validation checks the AAB's JAR signature, manifest, bundletool validation, 16 KB alignment request and native library alignment. Play signs delivered APKs with its app-signing key. The upload artifact is not what GitHub users install.

The script's test channels are for disposable verification keys only and label their output `letterpress-test-...`. Never distribute these files or use a test key to replace the existing release certificate. APKs built with `-PidSuffix=.r8check` can be installed alongside Letterpress for a separate local R8 smoke test, but cannot pass the production verifier.

## Optional manual GitHub Actions build

The **Build signed release artifacts** workflow is manual, runs only on reviewed `main`, and uploads a verified artifact to the workflow run. It cannot create a GitHub Release, publish to Play, push code or write a tag.

Configure GitHub Actions Environments `release-github` and, when ready, `release-play`. Use environment protections/required reviews where available and restrict deployments to main. Add these secrets to the chosen environment:

| Secret name | Value |
| --- | --- |
| RELEASE_KEYSTORE_BASE64 | Base64 of the correct keystore file |
| RELEASE_STORE_PASSWORD | Its store password |
| RELEASE_KEY_ALIAS | Its key alias |
| RELEASE_KEY_PASSWORD | Its key password |

For `release-play`, set the public environment variable `UPLOAD_CERT_SHA256` to the expected upload certificate fingerprint. GitHub mode always reads the public v1.0.0 signing pin from the repository. Do not supply real signing secrets until you decide to use CI rather than local signing. The private key and passwords are required only for the build step; the workflow uses a temporary keystore, removes it after building, and exports only the verified artifacts and checksums. The workflow uses a read-only repository token and pinned action commits. Never enable the workflow for untrusted branches.

Open Actions, choose **Build signed release artifacts**, Run workflow on main, select the channel and confirm the exact version in `version.properties`. Download the resulting artifact bundle and check its checksum. Do not download an artifact whose workflow failed.

## Review and distribute manually

1. Review and merge the patch, wait for green CI, and build the signed artifact as above.
2. For a GitHub upgrade, install the current v1.0.0 release on the S22 Ultra, save a theme and preferences, then install the correctly signed v1.1.0 build over it using `adb install -r <verified-signed.apk>`. Do not uninstall as part of the upgrade. Check saved settings, installed media, pinned clips, optional learning and key mappings; check that the keyboard remains enabled and works in ordinary and private fields. Verify the actual installed version in App info. Repeat on a clean installation if practical.
3. Follow the [physical device checklist](device-validation.md). A desktop test cannot prove phone input latency, battery use, native language accuracy or Play acceptance.
4. For GitHub, prepare a draft release tagged `v1.1.0` at the exact verified commit. Attach the APK and its matching SHA-256 file; link to the source tag and [changelog](../CHANGELOG.md). Verify the uploaded names/checksum before publishing manually. Do not replace the v1.0.0 assets.
5. For Google Play, follow the [Play Console checklist](play-store.md). Keep distribution in internal/closed testing until compliance, identity and public release decisions are made.

The signed APK cannot be reproduced bit-for-bit merely because dependencies are pinned; signing, build tool versions and build timestamps can affect bytes. The verification gate and published checksums are what identify the exact reviewed artifact.
