# GoreeCloud GitHub Access

**Internal document revision:** rev.6  
**Last edited:** 2026-12-26T18:40:01-06:00

An independent developer-preview GitHub management client for native Android and a self-hosted browser application. It opens on what needs you now: failed checks and open pull requests across your repositories. Android and web have the blue design approved on December 24 and 25, 2026, and follow the same rules. It is not an official GitHub product.

## Current capabilities

- Read the authenticated user and accessible public/private repositories with pagination; web searches names/descriptions locally; Android queries GitHub’s authenticated repository search API.
- Recent account events and notifications where token permissions allow them.
- Home checks at most 100 owned repositories and lists at most 100 open pull requests that are not drafts. It gives the number of drafts, says how many repositories it checked, and never shows an unknown result as passed.
- Read-only repository details: default branch, first 20 branches, latest 10 commits and latest 10 Actions runs, the first 30 open pull requests, the first 50 open issues and the first 20 releases. Sections report unavailable permissions independently.
- Read-only default-branch file explorer pinned to a commit SHA, folder navigation and plain-text line-numbered preview (128 KiB, first 5,000 lines; no raw URL, submodule traversal, edits or script execution).
- Repository management is enabled by default after sign-in. Settings retains a read-only toggle; the API client rejects writes when disabled. GitHub permissions, typed deletion confirmation and fresh identity checks remain mandatory.
- A repository shows its description, license, newest release and stage. The stage is a public topic: `stage-planning`, `stage-development`, `stage-alpha`, `stage-beta`, `stage-candidate`, `stage-stable` or `stage-anchor`. Without exactly one of them the app says "Not set" and never guesses.
- Both apps can merge, comment on, close and reopen pull requests, write and close issues, run failed jobs again and set the stage. Each change asks first, reads the repository and the target again, sends the exact commit when merging, and is refused in read-only mode or without the permission. GitHub's own rules always apply.
- Open issue counts for repositories owned by the signed-in user, A count that GitHub does not give is left out or shown as a dash, never made up.
- Create personal repositories, defaulting to private. Administrative deletion requires exact full repository-name confirmation, a fresh matching GitHub repository ID/name and administrative permission. Web archiving also checks identity and permission. These checks reduce stale-target risk but are not atomic with the mutation; concurrent rename or replacement remains possible. A successful mutation followed by a failed refresh clears the stale list and requires reconnection.
- Android uses Kotlin and native Jetpack Compose, not a WebView; web uses React.

## Product identity

