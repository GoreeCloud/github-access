package com.goreecloud.githubaccess

import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject

internal fun spoken(mark: Mark) = when (mark) {
    Mark.FAILED -> "Failed"
    Mark.WAITING -> "Waiting for you"
    Mark.PASSED -> "Passed"
    Mark.QUIET -> "Information"
}

internal fun JSONObject.words(key: String) = optString(key, "").takeUnless { it == "null" }.orEmpty()
internal fun repoFacts(repo: JSONObject) = listOf(if (repo.optBoolean("private")) "Private" else "Public", repo.words("language"), if (repo.optBoolean("archived")) "Archived" else "").filter { it.isNotBlank() }.joinToString(" · ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeScreen(needs: NeedsYou?, progress: Pair<Int, Int>, notice: String?, bottom: PaddingValues, onSearch: () -> Unit, onRetry: () -> Unit, onOpen: (WaitingItem) -> Unit, onRepo: (String) -> Unit, onBrowse: () -> Unit) {
    val b = LocalBlue.current
    if (needs == null) return LoadingHome(progress)
    if (needs.items.isEmpty() && needs.complete && notice == null) {
        Box {
            StateScreen(Badge.CHECK, needs.headline(), needs.summary(), "Browse repositories", onBrowse, bottom = bottom)
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                AppMark(32.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(R.drawable.gc_search, "Search repositories", onClick = onSearch)
                    ProfilePicture()
                }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(b.ground).clockBand(b.top), contentPadding = bottom) {
        item { TopArea(needs.headline(), needs.summary()) { RoundButton(R.drawable.gc_search, "Search repositories", onClick = onSearch) } }
        if (notice != null) item { Notice(notice, action = "Try again", onAction = onRetry) }
        item { Spacer(Modifier.height(8.dp)) }
        itemsIndexed(needs.items) { i, item -> LineRow(item.mark, item.title, item.note, spoken(item.mark), i == 0, i == needs.items.lastIndex) { onOpen(item) } }
        needs.draftLine()?.let { item { Note(it) } }
        needs.coverage()?.let { item { Note(it) } }
        if (needs.well.isNotEmpty()) {
            item { Heading("Running well") }
            item {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    needs.well.take(8).forEach { name ->
                        Row(Modifier.clip(Pill).clickable(role = Role.Button) { onRepo(name) }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            MarkGlyph(Mark.PASSED, b.ground, 20.dp)
                            Text(shortName(name), color = b.link, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LoadingHome(progress: Pair<Int, Int>) {
    val b = LocalBlue.current
    val (done, all) = progress
    val part = if (all == 0) 0f else done.toFloat() / all
    Column(Modifier.fillMaxSize().background(b.ground)) {
        TopArea("Checking your code", if (all == 0) "Reading your repositories" else "$done of $all repositories")
        Box(Modifier.fillMaxWidth().height(6.dp).background(b.rail).semantics { contentDescription = "Repositories checked"; progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f) }) {
            Box(Modifier.fillMaxWidth(part).height(6.dp).background(Sun))
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).clearAndSetSemantics { }.drawBehind { drawLine(b.skeleton, Offset(16.dp.toPx(), 28.dp.toPx()), Offset(16.dp.toPx(), size.height - 48.dp.toPx()), 4.dp.toPx()) }) {
            for ((wide, narrow) in listOf(.62f to .4f, .88f to .52f, .74f to .46f, .92f to .38f)) {
                Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(32.dp), Alignment.Center) { MarkGlyph(Mark.QUIET, b.ground) }
                    Column(Modifier.weight(1f).padding(top = 7.dp), Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.fillMaxWidth(wide).height(16.dp).background(b.skeleton, Pill))
                        Box(Modifier.fillMaxWidth(narrow).height(12.dp).background(b.bar, Pill))
                    }
                }
            }
        }
    }
}

internal data class SearchView(val text: String, val active: Boolean, val result: RepositorySearchResult?, val error: String?)

@Composable
internal fun ReposScreen(
    repos: List<JSONObject>, all: Int, filter: String, byName: Boolean, search: SearchView, canCreate: Boolean, focusSearch: Boolean, bottom: PaddingValues,
    onSearch: (String) -> Unit, onSearchAgain: () -> Unit, onFilter: (String) -> Unit, onSort: () -> Unit, onCreate: () -> Unit, onOpen: (JSONObject) -> Unit,
) {
    val b = LocalBlue.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) { if (focusSearch) runCatching { focus.requestFocus() } }
    LazyColumn(Modifier.fillMaxSize().background(b.ground).clockBand(b.top).imePadding(), contentPadding = bottom) {
        item { TopArea("Repositories", "$all you can open") { if (canCreate) RoundButton(R.drawable.gc_plus, "New repository", onClick = onCreate) } }
        item(key = "search") {
            OutlinedTextField(
                search.text, onSearch, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp).focusRequester(focus), singleLine = true, shape = Pill,
                placeholder = { Text("Search repositories") }, leadingIcon = { Glyph(R.drawable.gc_search, tint = b.muted) },
                trailingIcon = { if (search.text.isNotEmpty()) IconButton({ onSearch("") }) { Glyph(R.drawable.gc_close, "Clear search", b.muted) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearchAgain() }),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = b.bar, focusedContainerColor = b.bar, unfocusedBorderColor = Color.Transparent, focusedBorderColor = b.action),
            )
        }
        if (search.active) searchResults(search, onSearchAgain, onSearch, onOpen) else {
            item(key = "filters") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    listOf("All", "Public", "Private", "Archived").forEach { Choice(it, filter == it) { onFilter(it) } }
                }
                TextButton(onSort, Modifier.padding(start = 8.dp)) { Text(if (byName) "Sorted by name" else "Newest first", color = b.link, style = MaterialTheme.typography.labelMedium) }
            }
            if (repos.isEmpty()) item { Note("No repositories here. Choose another filter.") }
            itemsIndexed(repos, key = { _, r -> r.optLong("id") }) { _, r -> RepoRow(r) { onOpen(r) } }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

private fun LazyListScope.searchResults(search: SearchView, again: () -> Unit, onSearch: (String) -> Unit, onOpen: (JSONObject) -> Unit) {
    val found = search.result
    when {
        search.error != null -> item { Column { Heading("Search did not work"); Note(search.error); Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { MainButton("Try again", onClick = again) } } }
        found == null -> item { Note("Searching GitHub…", Modifier.padding(top = 12.dp)) }
        else -> {
            item { Note(if (found.incomplete) "Showing ${found.items.size} of ${found.total} matches" else if (found.items.size == 1) "One match" else "${found.items.size} matches", Modifier.padding(top = 12.dp)) }
            itemsIndexed(found.items, key = { _, r -> r.optLong("id") }) { _, r -> RepoRow(r) { onOpen(r) } }
            if (found.items.isEmpty()) item { Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { QuietButton("Clear search") { onSearch("") } } }
        }
    }
}

@Composable
internal fun Choice(text: String, on: Boolean, click: () -> Unit) {
    val b = LocalBlue.current
    Box(Modifier.clip(Pill).background(if (on) b.action else b.quietAction).selectable(on, role = Role.RadioButton, onClick = click).heightIn(min = 44.dp).padding(horizontal = 18.dp), Alignment.Center) {
        Text(text, color = if (on) b.onAction else b.onQuietAction, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun RepoRow(repo: JSONObject, open: () -> Unit) {
    val b = LocalBlue.current
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open).padding(horizontal = 20.dp)) {
        Row(Modifier.heightIn(min = 64.dp).padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Glyph(if (repo.optBoolean("private")) R.drawable.gc_lock else R.drawable.gc_repo, tint = b.link)
            Column(Modifier.weight(1f)) {
                Text(repo.words("name"), color = b.text, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(repoFacts(repo), color = b.muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        HorizontalDivider(color = b.divider)
    }
}

internal val repoTabs = listOf("Pull requests", "Issues", "Checks", "Releases", "Branches", "Commits")

@Composable
private fun Fact(label: String, value: String, edit: (() -> Unit)? = null) {
    val b = LocalBlue.current
    Column(
        Modifier.then(if (edit == null) Modifier else Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Change", role = Role.Button, onClick = edit)).heightIn(min = 48.dp).widthIn(min = 92.dp).semantics(mergeDescendants = true) { },
        Arrangement.Center,
    ) {
        Text(label, color = b.softTop, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, color = b.onTop, style = MaterialTheme.typography.titleSmall)
            if (edit != null) Glyph(R.drawable.gc_edit, tint = b.softTop, modifier = Modifier.size(15.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun RepoScreen(
    repo: JSONObject, details: RepoInspection?, failed: Boolean, checks: Map<String, Boolean>, tab: String, canChange: Boolean, canManage: Boolean, message: String?,
    onTab: (String) -> Unit, onBack: () -> Unit, onBrowse: () -> Unit, onGitHub: (String) -> Unit, onRow: (RepoLine) -> Unit, onStage: () -> Unit, onNewIssue: () -> Unit, onDelete: () -> Unit,
) {
    val b = LocalBlue.current
    val full = repo.words("full_name")
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(b.ground)) {
        Row(Modifier.fillMaxWidth().background(b.top).statusBarsPadding().padding(horizontal = 8.dp), Arrangement.SpaceBetween) {
            IconButton(onBack, Modifier.size(48.dp)) { Glyph(R.drawable.gc_arrow_left, "Back", b.onTop) }
            if (canChange || canManage) Box {
                IconButton({ menu = true }, Modifier.size(48.dp)) { Glyph(R.drawable.gc_more, "More options", b.onTop) }
                DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(18.dp)) {
                    if (canChange && repo.optBoolean("has_issues", true)) DropdownMenuItem({ Text("New issue") }, { menu = false; onNewIssue() })
                    if (canManage) DropdownMenuItem({ Text("Set the stage") }, { menu = false; onStage() })
                    if (canManage) DropdownMenuItem({ Text("Delete repository", color = MaterialTheme.colorScheme.error) }, { menu = false; onDelete() })
                }
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.fillMaxWidth().background(b.top).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp)) {
                    Text(repo.words("name"), Modifier.semantics { heading() }, color = b.onTop, style = MaterialTheme.typography.headlineLarge)
                    Text(repo.words("description").ifBlank { "No description yet." }, Modifier.padding(top = 6.dp, bottom = 6.dp), color = b.softTop, style = MaterialTheme.typography.bodyLarge)
                    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Arrangement.spacedBy(8.dp)) {
                        Fact("License", licenseOf(repo))
                        Fact("Stage", stageOf(topicsOf(repo)) ?: "Not set", if (canManage) onStage else null)
                        Fact("Release", if (details == null && !failed) "Reading…" else newestRelease(details?.releases))
                    }
                }
            }
            stickyHeader {
                Column(Modifier.background(b.top)) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp).selectableGroup()) {
                        repoTabs.forEach { name ->
                            val on = name == tab
                            Box(Modifier.selectable(on, role = Role.Tab) { onTab(name) }.heightIn(min = 48.dp).padding(horizontal = 10.dp).drawBehind {
                                if (on) drawLine(if (b.dark) b.action else Sun, Offset(0f, size.height - 1.5.dp.toPx()), Offset(size.width, size.height - 1.5.dp.toPx()), 3.dp.toPx())
                            }, Alignment.Center) { Text(name, color = if (on) b.onTop else b.softTop, style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                    if (b.dark) HorizontalDivider(color = b.divider)
                }
            }
            if (message != null) item { Notice(message, true) }
            item { Spacer(Modifier.height(8.dp)) }
            val rows = details?.let { repoRows(tab, it, full, checks) }
            when {
                details == null && !failed -> item { Note("Reading from GitHub…") }
                rows == null -> item { Note("GitHub did not share this. Your token may not allow it.") }
                rows.isEmpty() -> item {
                    Note(when (tab) { "Pull requests" -> "No pull requests are open."; "Issues" -> "No issues are open."; "Checks" -> "No checks have run yet."; "Releases" -> "Nothing has been released yet."; else -> "Nothing here yet." })
                }
                else -> itemsIndexed(rows) { i, r -> LineRow(r.mark, r.title, r.note, spoken(r.mark), i == 0, i == rows.lastIndex, onClick = if (r.url == null && r.number == 0 && r.run == 0L) null else ({ onRow(r) })) }
            }
            item { Note(repoFacts(repo) + repo.words("default_branch").let { if (it.isBlank()) "" else " · $it" }, Modifier.padding(vertical = 8.dp)) }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
            MainButton("Browse files", Modifier.weight(1f).fillMaxHeight(), onClick = onBrowse)
            QuietButton("Open on GitHub", Modifier.weight(1f).fillMaxHeight()) { onGitHub("https://github.com/$full") }
        }
    }
}

internal data class RepoLine(val mark: Mark, val title: String, val note: String, val url: String?, val number: Int = 0, val run: Long = 0)

/** null means GitHub refused or failed, which is not the same as an empty list. */
internal fun repoRows(tab: String, d: RepoInspection, repo: String, checks: Map<String, Boolean>): List<RepoLine>? = when (tab) {
    "Pull requests" -> d.pulls?.map { p ->
        val state = checks[pullKey(repo, p.optInt("number"))]
        RepoLine(if (state == false) Mark.FAILED else Mark.WAITING, p.words("title"), "#" + p.optInt("number") + (if (state == null) "" else if (state) " · checks passed" else " · checks failed") + if (p.optBoolean("draft")) " · draft" else "", p.words("html_url"), number = p.optInt("number"))
    }
    "Issues" -> d.issues?.map { RepoLine(Mark.WAITING, it.words("title"), "#" + it.optInt("number") + " · " + ago(it.words("updated_at")), it.words("html_url"), number = it.optInt("number")) }
    "Releases" -> d.releases?.map { r -> RepoLine(if (r.optBoolean("draft")) Mark.QUIET else Mark.PASSED, r.words("name").ifBlank { r.words("tag_name") }, listOf(r.words("tag_name"), if (r.optBoolean("draft")) "draft" else if (r.optBoolean("prerelease")) "test release" else "released", ago(r.words("published_at").ifBlank { r.words("created_at") })).joinToString(" · "), r.words("html_url")) }
    "Checks" -> d.runs?.map { r ->
        val result = r.words("conclusion")
        val mark = when (result) { "success" -> Mark.PASSED; "failure", "timed_out", "startup_failure" -> Mark.FAILED; else -> Mark.QUIET }
        val said = when { result == "success" -> "passed"; mark == Mark.FAILED -> "failed"; result.isBlank() -> r.words("status").replace('_', ' ').ifBlank { "running" }; else -> result.replace('_', ' ') }
        RepoLine(mark, r.words("name").ifBlank { "Workflow" } + " " + said, listOf(r.words("head_branch"), ago(r.words("created_at"))).filter { it.isNotBlank() }.joinToString(" · "), r.words("html_url"), run = r.optLong("id"))
    }
    "Branches" -> d.branches?.map { RepoLine(Mark.QUIET, it.words("name"), if (it.optBoolean("protected")) "Protected" else "Not protected", null) }
    else -> d.commits?.map { c ->
        val commit = c.optJSONObject("commit")
        RepoLine(Mark.QUIET, commit?.words("message").orEmpty().lineSequence().first(), c.words("sha").take(7) + " · " + ago(commit?.optJSONObject("author")?.words("date").orEmpty()), c.words("html_url").ifBlank { null })
    }
}

@Composable
internal fun ActivityScreen(events: List<JSONObject>?, loading: Boolean, totals: String?, bottom: PaddingValues, onRetry: () -> Unit, onOpen: (JSONObject) -> (() -> Unit)?) {
    LazyColumn(Modifier.fillMaxSize().background(LocalBlue.current.ground).clockBand(LocalBlue.current.top), contentPadding = bottom) {
        item { TopArea("Activity", totals) }
        item { Spacer(Modifier.height(8.dp)) }
        when {
            events == null && loading -> item { Note("Reading your activity…") }
            events == null -> item { Column { Note("GitHub did not share your activity."); Row(Modifier.padding(20.dp)) { MainButton("Try again", onClick = onRetry) } } }
            events.isEmpty() -> item { Note("Nothing happened lately.") }
            else -> itemsIndexed(events) { i, e ->
                val payload = e.optJSONObject("payload")
                val what = eventTitle(e.words("type"), payload?.words("action").orEmpty(), payload?.optJSONObject("issue")?.optJSONObject("pull_request") != null) + eventNumber(payload)
                val detail = payload?.optJSONObject("pull_request")?.words("title")?.ifBlank { null } ?: payload?.optJSONObject("issue")?.words("title")?.ifBlank { null }
                val where = shortName(e.optJSONObject("repo")?.words("name").orEmpty())
                LineRow(Mark.QUIET, detail ?: what, listOf(if (detail == null) "" else what, where, ago(e.words("created_at"))).filter { it.isNotBlank() }.joinToString(" · "), "Activity", i == 0, i == events.lastIndex, onClick = onOpen(e))
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** GitHub leaves out the title of many events, so the number tells them apart. */
internal fun eventNumber(payload: JSONObject?): String =
    listOfNotNull(payload?.optJSONObject("pull_request"), payload?.optJSONObject("issue"), payload).firstNotNullOfOrNull { it.optInt("number").takeIf { n -> n > 0 } }?.let { " #$it" }.orEmpty()

@Composable
internal fun InboxScreen(items: List<JSONObject>?, status: String, loading: Boolean, browserMissing: Boolean, bottom: PaddingValues, onRetry: () -> Unit, onGitHub: () -> Unit, onToken: () -> Unit) {
    if (items == null && !loading) {
        val noBrowser = if (browserMissing) "No browser could be opened." else null
        return if (status == "Permission unavailable") StateScreen(Badge.LOCK, "This token can’t open your inbox", "GitHub shares notifications only with classic tokens. The rest of the app works as usual.", "Open GitHub notifications", onGitHub, "Use another token", onToken, noBrowser, bottom)
        else StateScreen(Badge.CROSS, "Your inbox did not load", if (status == "Rate limited") "GitHub is limiting requests. Wait a few minutes, then try again." else "GitHub did not answer as expected. Your repositories still work.", "Try again", onRetry, "Open GitHub notifications", onGitHub, noBrowser, bottom)
    }
    if (items != null && items.isEmpty()) return StateScreen(Badge.CHECK, "Your inbox is empty", "New notifications from GitHub appear here.", "Refresh", onRetry, bottom = bottom)
    LazyColumn(Modifier.fillMaxSize().background(LocalBlue.current.ground).clockBand(LocalBlue.current.top), contentPadding = bottom) {
        val unread = items.orEmpty().count { it.optBoolean("unread") }
        item { TopArea("Inbox", if (items == null) "Reading your notifications" else if (unread == 0) "Everything is read" else "$unread not read yet") }
        item { Spacer(Modifier.height(8.dp)) }
        itemsIndexed(items.orEmpty()) { i, n ->
            val new = n.optBoolean("unread")
            LineRow(if (new) Mark.WAITING else Mark.QUIET, n.optJSONObject("subject")?.words("title").orEmpty(), shortName(n.optJSONObject("repository")?.words("full_name").orEmpty()) + " · " + ago(n.words("updated_at")), if (new) "Not read" else "Read", i == 0, i == items.orEmpty().lastIndex)
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
internal fun SettingRow(icon: Int, title: String, text: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    val b = LocalBlue.current
    Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Glyph(icon, tint = b.link)
        Column(Modifier.weight(1f)) {
            Text(title, color = b.text, style = MaterialTheme.typography.titleMedium)
            Text(text, color = b.muted, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked, null, enabled = enabled)
    }
}

@Composable
internal fun SettingLink(icon: Int, title: String, text: String?, enabled: Boolean = true, open: () -> Unit) {
    val b = LocalBlue.current
    Row(Modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = open).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Glyph(icon, tint = b.link)
        Column(Modifier.weight(1f)) {
            Text(title, color = b.text, style = MaterialTheme.typography.titleMedium)
            if (text != null) Text(text, color = b.muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The pass, the product's name and what this step asks. */
@Composable
private fun EntryScreen(height: Int, drop: Int, content: @Composable ColumnScope.() -> Unit) {
    val b = LocalBlue.current
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().background(b.ground).clockBand(Navy) { scroll.value > 0 }.imePadding().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().background(Navy), Alignment.Center) { PassArt(height, drop, Navy, Badge.CHECK) }
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppMark(34.dp)
                Text("GitHub Access", color = b.text, style = MaterialTheme.typography.titleSmall)
            }
            content()
        }
    }
}

/** The first step. [address] is null in an app that already knows its GoreeCloud Identity. */
@Composable
internal fun SignInScreen(address: String?, message: String?, busy: Boolean, onAddress: (String) -> Unit, onSignIn: () -> Unit) = EntryScreen(if (address == null) 420 else 330, if (address == null) 150 else 86) {
    val b = LocalBlue.current
    Text("Your code is waiting", Modifier.padding(top = 14.dp).semantics { heading() }, color = b.text, style = MaterialTheme.typography.headlineLarge)
    Text("Sign in with your GoreeCloud account to see what needs you.", Modifier.padding(top = 6.dp, bottom = 22.dp), color = b.muted, style = MaterialTheme.typography.bodyLarge)
    if (message != null) Text(message, Modifier.padding(bottom = 14.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    if (address != null) {
        Text("Address of your Identity", Modifier.padding(bottom = 8.dp), color = b.text, style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            address, onAddress, Modifier.fillMaxWidth().padding(bottom = 18.dp).semantics { contentDescription = "Address of your Identity" }, enabled = !busy, singleLine = true, shape = RoundedCornerShape(16.dp), placeholder = { Text("identity.example.org") },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { if (address.isNotBlank()) onSignIn() }),
        )
    }
    Button(onSignIn, Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = !busy && address?.isBlank() != true, shape = Pill, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Image(painterResource(R.drawable.identity_icon), null, Modifier.size(30.dp))
        Spacer(Modifier.width(12.dp))
        Text(if (busy) "One moment…" else "Continue with Identity", style = MaterialTheme.typography.labelLarge)
    }
}

/** The second step, once. */
@Composable
internal fun ConnectScreen(draft: String, message: String?, busy: Boolean, onDraft: (String) -> Unit, onConnect: () -> Unit, onCreateToken: () -> Unit, onSignOut: () -> Unit) = EntryScreen(330, 86) {
    val b = LocalBlue.current
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        MarkGlyph(Mark.PASSED, b.ground, 22.dp)
        Text("Signed in with Identity", color = if (b.dark) Color(0xFF8FE3C4) else Color(0xFF1B6E50), style = MaterialTheme.typography.titleSmall)
    }
    Text("Connect your GitHub", Modifier.padding(top = 14.dp).semantics { heading() }, color = b.text, style = MaterialTheme.typography.headlineLarge)
    Text("You do this once. Your token stays encrypted on this phone.", Modifier.padding(top = 6.dp, bottom = 18.dp), color = b.muted, style = MaterialTheme.typography.bodyLarge)
    if (message != null) Text(message, Modifier.padding(bottom = 14.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    Text("GitHub access token", Modifier.padding(bottom = 8.dp), color = b.text, style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(
        draft, onDraft, Modifier.fillMaxWidth().semantics { contentDescription = "GitHub access token" }, enabled = !busy, singleLine = true, shape = RoundedCornerShape(16.dp), placeholder = { Text("Paste your token") },
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { if (draft.isNotBlank()) onConnect() }),
    )
    MainButton(if (busy) "Connecting…" else "Connect GitHub", Modifier.fillMaxWidth().padding(top = 18.dp), enabled = draft.isNotBlank() && !busy, onClick = onConnect)
    // With large text the two links stand below each other.
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
        TextButton(onCreateToken, Modifier.padding(end = 20.dp).heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text("Create a token on GitHub", style = MaterialTheme.typography.labelMedium) }
        TextButton(onSignOut, Modifier.heightIn(min = 48.dp), !busy, contentPadding = PaddingValues(0.dp)) { Text("Sign out", style = MaterialTheme.typography.labelMedium) }
    }
}

/** Shown before the saved sign-in is known, so that the sign-in page never flashes. */
@Composable
internal fun OpeningScreen() = Box(Modifier.fillMaxSize().background(Navy), Alignment.Center) { AppMark(104.dp) }

@Composable
internal fun FilesScreen(title: String, facts: String, canUp: Boolean, loading: Boolean, error: String, onBack: () -> Unit, onUp: () -> Unit, onRefresh: () -> Unit, upLabel: String = "Up one folder", body: LazyListScope.() -> Unit) {
    val b = LocalBlue.current
    Column(Modifier.fillMaxSize().background(b.ground)) {
        Column(Modifier.fillMaxWidth().background(b.top).statusBarsPadding().padding(bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween) {
                IconButton(onBack, Modifier.size(48.dp)) { Glyph(R.drawable.gc_arrow_left, "Back", b.onTop) }
                IconButton(onRefresh, Modifier.size(48.dp), enabled = !loading) { Glyph(R.drawable.gc_sync, "Refresh", b.onTop) }
            }
            Text(title, Modifier.padding(horizontal = 20.dp).semantics { heading() }, color = b.onTop, style = MaterialTheme.typography.headlineSmall)
            Text(facts, Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp), color = b.softTop, style = MaterialTheme.typography.bodyMedium)
        }
        if (canUp) SettingLink(R.drawable.gc_arrow_left, upLabel, null, !loading, onUp)
        if (loading) Note("Reading files…", Modifier.padding(top = 8.dp))
        if (error.isNotEmpty()) Note(error, Modifier.padding(top = 8.dp))
        LazyColumn(Modifier.weight(1f).navigationBarsPadding(), content = body)
    }
}

@Composable
internal fun FileRow(entry: FileEntry, enabled: Boolean, open: () -> Unit) {
    SettingLink(if (entry.type == "dir") R.drawable.gc_folder else R.drawable.gc_file, entry.name, when (entry.type) { "dir" -> null; "file" -> fileSize(entry.size); else -> entry.type }, enabled, open)
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = LocalBlue.current.divider)
}

internal fun fileSize(bytes: Long) = if (bytes < 1024) "$bytes bytes" else if (bytes < 1024 * 1024) "${(bytes + 512) / 1024} KB" else "%.1f MB".format(java.util.Locale.US, bytes / 1048576.0)

@Composable
internal fun CodeLine(number: Int, text: String) {
    val b = LocalBlue.current
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 1.dp)) {
        Text(number.toString().padStart(4) + "  ", Modifier.clearAndSetSemantics { }, color = b.muted, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        Text(text.ifEmpty { " " }, color = b.text, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, softWrap = false)
    }
}
