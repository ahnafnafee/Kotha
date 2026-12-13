# English, Banglish and Bangla in SwiftFloris

[Prediction models](PredictionModels.md) · [Keyboard controls](KeyboardExperience.md) · [Backup and recovery](LearningBackup.md)

## Choose what to type

Start with a Latin keyboard such as English (US). Open **Settings → Typing** and select **Typing mode** under **Languages and prediction**. The mode controls what happens to words as you type. It leaves your layout, theme and clipboard in place.

| Mode | What you type | What to expect |
| --- | --- | --- |
| English | `I am going home` | Normal English typing and corrections. This is the default. |
| Banglish | `ami bashay jacchi` | Keep the Latin spelling and get romanized suggestions. English autocorrection stays out of the way. |
| Bangla Phonetic | `ami` followed by Space | Convert phonetic spelling to Bengali script, such as আমি. |
| Mixed | `ami university te jacchi` | Convert recognized Banglish and keep English words, such as আমি university তে যাচ্ছি. |

To switch while typing, tap **…** on the SwiftFloris toolbar or hold the globe. Choose a mode at the top of the menu to return to the keyboard. A short globe tap switches languages when you have several keyboards configured. With one keyboard, it opens the mode menu.

For next-word suggestions, enable **Predict the next word** in **Settings → Typing**. The separate **English prediction engine** setting controls the English model. You can use Banglish and Bangla Phonetic without installing Gemma.

## Correct a conversion

Space, punctuation and Enter finish the current word. After Space or punctuation, press Backspace immediately to restore the original Latin spelling. Press Space or the punctuation key again to keep that spelling. This is useful when Mixed mode interprets a name as Banglish. A normal Backspace also treats a Bengali conjunct as a unit.

The phonetic engine combines familiar chat spellings, Avro-style rules and suffix matching. For example, `tmr` can yield তোমার, `amk` আমাকে, `trpr` তারপর and `akon` এখন. Ambiguous spellings can have several readings. For `asi`, look for আছি and আসি in the suggestions. Capital letters can change phonetic spelling. Mixed mode is conservative with English words, so choose Bangla Phonetic when you want a word converted consistently.

Try these examples with English or Bengali selected in an ordinary text field. Automatic conversion skips private or sensitive input, address fields, selected text and edits inside a word. Mixed mode leaves words with capitals after the first letter alone, including initials and many brand names.

## Type directly on a Bengali layout

Open **Settings → Languages & Layouts** and add or edit **Bengali (Bangladesh)**. Under **Characters layout**, choose **বাংলা (Probhat)** or **বাংলা (Jatiya)** and save. The existing **বাংলা** layout remains the default. Hold the hasanta key (্) on the two new layouts for a zero-width non-joiner or joiner.

Layouts determine which characters the keys produce. To type `ami` on a Latin keyboard and get আমি, keep the Latin layout and select Bangla Phonetic.

## Use Gemma or Hypa for English next words

1. Open **Settings → Typing** and choose **Download Gemma model** or **Download Hypa SmolLM 135M**. Allow enough space for the download and a private copy.
2. Return to **Typing → Import GGUF model** and choose the downloaded file in the Android picker. SwiftFloris verifies its size and SHA-256 digest, then checks that the native engine can open it.
3. A successful import selects the new model and replaces any previous GGUF in the single model slot. Use **English prediction engine** to switch back to ONNX without deleting the model.
4. **Remove GGUF model** asks for confirmation, returns to ONNX and deletes the app's copy. Delete the original browser download separately if you no longer need it.

