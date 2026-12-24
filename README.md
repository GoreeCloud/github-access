# GoreeCloud GitHub Access

**Internal document revision:** rev.1 (first controlled baseline)  
**Last edited:** 2026-12-09T08:33:10-06:00

An independent developer-preview GitHub management client for native Android and a self-hosted browser application. The approved dashboard uses navy surfaces, rounded repository cards, blue accents, search, overview metrics, five navigation sections and a repository creation action. It is not an official GitHub product.

## Current capabilities

- Read the authenticated user and accessible public/private repositories with pagination; web searches names/descriptions locally; Android queries GitHub’s authenticated repository search API.
- Recent account events and notifications where token permissions allow them.
- Read-only repository details: default branch, stars/forks, first 20 branches, latest 10 commits and latest 10 Actions runs. Sections report unavailable permissions independently.
- Read-only default-branch file explorer pinned to a commit SHA, folder navigation and plain-text line-numbered preview (128 KiB, first 5,000 lines; no raw URL, submodule traversal, edits or script execution).
- Repository management is enabled by default after sign-in. Settings retains a read-only toggle; the API client rejects writes when disabled. GitHub permissions, typed deletion confirmation and fresh identity checks remain mandatory.
- Open issue and pull request counts for repositories owned by the signed-in user; unavailable metrics are displayed as an em dash, not fabricated numbers.
- Create personal repositories, defaulting to private. Administrative deletion requires exact full repository-name confirmation, a fresh matching GitHub repository ID/name and administrative permission. Web archiving also checks identity and permission. These checks reduce stale-target risk but are not atomic with the mutation; concurrent rename or replacement remains possible. A successful mutation followed by a failed refresh clears the stale list and requires reconnection.
- Android uses Kotlin and native Jetpack Compose, not a WebView; web uses React.

## Product identity

