# GitHub Access — Changelog

**Internal document revision:** rev.10  
**Last edited:** 2026-12-26T18:40:01-06:00

Developer preview. There is no signed or Stable release.

## Unreleased

- Android 0.4.0-dev and web 0.4.0: people sign in with GoreeCloud Identity, then connect GitHub once. From the drawings approved on December 24, 2026. See [Signing in](SIGN-IN.md).
  - Web: the sign-in gate of Identity stands in front, the server has no network port, and only named people get in. Each person has a GitHub connection of their own on every browser.
  - Android: the phone's own browser signs in. The app closes when Identity ends the sign-in, and each person's token is sealed separately.
  - A GitHub connection from before moves to the first person who signs in there.
- Android 0.3.3-dev and web 0.3.3: a failed check shows its steps at once and adds the last lines of the log when they arrive.
- Web 0.3.3 opens without a connection and can be installed. It keeps only its own files on the device: no answer from GitHub, no picture and no token. A new version is kept only when all of its files arrived. It looks again by itself when the connection is back.
- The container's base image is fixed to one exact version, and its files are readable for the app's own account whatever the builder's settings are.
- Android 0.3.2-dev and web 0.3.2: the profile picture at the top is slightly smaller, so it looks as big as the button beside it.
- Android 0.3.1-dev and web 0.3.1, after trying the new actions with a real account:
  - Failed checks and steps come first, and step names no longer show long version codes.
  - A new issue opens at once. Before, the list could still say that no issues are open.
  - Android reads a repository again when you come back from an issue or pull request, so a closed one no longer stays in the list.
  - A finished change is confirmed with a check mark instead of a warning sign.
- Web 0.3.0: every page rebuilt from the blue drawings approved on December 24 and 25, 2026, with the same rules as Android.
  - Home says what needs you now. On wide screens the chosen item stands next to the list.
  - Pages for a repository, pull request, issue, failed check, changed files and what the token can do.
  - Merge, comment, close and open again, write an issue, run failed jobs again and set the stage. The server checks each one again and accepts nothing else.
  - The account picture comes through the server, so the browser still talks to nobody else.
  - The address says where you are, so Back and bookmarks work. A wrong address has its own page.
  - Icons for the home screen, a web app manifest and a `/favicon.ico`, all made from the approved drawing.
  - A button reads everything again, and so does coming back after ten minutes.
- Android 0.3.0-dev, from the drawings approved on December 25, 2026:
  - A repository shows its description, license, stage and newest release. New lists for issues and releases.
  - The stage is a public topic such as `stage-alpha`. The owner sets it in the app. Without exactly one such topic the app says "Not set".
  - The account picture is at the top right and opens the profile and settings.
  - Pull requests, issues and failed checks open inside the app: text, checks, comments, changed files, steps and the last lines of the log.
  - New changes: merge a pull request, comment, close and open again, write an issue, run failed jobs again, set the stage. Each asks first, reads its target again, and is refused while the app is read only.
  - Home shows critical and high dependency alerts when the token may see them.
  - "What your token can do" in Settings asks GitHub with requests that cannot change anything, and shows when the token ends.
- Android 0.2.1-dev, after the first look with a real account:
  - Home counts pull requests that are ready. Drafts get one line with their number, because they are still being worked on.
  - The headline uses GitHub's own count. Before, it could never say more than 50 pull requests.
  - Checks are read for up to 100 owned repositories instead of 30.
  - The clock and status icons are dark on the pale screens, so they can be read.
  - Activity shows the number of a pull request or issue when GitHub leaves out its title, and large numbers have a separator.
- Android 0.2.0-dev: every screen rebuilt from the blue drawings approved on December 24, 2026 ([#18](https://github.com/GoreeCloud/github-access/pull/18)).
  - Home answers "what needs me now": failed checks on the default branch first, then open pull requests with their result. It says how many repositories were checked and never shows an unknown result as passed.
  - A repository lists its open pull requests, checks, branches and commits. Tapping one opens it on GitHub.
  - Pull down to read everything again. After ten minutes away, the app does it by itself.
  - A token that GitHub refuses is reported as refused, and one typed without a connection is kept in the field.
  - Files open as a full screen with a way back, not in a dialog.
  - New screens for no connection, no permission, loading and nothing to do.
  - Settings groups profile, look, privacy, repositories and support. "Report a problem" opens a public GitHub page only after a tap.
  - New app icon, one-color icon and start screen, all made from the approved drawing by `scripts/verify-brand.mjs`.
  - Stars and forks are no longer shown.
- Web: the tab icon is the new app icon.
- Development: a separate preview app with made-up data and no network permission makes pictures of every screen on each pull request.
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
