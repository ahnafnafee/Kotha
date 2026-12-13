# How SwiftFloris learns and ranks predictions

[Migration](SwiftKeyMigration.md) · **Prediction models** · [Multilingual typing](MultilingualTyping.md) · [Backup and recovery](LearningBackup.md) · [Keyboard, lighting and audio](KeyboardExperience.md) · [Verification](MigrationVerification.md)

## What was compared offline

The investigation asked three different questions. Which word does each numeric ID name? Which sequences of those IDs have positive weights? Which candidate does the keyboard actually display in each position? Answering the first two reconstructs useful personal history. The third also depends on general language predictions, context, candidate filtering and presentation order.

The reference was SwiftKey running on a temporarily offline OnePlus with an existing personal profile. The connected Pixel did not expose the same private files. Device-side observations included the visible suggestions, the files available on the OnePlus and process mappings for the native Fluency bridge and ONNX Runtime. Static inspection of the supplied Android package and the English language file helped identify the model containers. The local analysis setup included the missing JADX component for Rea. The test restored connectivity and returned the debugging shell to normal privileges. Normal import and typing require neither root nor the analysis tools.

| Evidence | Supported conclusion | Limit |
| --- | --- | --- |
| A separate word list, dynamic model and English language file | Word membership, weighted personal sequences and general English inference can be examined separately | File names alone do not establish how the runtime combines them |
| Matching decoded words in the companion list and coherent paths in the tree | The supported dynamic data can seed local pairs and triples | A stored weight is not a verified count of literal keystrokes |
| A 20,000-entry vocabulary and executable ORT graph in the tested English file | The local debug build can compute an independent next-word forecast | A mapped library does not prove which graph ran for any one suggestion |
| Suggestions persisted with connectivity off | The observed predictions could be produced locally in that session | This does not establish how earlier sync affected the profile or what was cached |

No process heap snapshot was used to recover live learning state. Whether SwiftKey held newer, unflushed weights in memory remains unresolved. The fork implements its own scoring and persistence. The comparison did not recover Microsoft's native ranking implementation, fit a statistical correlation coefficient or establish equivalent behavior across languages.

### How the comparison informed the implementation

The exploratory comparison covered 27 reference prompts across short Banglish questions, pronoun-led prefixes, longer conversational fragments and general English. The emulator used a filtered local fixture to exercise relevant branches. The prompts, personal continuations and device files are excluded from this guide. The comparison was useful for finding failure modes. It was not a blinded evaluation, and there is no measured overall match percentage.

* **The first failure was about order.** A familiar short word could be present in the dictionary while its expected continuation was absent. The next step was to inspect the paired model and vocabulary, since a dictionary frequency cannot describe what follows a word.
* **The second failure was about phrases.** The reference could show a one-word continuation beside a two-word phrase beginning with the same word. Looking only at the best pair loses that second alternative. The fork now checks whether the leading branch has a strong continuation of its own.
* **A preceding word changed the answer.** Adding unrelated history before an otherwise familiar suffix sometimes changed the middle prediction. The English path therefore considers up to eight preceding words and treats a matching two-word context differently from an isolated pair.
* **The order drifted as the test keyboard learned.** A near tie could flip after another use. Bounded lookahead lets a stronger second word break a close tie. This rule can still diverge from SwiftKey after more typing.
* **Position matters.** The local build reproduced the three visible slots for selected short prompts, including a phrase in the center. Other prompts differed. A matching set in the wrong order is a different result for a user who taps the middle key.

### A reproducible comparison protocol

Use synthetic profiles or keep the working material outside version control. Record the build, keyboard selected by Android, locale, number of slots, field type, case, punctuation and trailing space. Disable autocorrection during the comparison. Confirm that each keyboard is in ordinary mode, then repeat a separate privacy check in incognito. Use the same text field and reset it between probes.

1. Preserve a baseline learning copy. For exact repeatability, start each run in an isolated clean test profile. Restoring a backup merges with later learning and cannot rewind it.
2. Test an empty field, a partial word, a complete word with a space, two complete words and the same suffix after unrelated history. Include accented text, mixed English and Romanized Bengali, unknown words and common English phrases.
3. Record **left, center, right** independently. Keep a two-word suggestion in one slot. Record whether the result came before or after committing a candidate. Avoid accepting suggestions during the baseline.
4. Compare a word-list-only profile, a profile with imported pairs and triples, and the same profile with the optional English asset. Repeat after learning a synthetic phrase, rejecting a continuation and restarting the keyboard. Keep device clocks comparable because ranking uses wall time.
5. For a future quantitative study, report exact center matches, exact ordered triples, shared candidates and phrase matches separately. Keep tuning prompts separate from held-out prompts. Treat a missing candidate and an empty slot explicitly.

