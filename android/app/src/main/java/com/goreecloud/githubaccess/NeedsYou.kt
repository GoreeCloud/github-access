package com.goreecloud.githubaccess

import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/** What waits for the owner: failed checks on default branches, and open pull requests that are ready. A draft is still being worked on. */
internal const val NEEDS_REPO_LIMIT = 100
internal const val NEEDS_PULL_LIMIT = 100
private const val AT_ONCE = 8
private const val PROBES = 2

internal enum class Mark { FAILED, WAITING, PASSED, QUIET }

internal data class WaitingItem(
    val mark: Mark,
    val title: String,
    val repo: String,
    val number: Int?,
    val note: String,
    val at: String,
    val url: String,
    val run: Long = 0,
    val alert: Boolean = false,
)

internal data class RepoHealth(val repo: String, val failed: List<WaitingItem>, val anyPassed: Boolean)

internal data class NeedsYou(
    val items: List<WaitingItem>,
    val well: List<String>,
    val checkedRepos: Int,
    val eligibleRepos: Int,
    val pullsKnown: Boolean,
    val morePulls: Boolean,
    /** Only the pull requests that GitHub gave a result for. A missing one is unknown, not passed. */
    val checks: Map<String, Boolean> = emptyMap(),
    /** Ready pull requests that GitHub counted but that are not in the list. */
    val unlistedPulls: Int = 0,
    /** Null when GitHub did not say. */
    val drafts: Int? = null,
) {
    val complete: Boolean get() = pullsKnown && !morePulls && checkedRepos == eligibleRepos
    val failures: Int get() = items.count { it.mark == Mark.FAILED && !it.alert }
    val alerts: Int get() = items.count { it.alert }
    val waiting: Int get() = items.count { it.mark == Mark.WAITING } + unlistedPulls
    val total: Int get() = items.size + unlistedPulls

    fun headline(): String = when {
        items.isEmpty() && complete -> "Nothing needs you"
        items.isEmpty() -> "Nothing found so far"
        total == 1 -> "One thing needs you"
        else -> numberWord(total) + " things need you"
    }

    fun summary(): String {
        val parts = buildList {
            if (failures > 0) add(if (failures == 1) "one failed check" else numberWord(failures).lowercase() + " failed checks")
            if (waiting > 0) add(if (waiting == 1) "one pull request" else numberWord(waiting).lowercase() + " pull requests")
            if (alerts > 0) add(if (alerts == 1) "one alert" else numberWord(alerts).lowercase() + " alerts")
        }
        if (parts.isEmpty()) return if (complete) "All checks passed. " + (draftLine() ?: "No pull requests are waiting.") else "Not everything could be checked."
        return parts.joinToString(", ").replaceFirstChar { it.uppercase() }
    }

    fun draftLine(): String? = drafts?.takeIf { it > 0 }?.let { if (it == 1) "One draft is still being worked on." else numberWord(it) + " drafts are still being worked on." }

    /** Said out loud whenever the answer is not the whole answer. */
    fun coverage(): String? {
        if (complete) return null
        val parts = buildList {
            if (checkedRepos < eligibleRepos) add("Checks were read for $checkedRepos of $eligibleRepos repositories.")
            if (!pullsKnown) add("Pull requests could not be read.")
            if (morePulls) add("Only the $NEEDS_PULL_LIMIT newest pull requests are listed.")
        }
        return parts.joinToString(" ")
    }
}

private val words = listOf("No", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten")
internal fun numberWord(value: Int): String = words.getOrNull(value) ?: grouped(value)
internal fun grouped(value: Int): String = String.format(Locale.US, "%,d", value)

internal fun ago(raw: String, now: Instant = Instant.now()): String {
    val then = runCatching { Instant.parse(raw) }.getOrNull() ?: return "Time unknown"
    val minutes = Duration.between(then, now).toMinutes()
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> (minutes / 60).let { if (it == 1L) "1 hr ago" else "$it hrs ago" }
        else -> (minutes / (24 * 60)).let { if (it == 1L) "yesterday" else "$it days ago" }
    }
}

