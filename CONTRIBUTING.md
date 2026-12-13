# Development Notes

Kotha is a personal keyboard, so these notes are for working on it, not for an outside contribution process. An Android keyboard sees private input, so keep changes narrow, testable and offline-first.

## Project Rules

The base app must remain:

- No network permission.
- No telemetry, ads, account binding, or cloud processing.
- Apache-2.0-compatible in `:app`.
- Free of closed-source native blobs.
- Safe around password fields and `IME_FLAG_NO_PERSONALIZED_LEARNING`.

If a feature conflicts with those rules, design it as an isolated optional
addon instead of weakening the base app.

## Development Setup

Required:

- JDK 21.
- Android SDK with compile SDK 37 and Build Tools 37.0.0.
- The bundled Gradle wrapper.
- An Android device or emulator for manual IME smoke tests.

Common commands:

```powershell
.\gradlew.bat :app:verifyNoInternetPermission :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
.\gradlew.bat :app:verifyRoborazziDebug
.\gradlew.bat :app:installDebug
```

Linux/macOS shells can use `./gradlew` with the same tasks.

## Code Guidelines

- Match nearby Kotlin, Compose, and JetPref patterns.
- Extract deterministic rules into pure Kotlin helpers when it makes tests
  easier.
- Keep Android framework wiring thin in managers and activities.
- Prefer existing project helpers over new utility layers.
- Add comments only where the code path is non-obvious.
- Keep user-facing strings in resources; do not hard-code UI copy in Compose.
- Avoid adding dependencies unless they are necessary, actively maintained,
  license-compatible, and documented.

## Privacy And Permission Changes

Before adding a permission, provider, exported component, model, dataset, or
new file-sharing path:

1. Explain why the existing local-only route is insufficient.
2. Check `docs/THREAT_MODEL.md` and `docs/SECURITY.md`.
3. Update relevant tests or verification gates.
4. Update documentation and release notes.

Never add `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`,
`CHANGE_NETWORK_STATE`, or `CHANGE_WIFI_STATE` to the app manifest.

## Tests And Verification

At minimum, code changes should run:

```powershell
.\gradlew.bat :app:verifyNoInternetPermission :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Also run when relevant:

```powershell
.\gradlew.bat :app:verifyRoborazziDebug
.\gradlew.bat :app:installDebug
```

Manual QA is required for IME behavior. For keyboard changes, test at least:

- A normal text field.
- A password field.
- A multiline field.
- A field with suggestions disabled.
- A rich-content-capable app if the change touches clipboard, emoji, stickers,
  or media.

For autocorrect, spacebar, punctuation, backspace, glide-delete, or hardware
keyboard changes, extend the existing editor/candidate replay tests before
manual smoke testing the same behavior in a normal field and a multiline field.

Accessibility notes for manual QA:

- With TalkBack enabled, Settings screens should announce one pane title on
  entry, then traverse app bar controls, content, persistent actions, and
  floating actions in that order.
- Keyboard keys should announce specific labels for modifiers, clipboard,
  voice, mode, layout, input-method, and smartbar controls instead of generic
  "button" or "key" text.
- Candidate-row items should announce suggestion type, position, and candidate
  text, and eligible suggestions should expose the remove-from-predictions
  accessibility action.
- At high font scale, settings metadata, links, dialogs, extension components,
  and theme key previews should wrap or grow without clipping text.
- Warning, error, progress, success, cancellation, and ready/skipped states
  should remain understandable by icon shape and copy when color perception is
  unavailable.
- Re-check dark theme, SwiftKey High Contrast, compact/floating/split layouts,
  and at least one landscape viewport when the change touches keyboard or
  settings layout.

Record skipped visual or manual rows with a reason. Do not mark a
device-gated row complete from source inspection alone.

If your machine cannot run Gradle, say exactly which command was attempted and
why it failed. Do not mark a code change fully verified from source inspection
alone.

## Translations

Translations live in `app/src/main/res/values-<android-code>/strings.xml`. Edit them directly; there is no translation service. Add every new user-facing string to `values/strings.xml`; other locales fall back to English until translated.

## Licensing

Kotha is Apache-2.0 in the main app. New code should follow the existing
file-header style when adding Kotlin source. New third-party assets or
dependencies require license review and, when applicable, `NOTICE` / `LICENSES/`
updates.