## From bytes to a local prediction

### 1. Resolve IDs by word identity

[DictionaryImporter](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/DictionaryImporter.kt) recognizes the word-list header, skips introductory comments and blank lines, trims entries and assigns frequency 128 with no locale or shortcut. The export supplies none of those fields. Its line numbers are unsuitable as model IDs.

[SwiftKeyModel](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/SwiftKeyModel.kt) reads the supported little-endian Fluency v7 variant. It checks the outer `flue` block, the `voca` section, the version markers and a single `en_US` locale. The model contains a byte area and one length per ID. The decoder advances through that area using the lengths and the format's ID-dependent byte transformation. For every ID it checks exact membership in the companion vocabulary **before** normalizing the token. An unmatched token leaves an empty slot. Removing it would shift all subsequent IDs.

The parser skips the per-ID float area and reads the weighted `dmap` tree depth first. Each branch contributes one ID and a nonnegative weight. Zero terminates a sibling list. The decoder checks ordering, bounds, depth, node count, closing tags and end of input. It accepts up to 65,536 vocabulary slots and 500,000 nodes for this variant. Only positive-weight paths with two or three fully matched words become patterns. The parser traverses longer paths within its depth bound without adding them to the two local tables.

### Example of a vocabulary match

```mermaid
flowchart LR
    I["Dynamic tree IDs 17, 42, 93"] --> L["Look up each ID in its own model vocabulary"]
    L --> A{"All words in companion list?"}
    A -->|No| X["Skip the affected path, preserve ID positions"]
    A -->|Yes| T["meet, near, station"]
    T --> B["Pair node weight 100"]
    T --> C["Triple node weight 30000"]
    B --> H["meet predicts near, count 7"]
    C --> J["meet near predicts station, count 12"]
```

The ID values are illustrative. A pair requires a positive weight on its own node, even when a deeper triple exists.

### 2. Translate weights into evidence that new typing can change

Patterns are processed strongest first. The initial local count is `min(24, 2 + round(ln(weight)))` for positive integer weights. The initial timestamp is import time in milliseconds minus the pattern's zero-based rank. That millisecond offset preserves order when logarithmic compression creates a tie. It represents synthetic recency, so the original typing date cannot be reconstructed from it.

| Synthetic decoded path | Weight | Local representation | Seed count |
| --- | ---: | --- | ---: |
| meet → near | 100 | pair context `meet`, candidate `near` | 7 |
| meet → outside | 20 | pair context `meet`, candidate `outside` | 5 |
| meet → near → station | 30,000 | triple context `meet near`, candidate `station` | 12 |

These are separate observations. The third row allows the keyboard to extend `near` to `near station`. It does not add 12 to the first row. A strong extension alone does not guarantee that the combined English path will choose this phrase. The first branch must also pass the applicable selection rules.

Each store skips existing candidates, rejected candidates and additions beyond capacity. The import preserves local learning. The pair and triple stores flush independently, so an interrupted import can require a retry.

### 3. Learn from ordinary use

[KeyboardManager](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/keyboard/KeyboardManager.kt) checks the internal dictionary setting, the field variation, incognito state and the committed token. A refused word breaks the learning chain. Editor changes, private-mode transitions and language boundaries prevent joining unrelated words. With next-word prediction enabled, a committed word can update the preceding word's pair and the preceding two words' triple.

[DictionaryManager](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/DictionaryManager.kt) handles word admission separately. An unfamiliar typed word normally waits for a repeat. Known words and explicit choices can be learned immediately. [PendingLearnedWords](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/PendingLearnedWords.kt) keeps up to 1,000 first sightings. That distinction explains why a just-typed word can affect a phrase before appearing as a permanent dictionary entry.

| Store per locale | Context limit | Next words per context | Rejected contexts × alternatives |
| --- | ---: | ---: | ---: |
| [Pairs](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/PersonalBigramStore.kt) | 8,192 | 32 | 2,000 × 24 |
| [Triples](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/PersonalTrigramStore.kt) | 20,480 | 24 | 4,000 × 24 |

Learned counts saturate at 1,000 and rejection counts at eight. For the ranked lists the raw count must be at least two and the rejection-adjusted count at least one. The rejection discount is `max(0.05, 1 / (1 + 4 × rejectionCount))` within the supported count range. [Recency](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/PersonalNgramRecency.kt) orders eligible continuations by `count × 0.5^(ageDays / 21) × discount`. A count of eight at 21 days has the same decayed score as four today before any rejection discount. The eligibility check is separate from decay. Dated entries beyond 365 idle days are excluded. Legacy undated rows receive special handling.