private fun login(value: String): String {
    require(value.matches(Regex("[A-Za-z0-9-]{1,39}"))) { "Invalid account" }
    return value
}

/** which: null for pull requests that are ready, "draft" to count drafts, "success" or "failure" for the result of the checks. */
internal fun openPullsPath(account: String, which: String? = null): String {
    val query = "user:${login(account)} is:open is:pr archived:false" + when (which) {
        null -> " draft:false"
        "draft" -> " draft:true"
        "success", "failure" -> " status:$which"
        else -> throw IllegalArgumentException("Invalid filter")
    }
    return "/search/issues?q=" + encodeSegment(query) + "&sort=updated&per_page=" + (if (which == "draft") 1 else NEEDS_PULL_LIMIT)
}

internal fun defaultBranchRunsPath(repo: String, branch: String): String {
    require(branch.isNotEmpty() && branch.length <= 255 && branch.none { it.code < 32 || it.code == 127 }) { "Invalid branch" }
    return repoPath(repo) + "/actions/runs?branch=" + encodeSegment(branch) + "&status=completed&per_page=20"
}

internal fun repoOfIssue(issue: JSONObject): String {
    val name = issue.optString("repository_url").substringAfter("https://api.github.com/repos/", "")
    repoPath(name)
    return name
}

internal fun pullKey(repo: String, number: Int) = repo.lowercase() + "#" + number

internal fun shortName(repo: String) = repo.substringAfter('/')

/** The newest finished run of each workflow decides. An older failure that was fixed does not count. */
internal fun repoHealth(repo: String, branch: String, runs: List<JSONObject>): RepoHealth {
    val latest = runs.sortedByDescending { it.optString("created_at") }.distinctBy { it.optLong("workflow_id") }
    val failed = latest.filter { it.optString("conclusion") in listOf("failure", "timed_out", "startup_failure") }.map {
        WaitingItem(
            mark = Mark.FAILED,
            title = it.optString("name").ifBlank { "Workflow" } + " failed",
            repo = repo,
            number = null,
            note = shortName(repo) + " · " + ago(it.optString("created_at")),
            at = it.optString("created_at"),
            url = it.optString("html_url"),
            run = it.optLong("id"),
        )
    }
    return RepoHealth(repo, failed, latest.any { it.optString("conclusion") == "success" })
}

internal fun pullItem(issue: JSONObject, passed: Set<String>?, failed: Set<String>?): WaitingItem {
    val repo = repoOfIssue(issue)
    val number = issue.getInt("number")
    val key = pullKey(repo, number)
    val broken = failed != null && key in failed
    val checks = when {
        broken -> " · checks failed"
        passed != null && key in passed -> " · checks passed"
        else -> ""
    }
    return WaitingItem(
        mark = if (broken) Mark.FAILED else Mark.WAITING,
        title = issue.optString("title").ifBlank { "Pull request #$number" },
        repo = repo,
        number = number,
        note = shortName(repo) + " #" + number + checks + if (issue.optBoolean("draft")) " · draft" else "",
        at = issue.optString("updated_at"),
        url = issue.optString("html_url"),
    )
}

/** Only critical and high alerts are asked for. */
internal fun alertItem(repo: String, alert: JSONObject): WaitingItem {
    val fix = alert.optJSONObject("security_vulnerability")?.optJSONObject("first_patched_version")?.optString("identifier").orEmpty()
    return WaitingItem(
        mark = Mark.FAILED,
        title = alert.optJSONObject("security_advisory")?.optString("summary").orEmpty().ifBlank { "A dependency has a known weakness" }.take(160),
        repo = repo,
        number = null,
        note = listOf(shortName(repo), alert.optJSONObject("security_advisory")?.optString("severity").orEmpty(), if (fix.isBlank()) "no fix yet" else "fixed in $fix").filter { it.isNotBlank() }.joinToString(" · "),
        at = alert.optString("created_at"),
        url = alert.optString("html_url"),
        alert = true,
    )
}

