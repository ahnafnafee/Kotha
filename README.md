<div align="center"><a name="readme-top"></a>

<img src="./.github/assets/mark.png" alt="" height="72">

# Kotha

**Type Bangla and English the way you speak.**<br>
A private, offline Android keyboard with phonetic Bangla, mixed-language predictions and no internet permission. Free and open source.

[![Download APK][download-badge]][download-link]
[![Android 8.0+][android-badge]](#install)
[![Support on Ko-fi][kofi-badge]][kofi-link]

[Install](#install) · [Features](#features) · [Screenshots](#screenshots) · [Privacy](#privacy) · [Build from source](#build-from-source) · [Credits](#credits) · [User guide](docs/user-guide.md)

<a href="#screenshots"><img src="./.github/assets/kotha-preview.webp" alt="Kotha: Bangla and English in one sentence, next-word predictions, and email suggestions" width="100%"></a>

[![Apache-2.0][license-shield]](./LICENSE)
[![No internet permission][network-shield]](#privacy)
[![Star on GitHub][stars-shield]][stars-link]

</div>

<a id="install"></a>

## 🚀 Install

1. Download the latest APK from [Releases][download-link] and open it on your phone.
2. Open **Kotha** and follow the setup: enable the keyboard, then select it.
3. Tap the globe in the toolbar to choose a typing mode: **English**, **Banglish**, **Bangla Phonetic** or **Mixed**.

Kotha keeps SwiftFloris's package name, so it installs as an update over SwiftFloris and keeps your learned words.

<a id="features"></a>

## ✨ Features

- **Bangla phonetic typing.** Type `ami` and get আমি. Mixed mode keeps English words as they are, so `ami university te jacchi` becomes আমি university তে যাচ্ছি.
- **Predictions that learn.** Next-word and phrase suggestions, autocorrect and glide typing, all computed on the phone.
- **SwiftKey import.** Bring your SwiftKey OneDrive vocabulary and US English prediction model with you. [Migration guide](docs/SwiftKeyMigration.md)
- **Smart fields.** Email fields suggest addresses you have used before; password fields never learn.
- **Clipboard, emoji and stickers.** Encrypted clipboard history with pinning, emoji search and local sticker packs.
- **Themes.** Material You, SwiftKey-style light and dark, high contrast and more.

[Everything Kotha can do](docs/user-guide.md#features)

<a id="screenshots"></a>

## Screenshots

<p align="center">
<img src=".github/assets/screenshots/01-mixed.png" width="19%" alt="Bangla and English in one sentence">
<img src=".github/assets/screenshots/02-predict.png" width="19%" alt="Predictions that finish the thought">
<img src=".github/assets/screenshots/03-modes.png" width="19%" alt="Four typing modes">
<img src=".github/assets/screenshots/04-email.png" width="19%" alt="Email address suggestions">
<img src=".github/assets/screenshots/05-settings.png" width="19%" alt="Settings home">
</p>

<p align="center"><img src=".github/assets/kotha-demo.gif" width="300" alt="Typing a mixed Bangla and English sentence, then an English sentence with predictions"><br><sub><a href=".github/assets/kotha-demo.mp4">Watch the demo as MP4</a></sub></p>

<a id="privacy"></a>

## Privacy

Kotha has no `INTERNET` permission, so nothing you type can leave the phone through the keyboard. There is no account, no telemetry and no cloud processing. The personal dictionary and clipboard history are encrypted at rest, and password and incognito fields are never learned.

[Security](docs/SECURITY.md) · [Threat model](docs/THREAT_MODEL.md) · [Privacy and AI](docs/PRIVACY_AND_AI.md) · [Reproducible builds](docs/REPRODUCIBLE_BUILDS.md)

<a id="build-from-source"></a>

## Build from source

Requires JDK 21 and the Android SDK (compile SDK 37).

```bash
./gradlew :app:assembleDebug       # debug APK
./gradlew :app:testDebugUnitTest   # unit tests
```

[Development notes](CONTRIBUTING.md) · [Changelog](CHANGELOG.md)

<a id="credits"></a>

## Credits

Kotha is built on [FlorisBoard](https://github.com/florisboard/florisboard) by Patrick Goldinger and its contributors, which provides the keyboard engine, layouts and theming, and on [SwiftFloris](https://github.com/SysAdminDoc/SwiftFloris) by SysAdminDoc, which added the offline prediction stack and SwiftKey migration. All three projects are licensed under [Apache-2.0](./LICENSE); see [NOTICE](./NOTICE).

<a id="support"></a>

## Support Kotha

[![Support on Ko-fi][kofi-badge]][kofi-link]
[![Sponsor on GitHub][sponsor-badge]][sponsor-link]

[Star on GitHub][stars-link] · [Back to top](#readme-top)

<!-- LINK GROUP -->

[download-badge]: https://img.shields.io/badge/Download_APK-006A4E?logo=android&logoColor=white&style=for-the-badge
[download-link]: https://github.com/ahnafnafee/Kotha/releases/latest
[android-badge]: https://img.shields.io/badge/Android_8.0+-27221F?logo=android&logoColor=white&style=for-the-badge
[kofi-badge]: https://img.shields.io/badge/Ko--fi-F42A41?logo=ko-fi&logoColor=white&style=for-the-badge
[kofi-link]: https://ko-fi.com/ahnafnafee
[sponsor-badge]: https://img.shields.io/badge/GitHub_Sponsors-27221F?logo=githubsponsors&logoColor=white&style=for-the-badge
[sponsor-link]: https://github.com/sponsors/ahnafnafee
[license-shield]: https://img.shields.io/badge/license-Apache--2.0-006A4E?style=flat-square
[network-shield]: https://img.shields.io/badge/network-none-006A4E?style=flat-square
[stars-shield]: https://img.shields.io/github/stars/ahnafnafee/Kotha?style=flat-square
[stars-link]: https://github.com/ahnafnafee/Kotha/stargazers
