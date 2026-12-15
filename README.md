<div align="center">

<img src="docs/assets/ez-browser-logo.svg" alt="EZ Browser official logo" width="104" />

# EZ Browser

<p align="center">
  <a href="https://shiva-technologies-group.vercel.app/"><img src="https://img.shields.io/badge/Explore%20STG-Official%20Website-C9A96E?style=for-the-badge&labelColor=111111" alt="Explore Shiva Technologies Group" /></a>
</p>

**A focused Android browser for organised, flexible everyday browsing.**

Native Android · Kotlin · Android WebView

[![Android](https://img.shields.io/badge/Platform-Android-111111?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-111111?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-23-111111?style=flat-square)](https://developer.android.com/)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-35-111111?style=flat-square)](https://developer.android.com/about/versions/15)
[![Build](https://github.com/puttishiva147/EZ-Browser/actions/workflows/build-apk.yml/badge.svg)](https://github.com/puttishiva147/EZ-Browser/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-111111?style=flat-square)](LICENSE)

[Source](https://github.com/puttishiva147/EZ-Browser) · [Builds](https://github.com/puttishiva147/EZ-Browser/actions) · [Report an issue](https://github.com/puttishiva147/EZ-Browser/issues)

</div>

---

## About

EZ Browser is a native Android web browser built with **Kotlin** and **Android WebView**. The project brings everyday browsing together with multi-tab navigation, configurable browsing spaces, page tools and a personalised start page.

The repository is under active development. Features and security limitations are documented below so that the project does not imply capabilities that are not yet implemented or independently verified.

## Features

| Area | Current capabilities |
|---|---|
| Web navigation | Address and search handling, back/forward navigation, reload and page loading progress |
| Start page | Personalised home screen, pinned shortcuts, notes and recently visited pages |
| Tabs | Multiple tabs, tab switcher, close actions and recently closed tab restoration while the process remains active |
| Browsing spaces | Personal, Work and custom branches with separate workspace settings and saved resources |
| BranchGuard | Local branch and tab protection using PIN and supported biometric authentication |
| Split view | View two open pages together |
| EZ Side Panel | Quick access to browser tools and saved items |
| Bookmarks & history | Locally stored bookmark and browsing-history entries |
| Downloads | Android DownloadManager integration |
| Page controls | Desktop-site mode, find in page and website permission prompts |
| Appearance | Dark interface and AMOLED display option |

## Security and implementation notes

- EZ Browser uses Android WebView for website rendering. Website security and compatibility therefore depend partly on the installed Android System WebView provider and Android version.
- Private tabs currently disable WebView cache. This alone does **not** guarantee complete isolation of cookies, local storage, identifiers or network activity. Private browsing should not be treated as anonymity.
- Branch and tab protection controls restrict access within the app; they do not make a website account or its server-side data private.
- Biometric authentication depends on device hardware and Android biometric enrolment. Availability can vary by device.
- WebView multi-profile behavior depends on AndroidX WebKit and the installed WebView provider.
- Split view currently supports two pages.
- Recently closed tabs are held in memory and may not survive process termination.
- The project has not undergone an independent security audit.

## Technology

- **Language:** Kotlin
- **Platform:** Android
- **Rendering:** Android WebView
- **AndroidX:** WebKit, Biometric, Core SplashScreen
- **Cryptography:** Bouncy Castle (used by BranchGuard)
- **Build:** Gradle 8.9, Java 17
- **CI:** GitHub Actions

## Requirements

- Android Studio with Android Gradle Plugin 8.7.3-compatible tooling
- JDK 17
- Android SDK Platform 35
- Android SDK Build Tools
- Android device or emulator running Android 6.0 (API 23) or later

## Build from source

Clone the repository:

```bash
git clone https://github.com/puttishiva147/EZ-Browser.git
cd EZ-Browser
```

Open the project in Android Studio, allow Gradle sync to finish, then run the **app** configuration on a connected device or emulator.

To build a debug APK from a local Gradle 8.9 installation:

```bash
gradle assembleDebug
```

The APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

> **Build note:** A Gradle wrapper is not currently included. The command above assumes Gradle 8.9 is installed locally. The GitHub Actions workflow provisions Gradle 8.9 automatically.

### Automated builds

Every push to `main` or a `feature/**` branch, pull request targeting `main`, and manual workflow dispatch can trigger the APK build workflow.

- [View workflow runs](https://github.com/puttishiva147/EZ-Browser/actions/workflows/build-apk.yml)
- Successful runs publish the debug APK as the `EZ-Browser-debug-apk` workflow artifact.

Debug APKs are for testing. They are not signed production releases.

## Project layout

```text
EZ-Browser/
├── .github/
│   └── workflows/
│       └── build-apk.yml
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/ezflexz/browser/
│       └── res/
├── docs/
│   └── assets/
│       └── ez-browser-logo.svg
├── CHANGELOG.md
├── CODE_OF_CONDUCT.md
├── CONTRIBUTING.md
├── LICENSE
├── README.md
└── SECURITY.md
```

## Project configuration

Current values declared in `app/build.gradle.kts`:

| Setting | Value |
|---|---|
| Application ID | `com.ezflexz.browser` |
| Namespace | `com.ezflexz.browser` |
| Version name | `1.2.7` |
| Version code | `15` |
| Minimum SDK | `23` |
| Compile SDK | `35` |
| Target SDK | `35` |
| Java / Kotlin target | `17` |

## Roadmap

Planned work is tracked separately from implemented functionality. Current areas for improvement include:

- [ ] Persistent tab restoration and tab groups
- [ ] Tab search and richer tab previews
- [ ] Expanded multi-pane layouts
- [ ] Stronger, testable private-session isolation
- [ ] Per-site permission management and revocation
- [ ] More complete download management
- [ ] Search suggestions and optional voice search
- [ ] Consistent accessibility and responsive-layout testing
- [ ] Automated unit and instrumentation tests
- [ ] Gradle wrapper and reproducible release signing
- [ ] Verified device screenshots and release documentation

## Contributing

Contributions, bug reports and focused improvement proposals are welcome.

1. Read [CONTRIBUTING.md](CONTRIBUTING.md).
2. Search existing [issues](https://github.com/puttishiva147/EZ-Browser/issues) before opening a duplicate.
3. For security-sensitive reports, follow [SECURITY.md](SECURITY.md).
4. Keep pull requests focused and include relevant test or build evidence.

Please do not submit credentials, signing keys, private user data or other secrets.

## License

EZ Browser is distributed under the [MIT License](LICENSE).

## Maintainer

**Putti Shiva Mallaya**

- GitHub: [@puttishiva147](https://github.com/puttishiva147)
- Repository: [puttishiva147/EZ-Browser](https://github.com/puttishiva147/EZ-Browser)
- Issues and feedback: [GitHub Issues](https://github.com/puttishiva147/EZ-Browser/issues)

<div align="center">

<img src="docs/assets/ez-browser-logo.svg" alt="" width="36" />

**EZ Browser**  
*Browse smarter. Stay organised.*

</div>

## Creator & Founder

**Putti Shiva Mallaya — Founder of EZflexz.**

EZflexz is the founder's public-facing technology and creative brand. EZflexz Studios represents its creative and production work. SHIVA TECHNOLOGIES GROUP (STG) is the broader corporate identity and organizational umbrella. This project remains documented according to its own product identity and scope.

---

<div align="center">
  <img src="STG-logo.svg" alt="Shiva Technologies Group (STG) official wordmark" width="240" />
  <p><strong>Developed &amp; Maintained by Shiva Technologies Group (STG)</strong></p>
  <p>This project is part of the STG product portfolio. Its product identity, technical scope, licence, and third-party attributions remain as documented above.</p>
</div>


## Repository standards
[Contributing guidelines](CONTRIBUTING.md) · [Security policy](SECURITY.md)