Original first-party icon source: [GoreeCloud/brand-assets](https://github.com/GoreeCloud/brand-assets/tree/6a35775c233629aedd30e8cc34128abec5ac6d25/products/github-access). The pinned SVG is copied byte-for-byte to web/public/favicon.svg; Android adaptive, round and themed monochrome launcher resources derive from its geometry via scripts/verify-brand.mjs. Run node scripts/verify-brand.mjs to check provenance and packaging references; --write regenerates only native vector derivatives from the reviewed source. No GitHub logo is used. Founder visual review and separate artwork-rights decision remain pending. Source license does not grant third-party brand/trademark rights.

## Development

Web: Node 24, run `cd web && npm ci && npm test && npm run build`. For local development use `npm run dev` on loopback. For a native Android build use JDK 17 or a compatible newer JDK, Gradle 9.5.0, Android SDK platform 37.1, and run `gradle -p android :app:testDebugUnitTest :app:assembleDebug`. A debug APK is not a signed production release.

## Privacy and security

Android saves a GitHub-validated scoped token using AES-256-GCM with a non-exportable Android Keystore key; private preferences hold only encrypted ciphertext and IV. Restores on app launch, no app-imposed timeout. Disconnect destroys the local key and saved ciphertext. GitHub expiration/revocation, app-data deletion or key invalidation can require reconnecting. Network failures do not erase valid saved sign-in. Backups remain disabled.

Web persistent sign-in requires the session service configured with an exact HTTPS origin, owner-only session storage and a random 32-byte encryption key. Tokens are validated by GitHub and encrypted server-side; browser receives only an opaque Secure HttpOnly SameSite=Strict cookie (rolling 365-day inactivity lifetime, subject to browser limits). No browser local/session storage for tokens. The backend has an allowlisted GitHub proxy, bounded requests, exact origin/custom-header checks, session deletion and provider permission/identity checks for repository mutations. Owner login allowlisted; single process only; in-flight requests may complete after logout. GitHub token expiry/revocation always applies. The app's read-only toggle is a client safety control, not a separate provider authorization grant. Use a least-privilege token; no analytics or credential logging. No real token belongs in source, tests, logs or APKs.

## Deployment

Independent deployments must supply their own host, HTTPS origin, authorized GitHub login, storage and freshly generated session key. The example environment leaves all three session settings empty; the session-enabled Compose override rejects unset or empty values. Source access does not grant access to another operator's server or credentials.

The included container is for a separately qualified HTTPS reverse proxy. Persistent web sessions require the additional compose.sessions.yaml override, a private session-data directory writable by container UID 1000 (mode 0700), and an owner-only .env with GCA_ORIGIN, GCA_ALLOWED_LOGIN (authorized owner login) and GCA_SESSION_KEY. Use a securely generated 32-byte base64 key, preserve it securely, and never commit it. Run docker compose -f compose.yaml -f compose.sessions.yaml config --quiet before building; do not print expanded configuration. Base Compose alone serves the static UI but intentionally disables web sign-in. For the base container: run `docker compose up --build -d` on an authorized host after verifying images, ports, domain and access policy. Default host binding is loopback only on port 8780. Do not expose plain HTTP or an unreviewed public instance. This is deployment configuration, not evidence of a live deployment.

## Project records

[Changelog](docs/CHANGELOGS.md) · [Implemented features](docs/IMPLEMENTED%20FEATURES.md) · [Planned features](docs/PLANNED%20FEATURES.md) · [Roadmap](docs/ROADMAP.md) · [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md) · [Integrations](docs/INTEGRATIONS.md)

If the server cannot read a saved web session, for example because `GCA_SESSION_KEY` changed, the app asks for sign-in again and the server logs one line without session details. Restoring the previous key restores sessions that have not been replaced.

## Limitations and acceptance

GitHub App/OAuth sign-in, real-account persistent sign-in acceptance, organization creation, workflow controls, code editing, issues/PR management, Android archiving, real-account mutation acceptance, production deployment and signed release remain pending. Activity/notification previews show bounded recent results. Dashboard counts are scoped to the account's owned repositories and may be incomplete due to GitHub search visibility. Full GoreeCloud UI/Mesh/Identity/GoreeShield/Wardveil integration requires qualification; this is an original implementation of the founder-approved visual direction, not a claim of MIPS compliance.

Source license: [AGPL-3.0](LICENSE). React, Vite, AndroidX, Kotlin, Gradle and their dependencies remain independently licensed third-party components. GitHub names and marks belong to their respective owners. No third-party GitHub UI code or brand artwork is bundled.

### Appearance

Light is the default on web and Android. Settings offers Dark, with only the appearance preference saved locally. Current semantic colors and Iris accent roles are mapped from GoreeCloud/gc-ui 605bfb29ae6c83ecc75896b0abcda330fe193401 (alpha, provisional palette). The original launcher identity is unchanged. Switching appearance does not reset authentication or repository data.

### Android screen capture

Normal connected screens allow screenshots and recording by default, including repository details. Settings > Privacy > Block screenshots restores app-wide protection; the preference is stored only on the device. Credential entry and startup before session restoration remain protected with FLAG_SECURE, including before sign-out or rejected credentials return to sign-in. Screenshots can contain private repository data; use care when sharing. No changes to encrypted session storage or management defaults.

### Android profile photo

The authenticated GitHub account ID and avatar URL identify the header avatar. Only the HTTPS GitHub avatar host and exact account path are allowed; no token or external URL is forwarded, and redirects are refused. The Android system photo picker can replace the displayed photo with a device-only, per-account resized JPEG in private app storage; no broad media permission or upload. Settings offers reset to the GitHub photo, refresh and initials fallback. JPEG/PNG/WebP input capped at 8 MiB, dimensions and pixel count checked before downsampling. No change to GitHub account's actual profile photo.

### Native interface refresh

Android 0.1.8-dev redesigns all five main destinations with compact fixed headers, destination-specific actions, current GC UI glyphs (MIT notice in docs/GC-UI-LICENSE.txt), semantic surface cards, repository visibility filters and name sorting, human-readable chronological activity, actionable notification states, grouped settings and separate destructive confirmation. Existing authentication, capture policy, profile photo and management safeguards remain intact. Workflow totals remain unavailable.

### Workflow overview and repository workspace

Android 0.1.9-dev adds a seven-day workflow count across at most 30 owned repositories, four requests at a time, with explicit partial coverage and provider result cap. Requires Actions read access. No failure is counted as zero. Repository details now use a full-height workspace with Overview, Branches, Commits and Actions tabs; file browsing and explicit deletion confirmation retained. API responses are bounded to 4 MiB.

### Android online repository search

Android 0.1.10-dev queries the authenticated GitHub repository Search API from Home and Repositories, scoped to the signed-in owner (including forks and private repositories visible to the token). A 650 ms debounce limits requests; keyboard Search and the search icon allow an explicit refresh. Results replace the dashboard while searching, with loading, error, retry, empty and incomplete-result states and compact native repository rows. Search returns at most the first 100 GitHub-ranked matches; refine broad queries. Provider indexing, rate limits and token permissions apply. The unfiltered repository browser still shows the loaded authorized inventory with its existing sort and visibility controls. Queries are sent only to GitHub, are not persisted, and stale responses are discarded when the query or session changes. No token, permission or management-policy change.

### Android compact workspace

0.1.11-dev replaces repeated repository cards with shared content-first rows across Home, Repositories and online search, compacts the dashboard metrics and profile summary, flattens Activity and Settings, moves repository creation into the header, and displays the installed package version in Settings. Existing Iris tokens, navigation and account controls are retained. No search API or authorization behavior changes.

### Android Inbox compatibility

0.1.12-dev explains GitHub notifications API credential restrictions and offers a user-initiated browser link to the fixed official notifications page. No app credential is forwarded. Repository activity remains a separately labeled destination, not a substitute notification feed. GitHub account permissions are unchanged. Pull request comments in Activity are distinguished from issue comments when the event payload supplies the pull request marker. See https://docs.github.com/en/rest/activity/notifications.
