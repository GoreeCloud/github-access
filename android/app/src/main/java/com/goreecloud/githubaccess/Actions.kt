package com.goreecloud.githubaccess

import org.json.JSONArray
import org.json.JSONObject

/** One request to GitHub. The real one refuses every change while the app is read only. Tests use a recorded one. */
internal interface Wire {
    fun send(path: String, method: String = "GET", body: JSONObject? = null): String
}

private fun Wire.item(path: String) = JSONObject(send(path))
private fun Wire.items(path: String) = JSONArray(send(path)).objects()
internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

private fun positive(number: Long): Long {
    require(number > 0) { "Invalid number" }
    return number
}
private fun commit(sha: String): String {
    require(sha.matches(Regex("[a-f0-9]{40}"))) { "Invalid commit identity" }
    return sha
}
internal fun pullPath(repo: String, number: Int) = repoPath(repo) + "/pulls/" + positive(number.toLong())
internal fun issuePath(repo: String, number: Int) = repoPath(repo) + "/issues/" + positive(number.toLong())
internal fun runPath(repo: String, run: Long) = repoPath(repo) + "/actions/runs/" + positive(run)
internal fun alertsPath(repo: String) = repoPath(repo) + "/dependabot/alerts?state=open&severity=critical,high&per_page=30"

// ---- What a repository says about itself

internal fun licenseOf(repo: JSONObject): String {
    val license = repo.optJSONObject("license") ?: return "None"
    return license.words("spdx_id").takeIf { it.isNotBlank() && it != "NOASSERTION" } ?: "Not recognized"
}

internal val stages = listOf("Planning", "Development", "Alpha", "Beta", "Candidate", "Stable", "Anchor")
internal fun stageTopic(stage: String): String {
    require(stage in stages) { "Unknown stage" }
    return "stage-" + stage.lowercase()
}

/** Null when no topic says it, or when topics disagree. The app never guesses a stage. */
internal fun stageOf(topics: List<String>): String? = stages.filter { stageTopic(it) in topics }.singleOrNull()
internal fun topicsOf(repo: JSONObject): List<String> = repo.optJSONArray("topics")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()
internal fun newestRelease(releases: List<JSONObject>?): String = when {
    releases == null -> "Not shared"
    else -> releases.firstOrNull { !it.optBoolean("draft") }?.words("tag_name") ?: "None yet"
}

// ---- Pages for one pull request, one issue and one run

internal data class Step(val mark: Mark, val name: String, val note: String)
internal data class Said(val who: String, val at: String, val text: String)
internal data class PullPage(
    val repo: String, val number: Int, val title: String, val state: String, val sha: String, val base: String, val files: Int, val body: String,
    val conflicts: Boolean?, val checks: List<Step>?, val comments: List<Said>?, val url: String,
)
internal data class IssuePage(val repo: String, val number: Int, val title: String, val open: Boolean, val labels: List<String>, val said: List<Said>?, val url: String)
internal data class RunPage(val repo: String, val run: Long, val title: String, val branch: String, val at: String, val mark: Mark, val steps: List<Step>?, val job: Long?, val url: String)
internal data class ChangedFile(val name: String, val added: Int, val removed: Int, val patch: String?)

/** GitHub text without its markup. The links stay on GitHub. */
internal fun plain(markdown: String, limit: Int = 3000): String {
    val text = markdown.replace("\r", "").replace(Regex("(?s)<!--.*?-->"), "").replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1").replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "").replace(Regex("(?m)^(\\s*)[-*+]\\s+"), "$1• ")
        .replace("**", "").replace("`", "").replace(Regex("</?[A-Za-z][^>]*>"), "").replace(Regex("\n{3,}"), "\n\n").trim()
    return if (text.length <= limit) text else text.take(limit).trimEnd() + "…"
}

