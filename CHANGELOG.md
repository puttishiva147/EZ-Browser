## 1.2.22

- Fixed a reproducible Android 16 crash in the bottom navigation tab-count badge. The custom navigation glyph now draws the count directly on its Canvas instead of manually drawing a detached TextView with null LayoutParams.
- Version bumped to 1.2.22 (versionCode 30).

## 1.2.21

- Guarded Android Autofill integration behind Android 8.0 (API 26) to preserve compatibility with the declared API 23 minimum.
- Corrected the README version metadata to match the app configuration.
- Rebuilt the APK through GitHub Actions.

## 1.2.20

- Add optional voice search through Android speech recognition.
- Add basic reader view for extracting readable page text.
- Add Google Translate hand-off for the current webpage.
- Add optional lightweight filtering for a small list of known advertising/tracker domains.
- Mark WebView for Android system Autofill integration where supported.

## 1.2.19

- Enable Android WebView Safe Browsing when the installed provider exposes the feature.
- Configure third-party cookies through the active WebView profile's cookie manager, rather than always using the default profile.
- Handle website popup-window close callbacks so script-created tabs can close cleanly.
- Support HTML5 fullscreen custom views (including fullscreen video) and exit fullscreen with the system Back action.

# Changelog

Notable changes to EZ Browser.

## 1.2.17 (version code 25)
- Ensure copying the one-time BranchGuard recovery code also completes the protection setup flow.


## 1.2.16 (version code 24)
- Clear cookies and website storage using the active WebView profile instead of always clearing only the default profile.


## 1.2.15 (version code 23)
- Display the one-time BranchGuard recovery code after protection setup instead of silently discarding it.
- Add a recovery-code unlock path; a successful recovery code is consumed.


## 1.2.14 (version code 22)
- Clean up abandoned disposable private profiles on the next launch after an unexpected process termination.

## 1.2.13 (version code 21)
- Isolated private tabs in disposable AndroidX WebKit profiles; private tabs are refused when the WebView provider cannot isolate them.
- Delete ephemeral private profiles when their WebViews are destroyed.
- Use the originating WebView profile's cookies for downloads, preventing cross-branch session mix-ups.
- Add user-initiated popup links as browser tabs and persist tab closures immediately.
- Fail closed when branch profile assignment fails rather than continuing with the default session.
- Save branch-specific tab URLs and selected-tab state after completed navigation, including tab guard identifiers.
- Improve website file chooser and camera/microphone permission handling.


## Unreleased
- Added a compact EZflexz-branded Explore All Apps chip beside the native home search bar, opening AppKart in a browser tab.
- Added persistent 20-minute timestamp cooldown after opening or dismissing the chip, plus a Settings opt-out at the bottom of the page.
- Bumped Android version to 1.2.4 (version code 7).
- Replaced the fixed shortcut grid with medium-sized floating glass shortcut bubbles that drift independently, bounce off boundaries and softly collide; pinned shortcuts join the field automatically.
- Bumped Android version to 1.2.3 (version code 6).
- Rebuilt the native home search row with a vertically centered single-line editable query field and a centered Go action.
- Added a lightweight 34-particle floating background layer with varied sizes and muted charcoal/indigo tones.
- Aligned the main address field text, hint and cursor vertically within the toolbar.
- Bumped Android version to 1.2.2 (version code 5).
- Added a 1.8-second branded gradient splash with a centered EZ mark, fade/scale animation and “From EZflexz” signature.
- Added a Desktop site On/Off shortcut directly in the main browser menu.
- Corrected adaptive launcher foreground alignment and safe-zone sizing.
- Bumped Android version to 1.2.1 (version code 4).
- Added a native personalised homepage with wallpaper and shortcut controls.
- Added two-page split browsing with orientation-aware layout.
- Added tab switcher actions and in-memory recently closed restoration.
- Added an Android DownloadManager-backed downloads list.
- Added per-origin camera and microphone permission confirmation.
- Added EZ Side Panel shortcuts for bookmarks, history, downloads, notes, tabs, home and privacy.
- Added appearance preference controls and workspace interface refinements.
- Refreshed repository documentation and GitHub presentation.

## 1.2.0
- Version currently declared in the Android Gradle configuration.

## 1.2.18 (version code 26)
- Enabled third-party cookies per WebView to improve federated sign-in and OAuth redirect compatibility on websites.
- Google may still block sign-in flows embedded in WebViews; those sites require a supported external-browser or native identity flow.
