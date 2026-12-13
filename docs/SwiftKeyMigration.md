# SwiftKey migration and local learning in SwiftFloris

**Migration** · [Prediction models](PredictionModels.md) · [Backup and recovery](LearningBackup.md) · [Keyboard, lighting and audio](KeyboardExperience.md) · [Verification](MigrationVerification.md)

This guide describes the changes in [1e0c56acd](https://github.com/ahnafnafee/SwiftFloris/commit/1e0c56acd) and [7daa53e34](https://github.com/ahnafnafee/SwiftFloris/commit/7daa53e34) relative to `4dd9833d2`. It covers the import path, offline comparison, continued learning, recovery, keyboard layout, lighting and audio. All worked examples use invented data.

**What follows you to a new phone?** A learning backup carries your internal word list and SwiftFloris's learned prediction tables. The optional English neural model belongs to the installed build. Two phones with identical personal data can still offer different predictions if their builds, locales, field types or settings differ.

## How the parts fit together

```mermaid
flowchart TD
    Z["Original SwiftKey ZIP"] --> V["vocabulary.txt"]
    Z --> D["dynamic.lm"]
    V --> W["Internal dictionary"]
    V --> M["Match decoded words"]
    D --> M
    M --> P["Personal pairs and triples"]
    T["New typing"] --> G{"Learning allowed?"}
    G -->|Yes| W
    G -->|Yes| P
    G -->|No| R["Break learning chain"]
    W --> B["Learning backup"]
    P --> B
    P --> S["Rank next words and phrases"]
    N["Optional English graph in local build"] --> S
    W --> C["Complete a word being typed"]
    S --> K["Suggestion strip"]
    C --> K
```

The arrows distinguish the two inputs to prediction. The personal tables change with use. The English graph is a build asset. The backup captures the personal side of this diagram.

## Migration and recovery

| What you have | What to select | What it recovers |
| --- | --- | --- |
| OneDrive ZIP containing a matching word list and model | Import the ZIP twice using the two commands below | Words first, then supported word sequences |
| `vocabulary.txt` or a supported older JSON export | Personal dictionary import | Dictionary entries. A word list alone gives no evidence about word order |
| Standalone `dynamic.lm` | Locate the matching vocabulary from the same export and put both in one ZIP, in the same directory | Supported US English patterns after validation |
| SwiftFloris `.sflearn` | **Backup and restore → Restore data → Learning and dictionary → Choose .sflearn file** | Internal words, shortcuts, pending sightings, learned pairs and triples, rejection counts and timestamps |
| General SwiftFloris settings archive | The standard restore file selector | The sections included by that backup. Keep a separate learning copy |

### Import from SwiftKey

1. Keep the original export intact. Enable the internal SwiftFloris dictionary and select US English for this prediction path. Romanized Bengali can use the Latin keyboard with this locale.
2. In **User dictionaries → Manage internal user dictionary**, open the overflow menu and choose **Import**. Select the ZIP or word list. Review the import summary.
3. In the same menu choose **Import SwiftKey predictions (US English ZIP)** and select the matching ZIP. The import needs exactly one entry named `dynamic.lm` and a sibling `vocabulary.txt`. Preserve case. Additional directory levels are fine.
4. Enable next-word prediction. In a normal text field, enter a complete familiar word followed by a space. Compare that with the same characters before the space. The latter tests prefix completion.
5. Save a learning backup after migration. Retain the original ZIP separately if you want to preserve information that SwiftFloris does not import.

If import reports unsupported data, check the locale, the vocabulary header and whether the files came from the same export. A ZIP with several dynamic models is ambiguous. The importer checks the CRC, lengths and structural markers. It rejects incomplete data and a model with no matching patterns. Retrying a partially saved import skips existing continuations. Reimporting a ZIP does not refresh old counts or undo explicit rejections.
