# Kotha

<p align="center">
  <img src=".github/repo_icon.png" width="112" alt="Kotha app icon: a white Bangla letter ক on a red disc over green" />
</p>

![Version](https://img.shields.io/badge/version-v1.9.70-blue) ![License](https://img.shields.io/badge/license-Apache%202.0-green) ![Platform](https://img.shields.io/badge/platform-Android%208.0+-orange) ![Network](https://img.shields.io/badge/network-none-lightgrey)

**Kotha** (কথা, "words") is my personal Android keyboard: private, offline, and tuned for how I type in English and Bangla. It holds no `INTERNET` permission, binds no accounts, and ships under Apache-2.0.

Kotha started as a fork of [SwiftFloris](https://github.com/SysAdminDoc/SwiftFloris), which is itself a fork of [FlorisBoard](https://github.com/florisboard/florisboard). It has diverged a lot since, with SwiftKey-style suggestion behavior, Bangla phonetic typing, SwiftKey OneDrive imports, email address suggestions and many smaller fixes, so it now lives as its own project.

## Credits

Kotha stands on other people's work:

- **[FlorisBoard](https://github.com/florisboard/florisboard)** by Patrick Goldinger and the FlorisBoard contributors. The keyboard engine, layouts, theming and most of the settings app come from FlorisBoard.
- **[SwiftFloris](https://github.com/SysAdminDoc/SwiftFloris)** by SysAdminDoc and contributors, which added the offline prediction stack, SwiftKey migration, privacy hardening and much more on top of FlorisBoard.

Both are licensed under Apache-2.0, and so is Kotha. See [NOTICE](NOTICE) and [LICENSE](LICENSE). Internal package names (`dev.patrickgold.florisboard`, `io.github.sysadmindoc.swiftfloris`) are kept on purpose: they keep upstream fixes easy to merge and let Kotha install as an update over an existing SwiftFloris install without losing data.

> **Zero cloud processing. Zero telemetry. Zero account. All features work offline.**

## Highlights

| Area | What it does | Privacy posture |
|------|-------------------|-----------------|
| **Autocorrect / prediction** | SCOWL 117k English dictionary, heap-bounded SymSpell d1+d2, bigram + trigram next-word, capitalization-aware completions, contraction handling, instant-remember user-dictionary overlay | On-device |
| **Typing safety** | All-offensive and slurs-only suggestion filters, plus a 50% to 100% autocorrect confidence threshold selected from the local replay scorecard | On-device |
| **Multilingual typing** | Bilingual subtype presets (EN+ES / EN+FR / EN+DE), per-token Latin language identification, top-two straddle guard, sentence-local context scoring, opt-in remembered keyboard language per app, switching to the language a field or app says it's in (only from the ones you've added), and stale-id-safe manual subtype switching | On-device |
| **Scripts** | Shipped non-Latin layouts use direct key mappings; bundled Noto Nastaliq Urdu rendering is available for Urdu subtype key text | On-device |
| **Bangla** | Phonetic Bangla typing (romanized input turns into Bangla script) and mixed English/Bangla predictions | On-device |
| **Gesture typing** | `StatisticalGlideTypingClassifier` over bounded EN / DE / ES / FR / IT / PT dictionaries with adaptive touch evidence that stops in private sessions | On-device |
| **Foldable layouts** | Split-keyboard gutters follow a reported vertical hinge, with the centered layout retained on non-folding windows | On-device |
| **Voice input** | FUTO Voice Input handoff (live path), FUTO install guidance when no voice keyboard is available, plus preview-only local Whisper/Vosk route selector and model catalog until a recognizer runtime ships | Kotha itself does not record audio |
| **Emoji & stickers** | Emoji search/history/pinned groups with an in-keyboard pin-to-group sheet, bundled local sticker packs, share-to-sticker image copy-in, portable local sticker-pack import/export, and user-imported SAF sticker folders for PNG / WebP / JPEG / GIF files. Bundled emoji assets report their CLDR and Emoji versions at runtime when metadata drifts | App-private local files and local folder URI only |
| **Clipboard** | Room-backed history with pinning + per-app source tag, media/provider metadata, sensitive-item gates, long-press marking and four-second per-entry reveal with lock-screen and incognito blocks, a 64 KiB UTF-8 text-retention boundary with direct-paste-only handling for larger live clips, startup/restore reconciliation, in-keyboard text search with type-filter composition, TalkBack labels for image/video media history tiles, and passphrase-encrypted portable backups whenever clipboard data is included | On-device; encrypted before export |
| **Email fields** | Address suggestions from addresses you typed before, plus common-domain completion; no word predictions in address fields | On-device, follows the learning switch |
| **Password input** | Optional digit scrambling for numeric password fields, generated once per field focus so the visible key, TalkBack label, and committed digit stay aligned | On-device |
| **Input feedback** | Optional local sounds for standard, delete, return, and spacebar keys, with pooled playback and system effects retained as the default | On-device; files stay local |
| **Gestures** | Spacebar touchpad mode moves the cursor on both axes with a saved movement ratio, while the existing discrete swipe actions remain available | On-device |
| **Productivity** | Calendar quick-insert reads local agenda entries for today + next 7 days; task quick-insert sends selected text to user-chosen task / note apps | Calendar permission is explicit opt-in; no network |
| **Themes** | Fluent Dynamic follows Android system mode on fresh installs. Light and Dark use the Material You accent for the keys, prediction strip and Enter key. Leave the accent set to System to follow Android colors on Android 12 and newer. Choose Fluent (Fixed violet) to keep the original dark palette. In Settings → Keyboard, turn off Fluent QWERTY bottom row and symbol keypad to restore the standard Western layout. Custom bottom rows take precedence. The additional SwiftKey palette adaptations use Kotha controls. Other bundled themes include SwiftKey Pure (Light/Dark + M3 Expressive), SwiftKey High Contrast (AAA), Aurora Animated, Floris Day/Night, Swift Glacier, Swift Slate, M3E Nord (light + dark), Tokyo Night, Dracula, Catppuccin Mocha; borderless variants where applicable; Snygg theme engine; per-app accent with Settings preview and one-time opt-in hint | No telemetry |
| **Addon packs** | Addon manifest/enumerator contracts, IME-startup registry reconciliation, Settings -> Addons status/rescan, explicit trust for non-co-signed addons, trust reset/changed-certificate controls, dictionary-pack catalog details, persisted signing-certificate pins, descriptor validation, provenance reports, runtime bundle-size rejection reasons, typed dictionary-pack catalog, and addon APK dictionary asset mounting | Permission allowlist at enrolment |
| **Settings UX** | Minimal Settings home: a setup card only when the keyboard isn't enabled or selected, a search box, and one row per area that opens its settings in place (one open at a time); sections inside each page sit in rounded cards under small accent headings; global Settings search with accent-insensitive matching, first-open focus, clear action, Search IME action, no-results path back to all settings, synonym hits for dark theme, haptic, trace, punctuation, and privacy queries, result-list scroll reset, TalkBack labels/live result-status/result-row context, and destination search results that scroll to and briefly highlight their matching preference row; per-app keyboard profile editor for package-specific accent, incognito, clipboard, suggestion, and Smartbar gesture overrides with undo for profile deletion; clearer empty states for voice setup, selected user-dictionary languages, extension categories, language packs, filtered clipboard history, and theme-manager recovery; user-dictionary back feedback during active save/delete/import/export work; surfaced keyboard preview field with ready/active state feedback | Local UI only |
| **Migration** | First-run local dictionary import hint; preview-before-save personal dictionary imports with row exclusion; Gboard / FlorisBoard / SwiftKey JSON export importer; passphrase-encrypted Kotha dictionary export/import; Settings-based Keyman LDML / `.kmp` metadata + Windows KLC + macOS hardware-keyboard imports | All file-system based |
| **Editor reliability** | Expected-content generation for selection, text commit, composing finalize, and composing-region replacement paths now happens before `InputConnection` batch edits, with try/finally begin/end pairing and focused call-order tests | Local editor state only |
| **Alternative layouts** | Colemak / Dvorak / Workman from the FlorisBoard layout pack, plus selectable honeycomb hex layout with clipped hex keys and hex-aware hit testing (only FOSS Android keyboard shipping this: Typewise vacated the consumer market early 2026) | On-device |
| **AI transparency** | First-run AI/ML explainer plus Settings → About → AI features screen covering next-word, glide, voice, translation, and smart compose; glide typing keeps alternating two-pointer traces separate; async suggestion work consumes request-scoped privacy snapshots for incognito, no-personalized-learning, offensive-content, and ghost-text sensitivity gates; smartbar translation and NLP prediction share one audited addon hub | On-device, no account, no telemetry |

## Install

Kotha is a personal build with no store listing. Build it from source (see [Building](#building)) and install the APK with `adb install -r` or from Android Studio. Because the package name is unchanged, it installs over an existing SwiftFloris install and keeps its data.

### Enable as Default Keyboard

1. Open **Settings → System → Languages & input**.
2. Tap **Virtual keyboard** (or **On-screen keyboard**).
3. Select **Kotha** and grant permissions as prompted.

## Migrating from SwiftKey

[Migration guide](docs/SwiftKeyMigration.md) · [Prediction models and ranking](docs/PredictionModels.md) · [Multilingual typing](docs/MultilingualTyping.md) · [Learning backups](docs/LearningBackup.md) · [Keyboard, lighting and audio](docs/KeyboardExperience.md) · [Verification](docs/MigrationVerification.md)

In **Settings → Personal dictionary → Import**, select the downloaded SwiftKey OneDrive ZIP, its `vocabulary.txt` file, or an older `swiftkey-cloud.json` export. The OneDrive import copies the learned words. To seed next-word suggestions as well, open the personal dictionary menu, choose **Import SwiftKey predictions (US English ZIP)** and select the same ZIP. This supports the US English Fluency v7 model with its matching vocabulary. It adds the strongest available pairs and triples within the local history limits, keeps existing entries and respects rejected suggestions. Repeating the import skips existing patterns. Reset learned typing data to clear the combined history. The parser has cumulative-byte limits, post-import confirmation with rollback, and an encrypted Kotha export/import round-trip for users moving their local dictionary between installs. The optional Android system dictionary is browse-only in Kotha; use Android's system dictionary settings to add, edit, or remove shared entries.
## Documentation

[Security](docs/SECURITY.md) · [Threat model](docs/THREAT_MODEL.md) · [Privacy and AI](docs/PRIVACY_AND_AI.md) · [Reproducible builds](docs/REPRODUCIBLE_BUILDS.md) · [Changelog](CHANGELOG.md)

## Architecture & Stack

**Language and build**

- Kotlin 2.4.21, Compose BOM 2026.08.00, Material 3 + material-kolor 5.0.0.
- AGP 9.3.2, Gradle 9.7.1, JDK 21.
- KSP 2.3.11, Room 2.8.4, SQLCipher 4.20.0, Tink Android 1.23.0.
- Kotest 6.2.4 unit-test runner; Roborazzi 1.72.0 and Robolectric 4.16.1
  for screenshot/JVM Android regressions.
- minSdk **26** (Android 8.0); targetSdk **36** (Android 16); compileSdk **37** (Android 17 APIs available behind behavior gates).
  Targeting 36 while compiling against 37 is deliberate. Compiling against 37 is what makes the Android 17 APIs
  reachable behind version guards, which is how the CJK selected-candidate accessibility attribute already ships.
  Raising the target is a behavioural change, not a number: it opts the app into the API 37 enforcement set, and this
  project has no CI to catch a regression in it. `python scripts/verify-targetsdk37-shadow.py` therefore runs the
  manifest, unit-test and assemble lanes at `-PprojectTargetSdk=37` on demand and leaves the shipped pin alone.
  The target moves to 37 when that preflight is green on a device-backed run rather than a shadow one, and when there
  is a reason to move beyond keeping the number current; Kotha is not distributed through Google Play, so no
  policy deadline forces it.
- Crowdin for translations, synced locally with the Crowdin CLI (this project
  runs no CI); see CONTRIBUTING.md. Translated resources are reviewed and
  promoted independently from typing-language subtype coverage.
- No `INTERNET` permission in the manifest (local release gate enforced).

**Module layout**

```
:app                      : IME + Settings UI + addon facades
lib/android               : Android utility extensions
lib/color                 : color math
lib/compose               : Compose helpers
lib/kotlin                : pure-Kotlin utilities
lib/snygg                 : Snygg theme engine
:benchmark                : Macrobenchmark + adb benchmark harness (active in settings)
```

Optional runtime contracts keep future model engines outside the base APK.
None of the Bergamot, LiteRT-LM, handwriting, or local voice recognizer runtimes currently ships. The production Smart Compose path is the opt-in local n-gram heuristic; model-backed Smart Compose, rewrite, translation, handwriting, and local voice remain contract-only or preview-only.

The IME's main work lives under `app/src/main/kotlin/dev/patrickgold/florisboard/ime/{keyboard,nlp,theme,ext,emoji,voice,bidi,dictionary,kenlm}`.

## Building

### Prerequisites

```bash
# Android SDK 36 target plus Android SDK 37 compile platform
# JDK 21+
# Gradle 9.7.1 (use the bundled wrapper)
# NDK 29.0.14206865: pinned for the reproducible-build image, not used by the
#   app build itself (there are no native sources)
```

### Build commands

```bash
# Debug build
./gradlew assembleDebug

# Release build (unsigned)
./gradlew assembleRelease

# Clean
./gradlew clean

# Unit tests (Kotest)
./gradlew test

# Roborazzi screenshot verify (visual-regression gate)
./gradlew :app:verifyRoborazziDebug

# Release-variant Roborazzi gate (run before publishing)
./gradlew :app:verifyRoborazziRelease
```

**Signed release build**

```bash
./gradlew assembleRelease \
  -Pandroid.injected.signing.store.file=keystore.jks \
  -Pandroid.injected.signing.store.password=$STORE_PASS \
  -Pandroid.injected.signing.key.alias=$KEY_ALIAS \
  -Pandroid.injected.signing.key.password=$KEY_PASS
```

Published APKs are generated with pinned Gradle, Android Gradle Plugin, Kotlin, KSP, Compose, Roborazzi, and dependency-lock inputs so release fingerprints can be reproduced from the same toolchain set.

## Permissions

| Manifest permission | Purpose | Runtime behavior |
|---------------------|---------|------------------|
| `android.permission.VIBRATE` | Key-press haptic feedback | Used only when vibration is enabled |
| `android.permission.POST_NOTIFICATIONS` | User-visible notifications on Android 13+ | Runtime-granted where a notification flow needs it |
| `android.permission.READ_CALENDAR` | Calendar quick-insert agenda titles and times | Requested only from the explicit calendar action |
| `android.permission.QUERY_ADVANCED_PROTECTION_MODE` | Detect Android 16+ Advanced Protection Mode | Read-only signal; when it is on, learning, clipboard history and new addon enrolment are held off |

The IME and spellchecker services are protected by the platform's
`android.permission.BIND_INPUT_METHOD` and
`android.permission.BIND_TEXT_SERVICE` service permissions; Kotha does
not request either permission from the user. It also does not request
`android.permission.RECORD_AUDIO`; an external voice keyboard owns microphone
access.

> **Privacy note:** Kotha does not request `android.permission.INTERNET`. The local release gate derives and validates the complete permission set before publication.

## Privacy & Security

### Posture

- **No app-owned cloud service.** Kotha has no `INTERNET` permission, account, telemetry, ads, cloud processing, or cloud sync.
- **Android-managed backup is separate.** Android may retain the explicitly portable preferences and customization files through the backup provider configured on the device. API 28 and newer cloud export requires client-side encryption. API 26 and 27 export nothing. Device transfer carries the same portable allowlist on Android 12 and newer, while cross-platform transfer exports nothing. Learned text, clipboard data, encryption keys, authentication secrets, and adaptive-touch samples never enter these transports.
- **Apache-2.0 only** in the main app. GPL / AGPL / Source-First code cannot be linked into `:app`; it can only ship as a clearly-isolated optional addon under its own license.
- **No closed-source blobs.** No `libjni_latinimegoogle.so`-style glide binaries. Reproducible builds with toolchain pinning.

### Encryption and sensitive-field handling

- **Personal dictionary:** SQLCipher-encrypted Room database, with the
  SQLCipher passphrase wrapped by Tink / AndroidKeystore.
- **Clipboard history:** SQLCipher-encrypted at rest when the local provider is
  available, with a Keystore-wrapped passphrase and row-verified migration from
  older plaintext history. If SQLCipher cannot load, the UI reports an explicit
  unencrypted state; clipboard media remains in app-private plaintext files.
- **IME window:** `FLAG_SECURE` set on password/no-personalized-learning fields and while incognito is active, including mid-session dynamic incognito toggles, so the keyboard is excluded from screenshots and screen-recording overlays.
- **Long-press popups:** suppressed on every `KeyVariation.PASSWORD` (Android 17 password-visibility behavior closed on the IME side as of v1.8.44).
- **Personalized learning:** clipboard write / dictionary learn paths skip password and `IME_FLAG_NO_PERSONALIZED_LEARNING` fields.
- **Opt-in addon surfaces (smart-compose, translation):** live smart-compose and translation calls run through the audited `NlpAddonHub` and `SensitiveFieldGuard`; sensitive fields short-circuit to a safe no-result.
- **Personal dictionary backup:** excluded from Android cloud backup, device-to-device transfer, and cross-platform transfer. The SQLCipher passphrase is wrapped by an Android Keystore key that is non-exportable, so the ciphertext is undecryptable on a new device. Use Settings → Personal dictionary → Export/Import for explicit local migration.

The public posture is simple: no network permission, no telemetry, no account binding, no cloud learning, and explicit user action before sensitive local data is exported or shared with another app.

### Security reports

Report suspected vulnerabilities through [GitHub Security Advisories](https://github.com/ahnafnafee/Kotha/security/advisories/new) when available. If the advisory form is unavailable, open a GitHub issue with a minimal description and ask for private follow-up before sharing exploit details, device logs, personal dictionary content, clipboard content, or private APKs. Coordinated disclosure is preferred; see [Security](docs/SECURITY.md) for supported scope and response expectations.

### Open Source

- [GitHub](https://github.com/ahnafnafee/Kotha): Full source code available.
- [Apache License 2.0](LICENSE): Permissive, audit-friendly.

## Multilingual support

Kotha ships first-class **bilingual subtype presets** for SwiftKey-style EN+ES / EN+FR / EN+DE typing, plus per-token language identification over Latin-script subtypes (EN / ES / FR / DE / IT / PT). The multilingual ranker refuses to autocommit when the two strongest plausible replacement candidates come from different enrolled languages, so cross-language autocorrects stop bleeding into the wrong sentence.

The Settings UI language is separate from the language you type in. Pick it under
**Settings → Other → App language**, or, on Android 13 and newer, under
**Android Settings → Apps → Kotha → Language**. Both write the same value: the app
declares `android:localeConfig`, so the system picker lists every shipped translation, and
choosing one in either place is reflected in the other. Leaving it on the system default
follows your device language.

Android UI localization is separate from typing support. English `values/` is the only reviewed UI locale; other `values-*` directories are partial and fall back to English.

For non-Latin scripts, Kotha uses each selected subtype's shipped key mappings and Android/Compose text rendering. The bundled Noto Nastaliq Urdu font is available for Urdu subtype key text. Script-specific transliteration and RTL transformation engines are not included in the base IME until they have an end-to-end runtime path and acceptance coverage.

Inline translation has the cache + language detector + sentence tokenizer + language-pack manager + router shipped on the IME side; the Bergamot WASM runtime addon is the outstanding piece tracked as L2.1a in the roadmap.

## Troubleshooting

### Gesture typing not working?

See Multilingual Gesture Typing. Gesture typing currently uses the bounded statistical engine for EN / DE / ES / FR / IT / PT; the neural / open-glide path is gated on the HeliBoard NLnet release.

### Voice input unavailable?

See FUTO Voice Input Troubleshooting. Kotha does not record audio itself; live dictation hands off to the user-installed FUTO Voice Input app or another enabled external voice keyboard. The in-app Whisper/Vosk catalog is preview-only until the local recognizer runtime ships.

### Keyboard crashes on emoji insertion?

Root-caused in **v1.8.50** ([GitHub issue #1](https://github.com/ahnafnafee/Kotha/issues/1)). The trigger was `Paint.hasGlyph("")` aborting the palette render whenever an empty-value `Emoji` reached the initial filter pass. Three defensive filters landed at the palette, history-mapping, and asset-loader layers. If you still see this on v1.8.50+ please attach the device model, Android build, ROM, and a logcat capture to the issue.

### Theme changes not applying?

Force-close the keyboard via Settings → Apps → Kotha → Force stop, then re-open a text field. If a theme imported from an extension package fails, check Settings → Extensions for the asset's status: the asset resolver canonicalises paths and rejects anything outside the loaded theme directory.

## License

```
Copyright 2026 Kotha Contributors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

## Acknowledgments

- **FlorisBoard**: Solid IME architecture and Snygg theme engine.
- **FUTO**: Privacy-first voice input, available as a separate app.
- **SCOWL**: English word list.
- **Bergamot, librime, KenLM, LiteRT-LM**: Open-source language stacks that the addon scaffolds target.
- **HeliBoard, AnySoftKeyboard, Unexpected Keyboard, Thumb-Key, fcitx5-android, Trime, OpenBoard**: Adjacent open-source keyboards that this project learns from.
- **Jetpack Compose** and **Material Design 3**: Modern Android UI.

