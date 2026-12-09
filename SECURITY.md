# Security Policy

## Scope
EZ Browser is an Android WebView-based browser under active development. Its security posture depends on Android, the installed Android System WebView provider, application code and device configuration. The project has not undergone an independent security audit.

Private tabs currently disable WebView cache. This does not prove isolation of cookies, website storage, fingerprinting or network-level tracking. Do not treat private tabs as anonymous browsing.

## Reporting a vulnerability
Avoid posting exploitable details in public issues. Use GitHub's private vulnerability reporting feature if enabled for this repository. If unavailable, contact the maintainer through the GitHub profile and request a private disclosure channel. Include affected version/commit, impact and reproduction steps; remove secrets and personal data from evidence.

## Supported versions
Security fixes target the current development branch. Older APKs may not receive fixes. Use the latest verified build available from Actions or Releases.

## Security expectations
- Never commit credentials, signing keys, tokens or private browsing data.
- Do not bypass TLS certificate errors.
- Treat webpage content and downloaded files as untrusted.
- Request sensitive permissions only when needed and with clear user context.
- Do not describe cache-disabled private tabs as fully isolated or anonymous.
