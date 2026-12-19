# Security Policy

## Scope
EZ Browser is an Android WebView-based browser under active development. Its security posture depends on Android, the installed Android System WebView provider, application code and device configuration. The project has not undergone an independent security audit.

Private tabs use disposable AndroidX WebKit profiles when the installed WebView provider supports multi-profile sessions. Their profile is deleted after the private tab closes; abandoned private profiles are cleaned up on the next app launch after an unexpected process termination. If multi-profile support is unavailable, EZ Browser refuses to open a private tab instead of silently reusing the normal profile. This implementation has not been independently audited or verified against every WebView provider. It does not prevent IP-based tracking, fingerprinting, DNS/network observation, screenshots, or data a website has already received. Do not treat private tabs as anonymous browsing.

## Reporting a vulnerability
Avoid posting exploitable details in public issues. Use GitHub's private vulnerability reporting feature if enabled for this repository. If unavailable, contact the maintainer through the GitHub profile and request a private disclosure channel. Include affected version/commit, impact and reproduction steps; remove secrets and personal data from evidence.

## Supported versions
Security fixes target the current development branch. Older APKs may not receive fixes. Use the latest verified build available from Actions or Releases.

## Security expectations
- Never commit credentials, signing keys, tokens or private browsing data.
- Do not bypass TLS certificate errors.
- Treat webpage content and downloaded files as untrusted.
- Request sensitive permissions only when needed and with clear user context.
- Never fall back to the default WebView profile if creation of an isolated branch/private profile fails.
- Download requests should use cookies from the originating WebView profile, not a different branch's session.
- Do not describe cache-disabled private tabs as fully isolated or anonymous.
