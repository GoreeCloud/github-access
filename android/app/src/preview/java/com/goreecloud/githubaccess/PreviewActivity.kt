package com.goreecloud.githubaccess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import java.time.Instant
import org.json.JSONObject

/** Only in the separate preview app. Every screen with made-up data, no network and no sign-in, for pictures and tests. */
class PreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = intent.getStringExtra("screen") ?: "home"
        val mode = normalizedAppearance(intent.getStringExtra("mode"))
        styleBars(mode == "dark", screen in listOf("offline", "noaccess"))
        setContent { BlueTheme(mode) { Sample(screen, mode) } }
    }
}

private fun at(minutes: Long) = Instant.now().minusSeconds(minutes * 60).toString()
private fun waiting(mark: Mark, title: String, repo: String, number: Int?, note: String) = WaitingItem(mark, title, repo, number, note, at(20), "")
private val sampleNeeds = NeedsYou(
    listOf(
        waiting(Mark.FAILED, "Nightly build failed", "a/viewer", null, "viewer · 20 min ago"),
        waiting(Mark.WAITING, "Recover web sign-in when a saved session cannot be read", "a/github-access", 16, "github-access #16 · checks passed"),
        waiting(Mark.WAITING, "Search online GitHub repositories", "a/github-access", 14, "github-access #14 · checks passed"),
        waiting(Mark.WAITING, "Remove owner-specific deployment defaults", "a/github-access", 15, "github-access #15 · checks passed"),
    ),
    listOf("a/mesh", "a/identity", "a/launcher", "a/pdf"), 30, 30, true, false,
)

private fun repo(id: Long, name: String, language: String, hidden: Boolean = false, archived: Boolean = false) = JSONObject().put("id", id).put("name", name).put("full_name", "a/$name")
    .put("language", language).put("private", hidden).put("archived", archived).put("default_branch", "main")
private val sampleRepos = listOf(
    repo(1, "github-access", "Kotlin"), repo(2, "mesh", "Go"), repo(3, "family-notes", "Markdown", true), repo(4, "a-long-repository-name-that-has-to-wrap-well", "TypeScript"),
    repo(5, "viewer", "C++"), repo(6, "old-site", "HTML", false, true), repo(7, "launcher", "Kotlin"), repo(8, "backup", "Rust"),
)

private fun pull(number: Int, title: String, draft: Boolean) = JSONObject().put("number", number).put("title", title).put("draft", draft).put("html_url", "https://github.com/a/b")
private fun run(name: String, result: String, minutes: Long) = JSONObject().put("name", name).put("conclusion", result).put("head_branch", "main").put("created_at", at(minutes)).put("html_url", "https://github.com/a/b")
private val sampleDetails = RepoInspection(
    listOf(JSONObject().put("name", "main").put("protected", true), JSONObject().put("name", "fix/web-session-recovery")),
    listOf(JSONObject().put("sha", "f866ab0930f9").put("commit", JSONObject().put("message", "Recover web sign-in").put("author", JSONObject().put("date", at(300))))),
    listOf(run("CI", "success", 15), run("Nightly build", "failure", 90), run("CI", "cancelled", 3000)),
    listOf(pull(16, "Recover web sign-in when a saved session cannot be read", true), pull(15, "Remove owner-specific deployment defaults", true), pull(14, "Search online GitHub repositories", true), pull(12, "Compact web workspace header", false)),
)

private fun event(type: String, repo: String, minutes: Long, payload: JSONObject = JSONObject()) = JSONObject().put("type", type).put("repo", JSONObject().put("name", "a/$repo")).put("created_at", at(minutes)).put("payload", payload)
private val sampleEvents = listOf(
    event("PullRequestEvent", "github-access", 12, JSONObject().put("action", "opened").put("pull_request", JSONObject().put("title", "Recover web sign-in"))),
    event("PushEvent", "mesh", 95), event("CreateEvent", "viewer", 1500), event("ReleaseEvent", "launcher", 9000),
)
private fun mail(title: String, repo: String, unread: Boolean, minutes: Long) = JSONObject().put("subject", JSONObject().put("title", title)).put("repository", JSONObject().put("full_name", "a/$repo")).put("unread", unread).put("updated_at", at(minutes))
private val sampleMail = listOf(mail("Update the build tools", "viewer", true, 30), mail("Question about the backup format", "backup", true, 400), mail("Release notes for November", "launcher", false, 20000))

