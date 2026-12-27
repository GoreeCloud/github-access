# GitHub Access — Signing in

**Internal document revision:** rev.1  
**Last edited:** 2026-12-26T18:40:01-06:00

People sign in with GoreeCloud Identity. Then they connect GitHub once, with a token of their own. Without a person, nothing from GitHub opens.

## Web

The [sign-in gate](https://github.com/GoreeCloud/identity/tree/main/gate) of GoreeCloud Identity stands in front of the app. The web server asks it who is signed in and passes the fixed ID of the account on.

- **Only through the gate.** With Identity, the server listens on a private file socket and has no network port. It does not start with half of the settings.
- **Only the people you name.** `GCA_PEOPLE` lists the account IDs, as `identity.py people --ids` shows them. Anybody else is told that this account may not use the app, and gets nothing.
- **One GitHub connection for each person,** encrypted, on every browser of theirs. Signing out keeps it, "Disconnect GitHub" removes it.
- **A connection from before Identity** moves to the first allowed person who signs in with that same browser. The old cookie is removed.
- **An account that is blocked or signed out at Identity** stops working here within five minutes.

### Set it up

1. Connect the app at Identity: add it to the reviewed list, make a key, and run `identity.py connect github-access --host HOST --keys FOLDER --yes`.
2. Start the gate with `--client github-access-web`, as its README shows.
3. Put `GCA_ORIGIN`, `GCA_PEOPLE`, `GCA_SESSION_KEY`, `GCA_USER`, `GCA_SESSIONS` and `GCA_SOCKET_DIR` in a private `.env`. Both folders belong to that user alone (0700).
4. `docker compose -f compose.yaml -f compose.identity.yaml up --build -d`
5. In the web server, copy the example of the gate's README. The app's address is `unix//…/github-access.sock`. Remove every `X-GoreeCloud-*` header that a visitor sends.

**The way back:** start the app with `compose.sessions.yaml` again and take the gate out of the web server. Connections that were made with Identity stay sealed and unused, so people connect GitHub again.

Without these settings, the app keeps its earlier way: one GitHub login, and a cookie for each browser. The gate's header then means nothing.

## Android

The app opens the phone's own browser, with OpenID Connect, a one-time code and PKCE. It never sees the password.

- **Which Identity:** `gradle -PidentityHost=identity.example.org` builds an app for one Identity. Without it, the app asks for the address.
- **Its record at Identity** is `github-access-android`, a public client that returns to `com.goreecloud.githubaccess:/signed-in`.
- **On the phone:** the sign-in and each person's GitHub token are sealed with keys that Android never releases. Another person on the same phone gets a place of their own.
- **A token from before Identity** belongs to the first person who signs in on that phone.
- **When Identity ends the sign-in,** the app closes the next time it looks, at every start and refresh. Without a connection, nobody is signed out.
- **Signing out** ends it on the phone and at Identity. The GitHub token stays sealed for that person.