/** Null when the token may not see alerts. Repositories that turned them off are passed over. */
internal suspend fun loadAlerts(api: NeedsSource, repos: List<String>): List<WaitingItem>? = coroutineScope {
    fun read(repo: String): Pair<Boolean?, List<WaitingItem>> = try {
        true to api.alerts(repo).map { alertItem(repo, it) }
    } catch (e: GitHubHttpException) {
        allowed(e.status, e.reason).takeIf { it == false } to emptyList()
    } catch (e: java.io.IOException) {
        null to emptyList()
    }
    val first = repos.take(PROBES).map { repo -> read(repo).also { if (it.first == false) return@coroutineScope null } }
    first.flatMap { it.second } + repos.drop(PROBES).chunked(4).flatMap { batch -> batch.map { async(Dispatchers.IO) { read(it).second } }.awaitAll().flatten() }
}

internal fun assembleNeeds(pulls: List<WaitingItem>?, morePulls: Boolean, health: List<RepoHealth?>, eligible: Int, alerts: List<WaitingItem> = emptyList()): NeedsYou {
    val known = health.filterNotNull()
    val items = (known.flatMap { it.failed } + alerts + pulls.orEmpty())
        .sortedWith(compareBy<WaitingItem> { it.mark != Mark.FAILED }.thenByDescending { it.at })
    return NeedsYou(
        items = items,
        well = known.filter { it.failed.isEmpty() && it.anyPassed }.map { it.repo },
        checkedRepos = known.size,
        eligibleRepos = eligible,
        pullsKnown = pulls != null,
        morePulls = morePulls,
    )
}

/** repos: full name to default branch, newest first. progress is called with the number of repositories read so far. */
internal suspend fun loadNeeds(
    api: NeedsSource,
    account: String,
    repos: List<Pair<String, String>>,
    progress: (Int, Int) -> Unit,
): NeedsYou = coroutineScope {
    suspend fun <T> orNull(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
    val chosen = repos.distinctBy { it.first }.take(NEEDS_REPO_LIMIT)
    progress(0, chosen.size)
    val open = async(Dispatchers.IO) { orNull { api.openPulls(account, null) } }
    val passed = async(Dispatchers.IO) { orNull { api.openPulls(account, "success") } }
    val broken = async(Dispatchers.IO) { orNull { api.openPulls(account, "failure") } }
    val drafts = async(Dispatchers.IO) { orNull { api.openPulls(account, "draft").takeUnless { it.incomplete }?.total } }
    val alerts = async(Dispatchers.IO) { try { loadAlerts(api, chosen.map { it.first }) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    val health = mutableListOf<RepoHealth?>()
    // A few at a time, so that a refresh stays well inside GitHub's limits.
    for (batch in chosen.chunked(AT_ONCE)) {
        health += batch.map { (repo, branch) ->
            async(Dispatchers.IO) { orNull { repoHealth(repo, branch, api.defaultBranchRuns(repo, branch)) } }
        }.awaitAll()
        progress(health.size, chosen.size)
    }
    fun keys(found: PullSearch?) = found?.items?.map { pullKey(repoOfIssue(it), it.getInt("number")) }?.toSet()
    val found = open.await()
    val passedKeys = keys(passed.await())
    val brokenKeys = keys(broken.await())
    assembleNeeds(
        pulls = found?.items?.map { pullItem(it, passedKeys, brokenKeys) },
        morePulls = found != null && (found.incomplete || found.total > found.items.size),
        health = health,
        eligible = repos.distinctBy { it.first }.size,
        alerts = alerts.await().orEmpty(),
    ).copy(
        checks = passedKeys.orEmpty().associateWith { true } + brokenKeys.orEmpty().associateWith { false },
        unlistedPulls = found?.let { (it.total - it.items.size).coerceAtLeast(0) } ?: 0,
        drafts = drafts.await(),
    )
}

internal data class PullSearch(val items: List<JSONObject>, val total: Int, val incomplete: Boolean)

internal interface NeedsSource {
    fun openPulls(account: String, which: String?): PullSearch
    fun defaultBranchRuns(repo: String, branch: String): List<JSONObject>
    fun alerts(repo: String): List<JSONObject> = emptyList()
}
