# Contributing to EZ Browser

Thanks for your interest in improving EZ Browser.

## Before you start
- Read the feature-status and security notes in [README.md](README.md).
- Check existing issues and pull requests to avoid duplicate work.
- Open an issue before substantial architectural changes.

## Development setup
1. Install Android Studio, JDK 17 and Android SDK Platform 35.
2. Clone the repository and open it in Android Studio.
3. Allow Gradle sync to finish.
4. Build with `gradle assembleDebug` (CI provisions Gradle 8.9).

A Gradle wrapper is not currently checked in.

## Pull request guidelines
- Keep changes focused and explain user impact.
- Preserve the EZ Browser product identity and application ID unless a migration is planned.
- Avoid dependencies without a clear technical need.
- Do not claim security guarantees that have not been implemented and tested.
- Include screenshots for UI changes where possible.
- Update README feature status and CHANGELOG when behavior changes.
- Report exact test commands and results.
- Never commit signing keys, credentials, tokens or personal browsing data.

## Code style
Follow Kotlin official style. Prefer small, understandable functions, descriptive names, lifecycle-safe WebView handling, accessible controls and explicit permission flows. Treat webpage content as untrusted input.

## Bug reports
Include Android version, device/emulator, app version, reproduction steps, expected and actual behavior. Remove personal URLs and private data from logs/screenshots.
