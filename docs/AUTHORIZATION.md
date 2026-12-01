# Authorization architecture and acceptance gates

Status: proposed; not implemented or deployed. Current developer preview uses an owner-entered scoped personal access token. Android encrypts it with Android Keystore; configured web backend uses encrypted server storage and an opaque cookie. Repository management is enabled by default per founder direction; optional read-only mode rejects client writes but does not narrow the GitHub token itself.

## Recommended target

Register an owner-controlled GitHub App, with minimum repository permissions and explicit repository installation grants. Keep the app client secret and refresh tokens exclusively in a protected server-side credential store on the authorized VPS. Never embed the secret in Android or web assets. Use GitHub's browser authorization flow with state validation, PKCE where supported, exact allowlisted HTTPS callbacks, expiring user tokens, refresh rotation, and revocation. Use a confidential backend to exchange authorization codes and mediate requests; authenticate browser sessions with Secure, HttpOnly, SameSite cookies plus CSRF protection. For Android, use the external system browser and a verified app link with a one-use, short-lived handoff; store only the app session credential using Android Keystore-backed storage. Do not open provider sign-in in an embedded WebView. Do not enable device flow just to avoid the backend.

Use the existing GoreeCloud Identity, Mesh, GoreeShield and Wardveil contracts only once verified and qualified. Keep authentication separate from GitHub repository authorization. Write operations require fresh provider permission checks and explicit app management activation. No secret values or real user records in fixtures, logs or public source.

## Acceptance

- Verify registration owner, exact domain, redirect URI, installation grants, and app permissions before activation.
- Reject mismatched/replayed state, codes, expired handoffs and unapproved redirect destinations.
- Test token expiry, refresh replay, logout/revocation, account switching, privilege removal, secret rotation and backup/restore.
- Test read-only and write paths using separately scoped test grants; use disposable repositories for mutation acceptance.
- Verify TLS, nonroot deployment, bounded sessions, rate limits, CSP, cookie/CSRF controls and Android app-link ownership before any production exposure.

References: https://docs.github.com/en/apps/creating-github-apps/about-creating-github-apps/best-practices-for-creating-a-github-app and https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/generating-a-user-access-token-for-a-github-app . No app registration or credential enrollment is asserted here.
