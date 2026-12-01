# GoreeCloud GitHub Access

An independent developer-preview GitHub management client for native Android and a self-hosted browser application. The approved dashboard uses navy surfaces, rounded repository cards, blue accents, search, overview metrics, five navigation sections and a repository creation action. It is not an official GitHub product.

## Current capabilities

- Read the authenticated user and accessible public/private repositories with pagination; search names/descriptions locally.
- Recent account events and notifications where token permissions allow them.
- Read-only repository details: default branch, stars/forks, first 20 branches, latest 10 commits and latest 10 Actions runs. Sections report unavailable permissions independently.
- Read-only default-branch file explorer pinned to a commit SHA, folder navigation and plain-text line-numbered preview (128 KiB, first 5,000 lines; no raw URL, submodule traversal, edits or script execution).
- Sessions start read-only at the application API boundary. Enable repository management in Settings for each session; GitHub token permissions are unchanged.
- Open issue and pull request counts for repositories owned by the signed-in user; unavailable metrics are displayed as an em dash, not fabricated numbers.
- Create personal repositories, defaulting to private. Administrative deletion requires exact full repository-name confirmation, a fresh matching GitHub repository ID/name and administrative permission. Web archiving also checks identity and permission. These checks reduce stale-target risk but are not atomic with the mutation; concurrent rename or replacement remains possible. A successful mutation followed by a failed refresh clears the stale list and requires reconnection.
- Android uses Kotlin and native Jetpack Compose, not a WebView; web uses React.

## Product identity

Original first-party icon source: [GoreeCloud/brand-assets](https://github.com/GoreeCloud/brand-assets/tree/6a35775c233629aedd30e8cc34128abec5ac6d25/products/github-access). The pinned SVG is copied byte-for-byte to web/public/favicon.svg; Android adaptive, round and themed monochrome launcher resources derive from its geometry via scripts/verify-brand.mjs. Run node scripts/verify-brand.mjs to check provenance and packaging references; --write regenerates only native vector derivatives from the reviewed source. No GitHub logo is used. Founder visual review and separate artwork-rights decision remain pending. Source license does not grant third-party brand/trademark rights.

## Development

Web: Node 24, run `cd web && npm ci && npm test && npm run build`. For local development use `npm run dev` on loopback. For a native Android build use JDK 17 or a compatible newer JDK, Gradle 9.5.0, Android SDK platform 37.1, and run `gradle -p android :app:testDebugUnitTest :app:assembleDebug`. A debug APK is not a signed production release.

## Privacy and security

This preview accepts a short-lived personal access token entered directly by the owner. Clients send it only to HTTPS api.github.com, reject redirects, and keep it in process/tab memory, not persistent storage. Do not use a broad or long-lived production token; use appropriate repository grants and permissions, especially administration for deletion. A token in browser memory remains accessible to script executing in that origin; never deploy an untrusted build or enable third-party scripts. No telemetry, server-side token storage, or credential synchronization is included. Use a separate disposable repo for mutation tests. GitHub authorization governs actual API visibility and permissions. No GitHub credentials or private account data belong in source, test fixtures, logs or APKs.

## Deployment

The included container is for a separately qualified HTTPS reverse proxy: run `docker compose up --build -d` on an authorized host after verifying images, ports, domain and access policy. Default host binding is loopback only on port 8780. Do not expose plain HTTP or an unreviewed public instance. This is deployment configuration, not evidence of a live deployment.

## Limitations and acceptance

GitHub App/OAuth sign-in, secure persistent sessions, organization creation, workflow controls, code editing, issues/PR management, Android archiving, real-account mutation acceptance, production deployment and signed release remain pending. Activity/notification previews show bounded recent results. Dashboard counts are scoped to the account's owned repositories and may be incomplete due to GitHub search visibility. Full GoreeCloud UI/Mesh/Identity/GoreeShield/Wardveil integration requires qualification; this is an original implementation of the founder-approved visual direction, not a claim of MIPS compliance.

Source license: AGPL-3.0; see LICENSE. React, Vite, AndroidX, Kotlin, Gradle and their dependencies remain independently licensed third-party components. GitHub names and marks belong to their respective owners. No third-party GitHub UI code or brand artwork is bundled.