internal fun resultMark(conclusion: String) = when (conclusion) {
    "success" -> Mark.PASSED
    "failure", "timed_out", "startup_failure" -> Mark.FAILED
    else -> Mark.QUIET
}
internal fun resultWords(conclusion: String, status: String) = when {
    conclusion == "success" -> "Passed"
    resultMark(conclusion) == Mark.FAILED -> "Failed"
    else -> conclusion.ifBlank { status }.ifBlank { "running" }.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
/** GitHub names a borrowed step after its exact version: "Run actions/checkout@3d3c42e…". The version says nothing to a person. */
internal fun stepName(name: String) = name.replace(Regex("^((?:Post )?Run [\\w.-]+/[\\w./-]+)@[\\w.-]+$"), "$1").ifBlank { "Check" }

/** What failed comes first. Everything else keeps its order. */
internal fun failedFirst(steps: List<Step>) = steps.sortedBy { if (it.mark == Mark.FAILED) 0 else 1 }

internal fun step(item: JSONObject) = Step(resultMark(item.words("conclusion")), stepName(item.words("name")), resultWords(item.words("conclusion"), item.words("status")))
internal fun said(comment: JSONObject) = Said(comment.optJSONObject("user")?.words("login").orEmpty().ifBlank { "Someone" }, comment.words("created_at"), plain(comment.words("body")))

/** A refused part stays null, so that it is never shown as an empty one. Only a lost sign-in ends the page. */
internal fun <T> optional(read: () -> T): T? = try {
    read()
} catch (e: GitHubHttpException) {
    if (e.status == 401) throw e
    null
}

private fun Wire.comments(repo: String, number: Int) = optional { items(issuePath(repo, number) + "/comments?per_page=100").map(::said) }

internal fun Wire.pullPage(repo: String, number: Int): PullPage {
    val p = item(pullPath(repo, number))
    val sha = commit(p.optJSONObject("head")?.words("sha").orEmpty())
    return PullPage(
        repo, number, p.words("title").ifBlank { "Pull request #$number" },
        when { p.optBoolean("merged") -> "merged"; p.words("state") != "open" -> "closed"; p.optBoolean("draft") -> "draft"; else -> "ready" },
        sha, p.optJSONObject("base")?.words("ref").orEmpty(), p.optInt("changed_files"), plain(p.words("body")),
        if (p.isNull("mergeable")) null else !p.optBoolean("mergeable"),
        optional { item(repoPath(repo) + "/commits/" + sha + "/check-runs?per_page=50").getJSONArray("check_runs").objects().map(::step).let(::failedFirst) },
        comments(repo, number), p.words("html_url"),
    )
}

internal fun Wire.issuePage(repo: String, number: Int): IssuePage {
    val i = item(issuePath(repo, number))
    val first = Said(i.optJSONObject("user")?.words("login").orEmpty().ifBlank { "Someone" } + " opened this", i.words("created_at"), plain(i.words("body")).ifBlank { "No description." })
    val labels = i.optJSONArray("labels")?.objects().orEmpty().map { it.words("name") }
    return IssuePage(repo, number, i.words("title").ifBlank { "Issue #$number" }, i.words("state") == "open", labels, comments(repo, number)?.let { listOf(first) + it }, i.words("html_url"))
}

internal fun Wire.changedFiles(repo: String, number: Int): List<ChangedFile> = items(pullPath(repo, number) + "/files?per_page=100")
    .map { ChangedFile(it.words("filename"), it.optInt("additions"), it.optInt("deletions"), it.words("patch").ifBlank { null }) }

/** The steps of the job that failed, or of the first job when none failed. log reads the end of that job's log. */
/** Without the log. The screen asks for it afterwards with [RunPage.job], so that the steps show at once. */
internal fun Wire.runPage(repo: String, run: Long): RunPage {
    val r = item(runPath(repo, run))
    val jobs = optional { item(runPath(repo, run) + "/jobs?per_page=50").getJSONArray("jobs").objects() }
    val failed = jobs?.firstOrNull { resultMark(it.words("conclusion")) == Mark.FAILED }
    val steps = when {
        jobs == null -> null
        failed != null -> failed.optJSONArray("steps")?.objects().orEmpty().filter { it.words("conclusion") != "skipped" }.map(::step).let(::failedFirst)
        else -> failedFirst(jobs.map(::step))
    }
    val name = r.words("name").ifBlank { "Workflow" }
    return RunPage(repo, run, name + " " + resultWords(r.words("conclusion"), r.words("status")).lowercase(), r.words("head_branch"), r.words("created_at"), resultMark(r.words("conclusion")), steps, failed?.getLong("id"), r.words("html_url"))
}

/** The lines around the last error, without times and colors. */
internal fun logEnd(raw: String, count: Int = 10): List<String> {
    val lines = raw.lineSequence().map { it.replace(Regex("^\\uFEFF?\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ?"), "").replace(Regex("\\u001B\\[[0-9;]*[A-Za-z]"), "").trimEnd() }.filter { it.isNotBlank() }.toList()
    val error = lines.indexOfLast { it.startsWith("##[error]") }
    val end = if (error < 0) lines.size else error + 1
    return lines.subList((end - count).coerceAtLeast(0), end).filterNot { it.startsWith("##[group]") || it.startsWith("##[endgroup]") }.map { it.removePrefix("##[error]").take(400) }
}

/** The log is on another server. It gets no token, and only GitHub's own two storage names are allowed. */
internal fun logAddress(location: String?): java.net.URL {
    val url = java.net.URL(requireNotNull(location) { "No log" })
    val host = url.host.lowercase()
    require(url.protocol == "https" && url.userInfo == null && url.port == -1 && (host.endsWith(".blob.core.windows.net") || host.endsWith(".actions.githubusercontent.com"))) { "Unexpected log address" }
    return url
}

// ---- Changes. Each reads the target again first, so that an old screen cannot change something else.

private fun Wire.sameRepo(repo: String, id: Long): JSONObject {
    val now = item(repoPath(repo))
    check(id > 0 && now.optLong("id") == id && now.words("full_name") == repo) { "This repository changed on GitHub. Open it again." }
    return now
}

internal fun Wire.merge(repo: String, id: Long, page: PullPage) {
    val now = sameRepo(repo, id)
    val p = item(pullPath(repo, page.number))
    check(p.words("state") == "open" && !p.optBoolean("draft")) { "This pull request is not ready to merge." }
    check(p.optJSONObject("head")?.words("sha") == page.sha) { "The pull request changed since you opened it. Read it again first." }
    check(p.isNull("mergeable") || p.optBoolean("mergeable")) { "It has conflicts with ${page.base}." }
    val method = when { now.optBoolean("allow_squash_merge", true) -> "squash"; now.optBoolean("allow_merge_commit") -> "merge"; else -> "rebase" }
    send(pullPath(repo, page.number) + "/merge", "PUT", JSONObject().put("sha", page.sha).put("merge_method", method))
}

internal const val COMMENT_LIMIT = 10_000
internal fun Wire.comment(repo: String, id: Long, number: Int, text: String) {
    val body = text.trim()
    require(body.length in 1..COMMENT_LIMIT) { "Write something first." }
    sameRepo(repo, id)
    send(issuePath(repo, number) + "/comments", "POST", JSONObject().put("body", body))
}

internal fun Wire.setOpen(repo: String, id: Long, number: Int, open: Boolean) {
    sameRepo(repo, id)
    send(issuePath(repo, number), "PATCH", JSONObject().put("state", if (open) "open" else "closed"))
}

internal fun Wire.newIssue(repo: String, id: Long, title: String, text: String): Int {
    require(title.trim().length in 1..256) { "Give it a title of up to 256 letters." }
    require(text.length <= COMMENT_LIMIT) { "That text is too long." }
    sameRepo(repo, id)
    return JSONObject(send(repoPath(repo) + "/issues", "POST", JSONObject().put("title", title.trim()).put("body", text.trim()))).getInt("number")
}

internal fun Wire.runAgain(repo: String, id: Long, run: Long) {
    sameRepo(repo, id)
    send(runPath(repo, run) + "/rerun-failed-jobs", "POST")
}

/** Replaces only the stage. All other topics stay as they are on GitHub at this moment. */
internal fun Wire.setStage(repo: String, id: Long, stage: String): List<String> {
    val topics = topicsOf(sameRepo(repo, id)).filterNot { it.startsWith("stage-") } + stageTopic(stage)
    check(topics.size <= 20) { "GitHub allows 20 topics, and this repository already has 20." }
    val saved = JSONObject(send(repoPath(repo) + "/topics", "PUT", JSONObject().put("names", JSONArray(topics))))
    return saved.getJSONArray("names").let { a -> List(a.length()) { a.getString(it) } }
}

// ---- What the token may do

internal enum class Ability(val label: String, val used: String, val needs: String) {
    READ("Read code and files", "Used by Repos", "Contents: read"),
    MERGE("Merge pull requests", "Used by Home", "Contents: write and Pull requests: write"),
    WRITE("Write comments and issues", "Used by Home", "Issues: write and Pull requests: write"),
    RERUN("Run checks again", "Used by Home", "Actions: write"),
    STAGE("Set the stage of a repository", "Used by Repos", "Administration: write"),
    ALERTS("See security alerts", "Used by Home", "Dependabot alerts: read"),
    INBOX("Read your inbox", "Used by Inbox", "a classic token"),
}

/** What GitHub's answer says about the token. Null when it says nothing, for example without a connection. */
internal fun allowed(status: Int?, reason: String): Boolean? = when {
    status == null -> true
    status == 403 && ("not accessible" in reason || "must have admin" in reason.lowercase()) -> false
    status in listOf(404, 405, 409, 422) -> true
    else -> null
}

/**
 * Asks GitHub what the token may do, with requests that cannot change anything: an issue without a title, a run that
 * does not exist, and a pull request that is already merged. While the app is read only, only the reads are asked.
 */
internal fun Wire.abilities(repo: String, changes: Boolean): Map<Ability, Boolean> {
    val found = mutableMapOf<Ability, Boolean>()
    fun ask(ability: Ability, path: String, method: String = "GET", body: JSONObject? = null) {
        val answer = try {
            send(path, method, body)
            allowed(null, "")
        } catch (e: GitHubHttpException) {
            if (e.status == 401) throw e
            if (method == "GET" && e.status == 404) null else if (ability == Ability.INBOX && e.status == 403) false else allowed(e.status, e.reason)
        }
        if (answer != null) found[ability] = answer
    }
    ask(Ability.READ, repoPath(repo) + "/contents")
    ask(Ability.ALERTS, alertsPath(repo))
    ask(Ability.INBOX, "/notifications?per_page=1")
    if (changes) {
        ask(Ability.WRITE, repoPath(repo) + "/issues", "POST", JSONObject())
        ask(Ability.RERUN, runPath(repo, 1) + "/rerun-failed-jobs", "POST")
        val merged = optional { items(repoPath(repo) + "/pulls?state=closed&per_page=30") }?.firstOrNull { it.words("merged_at").isNotBlank() }
        if (merged != null) ask(Ability.MERGE, pullPath(repo, merged.getInt("number")) + "/merge", "PUT", JSONObject().put("sha", "0".repeat(40)))
    }
    return found
}

/** "2027-03-01 06:00:00 UTC" as GitHub writes it, in plain words. */
internal fun tokenEnd(header: String?): String? = header?.trim()?.take(10)?.let { day ->
    runCatching { java.time.LocalDate.parse(day).format(java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy", java.util.Locale.US)) }.getOrNull()
}

internal fun changeError(e: Exception, ability: Ability): String = when {
    e is GitHubHttpException && allowed(e.status, e.reason) == false -> "Your token may not do this. It needs “${ability.needs}”."
    e is GitHubHttpException && e.status == 405 -> "GitHub’s rules do not allow this merge yet. " + e.reason.take(200)
    e is GitHubHttpException && e.status == 409 -> "It changed on GitHub meanwhile. Read it again first."
    e is GitHubHttpException && e.status in listOf(403, 429) -> "GitHub refused this for now. Try again in a few minutes."
    e is GitHubHttpException && e.status == 422 -> "GitHub did not accept this. " + e.reason.take(200)
    e is java.io.IOException -> "No connection. Check on GitHub whether it still happened before you try again."
    else -> e.message ?: "That did not work."
}.trim()
