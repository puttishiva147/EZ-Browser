# EZ Browser — UI/UX and Feature Audit

Audit basis: source inspection of `MainActivity.kt`, `BranchGuardStore.kt`, manifest, Gradle configuration, resources, and README on the current `main` branch. This is a source audit, not a device test. A screen listed as implemented means a source path exists; it does not certify runtime correctness.

## Architecture
- Native Android app: Kotlin, Android Views, one `FragmentActivity`; no Compose UI.
- Android WebView is the page-rendering engine. Native Views build browser chrome, home, tab list, downloads, menu, side panel, branches, settings and privacy centre.
- `MainActivity.kt` is a 1,772-line single activity containing most UI, navigation, WebView callbacks and persistence.
- `BranchGuardStore.kt` holds per-scope credentials in an AES-GCM Android Keystore encrypted vault; PIN hashes use Argon2id.
- Local preferences/lists use SharedPreferences. Downloads use Android DownloadManager. Web permissions are mediated through WebChromeClient and Android runtime permission requests.
- Build: AGP 8.7.3, Kotlin 2.0.21, Gradle 8.9 in CI, Java 17, compile/target SDK 35, min SDK 23.

## Screen and interaction inventory

Status meanings:
- **Present** — a native screen/control path exists in source.
- **Partial** — some behaviour exists, but requested depth or lifecycle is incomplete.
- **Missing** — no implementation path found in the inspected source.
- **Platform/WebView** — supplied by Android/WebView rather than a bespoke browser screen.
- **Not applicable** — unsupported by the current architecture or not a current product capability.

| Area | Screen / feature | Status | Evidence / gap |
|---|---|---|---|
| Core | Main browser chrome + webpage | Present | Native top bar, address field, progress bar, WebView host, bottom navigation. |
| Core | New tab / start page | Present | Native start page and add-tab action. |
| Core | Address input and URL/search routing | Present | URL detection and selected search engine routing. |
| Core | Website loading indicator | Present | WebView progress callback and horizontal progress bar. |
| Core | Back / forward / reload / home | Present | Native toolbar actions. |
| Core | Search results | Platform/WebView | Search URL is loaded in the active WebView. |
| Core | Site navigation errors / offline / no internet / invalid URL | Partial | No dedicated designed error/offline screen confirmed in the inspected UI. |
| Core | Full-screen page view | Present | Hide/show browser chrome. |
| Core | Private browsing | Partial | Private tab flag and cache disabling; not complete cookie/storage/network isolation. |
| Core | Tab overview / switching | Present | Full-screen native tab list, active/private/locked labels, open and close actions. |
| Core | Recently closed tabs | Partial | In-memory URL list, max ten; no persistence across process death and no full tab/session restoration. |
| Navigation | Browser toolbar and address bar | Present | Functional but visually basic; suggestions/autocomplete not found. |
| Navigation | Site information / certificate details | Missing | No dedicated origin/security detail screen found. |
| Navigation | Website permission prompt | Present | Camera/microphone request confirmation and Android permission handoff. |
| Navigation | Share page | Present | Android chooser with current URL. |
| Navigation | Page actions menu | Partial | Native menu includes bookmark, pin, desktop, split, find, privacy and other routes; no full action sheet. |
| Navigation | Desktop/mobile site | Present | User-agent and viewport changes with reload. |
| Navigation | Find on page | Present | WebView findAllAsync dialog. |
| Navigation | Translate page | Missing | No translation flow found. |
| Tabs | Create, list, switch, close, restore last URL | Present/Partial | Restore is URL-only and in-memory; no tab preview thumbnails or tab-group model. |
| Tabs | Tab groups and group management | Missing | Branches/workspaces are separate browsing identities, not tab groups. |
| Tabs | Per-tab PIN protection | Present | Unique PIN per protected scope; PIN-only flow. |
| Bookmarks | Save bookmark | Present | Current URL stored locally. |
| Bookmarks | Bookmarks list / open / clear | Present | SharedPreferences-backed saved list. |
| Bookmarks | Edit, folders, toolbar, import/export | Missing | No structured bookmark model or management UI found. |
| Bookmarks | Speed dial / pinned shortcuts | Present/Partial | Home shortcuts can be added; no comprehensive favorites editor. |
| History | History list | Present | Local saved entries surfaced in library. |
| History | Search, date grouping, details, delete one | Missing | No search/date filters or per-entry management found. |
| History | Clear history | Present | Privacy centre clears local history list. |
| Downloads | Downloads dashboard | Present | DownloadManager query, status, progress, open and remove. |
| Downloads | Completed/active/failed filters, detail page, share | Partial | Status text exists; no filter tabs/detail/share workflow. |
| Downloads | Empty state / system downloads handoff | Present | Dedicated empty state and Android downloads intent. |
| Settings | Settings landing page | Present | Native settings page with grouped rows. |
| Settings | Search engine / homepage | Present | Selectable search engine and homepage editor. |
| Settings | Appearance / accent / text zoom / AMOLED | Present/Partial | Shared light/dark surface tokens are in place; app theme is selected before widget/dialog creation, with separate light dialog, edit-field and button styles. Some custom surfaces and home wallpaper combinations still require device visual review. |
| Settings | Toolbar customization | Partial | Reorder bottom navigation and home dock only; no global move/hide editor. |
| Settings | Privacy / app permissions | Partial | Privacy centre and Android app permission shortcut. |
| Settings | Password manager, autofill, language, notifications, accessibility, site settings, default browser, advanced reset | Missing | No browser-managed screens found. |
| Privacy | Privacy centre / clear history, cookies, cache | Present | Native controls and confirmations. |
| Privacy | Private mode explanation | Present | Explicit note that private mode is limited and not anonymity. |
| Privacy | Tracking protection dashboard / tracker blocking | Missing | No tracker-blocking engine or dashboard found. |
| Privacy | Saved passwords / unsafe-site warning / certificate / per-site permissions | Missing/Partial | WebView permissions prompt exists; no password manager or bespoke security dashboard. |
| Account | Branches/workspaces dashboard | Present | Branch creation, switching and protection. |
| Account | Sign-in, cloud sync, account profile, synced bookmarks/history/passwords | Missing | No account backend or sync implementation found. |
| Additional | Split view | Present | Two-page split layout; no 3–5 pane support. |
| Additional | Notes / side panel | Present | Side panel and local notes entry. |
| Additional | Reader mode, print, QR share, extensions, web apps, page source/devtools, update/what's new/help/feedback/about/legal pages | Missing | No corresponding product flows found. |
| Overlays | Main menu, side panel, settings, privacy, tab options, PIN/recovery dialogs, permission prompt, confirmation dialogs, toasts | Present | Native Dialog/AlertDialog and Toast usage. |
| States | Home empty / no bookmarks / no downloads | Partial | Download empty state exists; bookmarks/history have generic list/empty handling. |
| States | Offline / loading timeout / HTTP error / unsupported page / storage full / global app error | Missing/Partial | No unified error-state system found. |
| Responsive | Insets, portrait/landscape split view, scrollable screens | Present/Partial | Insets handled; split layout changes orientation. No tablet/desktop adaptive navigation system found. |
| Accessibility | Native controls and some content descriptions | Partial | Several controls expose descriptions; systematic screen-reader/focus/contrast audit not performed. |

