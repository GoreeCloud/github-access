# GitHub Access — Changelog

**Internal document revision:** rev.2  
**Last edited:** 2026-12-24T07:41:47-06:00

Developer preview. There is no signed or Stable release.

## Unreleased

- Web: on phones the bar at the bottom keeps its place while the page scrolls. Only the area above it scrolls now.
- Web: a saved session that the server cannot read, for example after `GCA_SESSION_KEY` changes, now returns the person to sign-in. Before this fix the page said that sign-in was not configured and kept Connect disabled until the cookie was cleared.
- Web: dialogs work from the keyboard. Focus moves in, Tab stays inside, Escape closes, and focus returns to the control that opened the dialog.
- Documentation: added the six required records in this folder ([#16](https://github.com/GoreeCloud/github-access/pull/16)).
- Android 0.1.12-dev: online repository search, flat lists instead of cards, creation in the header, and a clear explanation when the GitHub inbox does not accept the token ([#14](https://github.com/GoreeCloud/github-access/pull/14)).
- Example settings no longer name an owner's address or account ([#15](https://github.com/GoreeCloud/github-access/pull/15)).

## 2026-12-05

- Linked the root license from the README ([#13](https://github.com/GoreeCloud/github-access/pull/13)).

## 2026-12-01

- Android 0.1.9-dev: seven-day workflow count and a tabbed repository workspace ([#11](https://github.com/GoreeCloud/github-access/pull/11)).
- Android 0.1.8-dev: native interface refresh ([#10](https://github.com/GoreeCloud/github-access/pull/10)).
- Android: account picture with a device-only replacement ([#9](https://github.com/GoreeCloud/github-access/pull/9)); screenshot control ([#8](https://github.com/GoreeCloud/github-access/pull/8)).
- Web and Android: Light by default ([#7](https://github.com/GoreeCloud/github-access/pull/7)).
- Web: sign-in limited to one authorized account ([#6](https://github.com/GoreeCloud/github-access/pull/6)); encrypted server-side sessions ([#5](https://github.com/GoreeCloud/github-access/pull/5)).
- First-party icon ([#4](https://github.com/GoreeCloud/github-access/pull/4)); commit-pinned file browser ([#3](https://github.com/GoreeCloud/github-access/pull/3)); repository details and safer administration ([#2](https://github.com/GoreeCloud/github-access/pull/2)); first web and Android dashboard ([#1](https://github.com/GoreeCloud/github-access/pull/1)).
