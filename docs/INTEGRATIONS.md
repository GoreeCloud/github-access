# GitHub Access — Integrations

**Internal document revision:** rev.1  
**Last edited:** 2026-12-24T07:14:53-06:00

| Integration | State | Boundary |
| --- | --- | --- |
| GitHub REST API | In use | Only `api.github.com`. The web service allows a fixed list of paths and methods. |
| GitHub avatars | In use on Android | Only GitHub's avatar host and the signed-in account. No token is sent. |
| GoreeCloud UI | Partial. Color roles are copied from gc-ui `605bfb2` | The interface does not yet meet the content-first rule |
| GoreeCloud Mesh | Not integrated | Would need read-only status first |
| GoreeCloud Identity | Not integrated | Web access is limited to one configured GitHub login |
| Open Sync | Not integrated | Preferences stay on each device |
| Wardveil | Not integrated | No qualified security check of a release yet |
| GoreeShield | Not integrated | No analytics. Tokens are never logged |

Missing required integrations block Anchor status.

## Dependencies

React and Vite for web; Kotlin, Jetpack Compose and AndroidX for Android; Node 24 for the service. Each keeps its own license. This project is [AGPL-3.0](../LICENSE).
