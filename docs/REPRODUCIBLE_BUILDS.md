# Kotha Reproducible Builds

Kotha pins every build input so the same commit produces the same APK payload, apart from the signature.

## Pinned toolchain inputs

| Input | Pin location | Current version | SHA-256 / verification |
|---|---|---|---|
| Gradle distribution | `gradle/wrapper/gradle-wrapper.properties` | 9.7.1 | `distributionSha256Sum=acd53f1e...` |
| Android Gradle Plugin | `gradle/libs.versions.toml` `[versions] android-gradle-plugin` | 9.3.2 | resolves to a fixed Maven artifact |
| Kotlin | `gradle/libs.versions.toml` `[versions] kotlin` | 2.4.10 | fixed Maven artifact |
| KSP | `gradle/libs.versions.toml` `[versions] ksp` | 2.3.11 | fixed Maven artifact (KSP 2.x has its own release cadence; version no longer tracks Kotlin 1:1) |
| Build Tools | `gradle/tools.versions.toml` `buildTools` | 37.0.0 | fixed Android SDK component |
| NDK | `gradle/tools.versions.toml` `ndk` | 29.0.14206865 | fixed Android SDK component |
| JDK | `gradle/tools.versions.toml` `jdk` | 17 | enforced by `compileOptions { sourceCompatibility = JavaVersion.VERSION_11 }` and `kotlin { compilerOptions { jvmTarget = JVM_11 } }`; build container uses `setup-java@v4 java-version: 17 distribution: temurin` |
| CMake | `gradle/tools.versions.toml` `cmake` | 4.1.2 | fixed |
| cmdline tools | `gradle/tools.versions.toml` `cmdlineTools` + `cmdlineToolsChecksum` | 14742923 | SHA-256 pinned |
| Rust toolchain | `gradle/tools.versions.toml` `rustToolchain` | 1.93.0 | dormant pin retained for future out-of-tree native addons; `:app` ships no Rust today (the `:lib:native` placeholder was dropped in v1.8.185) |

All Compose / library dependencies live behind `gradle/libs.versions.toml` version refs: no transitive `+` or `latest.release` selectors.

The Compose BOM is applied as an `enforcedPlatform`, which is what makes that true for Compose. It was not true before: four Compose Multiplatform dependencies (`aboutlibraries-compose-m3`, `jetpref-datastore-ui`, `jetpref-material-ui`, `material-kolor`) depend on `org.jetbrains.compose.material3`, which constrains `androidx.compose.material3:material3` to a pre-release alpha, and ordinary conflict resolution picked that alpha over the BOM's stable pin. The app shipped against a Material 3 version no file here named. `./gradlew :app:verifyComposeBomAuthority` fails the build if any `androidx.compose` artifact resolves to a pre-release version again.

## Check a build

Build the release APK twice from clean checkouts of the same commit, with build caches off, and compare the payloads:

```bash
./gradlew :app:assembleRelease --no-build-cache --rerun-tasks -Dorg.gradle.caching=false -Dkotlin.caching.enabled=false

apkdiff() {
  unzip -p "$1" classes.dex | sha256sum
  unzip -p "$1" resources.arsc | sha256sum
  unzip -l "$1" | sort
}
apkdiff first.apk  > a.txt
apkdiff second.apk > b.txt
diff a.txt b.txt && echo "Reproducible"
```

`scripts/check-kotlin-build-cache-cve-guard.py` fails a release build that drops the cache-off flags while the Kotlin compiler still has the build-cache CVE. Remove that mitigation once the project moves to a Kotlin 2.4.20+ compiler with the fix and a matching KSP release.

## What can still drift

- **APK signing**: the release keystore is private, so compare payloads, not signed files.
- **Build timestamps**: AGP writes deterministic ZIP timestamps by default, and Kotha does not override them.
