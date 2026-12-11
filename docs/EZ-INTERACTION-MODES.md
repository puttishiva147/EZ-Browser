# EZ Browser — Experimental Interaction Modes

## Scope

Implement five integrated mobile interaction modes in the existing native Android Kotlin/WebView browser:

1. Infinite Canvas
2. Morphing Interface
3. Radial Browser
4. Split-Reality
5. Gesture-First

Explicitly excluded: 3D Spatial Browser. Do not add 3D scenes, spatial navigation, or headset-style UI.

This is an evolution of the existing EZ Browser, not a replacement browser and not a separate demo app. Preserve the current application ID, WebView engine, navigation, tab lifecycle, workspace/branch security, downloads, permissions, bookmarks, and visual identity.

## Product principles

- Mobile-first, thumb-reachable, responsive to small Android screens.
- Existing webpages remain real WebViews; modes must not replace them with screenshots or mock page cards.
- A mode changes presentation and interaction, never silently changes a page's URL, account, cookies, or branch.
- Always provide a clear, discoverable way to exit a mode and return to the normal browser.
- Persist user-selected mode and safe layout preferences locally; do not persist sensitive page contents.
- Respect Android system insets, keyboard, accessibility labels, touch target sizes, and back navigation.
- Do not introduce 3D rendering or heavy dependencies.

## Mode definitions

### 1. Infinite Canvas

A 2D pannable and zoomable surface containing live webpage panels.

- Existing WebViews are hosted in movable/resizable panel containers.
- Users can add the current tab to the canvas, drag panels, resize them, bring a panel forward, and remove a panel from the canvas without closing its tab.
- Provide fit-all, reset-view, and return-to-active-tab actions.
- Use bounded zoom and pan; prevent panels from becoming permanently unreachable.
- Canvas state stores panel-to-tab IDs and panel geometry only.
- If Android WebView limitations make simultaneous live rendering too expensive, keep the active panel live and explicitly pause/suspend off-screen panels; never render fake webpage thumbnails as if they were live.

### 3. Morphing Interface

A responsive UI layout mode, not a new browser engine.

- Reading: reduce browser chrome and prioritize the active page.
- Watching: maximize page area and keep only essential controls.
- Research: show compact tab/page switching and quick access to split view.
- Standard: restore the existing browser layout.
- Transitions must preserve the active WebView instance and scroll position.
- Do not guess a page's purpose from content in the first iteration; let the user select a layout, with optional later heuristics.

### 4. Radial Browser

A contextual circular action launcher anchored near the user's touch point.

- Open from a dedicated accessible control and supported long-press gesture.
- Actions: back, forward, reload, new tab, tabs, bookmark, share, find on page, and close radial menu.
- Keep the menu inside screen bounds and avoid covering essential page controls.
- Support touch, keyboard/accessibility alternatives, and predictable dismissal.
- Radial actions invoke existing browser functions; do not duplicate navigation logic.

### 5. Split-Reality

A 2D multi-page viewing mode, distinct from 3D.

- Show two live WebViews side-by-side when screen width permits.
- On narrow phones, use a stacked or swipe-between-panes layout with a clear active-pane indicator.
- Each pane maps to an existing tab; switching panes must not create duplicate tabs unexpectedly.
- Provide swap panes, choose tab for pane, close split, and return to single-page view.
- Preserve each WebView's state and branch/profile ownership.
- Respect existing workspace and WebView multi-profile boundaries.

### 6. Gesture-First

Optional gesture controls layered over the existing browser.

- Edge swipe: back/forward only when it does not conflict with webpage horizontal gestures; provide an on-screen fallback.
- Two-finger pinch may enter/exit a supported canvas zoom interaction only while Canvas mode is active.
- Long press on browser chrome opens the relevant contextual action.
- Gestures must be configurable and individually disableable.
- Do not intercept text selection, form controls, video controls, accessibility gestures, or normal page scrolling.
- Avoid gestures that users cannot discover; show a short first-use hint and a settings reference.

## Architecture and integration constraints

- Keep the existing Kotlin Android app and AndroidX WebKit dependency.
- Prefer small focused classes for mode state, canvas geometry, radial menu, and gesture routing instead of growing MainActivity further.
- MainActivity remains the owner of WebView/tab lifecycle and delegates presentation decisions to focused controllers.
- Never detach a WebView from one parent before safely removing it from that parent; never attach one View to two parents.
- Use stable tab IDs rather than list indices for saved canvas/split references.
- Avoid adding dependencies unless a concrete platform gap requires one.
- Keep mode settings scoped to the app and, where appropriate, the active workspace; do not leak state across protected branches.

## Delivery sequence

1. Audit current MainActivity layout, tab ownership, split-view implementation, workspace switching, and back handling.
2. Add a mode state model and safe entry/exit plumbing without changing default startup behavior.
3. Implement Radial Browser and Morphing Interface using existing browser actions and views.
4. Implement Split-Reality by reusing existing split-view logic and stable tab references.
5. Implement Infinite Canvas with live WebView panel lifecycle and bounded pan/zoom.
6. Add Gesture-First routing last, after touch conflicts are tested.
7. Add settings, accessibility labels, empty states, and regression tests.
8. Build a debug APK and test on a narrow Android phone before claiming completion.

## Acceptance criteria

- Normal browser startup and navigation remain unchanged unless the user selects a mode.
- All five modes are reachable, usable, and can return to normal browsing.
- The active webpage remains a real WebView with preserved state across mode changes.
- Split and canvas never violate WebView parent ownership or branch/profile boundaries.
- Back button behavior is deterministic in every mode.
- Gesture controls do not break text selection, form entry, video playback, or page scrolling.
- No 3D Spatial Browser code or UI is introduced.
- Build and test status must be reported honestly; do not claim an APK or feature works without a successful build and device-level verification.
