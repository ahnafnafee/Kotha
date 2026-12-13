# Back up, sync and restore

[Migration](SwiftKeyMigration.md) · [Prediction models](PredictionModels.md) · **Backup and recovery** · [Keyboard, lighting and audio](KeyboardExperience.md) · [Verification](MigrationVerification.md)

In **Backup and restore → Back up data → Learning and dictionary**, choose a writable directory through Android's folder picker. Select **Encrypt** or **Use without encryption**. Connecting immediately merges compatible copies and writes the current learning state if changed. **Sync now** runs on demand. The optional background task requests a 15-minute interval from WorkManager. Android may defer it. Verify the status and time after the first run.

A local directory is sufficient for recovery on one phone. For two devices, both need access to the same files, for example through a removable drive or a folder mirrored by a tool you choose. SwiftFloris does not transport files between unconnected directories. The storage provider controls where the directory resides. Select local device storage if you want files to stay there.

## File lifecycle

```mermaid
sequenceDiagram
    participant A as Phone A
    participant F as Selected folder
    participant B as Phone B
    A->>F: Read latest compatible copies
    A->>A: Merge and capture local learning
    opt Payload changed
        A->>F: Write new generation
        F-->>A: Read back file and check name
        A->>F: Prune older verified copies from A
    end
    Note over F,B: Both devices need access to the files
    B->>F: Select a single learning file
    F-->>B: Return archive
    alt Encrypted
        B->>B: Authenticate using original passphrase
    else Unencrypted
        B->>B: Confirm trust and verify checksum
    end
    B->>B: Validate complete payload and merge
    Note over B: Standalone restore does not enable sync
```

This sequence illustrates the intended two-device workflow. The verification section distinguishes the device checks from the automated tests.

## What the file contains

[LearningSnapshot](../app/src/main/kotlin/dev/patrickgold/florisboard/ime/dictionary/LearningSnapshot.kt) captures the internal database rows, pending sightings, and per-locale pair and triple tables with accepted and rejected continuations. A row includes the word, frequency, locale and shortcut. Each continuation includes its count and last-seen timestamp. The first snapshot format remains readable. The second adds a section for pending sightings when present. The payload limit is 16 MiB, with up to 150,000 dictionary rows and 128 locales per store. A snapshot exceeding a bound can fail even if the individual tables fit in memory.

The snapshot excludes Android's system dictionary, the original SwiftKey files, static English graph, clipboard, sound files, theme preferences and raw editor text. Words and short sequences can still be sensitive. General settings backup and learning backup are separate controls. The general backup button alone does not produce a learning archive.

[LearningFolder](../app/src/main/kotlin/dev/patrickgold/florisboard/app/settings/advanced/LearningFolder.kt) uses two explicit formats with the same `.sflearn` extension.

| Format | File identification and protection |
| --- | --- |
| Encrypted | `SwiftFloris-` filename prefix and `SFLearn1` header. PBKDF2-HMAC-SHA256 with 210,000 iterations, a random 16-byte salt and a 256-bit key. AES-GCM uses a random 12-byte nonce, authenticated header and 128-bit tag |
| Unencrypted | `SwiftFlorisPlain-` prefix and `SFPlain1` header. A SHA-256 digest detects accidental changes. Anyone with access can read or rewrite both the content and digest. This is a binary archive, not a CSV |

Encrypted sync remembers a protected passphrase on the device using the app's Tink and Android Keystore helper. Keep a separate recovery copy of the passphrase. A replacement device cannot reconstruct it from the backup. A failed key read does not silently switch to unencrypted writes. The two formats sync separately. Changing mode leaves previous files in place. To use a different passphrase, choose a fresh directory and verify recovery there before retiring the old copies.

## Merge behavior and failure cases

* Each installation uses a random writer ID. Sync reads the newest matching generation per writer, merges other writers' data and compares its own latest payload before writing. A manual restore can also read an older local generation.
* A write creates a new file. SwiftFloris reads it back and checks the directory entry before pruning older generations. The normal retention target is three copies per writer and format. Failed deletion or verification can leave extra files. Disconnecting forgets local sync settings and can result in a new writer ID next time.
* Dictionary identity uses word, normalized locale and shortcut. Existing local IDs survive. The stronger frequency wins. For the same phrase, count and timestamp use independent maxima. A newer acceptance can supersede an older rejection. Pending sightings are merged as a bounded set.
* Maxima make replay safe but can undercount simultaneous learning on different phones. Deletions do not propagate. Another writer can reintroduce a forgotten word. At capacity, new contexts or continuations can be skipped to protect local entries. A successful merge is not proof of identical stores.
* The decoder checks the entire payload before applying it. Dictionary changes use a database transaction. The per-locale files and pending store persist separately, so a storage failure can leave a partial merge. Keep the source file and retry after resolving the failure. A malformed latest generation can block sync. Use the standalone picker to recover an earlier good copy.

## Recover without a sync connection

1. Enable the internal dictionary. Open **Restore data → Learning and dictionary → Choose .sflearn file**. Use the learning picker even if the regular settings restore controls also appear on the screen.
2. Select one file. Supply its original passphrase for encrypted data. For an unencrypted file, confirm only if you trust its source. This operation merges and does not enroll the folder for future writes.
3. Check the reported changed-entry count. Replaying an unchanged copy can report zero. Check a known shortcut and a complete phrase after a space in the same locale, then reopen the keyboard and repeat.
4. If suggestions differ, check next-word prediction, incognito, the active input method, language, optional asset availability and elapsed time. A recovered low-count pair can remain below the display threshold.
