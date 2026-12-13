# Bengali phonetic lexicon

SwiftFloris reads `app/src/main/assets/ime/bangla/phonetic.tsv` locally when a bilingual typing mode starts. The app needs no network connection, additional dictionary installation or native transliteration library. The Latin layout feeds a Kotlin transliterator and the same lookup table supplies spelling suggestions, including informal forms that omit vowels. An early set of common words works while the table loads.

## Rebuilding the asset

Use a JDK, the Kotlin command-line compiler and a local checkout of [WM Keyboard at 024e6d7](https://github.com/wasi-master/wmkeyboard/tree/024e6d7693f5d2c4ce6e51360a04264923c9a786) alongside SwiftFloris. From the SwiftFloris project root run the following PowerShell commands.

```powershell
$src = "app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/wm"
$jar = Join-Path $env:TEMP "build-bengali-lexicon.jar"
kotlinc "$src/BengaliRules.kt" utils/bangla/BuildLexicon.kt -include-runtime -d $jar
java -jar $jar ../wmkeyboard
./gradlew.bat :app:testDebugUnitTest --tests dev.patrickgold.florisboard.ime.nlp.wm.BengaliPhoneticTest
```

The source data in that checkout comprises the following files.

- `app/src/main/assets/dictionaries/bn_rom.tsv` contains conversational variants from the WM romanized Bengali frequency list and BanglaTLit TrickBD annotations by Farhan Ishmam and contributors.
- `app/src/main/assets/dictionaries/en_bn.tsv` contains loanwords and imports from the OmicronLab Avro Keyboard autodictionary.
- `app/dictionaries-src/bn.txt` supplies Bengali frequency estimates. `app/dictionaries-src/en.txt` identifies English spellings for conservative mixed-mode conversion.

The builder uses the same romanization and phonetic folding as the keyboard. It reads only the shipped data files. No personal vocabulary, chats, clipboard history or device backups enter this table.

## How lookup works

The generated file has 29,693 Latin spelling keys and 38,809 completion prefixes. The builder incorporates 20,765 distinct Bengali dictionary words. Every row begins with a one-character namespace and an ASCII lookup key. The remaining columns hold ranked suggestions. The table is sorted by key, uses UTF-8 and has LF line endings.

| Namespace | Data |
| --- | --- |
| a | Spellings available for automatic recognition in mixed mode |
| x | Spellings available in phonetic mode, including ambiguous English and loanwords |
| f | Sound-alike Bengali alternatives ranked by frequency |
| p | Latin completions ordered by chat usage and dictionary rank |

During preload, the engine stores the byte array and line offsets. Each lookup uses binary search and decodes only the row it needs. A small list of frequent Bengali chat words takes priority over ambiguous English entries. The raw Avro-style spelling remains available when a conversational form leads, as with `asi` giving আছি and আসি. Explicit capitals inside a word select the phonetic rule, for example `valO` giving ভালো. A recognized stem can also combine with common inflections such as `boigulote` giving বইগুলোতে.

Mixed mode cannot reliably resolve every ambiguous name, short word or regional spelling. Reverse romanization maps several spellings to one common form. The keyboard retains the original Latin input when available for learning.
