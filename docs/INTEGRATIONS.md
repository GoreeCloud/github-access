# GitHub Access — Integrations

**Internal document revision:** rev.5  
**Last edited:** 2026-12-26T18:40:01-06:00

| Integration | State | Boundary |
| --- | --- | --- |
| GitHub REST API | In use | Only `api.github.com`. The web service allows a fixed list of paths and methods. |
| GitHub log storage | In use | The end of a failed log comes from the address that GitHub gives. Only its two storage names are allowed, and they get no token. |
| GitHub avatars | In use | Only GitHub's avatar host and the signed-in account. No token is sent. |
| GoreeCloud UI | Partial. Line icons are copied from gc-ui `605bfb2` | Both apps use this product's own approved blue palette |
| GoreeCloud Mesh | Not integrated | Would need read-only status first |
| GoreeCloud Identity | Built, not connected yet | Web uses the sign-in gate, Android the phone's browser. See [Signing in](SIGN-IN.md) |
| Open Sync | Not integrated | Preferences stay on each device |
| Wardveil | Not integrated | No qualified security check of a release yet |
| GoreeShield | Not integrated | No analytics. Tokens are never logged |

Missing required integrations block Anchor status.

## Dependencies

React and Vite for web; Kotlin, Jetpack Compose and AndroidX for Android; Node 24 for the service. Android bundles the Hanken Grotesk font under the [SIL Open Font License](HankenGrotesk-OFL.txt). Unit tests use `org.json`. Each keeps its own license. This project is [AGPL-3.0](../LICENSE).