When pruning a full table, up to one eighth of the retained slots favor recent activity from the last week. This gives fresh phrases room alongside imported high counts. Relearning a continuation can clear its rejection. The model-assisted path also filters out choices carrying a rejection penalty, including the second part of a phrase.

### 4. Combine personal evidence with the optional English model

[OfflineEnglishModel](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/latin/OfflineEnglishModel.kt) reads the packaged asset `offline/en_US.lm`. Local builds can supply this file in `app/src/debug/assets/offline/en_US.lm` or `app/src/release/assets/offline/en_US.lm`. Check the APK for `assets/offline/en_US.lm` before comparing build variants. The repository excludes the asset, personal vocabulary, dynamic model and learning archives. A clean checkout can build and use local history without the asset. A model supplied in a dictionary ZIP is never loaded as executable neural inference data.

The English file has its own vocabulary. The loader expects 20,000 entries beginning with `[BOS]`, `[EOS]` and `[UNK]`, then locates the embedded `ORTM` graph. Its word IDs have a separate meaning from the personal tree IDs. Both sources meet at decoded text. Matching the same integer across files would associate unrelated words.

[LatinLanguageProvider](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/latin/LatinLanguageProvider.kt) enters this path for next-word prediction in a non-private US English session with a previous word and at least three available slots. It collects up to eight preceding words in order. Each is looked up lowercase first, then as written, with unknown ID 2 as a fallback. The ONNX Runtime Android dependency is 1.20.0. The session uses a single intra-op thread. It receives a batch of one integer sequence named `input_ids`. The loader retains the six highest finite outputs starting with a letter and exponentiates the scores. The code treats these values as probability-like ranking signals. Their calibration was not independently measured.

The graph stays fixed. Typing updates the local tables. [OfflineContinuations](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/latin/OfflineContinuations.kt) consults up to eight pair and eight triple alternatives and uses the following implementation choices. The fork uses these thresholds as heuristics. Microsoft’s thresholds remain unknown.

| Decision | Rule in this revision |
| --- | --- |
| Which personal list is primary? | With one preceding word, use pairs. With more history, use triples. This avoids blindly repeating the same pair for every longer prefix |
| When is a triple strong? | A single available candidate, or a leading score of at least 8.5 with a margin of at least 0.9 |
| When is a pair strong? | A single available candidate, a score of at least 13.5, or at least 12.5 with fewer than eight alternatives |
| When can local history lead? | An eligible primary candidate, top neural score below 0.15 and either strong triple evidence or no triples with strong pair evidence. A unique triple scoring at least 8.5 can lead when the neural score is below 0.40 |
| When can lookahead change the lead? | For a personal single-context lead, examine up to three rivals within 1.1 points. The rival's extension needs at least 11.5 and must improve on the current extension by more than 1.5 |
| When can the graph extend a phrase? | Append the top word and run a second inference except for a single unknown input. Keep the second word at a conditional probability of at least 0.15 |
| When can local evidence extend a phrase? | Look up the triple formed by the last context word and candidate. Require an extension score of at least 11.5, or at least 7.5 for a personal lead with only one primary choice |

The combiner puts a qualifying phrase before its first word, suppresses repeated identical lead and tail words, and deduplicates choices case-insensitively. It can include a strong alternative for an unknown last token. For an all-model list of at least three next-word candidates, [SwiftKeyCandidateRanker](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/SwiftKeyCandidateRanker.kt) puts rank one in the middle and rank two on the left. For example, internal order `near station | near | outside` displays as `near | near station | outside`. This avoids applying the history bonus twice. A model candidate is ineligible for automatic commit.

If the asset is absent, incompatible or fails to run, this path becomes unavailable for the process. The provider can still consult learned triples, pairs and other existing candidates. Where there is no direct triple hit it can examine the first four pair branches for a two-word phrase. Mid-word completion has a separate path. A differing prediction on a clean build is therefore a reason to check which path is active before diagnosing data loss.

### Trace one decision with numbers

Consider a synthetic fixture in which the only preceding word is `meet`. Assume all entries are fresh and unrejected. The candidate `near` has score 14 and `outside` scores 13. The top neural alternative is `again` at 0.08. These numbers describe a separate fixture with more history than the seed example above.

