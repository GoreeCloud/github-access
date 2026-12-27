package com.goreecloud.githubaccess

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** What is open on top of the lists. */
internal sealed interface Item {
    val repo: String

    data class Pull(override val repo: String, val number: Int) : Item
    data class Issue(override val repo: String, val number: Int) : Item
    data class Run(override val repo: String, val run: Long) : Item
}

/** busy: a change is on its way. message: what went wrong or right, said on the page. */
internal data class Doing(val busy: Boolean = false, val message: String? = null, val good: Boolean = false)

private val Edge = PaddingValues(vertical = 8.dp)

/** Title area of a page with a way back. */
@Composable
internal fun PageTop(title: String, facts: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    val b = LocalBlue.current
    Column(Modifier.fillMaxWidth().background(b.top).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween) {
            IconButton(onBack, Modifier.size(48.dp)) { Glyph(R.drawable.gc_arrow_left, "Back", b.onTop) }
            Row(content = actions)
        }
        Text(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp).semantics { heading() }, color = b.onTop, style = MaterialTheme.typography.headlineMedium)
        Text(facts, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 18.dp), color = b.softTop, style = MaterialTheme.typography.bodyMedium)
        if (b.dark) HorizontalDivider(color = b.divider)
    }
}

@Composable
internal fun MoreMenu(entries: List<Pair<String, () -> Unit>>) {
    if (entries.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, Modifier.size(48.dp)) { Glyph(R.drawable.gc_more, "More options", LocalBlue.current.onTop) }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(18.dp)) {
            for ((text, act) in entries) DropdownMenuItem({ Text(text) }, { open = false; act() })
        }
    }
}

@Composable
private fun Page(top: @Composable () -> Unit, doing: Doing, foot: @Composable RowScope.() -> Unit, body: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(LocalBlue.current.ground)) {
        top()
        LazyColumn(Modifier.weight(1f), contentPadding = Edge) {
            if (doing.message != null) item { Notice(doing.message, doing.good) }
            body()
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp), content = foot)
    }
}