## High-priority findings
1. The current UI is not a complete premium redesign. It uses many hand-built LinearLayouts, TextViews and AlertDialogs. A shared semantic palette and light/dark dialog styles now reduce (but do not eliminate) repeated hard-coded colors and dimensions.
2. The light-theme setting is not a true complete light theme: the shared `textColor()` returns the light foreground constant, while many screens hard-code dark surfaces and light text.
3. Most UI/navigation is concentrated in one very large activity, increasing regression risk and making visual consistency difficult.
4. The requested full-screen inventory contains many capabilities not present in the current architecture. They must not be represented as working controls until implemented.
5. The README feature/security table is stale relative to the current PIN-only direction and needs correction.
6. Main-frame WebView load failures now have a native retry/home recovery surface. Recently closed tabs are URL-only and in-memory. Private browsing is explicitly limited and must not be marketed as anonymity.
7. Browser-level features such as certificate inspection, tracking protection, password/autofill management, translation, extensions, and cloud sync require additional architecture or platform integrations; they are not simple visual additions.

## Redesign implementation sequence
1. Establish shared theme tokens, typography, spacing, component styles and responsive surfaces. Shared light/dark surfaces, theme-aware native dialogs, and consistent touch ripple feedback on major native controls are now started; remaining custom surfaces need visual QA.
2. Redesign the browser shell and home/start page without replacing WebView. Browser chrome uses a monochrome black/white theme, floating pill navigation and a top address/search bar. The native home page has a large greeting/heading, address prompt, circular three-column shortcuts and recent pages. Tabs, menu and side panel now use coordinated monochrome card/grid/dashboard layouts. Branch and settings screens retain native feature flows; detailed visual/device QA remains outstanding.
3. Tab overview, browser action menu and side-panel dashboard have received a coordinated monochrome redesign. Downloads supports search and basic file-type filters; bookmarks/history support search and per-item removal. Branch detail, richer site information, reader mode, QR sharing, extension management and several other reference concepts remain missing or unsupported and must not be shown as working controls.
4. Replace generic settings/dialog styling with consistent native screens and accessible controls.
5. Add a real layout editor for supported action groups (reorder and hide/show where safe); do not promise arbitrary pixel placement.
6. Implement only architecture-appropriate missing states/features, prioritizing offline/error states, URL suggestions and richer local library management.
7. Run CI builds after each coherent change; device-specific behaviour remains pending a Realme C71 test.

## Verification boundary
This document records source paths and gaps. It does not claim automated UI tests, emulator tests, manual device tests, security certification, or production readiness.