private val nothing = object : SettingsActions {
    override fun choosePhoto() = Unit
    override fun useGitHubPhoto() = Unit
    override fun appearance(mode: String) = Unit
    override fun blockScreenshots(on: Boolean) = Unit
    override fun allowChanges(on: Boolean) = Unit
    override fun report() = Unit
    override fun disconnect() = Unit
}

@Composable
private fun Sample(screen: String, mode: String) {
    when (screen) {
        "opening" -> OpeningScreen()
        "connect" -> ConnectScreen("", null, false, {}, {}, {})
        "connect-error" -> ConnectScreen("sample", "GitHub ended this sign-in. Connect again.", false, {}, {}, {})
        "repo", "checks" -> RepoScreen(sampleRepos[0], sampleDetails, false, mapOf("a/github-access#16" to true, "a/github-access#15" to true, "a/github-access#14" to true, "a/github-access#12" to false), if (screen == "repo") "Pull requests" else "Checks", true, {}, {}, {}, {}, {})
        "files" -> FilesScreen("Files", "github-access · main · f866ab0", false, false, "", {}, {}, {}) {
            val entries = listOf(FileEntry("android", "dir", 0), FileEntry("docs", "dir", 0), FileEntry("web", "dir", 0), FileEntry("LICENSE", "file", 34523), FileEntry("README.md", "file", 8873))
            items(entries.size) { FileRow(entries[it], true) {} }
        }
        "code" -> FilesScreen("compose.yaml", "github-access / compose.yaml · main · f866ab0", true, false, "", {}, {}, {}) {
            val lines = listOf("services:", "  web:", "    build: ./web", "    ports:", "      - \"127.0.0.1:8780:8780\"", "    read_only: true", "    cap_drop: [ALL]")
            items(lines.size) { CodeLine(it + 1, lines[it]) }
        }
        "create" -> { Tabs("Repos") { Repos(it) }; CreateDialog(false, "", {}) { _, _, _ -> } }
        "delete" -> { Tabs("Repos") { Repos(it) }; DeleteDialog("a/old-site", false, "", {}) {} }
        "repos" -> Tabs("Repos") { Repos(it) }
        "activity" -> Tabs("Activity") { ActivityScreen(sampleEvents, false, "214 workflow runs in 7 days · 12 open issues", it, {}) { null } }
        "inbox" -> Tabs("Inbox") { InboxScreen(sampleMail, "Ready", false, false, it, {}, {}, {}) }
        "noaccess" -> Tabs("Inbox") { InboxScreen(null, "Permission unavailable", false, false, it, {}, {}, {}) }
        "offline" -> Tabs("Home") { StateScreen(Badge.CROSS, "No connection", "Your sign-in is safe on this phone. Try again when you are back online.", "Try again", {}, bottom = it) }
        "settings" -> Tabs("Settings") { SettingsScreen(SettingsView("GoreeCloud", null, false, false, "", mode, false, true, false, "preview"), nothing, it) }
        "loading" -> Tabs("Home") { HomeScreen(null, 12 to 30, null, it, {}, {}, {}, {}, {}) }
        "quiet" -> Tabs("Home") { HomeScreen(NeedsYou(emptyList(), listOf("a/mesh"), 30, 30, true, false), 30 to 30, null, it, {}, {}, {}, {}, {}) }
        "partial" -> Tabs("Home") { HomeScreen(sampleNeeds.copy(checkedRepos = 27, eligibleRepos = 46, items = sampleNeeds.items.take(2), unlistedPulls = 151, morePulls = true, drafts = 1330), 30 to 30, "No connection. This may be out of date.", it, {}, {}, {}, {}, {}) }
        else -> Tabs("Home") { HomeScreen(sampleNeeds, 30 to 30, null, it, {}, {}, {}, {}, {}) }
    }
}

@Composable
private fun Repos(bottom: PaddingValues) = ReposScreen(sampleRepos, 46, "All", false, SearchView("", false, null, null), true, false, bottom, {}, {}, {}, {}, {}, {})

@Composable
private fun Tabs(tab: String, content: @Composable (PaddingValues) -> Unit) =
    Scaffold(containerColor = LocalBlue.current.ground, contentWindowInsets = WindowInsets(0, 0, 0, 0), bottomBar = { BottomBar(tab) {} }) { content(PaddingValues(bottom = it.calculateBottomPadding())) }