The [Gemma 3 270M Q8_0 file](https://huggingface.co/ggml-org/gemma-3-270m-GGUF/resolve/360e988e4c99209d62d171ca1a46aceb4b224791/gemma-3-270m-Q8_0.gguf?download=true) is 291,543,744 bytes with SHA-256 `e00cf79514204dfe2f4d6943f277ffea7fd8a4c8e955b4b7a869cfc157694881`. The smaller [Hypa SmolLM 135M Instruct Q4_K_M file](https://huggingface.co/hypaai/Hypa-SmolLM-135M-Instruct-GGUF/resolve/f8af29440c388ac08d3377db1b428e1a11a62872/smollm-135m-instruct.Q4_K_M.gguf?download=true) is 105,454,208 bytes with SHA-256 `2f47d814472b9dd3d8e671d17f8e5e3190e94307d850245685fc551f5a7c21c6`. Only these two files are accepted. If you restore SwiftFloris on a different phone, import it again. The private copy lives in `noBackupFilesDir/prediction/gemma.gguf`.

## How a prediction reaches the Smartbar

```mermaid
flowchart TD
    K["SwiftFloris text input"] --> G{"Eligible text and suggestions enabled?"}
    G -->|No| S["Skip multilingual inference"]
    G -->|Yes| M{"Typing mode"}
    M -->|English| E{"English engine"}
    M -->|Mixed| D{"Recent Banglish or Bengali script?"}
    D -->|No| E
    D -->|Yes| W["English and Banglish WMLM"]
    M -->|Banglish or Bangla Phonetic| W
    E -->|Default| O["ONNX"]
    E -->|GGUF selected| L["Gemma or Hypa whole-word search"]
    L -->|No usable result| O
    W -->|No usable result| Q["Cached Banglish word pairs and triples"]
    Q -->|No match| O
    Q --> R
    L --> R["Rank candidate words and phrases"]
    O --> R
    W --> R
    P["Local dictionary, learned pairs and triples"] --> R
    R --> B["Display Latin or Bengali candidates for the selected mode"]
    B --> T["Optional English context score for right slot"]
    T --> A["Smartbar"]
```

SwiftFloris considers up to eight preceding words in the current sentence. In Mixed mode, a Bengali word or recognized Banglish spelling among the last three words selects the bilingual route. Otherwise the keyboard uses the English route. Mixed detection works word by word and can miss unfamiliar spellings. The default ONNX route targets English (US). GGUF prediction also works with other English subtypes.

| Route | What the engine returns | If a result is missing or late |
| --- | --- | --- |
| ONNX | The existing English forecast and, where appropriate, a second word | Local phrase tables and other available candidates |
| Gemma or Hypa | Up to six scored English words. Whole-word search can join several tokens and accepts English letters and apostrophes. | Try ONNX on empty results or after 350 ms |
| WMLM | Up to eight romanized continuations from the bilingual transformer and word frequency index. Phonetic mode converts candidates for display. | On empty results or after 70 ms, try the loaded index alone, then ONNX |

The budgets cover only the wait for each engine. Total latency also depends on fallback and ranking. A native call can finish after cancellation, but its result cannot replace a newer prediction. The optional [Pixel context scorer](PredictionModels.md#optional-pixel-context-scorer) can adjust the right slot on the English route for English (US). Both GGUF models and WMLM run on the CPU.

When the bilingual engine misses its deadline, `BanglishEngine.quick` checks the preloaded `bn_rom.sfngrams` index for the last one or two words. The pinned data produces 16,397 contexts in 448,883 bytes. This lookup works without native inference. If the index has yet to load or supplies no usable candidates, SwiftFloris tries ONNX.

The [bilingual ranking code](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/wm/BanglishPriors.kt) starts with weights of 0.55 for the neural estimate, 0.20 for word pairs and 0.25 for triples. It discounts sparse counts, repeated words and most single letters. These weights control the initial ranking. They do not measure prediction accuracy. The [forecast filter](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/wm/MultilingualPredictions.kt) then groups recognized spelling variants such as `kaj` and `kaaj`, keeping the higher score.

SwiftFloris combines this forecast with your personal word pairs and triples. Choosing a suggestion can change future rankings through the local learning stores while the neural weights stay fixed.

## Build the optional engines on Windows

Run the commands below in PowerShell at the SwiftFloris root. Start with Git, the [Android build toolchain](REPRODUCIBLE_BUILDS.md), Python 3.10 or later on your PATH, rustup and Cargo. The optional scripts use Android NDK 28.2.13676358 and SDK CMake 3.22.1 with Ninja independently of the standard Gradle build. If your Android SDK lives elsewhere, adjust the two paths. The first build needs a network connection to fetch the pinned sources and model.

The WMLM script uses `git archive` to extract the model reader, vocabulary, sorting, dot product and test helpers from a pinned [WM Keyboard revision](https://github.com/wasi-master/wmkeyboard/tree/024e6d7693f5d2c4ce6e51360a04264923c9a786). It runs host Rust tests before compiling the Android libraries. If you already have a local repository containing this commit, skip the clone and pass that repository's path to `-Source` below. No WM app installation is needed.

```powershell
git clone --no-checkout https://github.com/wasi-master/wmkeyboard.git ./build/wm-source
```

Build both native engines before Gradle packages the app. Use `arm64-v8a` for an ARM64 phone and `x86_64` for an x86-64 emulator.

```powershell
$ndk = "$env:LOCALAPPDATA/Android/Sdk/ndk/28.2.13676358"
$cmake = "$env:LOCALAPPDATA/Android/Sdk/cmake/3.22.1/bin"
rustup toolchain install 1.99.1
rustup target add --toolchain 1.99.1 aarch64-linux-android x86_64-linux-android
./utils/wmlm/build.ps1 -Ndk $ndk -Source (Resolve-Path ./build/wm-source).Path
./utils/gguf/build.ps1 -Ndk $ndk -CMakeBin $cmake -Abi arm64-v8a
./utils/gguf/build.ps1 -Ndk $ndk -CMakeBin $cmake -Abi x86_64
./gradlew.bat :app:assembleDebug
```

- **Bengali phonetics** uses the packaged lexicon with 29,693 Latin spellings. See [lexicon generation](../utils/bangla/README.md) to refresh it from a checked-out source tree.
- **WMLM** uses the [Rust build script](../utils/wmlm/build.ps1) to compile `libsfwmlm.so` for both architectures. The [data preparation script](../utils/wmlm/prepare.py) verifies the [bilingual model](https://github.com/wasi-master/wmkeyboard-data/blob/801f31a4e314999b586ca6f5162396f65de17bc0/data/bn/bn_rom_context.wmlm) and builds a separate word pair and triple index. Both `bn_rom_context.wmlm` and `bn_rom.sfngrams` go in `app/src/main/assets/offline/`. The runtime checks the 10,801,084-byte model's SHA-256 digest before loading it.
- **GGUF prediction** uses the [CMake build script](../utils/gguf/build.ps1) to compile `libsfgemma.so` against [llama.cpp b11951](https://github.com/ggml-org/llama.cpp/tree/a71c00f0bb2d60a4a52837d80baa534b651ebd91). The script clones its pinned source into `build/gguf/llama`. The model itself is imported after installation.

Generated native libraries live under `app/src/main/jniLibs/<abi>/`. The native libraries and optional model files are ignored by Git. Recreate the desired artifacts before building an APK from a clean checkout.

## Check a build

To check the GGUF bridge on Windows, build the Android library first so the pinned llama.cpp sources are present. With desktop CMake on your PATH, Visual Studio C++ Build Tools installed and `JAVA_HOME` set to a JDK, run `./utils/gguf/smoke.ps1 -Model ./build/gemma-3-270m-Q8_0.gguf` using a local copy of the supported file. The script checks the digest and exercises the desktop JNI bridge with synthetic prompts. Test the APK separately on each target architecture.

### Troubleshooting

- **English and Banglish model unavailable in this build** means you should check for both `assets/offline/bn_rom_context.wmlm` and `lib/<abi>/libsfwmlm.so` inside the APK. The phonetic dictionary is packaged separately.
- **GGUF prediction requires a compatible native runtime** means you should check for `lib/<abi>/libsfgemma.so`. Downloading the model alone cannot supply the native code.
- **ONNX is selected but English predictions differ** can indicate that the optional English asset is absent. Supply the compatible `en_US.lm` in `app/src/debug/assets/offline/` or `app/src/release/assets/offline/` before building the corresponding variant. [Prediction models](PredictionModels.md) describes how the keyboard uses local history without this asset.
