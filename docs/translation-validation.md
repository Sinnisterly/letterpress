# Offline translation validation

## Engine choice

Letterpress keeps ML Kit for now. Its Android integration supports over 50 languages, models are roughly 30 MB per language, and it can manage local downloads. The text is processed on-device. Translation quality is not uniform across languages, especially when both languages are non-English because ML Kit pivots via English.

Bergamot and Marian are the most promising alternatives for a future prototype. Mozilla's published English-to-Portuguese FLORES benchmark compared a quantized 17 MB student model (50.7 BLEU and 17.9 seconds on one CPU core) to its 798 MB teacher (52.5 BLEU, 631 seconds). These are the developer's own desktop results, not Letterpress measurements or an ML Kit comparison. The modern model weights are MPL-2.0; a shipped engine would also need to manage its own directional model downloads, licenses, native libraries and Android lifecycle. The Android translate-kit wrapper is still described as early development. A desktop or browser evaluation alone does not establish a keyboard-safe memory footprint or better chat translation on a phone.

Argos Translate is a Python library and LibreTranslate is a server built on it. A server would violate the offline requirement and embedding the Python runtime in a keyboard adds substantial complexity. OPUS-MT supplies pretrained directional models under CC BY 4.0, but running them on Android needs a native runtime plus per-model storage and license validation. None of these alternatives is assumed more accurate than ML Kit without a matched-device evaluation.

Sources:
- [ML Kit translation overview](https://developers.google.com/ml-kit/language/translation)
- [Model management and Android API](https://developers.google.com/ml-kit/language/translation/android)
- [Bundled language identification](https://developers.google.com/ml-kit/language/identification/android)
- [Mozilla model efficiency results](https://hacks.mozilla.org/2022/06/training-efficient-neural-network-models-for-firefox-translations/)
- [Mozilla training pipeline and model licensing](https://github.com/mozilla/translations)
- [Bergamot Android wrapper](https://github.com/marcosholgado/translate-kit)
- [Argos Translate](https://github.com/argosopentech/argos-translate)
- [OPUS-MT](https://github.com/Helsinki-NLP/Opus-MT)

## Phone test

Run this on the S22 Ultra before making a translation accuracy or performance claim. Download Spanish, French and German packs (English is built in), then enable airplane mode. Record the installed app size and each pack's storage contribution. Measure five cold executions after force-stopping Letterpress and ten warm runs without leaving the keyboard. Record median and worst time from pressing Translate to output, and memory with `adb shell dumpsys meminfo com.alkeyboard` before and after. Check responsiveness, input retention and no automatic replacement.

Use both directions with a fluent reviewer where possible. Rate each result 0 (wrong meaning), 1 (meaning preserved but awkward), or 2 (natural and accurate). Record source detection separately. Include short or mixed-language text, which should ask for a manual source when ambiguous. Check names, numbers, negations, punctuation and line breaks.

| Source | Target | Text / intended check |
| --- | --- | --- |
| English | Spanish | I didn't say she stole my phone. (negation and meaning) |
| Spanish | English | ¿Me avisas cuando llegues a casa? (natural question) |
| English | Spanish | I'll be there at 7:30, unless the train is late. (time and condition) |
| Spanish | English | No hace falta que vengas mañana. (idiom and negation) |
| English | French | Could you send me the address again, please? (politeness) |
| French | English | Il fait froid, mais je n'ai pas besoin de manteau. (contrast and negation) |
| German | English | Ich habe den Termin auf nächsten Montag verschoben. (time) |
| Spanish | French | Te llamo cuando termine el trabajo. (English pivot) |
| Auto | English | Hola, ¿cómo estás? (detected Spanish) |
| Auto | Spanish | OK (possibly ambiguous; manually choose if unsure) |
| English | Spanish | Alex bought 2 tickets for $35.50 each. (names and amounts) |

The JVM tests exercise language selection, downloads, cancellation and editor safety with a substitute backend, not ML Kit model accuracy. Do not claim translation quality, speed, or offline behavior on a physical device from those tests alone.