1. The pair list qualifies because 14 exceeds 13.5. The neural score is below 0.15, so the initial lead is `near`.
2. Suppose `meet near → station` scores 9 and `meet outside → school` scores 12. The rival is only one point behind, inside the 1.1 window. Its extension clears 11.5 and beats the original extension by more than 1.5.
3. The new lead is `outside`. The combiner emits `outside school` first, then `outside`, then the leading neural alternative `again`. With three model-only slots, the strip reads **outside | outside school | again**.
4. Change only the neural score to 0.20. The personal override now fails. The lead becomes `again` and the graph does not attempt a second inference because 0.20 is below 0.40. This change requires no edits to the stored phrase counts.

The fixture shows why looking up the largest pair count alone cannot reproduce the middle key. The same personal data can lead to a different result after a change in the preceding text or the general forecast.

### From editor text to three positions

```mermaid
flowchart TD
    A["Editor text"] --> B{"Still typing a word?"}
    B -->|Yes| C["Prefix completion path"]
    B -->|No| D{"Next-word suggestions allowed?"}
    D -->|No| E["No next-word candidates"]
    D -->|Yes| F{"US English with context, three slots and optional model?"}
    F -->|No| G["Local triples, pairs and fallback candidates"]
    F -->|Yes| H["Score up to eight previous words"]
    H --> I["Compare neural score and personal evidence"]
    I --> J["Check second word and rejections"]
    J --> K{"At least three model choices only?"}
    K -->|Yes| L["Left rank 2, center rank 1, right rank 3"]
    K -->|No| M["General candidate ranker"]
    G --> M
    C --> M
```

## Saved spellings and addresses

The dictionary import supplies spellings and email addresses. The separate **Import SwiftKey predictions** action supplies the word sequences. Import both from the same archive when comparing keyboards. Untagged words supply casing across languages without contributing a frequency to every locale. Editing an untagged word or importing or rolling back a dictionary invalidates the cached spellings.

The Latin provider looks up the original case after scoring normalized words. A saved spelling with internal capitals can restore a brand name. A word with both lowercase and title-case spellings can stay lowercase in ordinary prose. For a saved first name, the keyboard checks up to five learned continuations and the strongest third word for each. A sequence with saved capitals on the middle and last words can put a full continuation in the center. This heuristic depends on evidence in the dictionary. It cannot identify every person or organization from context alone.

After four matching letters, an address can occupy the left slot. The label shortens long addresses, but a tap inserts the full saved value. The address candidate cannot auto-commit. Private and sensitive input sessions skip this personal completion step. Tests use synthetic addresses and names.

The optional English network forecasts next words with ONNX Runtime on CPU. Its graph includes dynamic quantized matrix multiplication, and the personal phrase tables and spelling lookups run separately in Kotlin. An accelerator comparison should measure actual operator placement, warm and cold latency, and top-three agreement on the same input history. Device hardware alone does not establish whether the runtime delegates those operations.

## Optional Pixel context scorer

The primary model keeps up to eight words. A second model estimates the relative strength of English continuations for the last word or a frequent pair. Its training script reads the bundled English context table, normalizes the rows and learns a 256-dimensional basis with randomized subspace iteration. The generated asset has 32,768 word rows, 8,192 pair rows and a 32,768 by 256 output projection. Inputs and weights use unsigned bytes with zero point 128 and scale 1/512. The output uses zero point 64 and scale 1/256.

For an ARM64 Android target, generate both local artifacts before the normal signed release build. The scripts need Python with NumPy and SciPy, and an Android NDK with the ARM64 API 31 compiler. Run these commands from the project root on Windows.

```powershell
python utils/build_tpu_context.py
./utils/build_tpu_native.ps1 -Ndk "$env:LOCALAPPDATA/Android/Sdk/ndk/28.2.13676358"
```

Android loads the optional library on API 31 or later. The native code checks operator support and compiles only for the named google-edgetpu device. Builds without these local artifacts and phones without the device continue to use CPU prediction. The generated files are ignored by Git. Rebuild both when changing the binary format or dimensions.

At a word boundary in eligible US English text, including a pending space after a candidate tap, the keyboard starts a parallel scoring request. It combines the projection with sparse weights from live learned pairs, triples and dictionary membership when personal suggestions are enabled. This keeps personal words outside the generated asset, supports words absent from the projection and lets the dictionary change between requests. The learned words still have to pass the main candidate pipeline. Private, sensitive and password fields skip the auxiliary request.

Only the right slot can change. The alternative needs at least 32 score units and a margin of 16 over the current choice. A personal continuation already in that slot stays there. The CPU publishes its results without waiting for hardware. A busy accelerator skips the request, and a result arriving after publication cannot change a visible target.
