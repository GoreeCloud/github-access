package com.goreecloud.githubaccess

import java.net.URLDecoder
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NeedsYouTest {
    private val now = Instant.parse("2026-12-24T14:00:00Z")

    private fun run(name: String, workflow: Long, conclusion: String, at: String) = JSONObject()
        .put("name", name).put("workflow_id", workflow).put("conclusion", conclusion).put("created_at", at).put("html_url", "https://github.com/a/b/actions/runs/1")

    private fun pull(repo: String, number: Int, draft: Boolean = false) = JSONObject()
        .put("repository_url", "https://api.github.com/repos/$repo").put("number", number).put("title", "Change $number")
        .put("draft", draft).put("updated_at", "2026-12-24T12:00:00Z").put("html_url", "https://github.com/$repo/pull/$number")

    @Test fun onlyTheNewestRunOfEachWorkflowCounts() {
        val fixed = repoHealth("a/b", "main", listOf(run("CI", 1, "failure", "2026-12-23T10:00:00Z"), run("CI", 1, "success", "2026-12-24T10:00:00Z")))
        assertTrue(fixed.failed.isEmpty())
        assertTrue(fixed.anyPassed)
        val broken = repoHealth("a/b", "main", listOf(run("CI", 1, "success", "2026-12-24T10:00:00Z"), run("Nightly build", 2, "timed_out", "2026-12-24T11:00:00Z")))
        assertEquals(listOf("Nightly build failed"), broken.failed.map { it.title })
        assertFalse(repoHealth("a/b", "main", listOf(run("CI", 1, "cancelled", "2026-12-24T10:00:00Z"))).anyPassed)
    }

    @Test fun checksAreNeverGuessed() {
        assertEquals("b #3", pullItem(pull("a/b", 3), null, null).note)
        assertEquals("b #3 · checks passed · draft", pullItem(pull("a/b", 3, true), setOf("a/b#3"), emptySet()).note)
        val failed = pullItem(pull("A/B", 3), emptySet(), setOf("a/b#3"))
        assertEquals(Mark.FAILED, failed.mark)
        assertEquals("B #3 · checks failed", failed.note)
    }

    @Test fun wordingMatchesTheCounts() {
        fun needs(failed: Int, waiting: Int, checked: Int = 2, pulls: Boolean = true) = NeedsYou(
            List(failed) { WaitingItem(Mark.FAILED, "x", "a/b", null, "", "", "") } + List(waiting) { WaitingItem(Mark.WAITING, "x", "a/b", 1, "", "", "") },
            emptyList(), checked, 2, pulls, false,
        )
        assertEquals("Four things need you", needs(1, 3).headline())
        assertEquals("One failed check, three pull requests", needs(1, 3).summary())
        assertEquals("One thing needs you", needs(0, 1).headline())
        assertEquals("12 things need you", needs(2, 10).headline())
        assertEquals("Nothing needs you", needs(0, 0).headline())
        assertNull(needs(0, 0).coverage())
    }

    @Test fun theHeadlineCountsWhatGitHubCountedNotWhatIsListed() {
        val many = NeedsYou(List(100) { WaitingItem(Mark.WAITING, "x", "a/b", it, "", "", "") } + WaitingItem(Mark.FAILED, "x", "a/b", null, "", "", ""), emptyList(), 2, 2, true, true, unlistedPulls = 1150)
        assertEquals("1,251 things need you", many.headline())
        assertEquals("One failed check, 1,250 pull requests", many.summary())
        assertEquals("Only the 100 newest pull requests are listed.", many.coverage())
        assertNull(many.draftLine())
    }

    @Test fun draftsAreMentionedButDoNotNeedYou() {
        val quiet = NeedsYou(emptyList(), emptyList(), 2, 2, true, false, drafts = 1)
        assertEquals("Nothing needs you", quiet.headline())
        assertEquals("All checks passed. One draft is still being worked on.", quiet.summary())
    }

    @Test fun alertsAreReadOnlyWhenTheTokenAllowsThem() = runBlocking {
        val alert = JSONObject().put("created_at", "2026-12-24T10:00:00Z").put("html_url", "https://github.com/a/r1/security/dependabot/1").put("security_advisory", JSONObject().put("summary", "Uses all memory").put("severity", "high"))
        class Source(val answer: (String) -> List<JSONObject>) : NeedsSource {
            val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
            override fun openPulls(account: String, which: String?) = PullSearch(emptyList(), 0, false)
            override fun defaultBranchRuns(repo: String, branch: String) = emptyList<JSONObject>()
            override fun alerts(repo: String): List<JSONObject> { asked += repo; return answer(repo) }
        }
        val repos = List(9) { "a/r$it" to "main" }
        val refused = Source { throw GitHubHttpException(403, "Resource not accessible by personal access token") }
        assertEquals("Nothing needs you", loadNeeds(refused, "a", repos) { _, _ -> }.headline())
        assertEquals(1, refused.asked.size)
        val open = Source { if (it == "a/r1") listOf(alert) else if (it == "a/r0") throw GitHubHttpException(403, "Dependabot alerts are disabled for this repository.") else emptyList() }
        val needs = loadNeeds(open, "a", repos) { _, _ -> }
        assertEquals(9, open.asked.size)
        assertEquals("One thing needs you", needs.headline())
        assertEquals("One alert", needs.summary())
        assertEquals("r1 · high · no fix yet", needs.items.single().note)
    }

    @Test fun missingAnswersAreSaidAndNeverCalledQuiet() {
        val partial = assembleNeeds(null, false, listOf(RepoHealth("a/b", emptyList(), true), null), 2)
        assertEquals("Nothing found so far", partial.headline())
        assertEquals("Checks were read for 1 of 2 repositories. Pull requests could not be read.", partial.coverage())
        assertEquals(listOf("a/b"), partial.well)
    }

    @Test fun loadsInBoundsAndReportsProgress() = runBlocking {
        val seen = java.util.Collections.synchronizedList(mutableListOf<String>())
        val steps = mutableListOf<Pair<Int, Int>>()
        val source = object : NeedsSource {
            override fun openPulls(account: String, status: String?) = when (status) {
                null -> PullSearch(listOf(pull("a/r0", 7), pull("a/r1", 8)), 2, false)
                "success" -> PullSearch(listOf(pull("a/r0", 7)), 1, false)
                "draft" -> PullSearch(listOf(pull("a/r9", 90, true)), 133, false)
                else -> error("denied")
            }

            override fun defaultBranchRuns(repo: String, branch: String): List<JSONObject> {
                seen += repo
                if (repo == "a/r3") throw GitHubHttpException(403)
                return listOf(run("CI", 1, if (repo == "a/r2") "failure" else "success", "2026-12-24T10:00:00Z"))
            }
        }
        val needs = loadNeeds(source, "a", List(120) { "a/r$it" to "main" }) { done, all -> steps += done to all }
        assertEquals(NEEDS_REPO_LIMIT, seen.size)
        assertEquals(0 to 100, steps.first())
        assertEquals(100 to 100, steps.last())
        assertEquals(120, needs.eligibleRepos)
        assertEquals(99, needs.checkedRepos)
        assertFalse(needs.complete)
        assertEquals(listOf("CI failed", "Change 7", "Change 8"), needs.items.map { it.title })
        assertEquals("r0 #7 · checks passed", needs.items[1].note)
        assertEquals("133 drafts are still being worked on.", needs.draftLine())
    }

    @Test fun requestsAreEncodedAndScoped() {
        val path = openPullsPath("GoreeCloud", "failure")
        assertEquals("user:GoreeCloud is:open is:pr archived:false status:failure", URLDecoder.decode(path.substringAfter("q=").substringBefore("&"), "UTF-8"))
        assertTrue(URLDecoder.decode(openPullsPath("a"), "UTF-8").contains("archived:false draft:false&"))
        assertTrue(URLDecoder.decode(openPullsPath("a", "draft"), "UTF-8").endsWith("archived:false draft:true&sort=updated&per_page=1"))
        assertThrows(IllegalArgumentException::class.java) { openPullsPath("a b") }
        assertThrows(IllegalArgumentException::class.java) { openPullsPath("a", "pending") }
        assertEquals("/repos/a/b/actions/runs?branch=feature%2Fx%26y&status=completed&per_page=20", defaultBranchRunsPath("a/b", "feature/x&y"))
        assertThrows(IllegalArgumentException::class.java) { defaultBranchRunsPath("a/b/c", "main") }
        assertThrows(IllegalArgumentException::class.java) { repoOfIssue(JSONObject().put("repository_url", "https://evil.example/repos/a/b")) }
    }

    @Test fun agesReadNaturally() {
        assertEquals("just now", ago("2026-12-24T13:59:40Z", now))
        assertEquals("20 min ago", ago("2026-12-24T13:40:00Z", now))
        assertEquals("1 hr ago", ago("2026-12-24T12:50:00Z", now))
        assertEquals("yesterday", ago("2026-12-23T10:00:00Z", now))
        assertEquals("19 days ago", ago("2026-12-05T10:00:00Z", now))
        assertEquals("Time unknown", ago("bad", now))
    }
}
