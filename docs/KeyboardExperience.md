# Keyboard behavior and visual reference work

[Migration](SwiftKeyMigration.md) · [Prediction models](PredictionModels.md) · [Backup and recovery](LearningBackup.md) · **Keyboard, lighting and audio** · [Verification](MigrationVerification.md)

**Fluent Dynamic.** The supplied screenshots guided separate changes to geometry, colors and behavior. Material You supplies the changing palette. The layout preference controls geometry separately from the theme. The symbol keypad puts numbers on the right and keeps both pages at four rows with matching total widths and bottom corner actions. The wide symbol-space mark is drawn separately from the main spacebar label. The toolbar and three suggestion positions use the new layout. Incognito has its own continuous strip and keyboard treatment. The keyboard brand remains SwiftFloris.

**Input controls.** The action key can show an emoji shortcut above its normal action. A tap uses the editor action and a long press can open emoji. Dedicated emoji and chat-Enter replacement are separate settings. The revised defaults disable automatic capitalization and correction, enable spacebar touchpad control, select precise left-swipe deletion and use a 450 ms long press. Existing saved preferences may override defaults. The reference screenshots also showed services outside the keyboard. This work does not implement Microsoft's online services.

**Carbon.** The ARM app preview was inspected temporarily on the OnePlus after it failed on the emulator. SwiftKey remained selected on the phone, and the temporary installation was removed. The reference showed about nine pixels of travel on a 150-pixel cap. [CarbonKey](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/text/keyboard/CarbonKey.kt) approximates that with 8.8% depth and 76% of that depth as travel, or about 6.7% of height. The tap target stays fixed. Press and release use 36 ms and 105 ms transitions. Reduced motion removes travel. The renderer keeps labels legible on illuminated keys.

**Reflections.** The first attempt spread a glow across the gaps. A held-key comparison in the OnePlus preview showed tint concentrated on the neighboring plastic. [TextKeyboardLayout](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/text/keyboard/TextKeyboardLayout.kt) now paints a falloff over neighboring rounded key faces, leaving the gaps clear. The controls under **Theme → Carbon key lighting** separate press color, theme accent, reflections, intensity and idle Enter reflection. Idle Enter reflection defaults off after feedback on the constant orange cast. Carbon rendering is suppressed in incognito. Carbon (Fluent Dynamic) uses the Fluent presentation. Plain Carbon uses the regular presentation. These are approximations across different displays and keyboard dimensions.

## Carbon under a finger

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Pressed: Touch down
    Pressed --> Lit: Color enabled
    Lit --> Reflected: Reflections enabled
    Pressed --> Returning: Release or cancel
    Lit --> Returning: Release or cancel
    Reflected --> Returning: Release or cancel
    Returning --> Idle: Key face returns
```

These are visual states. Reduced motion removes travel, and the optional idle Enter reflection is independent of the press sequence.

**Sound.** Under **Sounds & vibration → Keyboard sound pack**, choose the system, custom or one of 14 bundled packs. The 228 WAV assets came from the supplied Bram's Keyboard package. [KeypressSoundPack](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/input/KeypressSoundPack.kt) loads the chosen pack asynchronously through SoundPool, groups samples by key type and press or release, and randomly selects a ready variant. Mechanical, Silent and Thock provide release events. The build check compared packaged WAV bytes against the local source assets and verified uncompressed storage. This check does not measure latency or perceived loudness.
