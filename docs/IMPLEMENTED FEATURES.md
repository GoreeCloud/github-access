# GitHub Access — Implemented features

**Internal document revision:** rev.7  
**Last edited:** 2026-12-26T18:40:01-06:00

Evidence is the unit tests and builds that [CI](../.github/workflows/ci.yml) runs on every pull request. "Not yet tested" lists what CI does not prove.

| Capability | Android | Web |
| --- | --- | --- |
| Account and accessible repositories, public and private | Yes | Yes |
| Search the loaded repositories | No, search is online | Yes |
| Search GitHub for the signed-in owner's repositories, first 100 matches | Yes | No |
| What needs you: failed default-branch checks and open pull requests that are not drafts, at most 100 owned repositories and 100 listed pull requests | Yes | Yes |
| Open issue total for owned repositories | Yes, in Activity | Yes |
| Open pull requests of one repository, first 30 | Yes | Yes |
| Description, license, stage and newest release of a repository | Yes | Yes |
| Open issues, first 50, and releases, first 20, of one repository | Yes | Yes |
| One pull request, issue or run with checks, comments, changed files and the end of a failed log | Yes | Yes |
| Merge, comment, close, open again, write an issue, run failed jobs again, set the stage | Yes | Yes |
| Critical and high dependency alerts on Home, when the token may see them | Yes | Yes |
| What the token may do and when it ends | Yes | Yes |
| Seven-day workflow count, at most 30 owned repositories | Yes | No |
| Repository branches, commits and Actions runs, read only | Yes | Yes |
| File browser pinned to one commit, text up to 128 KiB | Yes | Yes |
| Recent activity and notifications, where the token allows them | Yes | Yes |
| Create a repository, private by default | Yes | Yes |
| Archive a repository | No | Yes |
| Delete a repository after typing its full name | Yes | Yes |
| Read-only switch | Yes | Yes |
| Light and Dark | Yes | Yes |
| Saved sign-in | Encrypted with Android Keystore | Encrypted on the server, opaque cookie in the browser |
| Dialogs usable from the keyboard | Not yet tested | Yes |
| First start, a refused token and no connection tested on an emulator, and every control checked for a spoken name and a size of at least 44 dp | Yes, with no real account | No |
| Pictures of every screen in Light, Dark and large text on each pull request | Yes, with made-up data | No |
| Opens without a connection, and can be installed from the browser | Yes, as an app | Yes |
| Sign in with GoreeCloud Identity, then connect GitHub once | Built, not connected yet | Built, not connected yet |

## Not yet tested

- Creating, archiving or deleting a repository, and merging, commenting, closing, running again or setting a stage, with a real account.
- A real screen reader on either platform.
- Upgrade and data continuity between Android versions as a repeatable test.

## Known limits

- GitHub's notifications API does not accept fine-grained tokens. The inbox stays unavailable with one.
- Identity checks before archive and delete reduce the risk of acting on the wrong repository. They are not atomic with the change.
- One server process only. The web service has no shared session store.
