# GitHub Access — Implemented features

**Internal document revision:** rev.2  
**Last edited:** 2026-12-24T07:41:47-06:00

Evidence is the unit tests and builds that [CI](../.github/workflows/ci.yml) runs on every pull request. "Not yet tested" lists what CI does not prove.

| Capability | Android | Web |
| --- | --- | --- |
| Account and accessible repositories, public and private | Yes | Yes |
| Search the loaded repositories | No, search is online | Yes |
| Search GitHub for the signed-in owner's repositories, first 100 matches | Yes | No |
| Open issue and pull request totals for owned repositories | Yes | Yes |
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

## Not yet tested

- Creating, archiving or deleting a repository with a real account.
- Screen readers, large text and high contrast on either platform.
- Upgrade and data continuity between Android versions as a repeatable test.

## Known limits

- GitHub's notifications API does not accept fine-grained tokens. The inbox stays unavailable with one.
- Identity checks before archive and delete reduce the risk of acting on the wrong repository. They are not atomic with the change.
- One server process only. The web service has no shared session store.
