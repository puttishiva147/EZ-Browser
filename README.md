<div align="center">

<img src="docs/assets/ez-browser-logo.svg" alt="EZ Browser logo" width="112" />

# EZ Browser

### A focused Android web browser with a customizable home, tab workflows and practical browsing tools.

[![Android](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/language-Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Min SDK](https://img.shields.io/badge/minSdk-23-informational)](https://developer.android.com/)
[![Target SDK](https://img.shields.io/badge/targetSdk-35-informational)](https://developer.android.com/about/versions/15)
[![Build](https://github.com/puttishiva147/EZ-Browser/actions/workflows/build-apk.yml/badge.svg)](https://github.com/puttishiva147/EZ-Browser/actions/workflows/build-apk.yml)

**Project status: active development · Android application**

</div>

---

## Overview

EZ Browser is a native Android browser project built with Kotlin and Android WebView. It combines everyday web navigation with a customizable start page, tab controls, bookmarks, history, downloads, workspaces and a two-page split view.

This README separates implemented behavior from incomplete or proposed work. EZ Browser is under active development and has not been independently security-audited.

## Feature status

| Area | Current implementation |
|---|---|
| Web browsing | Android WebView navigation, back/forward, reload and URL/search handling |
| Homepage | Native start page with clock/date, greeting, shortcuts, wallpaper presets/custom image, notes and recently opened tabs |
| Tabs | Multiple WebView tabs, tab switcher, per-tab PIN, fingerprint and combined authentication, close actions and in-memory recently-closed restoration |
| Split view | Two-page layout with portrait/landscape arrangements and pane controls |
| EZ Side Panel | Shortcuts to bookmarks, history, downloads, notes, tabs, home and privacy controls |
| Bookmarks & history | Local SharedPreferences-backed entries |
| Downloads | Android DownloadManager-backed list and system downloads handoff |
| Search | Search-engine selection and address/search navigation |
| Desktop mode | Desktop user-agent/viewport option |
| Branches / workspaces | WebView multi-profile sessions when supported; branch PIN, fingerprint and combined authentication through the encrypted BranchGuard vault |
| Workspace dashboard | Branch-specific website and Drive-folder shortcuts plus private notes, stored separately per branch |
| Site permissions | Camera/microphone confirmation before passing supported WebView requests to Android |
| Appearance | Dark/light preference controls and AMOLED option; visual coverage is still being refined |
| BranchGuard | Encrypted local vault using Android Keystore AES-GCM and Argon2id PIN/recovery hashes; tab and branch PIN/fingerprint controls are integrated |

### Important security and capability notes

- Private tabs currently disable WebView cache, but this does **not** establish complete cookie, storage, fingerprinting or network isolation from regular tabs. Do not treat this as anonymity. BranchGuard protection supports PIN, strong biometric authentication (fingerprint where enrolled), and a combined PIN + biometric mode. Biometric availability depends on the device hardware and enrolled biometrics; PIN remains available as fallback except in the combined mode, where both are required.
- WebView multi-profile support depends on the installed Android System WebView provider and supported AndroidX WebKit features.
- Split view currently supports two pages, not 3–5 page tiling.
- Recently closed tabs are held in memory and are not guaranteed to survive process death.
- Browser security also depends on Android System WebView updates and the host device.

## Screenshots

No verified in-repository app screenshots are currently available. Add genuine device screenshots here when captured; do not use mockups that imply unavailable functionality.

## Technology stack

- Kotlin and Android SDK
- Android WebView for page rendering
- AndroidX WebKit 1.15.0
- Bouncy Castle 1.83 for Argon2id hashing in BranchGuard
- Gradle 8.9 in GitHub Actions
- Java 17
- GitHub Actions debug APK workflow

## Requirements

- Android Studio with a compatible Android Gradle Plugin 8.7.3 toolchain
- JDK 17
- Android SDK Platform 35
- Android SDK Build Tools

The app's minimum SDK is 23 and target SDK is 35.

## Build and run

Clone the repository:

```bash
git clone https://github.com/puttishiva147/EZ-Browser.git
cd EZflexz-Browser-
```

Open the project in Android Studio and allow Gradle sync to complete. Select the **app** run configuration and launch it on an Android device or emulator.

To build a debug APK with Gradle 8.9 installed locally:

```bash
gradle assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

> A Gradle wrapper is not currently checked in. The command assumes a compatible local Gradle installation. GitHub Actions provisions Gradle 8.9.

## Project structure

```text
.
├── .github/workflows/build-apk.yml
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/ezflexz/browser/
│       │   ├── MainActivity.kt
│       │   └── BranchGuardStore.kt
│       └── res/
│           ├── drawable/
│           ├── mipmap-anydpi/
│           ├── mipmap-anydpi-v26/
│           └── values/
├── docs/assets/ez-browser-logo.svg
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
├── README.md
├── CONTRIBUTING.md
├── CHANGELOG.md
├── SECURITY.md
├── CODE_OF_CONDUCT.md
└── LICENSE
```

## Configuration

Defined in `app/build.gradle.kts`:

| Setting | Value |
|---|---|
| Application ID / namespace | `com.ezflexz.browser` |
| Version name / code | `1.2.0` / `3` |
| Minimum / compile / target SDK | `23` / `35` / `35` |
| Java/Kotlin target | `17` |

Preferences are stored in SharedPreferences under the internal file name `ezflexz_browser`. BranchGuard's encrypted vault is stored in the app's private internal files directory.

## Usage

- Enter a website address or search query in the address field.
- Use tab controls to create, switch and close tabs.
- Use the bottom **Side panel** shortcut or the animated navigation drawer for EZ Side Panel, bookmarks, history, downloads, workspaces, split view and settings.
- Tap the hide-bars control in the top bar to expand the page. Tap **SHOW BARS** to restore the browser controls at any time.
- Open **EZ Side Panel** from the bottom navigation or browser menu for quick access to library items, notes, tabs and privacy settings.
- In the tab switcher, choose **Protect tab** to select a 4-digit PIN, 6-digit PIN, fingerprint with PIN fallback, or PIN + fingerprint. In Workspaces, choose a branch and select **Protect branch** for the same options.
- Use Homepage personalisation for supported wallpaper and shortcut options.
- Open at least two tabs to use split view.

## Keyboard shortcuts

A dedicated browser keyboard-shortcut map is not currently implemented or documented. Hardware keyboard behavior is primarily provided by Android text fields and WebView.

## Roadmap

These are proposed or incomplete, not current feature claims:

- [ ] Persistent tab restore and tab groups
- [ ] Real tab thumbnail previews and tab search
- [ ] Resizable multi-pane browsing beyond two pages
- [ ] Stronger private-session isolation with testable guarantees
- [ ] Per-site permission dashboard and revoke flows
- [ ] Download open/share/retry handling
- [ ] Search suggestions and optional voice search
- [ ] Consistent light, dark and AMOLED styling across every screen
- [ ] Homepage widget management and shortcut organisation
- [ ] Network error/retry experiences and accessibility checks
- [ ] Automated unit/instrumentation tests and device test matrix
- [ ] Gradle wrapper and reproducible release signing workflow
- [ ] Verified screenshots and versioned release notes

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening an issue or pull request. Security-sensitive reports should follow [SECURITY.md](SECURITY.md).

## License

MIT License. See [LICENSE](LICENSE).

## Acknowledgements

Android, AndroidX WebKit, Kotlin, Gradle, Bouncy Castle and GitHub Actions.

## Contact and support

- Maintainer: [Putti Shiva Mallaya](https://github.com/puttishiva147)
- Repository: [puttishiva147/EZ-Browser](https://github.com/puttishiva147/EZ-Browser)
- Issues: [GitHub Issues](https://github.com/puttishiva147/EZ-Browser/issues)
- Builds: [GitHub Actions](https://github.com/puttishiva147/EZ-Browser/actions)

<div align="center">

**EZ Browser** · Built for a more organised way to browse.

</div>
