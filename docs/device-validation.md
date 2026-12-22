# Physical-device release checklist

Use the signed release on the S22 Ultra, not only the debug APK. Capture the build version, Android version and any failure steps without including private text or clipboard contents.

- Upgrade from the official 1.0.0 without uninstalling. Verify appearance, custom fonts, key mapping, theme sources, pins and learning survive. Clean install separately where practical. Confirm clipboard history, translation and learning start off.
- Enable Letterpress through Android Settings; switch between it and Samsung Keyboard. Check keyboard size, toolbar overflow, large system text, portrait/landscape, one-handed mode, voice/selection controls, email/URL/number fields, passwords and no-personalized-learning fields.
- Use the included practice sentences plus your own English and Spanish examples. Record tapped and swipe-word error rates, correction undo and manual alternatives, accents, multi-character long holds. Ask a Spanish speaker to check accuracy before claiming quality parity.
- Type normally with suggestions/swipe active on a static background, then a GIF and an animated WebP. Check animation stop/restart on hiding the keyboard and power saver, blur/pixelation fallback, recrop, import/export and rapid typing. Note memory, visible jank and heat with several minutes of use; compare static and animated variants.
- With translation packs installed, use airplane mode. Follow the [translation validation guide](translation-validation.md) and verify automatic source detection, manual choice, downloads, cancellation, preview, safe insert/replace, and no stale results after editing the field. Confirm the official Google Translate attribution is completely visible beside a translation result on light, dark and custom backgrounds. Compare cold/warm latency and language accuracy.
- Opt into clipboard history; search, pin and unpin; clear recent and clear pins with confirmation; verify expiration and private-field/sensitive clip exclusion. Disable history and confirm recent history disappears.
- Try importing a valid theme and font, and an invalid archive. Confirm failure leaves the prior settings intact. Check file pickers and privacy links.
- Inspect the release build's logs for crashes and unexpected network behavior. Never put real passwords or private messages into logs, bug reports or test fixtures.
- Before a broad rollout, test on a 16 KB Android device/emulator as well as the S22 Ultra; artifact structure checks are not a substitute for running on such a device.