@Composable
private fun StepRow(step: Step) {
    val b = LocalBlue.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics(mergeDescendants = true) { contentDescription = step.name + ". " + step.note }) {
        Row(Modifier.heightIn(min = 48.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            MarkGlyph(step.mark, b.ground, 22.dp)
            Text(step.name, Modifier.weight(1f), color = b.text, style = MaterialTheme.typography.titleSmall)
            Text(step.note, color = b.muted, style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider(color = b.divider)
    }
}

private fun LazyListScope.steps(steps: List<Step>?, none: String) = when {
    steps == null -> item { Note("GitHub did not share this. Your token may not allow it.") }
    steps.isEmpty() -> item { Note(none) }
    else -> items(steps) { StepRow(it) }
}

@Composable
internal fun PullScreen(page: PullPage, checksFromList: Boolean?, doing: Doing, canChange: Boolean, onBack: () -> Unit, onFiles: () -> Unit, onMerge: () -> Unit, onComment: () -> Unit, onOpen: (Boolean) -> Unit, onGitHub: () -> Unit) {
    val b = LocalBlue.current
    val open = page.state == "ready" || page.state == "draft"
    val facts = listOf(shortName(page.repo) + " #" + page.number, page.state, if (page.files == 1) "1 file changed" else grouped(page.files) + " files changed").joinToString(" · ")
    val menu = listOf("Open on GitHub" to onGitHub) + when {
        !canChange || page.state == "merged" -> emptyList()
        open -> listOf("Close without merging" to { onOpen(false) })
        else -> listOf("Open again" to { onOpen(true) })
    }
    Page({ PageTop(page.title, facts, onBack) { MoreMenu(menu) } }, doing, {
        val ready = page.state == "ready" && page.conflicts != true
        if (canChange && ready) MainButton("Merge", Modifier.weight(1f).fillMaxHeight(), !doing.busy, onMerge)
        if (canChange) (if (ready) QuietButton("Comment", Modifier.weight(1f).fillMaxHeight(), !doing.busy, onClick = onComment) else MainButton("Comment", Modifier.weight(1f).fillMaxHeight(), !doing.busy, onComment))
        else MainButton("Open on GitHub", Modifier.weight(1f).fillMaxHeight(), onClick = onGitHub)
    }) {
        if (page.conflicts == true && open) item { Notice("This has conflicts with ${page.base}. They have to be solved before it can be merged.") }
        if (page.state == "draft") item { Note("This is a draft. It is still being worked on.") }
        item { Heading("Checks") }
        if (page.checks == null && checksFromList != null) item { StepRow(Step(if (checksFromList) Mark.PASSED else Mark.FAILED, "All checks together", if (checksFromList) "Passed" else "Failed")) }
        else steps(page.checks, "No checks ran for this.")
        item { Heading("What it does") }
        item { SelectionContainer { Text(page.body.ifBlank { "No description." }, Modifier.padding(horizontal = 20.dp), color = if (page.body.isBlank()) b.muted else b.text, style = MaterialTheme.typography.bodyLarge) } }
        item { TextButton(onFiles, Modifier.padding(start = 8.dp, top = 4.dp).heightIn(min = 48.dp)) { Text(if (page.files == 1) "Read the changed file" else "Read the ${grouped(page.files)} changed files", color = b.link, style = MaterialTheme.typography.labelLarge) } }
        item { Heading("Comments") }
        talk(page.comments, "No comments yet.")
    }
}

private fun LazyListScope.talk(said: List<Said>?, none: String) = when {
    said == null -> item { Note("GitHub did not share the comments.") }
    said.isEmpty() -> item { Note(none) }
    else -> itemsIndexed(said) { i, s -> LineRow(Mark.QUIET, s.who + " · " + ago(s.at), s.text, "Comment", i == 0, i == said.lastIndex) }
}

@Composable
internal fun IssueScreen(page: IssuePage, doing: Doing, canChange: Boolean, onBack: () -> Unit, onComment: () -> Unit, onOpen: (Boolean) -> Unit, onGitHub: () -> Unit) {
    val facts = (listOf(shortName(page.repo) + " #" + page.number, if (page.open) "open" else "closed") + page.labels.take(3)).joinToString(" · ")
    Page({ PageTop(page.title, facts, onBack) { MoreMenu(listOf("Open on GitHub" to onGitHub)) } }, doing, {
        if (canChange) {
            MainButton("Comment", Modifier.weight(1f).fillMaxHeight(), !doing.busy, onComment)
            QuietButton(if (page.open) "Close issue" else "Open again", Modifier.weight(1f).fillMaxHeight(), !doing.busy) { onOpen(!page.open) }
        } else MainButton("Open on GitHub", Modifier.weight(1f).fillMaxHeight(), onClick = onGitHub)
    }) { talk(page.said, "") }
}

@Composable
internal fun RunScreen(page: RunPage, log: List<String>?, doing: Doing, canChange: Boolean, onBack: () -> Unit, onAgain: () -> Unit, onGitHub: () -> Unit) {
    val b = LocalBlue.current
    Page({ PageTop(page.title, listOf(shortName(page.repo), page.branch, ago(page.at)).filter { it.isNotBlank() }.joinToString(" · "), onBack) }, doing, {
        val again = canChange && page.mark == Mark.FAILED
        if (again) MainButton("Run again", Modifier.weight(1f).fillMaxHeight(), !doing.busy, onAgain)
        if (again) QuietButton("Open on GitHub", Modifier.weight(1f).fillMaxHeight(), onClick = onGitHub) else MainButton("Open on GitHub", Modifier.weight(1f).fillMaxHeight(), onClick = onGitHub)
    }) {
        item { Heading(if (page.mark == Mark.FAILED) "Steps" else "Jobs") }
        steps(page.steps, "GitHub lists no steps.")
        if (page.job != null && log == null) item { Note("Reading the last lines…", Modifier.padding(top = 8.dp)) }
        else if (!log.isNullOrEmpty()) {
            item { Heading("Last lines") }
            item {
                SelectionContainer(Modifier.padding(horizontal = 20.dp)) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(b.bar).padding(14.dp), Arrangement.spacedBy(4.dp)) {
                        for (line in log) Text(line, color = b.text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    }
                }
            }
        } else if (page.mark == Mark.FAILED) item { Note("GitHub did not share the log.", Modifier.padding(top = 8.dp)) }
    }
}

/** While a page is read, or when it cannot be. */
@Composable
internal fun WaitScreen(title: String, facts: String, error: String?, onBack: () -> Unit, onRetry: () -> Unit, onGitHub: () -> Unit) =
    Page({ PageTop(title, facts, onBack) }, Doing(), {
        if (error != null) MainButton("Try again", Modifier.weight(1f).fillMaxHeight(), onClick = onRetry)
        if (error != null) QuietButton("Open on GitHub", Modifier.weight(1f).fillMaxHeight(), onClick = onGitHub) else Spacer(Modifier.height(54.dp))
    }) { item { Note(error ?: "Reading from GitHub…", Modifier.padding(top = 12.dp)) } }

@Composable
internal fun TokenScreen(end: String?, found: Map<Ability, Boolean>, checking: Boolean, changesAllowed: Boolean, error: String?, onBack: () -> Unit, onCheck: () -> Unit, onChange: () -> Unit) {
    val b = LocalBlue.current
    Page({
        PageTop("What your token can do", if (end == null) "GitHub gives no end date" else "Ends on $end", onBack) {
            IconButton(onCheck, Modifier.size(48.dp), enabled = !checking) { Glyph(R.drawable.gc_sync, "Check again", b.onTop) }
        }
    }, Doing(checking, error), {
        MainButton("Change the token", Modifier.weight(1f).fillMaxHeight(), onClick = onChange)
        QuietButton("Close", Modifier.weight(1f).fillMaxHeight(), onClick = onBack)
    }) {
        items(Ability.entries) { a ->
            val may = found[a]
            val note = when (may) { true -> a.used; false -> "Needs " + if (a == Ability.INBOX) a.needs else "“${a.needs}”"; null -> if (checking) "Checking…" else "Not known yet" }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics(mergeDescendants = true) { contentDescription = a.label + ". " + (if (may == true) "Allowed. " else if (may == false) "Not allowed. " else "") + note }) {
                Row(Modifier.heightIn(min = 64.dp).padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    when (may) {
                        true -> MarkGlyph(Mark.PASSED, b.ground, 26.dp)
                        false -> LockMark(26.dp)
                        null -> MarkGlyph(Mark.QUIET, b.ground, 26.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(a.label, color = b.text, style = MaterialTheme.typography.titleSmall)
                        Text(note, color = b.muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider(color = b.divider)
            }
        }
        item { Note(if (changesAllowed) "The app asks GitHub with requests that cannot change anything." else "The app is read only, so only reading was checked. You can allow changes in Settings.", Modifier.padding(top = 8.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, busy: Boolean, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val b = LocalBlue.current
    ModalBottomSheet({ if (!busy) close() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), containerColor = if (b.dark) b.bar else b.ground, contentColor = b.text, dragHandle = null,
        properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = !b.dark)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 20.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            body()
        }
    }
}

@Composable
private fun SheetButtons(no: String, yes: String, busy: Boolean, enabled: Boolean, close: () -> Unit, act: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 20.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
        QuietButton(no, Modifier.weight(1f).fillMaxHeight(), !busy, onClick = close)
        MainButton(yes, Modifier.weight(1f).fillMaxHeight(), enabled && !busy, act)
    }

@Composable
private fun SheetError(text: String?) { if (text != null) Text(text, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

/** Merging and closing always ask first, and say what is known and what is not. */
@Composable
internal fun MergeSheet(page: PullPage, doing: Doing, close: () -> Unit, merge: () -> Unit) = Sheet("Merge into ${shortName(page.repo)}?", doing.busy, close) {
    val b = LocalBlue.current
    Text("The change joins ${page.base} as one commit. GitHub’s own rules still apply.", color = b.muted, style = MaterialTheme.typography.bodyMedium)
    val checks = page.checks
    val passed = checks?.count { it.mark == Mark.PASSED } ?: 0
    val lines = listOf(
        when {
            checks == null -> Mark.QUIET to "The checks are not known"
            checks.isEmpty() -> Mark.QUIET to "No checks ran for this"
            checks.any { it.mark == Mark.FAILED } -> Mark.FAILED to "$passed of ${checks.size} checks passed"
            passed == checks.size -> Mark.PASSED to "$passed of ${checks.size} checks passed"
            else -> Mark.QUIET to "$passed of ${checks.size} checks passed so far"
        },
        if (page.conflicts == false) Mark.PASSED to "No conflicts with ${page.base}" else Mark.QUIET to "GitHub is still looking for conflicts",
    )
    for ((mark, text) in lines) {
        Row(Modifier.heightIn(min = 48.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { MarkGlyph(mark, if (b.dark) b.bar else b.ground, 22.dp); Text(text, style = MaterialTheme.typography.titleSmall) }
        HorizontalDivider(color = b.divider)
    }
    SheetError(doing.message)
    SheetButtons("Not now", if (doing.busy) "Merging…" else "Merge", doing.busy, true, close, merge)
}

@Composable
internal fun AskSheet(title: String, text: String, yes: String, doing: Doing, close: () -> Unit, act: () -> Unit) = Sheet(title, doing.busy, close) {
    Text(text, color = LocalBlue.current.muted, style = MaterialTheme.typography.bodyMedium)
    SheetError(doing.message)
    SheetButtons("Not now", yes, doing.busy, true, close, act)
}

@Composable
internal fun WriteSheet(title: String, public: Boolean, withTitle: Boolean, doing: Doing, close: () -> Unit, send: (String, String) -> Unit) = Sheet(title, doing.busy, close) {
    var head by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(16.dp)
    if (withTitle) OutlinedTextField(head, { head = it.take(256) }, Modifier.fillMaxWidth().padding(bottom = 10.dp), label = { Text("Title") }, singleLine = true, shape = shape)
    OutlinedTextField(text, { text = it.take(COMMENT_LIMIT) }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text(if (withTitle) "What happens, and what should happen" else "Your comment") }, shape = shape)
    Text(if (public) "Everyone on the internet can read this." else "Only people who can open this repository can read this.", Modifier.padding(top = 8.dp), color = LocalBlue.current.muted, style = MaterialTheme.typography.bodyMedium)
    SheetError(doing.message)
    SheetButtons("Cancel", if (doing.busy) "Sending…" else "Send", doing.busy, if (withTitle) head.isNotBlank() else text.isNotBlank(), close) { send(head, text) }
}

@Composable
internal fun StageSheet(repo: String, public: Boolean, now: String?, doing: Doing, close: () -> Unit, save: (String) -> Unit) = Sheet("Stage of ${shortName(repo)}", doing.busy, close) {
    var picked by remember { mutableStateOf(now) }
    val b = LocalBlue.current
    Text(if (public) "Saved as a topic on GitHub that everyone can see." else "Saved as a topic on GitHub.", color = b.muted, style = MaterialTheme.typography.bodyMedium)
    Column(Modifier.selectableGroup().padding(top = 6.dp)) {
        for (stage in stages) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).selectable(stage == picked, !doing.busy, Role.RadioButton) { picked = stage }.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RadioButton(stage == picked, null)
            Text(stage, style = MaterialTheme.typography.titleSmall)
        }
    }
    if (picked in listOf("Candidate", "Stable", "Anchor")) Text("Your rules ask for evidence before a product is called $picked.", Modifier.padding(top = 8.dp), color = b.muted, style = MaterialTheme.typography.bodyMedium)
    SheetError(doing.message)
    SheetButtons("Cancel", if (doing.busy) "Saving…" else "Save", doing.busy, picked != null && picked != now, close) { picked?.let(save) }
}

/** The changed files, and the change inside one of them. */
@Composable
internal fun ChangesScreen(facts: String, files: List<ChangedFile>?, error: String, loading: Boolean, onBack: () -> Unit, onRefresh: () -> Unit) {
    var open by remember(files) { mutableStateOf<ChangedFile?>(null) }
    val b = LocalBlue.current
    val file = open
    androidx.activity.compose.BackHandler { if (file == null) onBack() else open = null }
    FilesScreen(file?.name?.substringAfterLast('/') ?: "Changed files", file?.name ?: facts, file != null, loading, error, onBack, { open = null }, onRefresh, "All changed files") {
        when {
            file == null -> {
                if (files?.isEmpty() == true) item { Note("No files changed.") }
                items(files.orEmpty()) { f ->
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = f }.padding(horizontal = 20.dp)) {
                        Row(Modifier.heightIn(min = 60.dp).padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            Glyph(R.drawable.gc_file, tint = b.link)
                            Text(f.name, Modifier.weight(1f), color = b.text, style = MaterialTheme.typography.titleSmall)
                            Text("+${grouped(f.added)} −${grouped(f.removed)}", Modifier.semantics { contentDescription = "${f.added} lines added, ${f.removed} removed" }, color = b.muted, style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider(color = b.divider)
                    }
                }
                if (files?.size == 100) item { Note("Only the first 100 files are shown.") }
            }
            file.patch == null -> item { Note("GitHub does not show this change as text.") }
            else -> {
                val lines = file.patch.lines()
                items(lines.take(3000)) { line ->
                    val ground = when { line.startsWith("+") -> b.passed.copy(alpha = .16f); line.startsWith("-") -> b.failed.copy(alpha = .16f); else -> b.ground }
                    Row(Modifier.fillMaxWidth().background(ground).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 1.dp)) {
                        Text(line.ifEmpty { " " }, color = if (line.startsWith("@@")) b.muted else b.text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), softWrap = false)
                    }
                }
                if (lines.size > 3000) item { Note("Only the first 3,000 lines are shown.") }
            }
        }
    }
}
