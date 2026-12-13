# Verification and reproduction

[Migration](SwiftKeyMigration.md) · [Prediction models](PredictionModels.md) · [Backup and recovery](LearningBackup.md) · [Keyboard, lighting and audio](KeyboardExperience.md) · **Verification**

Run the following from the repository root on Windows with the Android build environment installed. Remove `--offline` on a first build if Gradle dependencies are missing. A clean checkout excludes the local English asset. The focused tests use synthetic inputs and do not require a personal export.

```powershell
$tests = @(
    'ime.dictionary.DictionaryImporterTest'
    'ime.nlp.SwiftKeyCandidateRankerTest'
    'ime.nlp.CandidateSignalAssemblerTest'
    'ime.nlp.latin.OfflineContinuationsTest'
    'app.AppPrefsPartitionTest'
    'ime.input.KeypressSoundPackTest'
    'ime.dictionary.LearningSnapshotTest'
    'app.settings.advanced.LearningArchiveTest'
    'ime.keyboard.FluentSymbolRowsTest'
    'ime.dictionary.PendingLearnedWordsTest'
    'ime.dictionary.PersonalDictionaryImportBatchTest'
    'ime.dictionary.PersonalNgramRecencyTest'
)
$filters = foreach ($test in $tests) {
    '--tests'
    "dev.patrickgold.florisboard.$test"
}
.\gradlew.bat --offline :app:assembleDebug :app:testDebugUnitTest @filters
```

The documentation verification run passed **143 focused tests** and assembled the debug APK. This is a subset of the project suite. The tests cover format parsing, personal dictionary import, ranking, recency, pending sightings, replay, archive integrity, defaults, symbol rows and sound grouping. They do not measure Microsoft parity or run a live two-phone synchronization cycle.

The Android emulator test selected the SwiftFloris debug input method, saved an encrypted copy and reopened it. A subsequent unencrypted test independently checked the digest and counted 15 dictionary rows, seven pending sightings, three pair entries and two triple entries. After disconnecting the folder, the standalone restore picker reported zero changes against the same data. A separate automated round trip restored words, pending sightings and both phrase orders into empty test stores, compared the re-encoded payload and checked that replay added zero entries. This separates the Android picker check from the empty-store recovery test. The temporary test archive was removed.

To repeat the UI check, choose an empty test folder, back up a synthetic shortcut and repeated phrase, disconnect, then use the standalone picker. Test a wrong passphrase and a damaged duplicate without modifying the original. For Carbon, hold a letter, release it and rapidly tap adjacent keys. Check that the faces return, gaps stay dark and Enter has no idle reflection with its switch off. For symbol sizing, switch repeatedly between the two symbol pages while watching the top edge.