The icon is an access pass with a yellow check, chosen by the founder on December 24, 2026. Source: [GoreeCloud/brand-assets](https://github.com/GoreeCloud/brand-assets/tree/24754f852e02e7c2136594503273126f3f53f062/products/github-access). The pinned SVG is copied byte-for-byte to web/public/favicon.svg. The Android launcher, one-color, in-app and start-screen icons are made from it by scripts/verify-brand.mjs: run it to check them, or with --write to make them again from a newly approved source. No GitHub logo is used. A trademark check is still to be done, and the source license grants no third-party brand rights.

### Web server

The browser talks only to its own server. `session.mjs` passes on a fixed list of reads. `actions.mjs` makes the changes: merge, comment, close or open, new issue, run again and stage. It reads the repository and the target again before each one and refuses everything else. Files under `/assets/` may be kept by the browser because their names change with their content; nothing else is.

## Development

Web: Node 24, run `cd web && npm ci && npm test && npm run build`. For local development use `npm run dev` on loopback. For a native Android build use JDK 17 or a compatible newer JDK, Gradle 9.5.0, Android SDK platform 37.1, and run `gradle -p android :app:testDebugUnitTest :app:assembleDebug`. A debug APK is not a signed production release.

`gradle -p android :app:assemblePreview` builds a second app, "GitHub Access preview", which shows every screen with made-up data. It has no network permission and never touches the real app. The Pictures workflow uses it with `scripts/android-pictures.sh` to photograph every screen in Light, Dark and large text.

## Privacy and security

Android saves a GitHub-validated scoped token using AES-256-GCM with a non-exportable Android Keystore key; private preferences hold only encrypted ciphertext and IV. Restores on app launch, no app-imposed timeout. Disconnect destroys the local key and saved ciphertext. GitHub expiration/revocation, app-data deletion or key invalidation can require reconnecting. Network failures do not erase valid saved sign-in. Backups remain disabled.

Web persistent sign-in requires the session service configured with an exact HTTPS origin, owner-only session storage and a random 32-byte encryption key. Tokens are validated by GitHub and encrypted server-side; browser receives only an opaque Secure HttpOnly SameSite=Strict cookie (rolling 365-day inactivity lifetime, subject to browser limits). No browser local/session storage for tokens. The backend has an allowlisted GitHub proxy, bounded requests, exact origin/custom-header checks, session deletion and provider permission/identity checks for repository mutations. Owner login allowlisted; single process only; in-flight requests may complete after logout. GitHub token expiry/revocation always applies. The app's read-only toggle is a client safety control, not a separate provider authorization grant. Use a least-privilege token; no analytics or credential logging. No real token belongs in source, tests, logs or APKs.

## Signing in

People sign in with GoreeCloud Identity and then connect GitHub once. [Signing in](docs/SIGN-IN.md) says how it works, how to set it up and how to go back. The two paragraphs above and below about one GitHub login and a browser cookie describe the earlier way, which stays for a server without Identity.

## Deployment

Independent deployments must supply their own host, HTTPS origin, authorized GitHub login, storage and freshly generated session key. The example environment leaves all three session settings empty; the session-enabled Compose override rejects unset or empty values. Source access does not grant access to another operator's server or credentials.

The included container is for a separately qualified HTTPS reverse proxy. Persistent web sessions require the additional compose.sessions.yaml override, a private session-data directory writable by container UID 1000 (mode 0700), and an owner-only .env with GCA_ORIGIN, GCA_ALLOWED_LOGIN (authorized owner login) and GCA_SESSION_KEY. Use a securely generated 32-byte base64 key, preserve it securely, and never commit it. Run docker compose -f compose.yaml -f compose.sessions.yaml config --quiet before building; do not print expanded configuration. Base Compose alone serves the static UI but intentionally disables web sign-in. For the base container: run `docker compose up --build -d` on an authorized host after verifying images, ports, domain and access policy. Default host binding is loopback only on port 8780. Do not expose plain HTTP or an unreviewed public instance. This is deployment configuration, not evidence of a live deployment.

## Project records

[Changelog](docs/CHANGELOGS.md) · [Implemented features](docs/IMPLEMENTED%20FEATURES.md) · [Planned features](docs/PLANNED%20FEATURES.md) · [Roadmap](docs/ROADMAP.md) · [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md) · [Integrations](docs/INTEGRATIONS.md)

If the server cannot read a saved web session, for example because `GCA_SESSION_KEY` changed, the app asks for sign-in again and the server logs one line without session details. Restoring the previous key restores sessions that have not been replaced.

## Limitations and acceptance

GitHub App/OAuth sign-in, real-account persistent sign-in acceptance, organization creation, workflow controls, code editing, code reviews, Android archiving, real-account mutation acceptance, production deployment and signed release remain pending. Activity/notification previews show bounded recent results. Dashboard counts are scoped to the account's owned repositories and may be incomplete due to GitHub search visibility. Full GoreeCloud UI/Mesh/Identity/GoreeShield/Wardveil integration requires qualification; this is an original implementation of the founder-approved visual direction, not a claim of MIPS compliance.

Source license: [AGPL-3.0](LICENSE). React, Vite, AndroidX, Kotlin, Gradle and their dependencies remain independently licensed third-party components. GitHub names and marks belong to their respective owners. No third-party GitHub UI code or brand artwork is bundled.

### Appearance

Light is the default on web and Android. Settings offers Dark, with only the appearance preference saved locally. Android uses the approved blue palette, and a unit test checks its contrast in both looks. The web uses the same palette, with its own contrast test. Switching appearance does not reset authentication or repository data.

### Android screen capture

Normal connected screens allow screenshots and recording by default, including repository details. Settings > Privacy > Block screenshots restores app-wide protection; the preference is stored only on the device. Credential entry and startup before session restoration remain protected with FLAG_SECURE, including before sign-out or rejected credentials return to sign-in. Screenshots can contain private repository data; use care when sharing. No changes to encrypted session storage or management defaults.

### Android profile photo

The authenticated GitHub account ID and avatar URL identify the header avatar. Only the HTTPS GitHub avatar host and exact account path are allowed; no token or external URL is forwarded, and redirects are refused. The Android system photo picker can replace the displayed photo with a device-only, per-account resized JPEG in private app storage; no broad media permission or upload. Settings offers reset to the GitHub photo, refresh and initials fallback. JPEG/PNG/WebP input capped at 8 MiB, dimensions and pixel count checked before downsampling. No change to GitHub account's actual profile photo.

### Android screens

Home, Repos, Activity, Inbox and Settings sit in a floating bar at the bottom. A repository and its files open as full screens with a way back. Light and Dark, loading, no connection, no permission and nothing-to-do each have their own screen. Line icons come from GC UI (MIT notice in docs/GC-UI-LICENSE.txt) and the font is Hanken Grotesk (docs/HankenGrotesk-OFL.txt).

Activity counts workflow runs of the last seven days across at most 30 owned repositories, four requests at a time, and says when the count covers only some of them. It needs Actions read access. No failure is counted as zero. API responses are limited to 4 MiB.

### Android online repository search

Repos searches with the authenticated GitHub repository Search API, scoped to the signed-in owner (including forks and private repositories visible to the token). A 650 ms debounce limits requests; keyboard Search and the search icon allow an explicit refresh. Results replace the list while searching, with loading, error, retry, empty and incomplete-result states. Search returns at most the first 100 GitHub-ranked matches; refine broad queries. Provider indexing, rate limits and token permissions apply. The unfiltered repository browser still shows the loaded authorized inventory with its existing sort and visibility controls. Queries are sent only to GitHub, are not persisted, and stale responses are discarded when the query or session changes. No token, permission or management-policy change.

### Android Inbox compatibility

The inbox explains GitHub notifications API credential restrictions and offers a user-initiated browser link to the fixed official notifications page. No app credential is forwarded. Repository activity remains a separately labeled destination, not a substitute notification feed. GitHub account permissions are unchanged. Pull request comments in Activity are distinguished from issue comments when the event payload supplies the pull request marker. See https://docs.github.com/en/rest/activity/notifications.
