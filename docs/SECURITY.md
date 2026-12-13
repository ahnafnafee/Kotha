# Kotha Security

This document explains Kotha's release-time security posture, the dependency-scanning policy, and how the
"checked on date X" status note for each release is produced.

## At a glance

- Kotha does not request the `INTERNET` permission. The build verifies this with
  `:app:verifyNoInternetPermission`.
- Local sensitive stores use Android platform keys: the SQLCipher personal-dictionary passphrase is wrapped with
  Tink `Aead` and AndroidKeystore-held AES-256-GCM keys.

## Supported scope

Security reports are in scope when they affect the Kotha app, release artifacts, update channel, build
pipeline, bundled data, addon trust path, local storage, backup/restore flow, clipboard handling, IME field-sensitivity
handling, or any other path that can expose typed text, personal dictionaries, clipboard content, local files, signing
trust, or device-local settings.

Reports about upstream dependencies are still useful, but the primary fix usually belongs upstream. File those with
the affected Android, AndroidX, Compose, Kotlin, Room, SQLCipher, Tink, or Gradle project first, then
link the advisory in a Kotha issue if Kotha needs an emergency pin, workaround, or release note.

## Reporting channel

Use [GitHub Security Advisories](https://github.com/ahnafnafee/Kotha/security/advisories/new) for private
reports. If that form is unavailable, open a public GitHub issue with only a minimal summary and ask for private
follow-up before sharing exploit details, crash logs, personal dictionary data, clipboard content, private APKs, or
proof-of-concept files.

Include the affected Kotha version, Android version, install channel, reproduction steps, impact, and whether
the issue requires a malicious app, a crafted local file, physical access, debug tooling, or normal keyboard use.

## Response expectations

Maintainers aim to acknowledge valid reports within seven days, confirm scope and severity before public disclosure,
and keep the reporter updated when a fix needs a release train or upstream dependency change. Confirmed vulnerabilities
receive release-note credit unless the reporter asks to stay anonymous.

## Threat model

Kotha is designed as a no-network keyboard: typed text, suggestions, clipboard history, dictionaries, settings,
and addon audit records stay on the device unless the user explicitly exports or shares them. Optional integrations
are local handoffs to user-installed providers, and sensitive fields suppress risky surfaces such as external voice
handoff. This document focuses on the dependency and supply-chain side of that posture.

## Local key storage

As of v1.8.68, Kotha no longer depends on AndroidX Security Crypto's deprecated
`EncryptedSharedPreferences` APIs. `TinkStringPreferenceCrypto` uses Tink Android `1.23.0`, creates
AndroidKeystore-held AES-256-GCM wrapping keys, and binds ciphertext to the `prefsFile:key` associated-data tuple.
Reads of existing ciphertext do not generate replacement Keystore keys; missing keys fail closed and writes are the
only path that create a new wrapper key.

The helper is used for the SQLCipher personal-dictionary passphrase
(`sqlcipher_passphrase_tink_v1`). The old parallel in-process clipboard-history
Tink store was removed in v1.8.121 after the seventh-pass audit confirmed it was
not on the live IME path; clipboard history is stored through the Room-backed
`ClipboardManager`/`ClipboardHistoryDatabase` path.

Legacy AndroidX encrypted-preference payloads are read only for one-shot migration when their keysets are still
recoverable. The normal runtime dependency is now `com.google.crypto.tink:tink-android`.

## SQLCipher crypto provider watch

Kotha currently uses the stock SQLCipher Android Community AAR. As of
SQLCipher 4.20.0, Zetetic's Android Community build still compiles with
LibTomCrypt (`-DSQLCIPHER_CRYPTO_LIBTOMCRYPT` in the v4.20.0
`sqlcipher/src/main/jni/sqlcipher/Android.mk`), while OpenSSL is the supported
build path for commercial and enterprise non-FIPS packages and custom source
builds. The
provider-removal risk is tracked, but there is no immediate dependency swap in
`:app`; migration experiments and rollback notes stay in maintainer-local
planning docs until they are ready for public review.
## Dependency scanning

Run OSV-Scanner over the Gradle catalog and build files before a release, and fix any HIGH or CRITICAL advisory first.


Release evidence also runs `scripts/check-security-dependency-freshness.py` for security-critical dependencies whose
embedded native baselines are not fully modeled by OSV. The reviewed floors and temporary override records live in
`.github/security-dependency-freshness.json`; each override must name an owner, rationale, and expiry date.

To override a blocking advisory (e.g. not reachable, awaiting upstream fix), add an entry to `.github/osv-overrides.json`
with the advisory `id`, `severity`, `rationale`, `owner`, and `expiry` (YYYY-MM-DD). Expired overrides are ignored and
produce a local warning. The override file is committed and auditable.

Kotha currently publishes local release evidence, APK hashes, and OSV summaries. It does not claim automated
remote attestation or component-inventory generation for current releases.

## What "clean" means

A "0 known vulnerabilities" line in a release body means:

- **Yes:** As of `<release-date>`, the OSV database knew of no CVE affecting any package version on the
  `releaseRuntimeClasspath` of `:app` at the resolved versions in `gradle/libs.versions.toml`.
- **No:** Kotha is forever free of vulnerabilities.
- **No:** Kotha has been audited for unknown / zero-day issues.
- **No:** Every dependency author has done a clean security review of their code.

A non-empty list in a release body means at least one advisory matched. The advisory IDs are linked back to OSV.dev
so readers can check severity, exploit vector, and patch availability without re-running the scan.

Run `osv-scanner scan source -r ./` from the repository root to scan the Gradle files and lockfiles by hand.


Do not publish unpatched exploit details, private user data, or weaponized proof-of-concept files before maintainers
have had a chance to triage and patch. After a fix ships, Kotha documents the affected version range, fix
version, and security-scan context in the GitHub Release notes.
