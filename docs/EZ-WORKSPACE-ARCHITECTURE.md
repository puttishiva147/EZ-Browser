# EZ Workspace — Branch Environments

## Product contract

Each branch is a named workspace inside EZ Browser. A branch contains:
- Its own protected entry gate (existing BranchGuard PIN / biometric policy).
- Its own AndroidX WebKit browser profile when the installed WebView provider supports multi-profile.
- A branch-specific collection of website shortcuts and Drive folder links.
- A branch-specific quick note.
- Tabs opened while the branch is active, using that branch's WebView profile.

## Data boundaries

| Data | Owner / storage |
|---|---|
| Website cookies, local storage and service workers | AndroidX WebKit profile for that branch |
| Branch PIN / biometric policy | Existing encrypted BranchGuard vault |
| Resource shortcuts and Drive folder URLs | WorkspaceRepository, branch-keyed app-private SharedPreferences |
| Workspace notes | WorkspaceRepository, branch-keyed app-private SharedPreferences |
| Google Drive contents | Google; EZ Browser stores only the user-selected folder URL, not Drive files |

The app must never ask for or store Google, GitHub, Netlify, YouTube or ChatGPT passwords. Users sign in on the official website inside the branch's isolated profile.

## Platform limitations

- Independent web logins require WebViewFeature.MULTI_PROFILE; if unavailable, the app must explain that branch sessions cannot be isolated and must not silently share sessions.
- A branch shortcut to a website is supported. Independent Android app instances are not created by browser profiles.
- A Drive folder shortcut opens the official Drive website in the selected branch. This is not a Drive API integration or an Android document-tree permission.
- Biometric prompts authenticate the device user; BranchGuard remains the local access gate. Do not describe the browser as a secure vault or claim an independent hardware-backed biometric identity per branch.

## Planned mobile flow

1. Open EZ Browser → Branches.
2. Tap a branch → authenticate with its configured BranchGuard method.
3. Open that branch dashboard.
4. Add website, Drive folder URL, or note; edit, reorder and remove resources.
5. Open a resource in the same branch profile.
6. Switch branches only after the destination branch has been unlocked.

## Acceptance checks

- Branch A and Branch B can be signed into different accounts on the same supported website.
- Switching branches never reuses the other branch's WebView profile.
- Notes and shortcuts remain attached to the branch after app restart.
- Removing a shortcut does not delete website data.
- Deleting a branch must require confirmation and clearly explain whether its WebView profile/site data will also be removed.
- On providers without multi-profile support, no claim of independent sessions is shown.
