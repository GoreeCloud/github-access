package com.goreecloud.githubaccess

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ActionsTest {
    private val sha = "a".repeat(40)

    /** Answers from a table and remembers every request. A number stands for a refused request. */
    private class Fake(private val answers: Map<String, Any>) : Wire {
        val asked = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        val changes get() = asked.filterNot { it.startsWith("GET") }
        override fun send(path: String, method: String, body: JSONObject?): String {
            asked += "$method $path"
            if (body != null) bodies += body.toString()
            return when (val a = answers["$method $path"] ?: 404) {
                is Int -> throw GitHubHttpException(a, if (a == 403) "Resource not accessible by personal access token" else "")
                else -> a.toString()
            }
        }
    }

    private fun repo(id: Long = 7, topics: List<String> = emptyList()) = JSONObject().put("id", id).put("full_name", "a/b").put("allow_squash_merge", true).put("topics", JSONArray(topics))
    private fun pull(state: String = "open", draft: Boolean = false, head: String = sha, mergeable: Any = true) = JSONObject().put("state", state).put("draft", draft).put("mergeable", mergeable)
        .put("title", "Change").put("head", JSONObject().put("sha", head)).put("base", JSONObject().put("ref", "main")).put("changed_files", 4).put("body", "## What\nIt **works**.").put("html_url", "https://github.com/a/b/pull/5")
    private val page = PullPage("a/b", 5, "Change", "ready", sha, "main", 4, "", false, null, null, "")

    @Test fun factsAreSaidAndNeverGuessed() {
        assertEquals("None", licenseOf(JSONObject()))
        assertEquals("None", licenseOf(JSONObject().put("license", JSONObject.NULL)))
        assertEquals("Not recognized", licenseOf(JSONObject().put("license", JSONObject().put("spdx_id", "NOASSERTION"))))
        assertEquals("AGPL-3.0", licenseOf(JSONObject().put("license", JSONObject().put("spdx_id", "AGPL-3.0"))))
        assertEquals("Alpha", stageOf(listOf("android", "stage-alpha")))
        assertNull(stageOf(listOf("android")))
        assertNull(stageOf(listOf("stage-alpha", "stage-stable")))
        assertNull(stageOf(listOf("stage-finished")))
        assertEquals("Not shared", newestRelease(null))
        assertEquals("None yet", newestRelease(listOf(JSONObject().put("draft", true).put("tag_name", "v9"))))
        assertEquals("v1", newestRelease(listOf(JSONObject().put("draft", true).put("tag_name", "v9"), JSONObject().put("tag_name", "v1"))))
    }

    @Test fun aStageReplacesOnlyTheOldStage() {
        val wire = Fake(mapOf("GET /repos/a/b" to repo(topics = listOf("android", "stage-alpha", "linux")), "PUT /repos/a/b/topics" to """{"names":["android","linux","stage-beta"]}"""))
        assertEquals(listOf("android", "linux", "stage-beta"), wire.setStage("a/b", 7, "Beta"))
        assertEquals(listOf("""{"names":["android","linux","stage-beta"]}"""), wire.bodies)
        assertThrows(IllegalArgumentException::class.java) { wire.setStage("a/b", 7, "Finished") }
        val full = Fake(mapOf("GET /repos/a/b" to repo(topics = List(20) { "t$it" })))
        assertThrows(IllegalStateException::class.java) { full.setStage("a/b", 7, "Beta") }
        assertTrue(full.changes.isEmpty())
    }

    @Test fun everyChangeStopsWhenTheRepositoryIsAnotherOne() {
        val wire = Fake(mapOf("GET /repos/a/b" to repo(id = 8)))
        val changes: List<() -> Unit> = listOf({ wire.merge("a/b", 7, page) }, { wire.comment("a/b", 7, 5, "Hi") }, { wire.setOpen("a/b", 7, 5, false) }, { wire.newIssue("a/b", 7, "T", "") }, { wire.runAgain("a/b", 7, 9) }, { wire.setStage("a/b", 7, "Alpha") })
        for (change in changes) assertThrows(IllegalStateException::class.java) { change() }
        assertTrue(wire.changes.isEmpty())
    }

    @Test fun mergingNeedsAnOpenReadyUnchangedPullRequest() {
        for (bad in listOf(pull(state = "closed"), pull(draft = true), pull(head = "b".repeat(40)), pull(mergeable = false))) {
            val wire = Fake(mapOf("GET /repos/a/b" to repo(), "GET /repos/a/b/pulls/5" to bad))
            assertThrows(IllegalStateException::class.java) { wire.merge("a/b", 7, page) }
            assertTrue(wire.changes.isEmpty())
        }
        val wire = Fake(mapOf("GET /repos/a/b" to repo(), "GET /repos/a/b/pulls/5" to pull(), "PUT /repos/a/b/pulls/5/merge" to "{}"))
        wire.merge("a/b", 7, page)
        assertEquals(listOf("PUT /repos/a/b/pulls/5/merge"), wire.changes)
        assertEquals(sha, JSONObject(wire.bodies.single()).getString("sha"))
        assertEquals("squash", JSONObject(wire.bodies.single()).getString("merge_method"))
        val plain = Fake(mapOf("GET /repos/a/b" to repo().put("allow_squash_merge", false).put("allow_merge_commit", true), "GET /repos/a/b/pulls/5" to pull(), "PUT /repos/a/b/pulls/5/merge" to "{}"))
        plain.merge("a/b", 7, page)
        assertEquals("merge", JSONObject(plain.bodies.single()).getString("merge_method"))
    }

    @Test fun commentsAndIssuesNeedWords() {
        val wire = Fake(mapOf("GET /repos/a/b" to repo(), "POST /repos/a/b/issues/5/comments" to "{}", "PATCH /repos/a/b/issues/5" to "{}", "POST /repos/a/b/issues" to """{"number":12}""", "POST /repos/a/b/actions/runs/9/rerun-failed-jobs" to "{}"))
        assertThrows(IllegalArgumentException::class.java) { wire.comment("a/b", 7, 5, "  ") }
        assertThrows(IllegalArgumentException::class.java) { wire.comment("a/b", 7, 5, "x".repeat(COMMENT_LIMIT + 1)) }
        assertThrows(IllegalArgumentException::class.java) { wire.newIssue("a/b", 7, " ", "text") }
        assertTrue(wire.changes.isEmpty())
        wire.comment("a/b", 7, 5, " Looks good ")
        wire.setOpen("a/b", 7, 5, false)
        assertEquals(12, wire.newIssue("a/b", 7, "Title", ""))
        wire.runAgain("a/b", 7, 9)
        assertEquals(listOf("""{"body":"Looks good"}""", """{"state":"closed"}"""), wire.bodies.take(2))
        assertEquals(4, wire.changes.size)
    }

    @Test fun pagesKeepRefusedPartsApartFromEmptyOnes() {
        val wire = Fake(mapOf("GET /repos/a/b/pulls/5" to pull(), "GET /repos/a/b/commits/$sha/check-runs?per_page=50" to 403, "GET /repos/a/b/issues/5/comments?per_page=100" to "[]"))
        val p = wire.pullPage("a/b", 5)
        assertNull(p.checks)
        assertEquals(emptyList<Said>(), p.comments)
        assertEquals("What\nIt works.", p.body)
        assertEquals("ready", p.state)
        assertEquals(false, p.conflicts)
        assertNull(Fake(mapOf("GET /repos/a/b/pulls/5" to pull(mergeable = JSONObject.NULL))).pullPage("a/b", 5).conflicts)
        val lost = Fake(mapOf("GET /repos/a/b/pulls/5" to pull(), "GET /repos/a/b/commits/$sha/check-runs?per_page=50" to 401))
        assertThrows(GitHubHttpException::class.java) { lost.pullPage("a/b", 5) }
    }

    @Test fun aFailedRunShowsTheFailedJobAndTheEndOfItsLog() {
        val jobs = """{"jobs":[{"id":1,"name":"Web","conclusion":"success"},{"id":2,"name":"Android","conclusion":"failure","steps":[{"name":"Set up","conclusion":"success"},{"name":"Cache","conclusion":"skipped"},{"name":"Package","conclusion":"failure"}]}]}"""
        val wire = Fake(mapOf("GET /repos/a/b/actions/runs/9" to """{"name":"CI","conclusion":"failure","head_branch":"main","created_at":"2026-12-24T10:00:00Z"}""", "GET /repos/a/b/actions/runs/9/jobs?per_page=50" to jobs))
        val asked = mutableListOf<Long>()
        val r = wire.runPage("a/b", 9) { asked += it; listOf("BUILD FAILED") }
        assertEquals("CI failed", r.title)
        assertEquals(listOf("Package" to Mark.FAILED, "Set up" to Mark.PASSED), r.steps!!.map { it.name to it.mark })
        assertEquals(listOf(2L), asked)
        assertEquals(listOf("BUILD FAILED"), r.log)
    }

    @Test fun logsAreShortAndReadable() {
        val raw = "2026-12-25T10:00:00.1234567Z ##[group]Run\n2026-12-25T10:00:01.0Z \u001B[31mCould not find signing key\u001B[0m\n\n2026-12-25T10:00:02.0Z ##[error]Process completed with exit code 1.\n2026-12-25T10:00:03.0Z Post job cleanup."
        assertEquals(listOf("Could not find signing key", "Process completed with exit code 1."), logEnd(raw))
        assertEquals(10, logEnd((1..50).joinToString("\n") { "line $it" }).size)
        assertEquals("results.blob.core.windows.net", logAddress("https://results.blob.core.windows.net/x?sig=1").host)
        for (bad in listOf(null, "http://a.blob.core.windows.net/x", "https://evil.example/x", "https://blob.core.windows.net.evil.example/x", "https://me@a.blob.core.windows.net/x", "https://a.blob.core.windows.net:8443/x"))
            assertThrows(Exception::class.java) { logAddress(bad) }
    }

    @Test fun abilitiesComeFromRequestsThatCannotChangeAnything() {
        val closed = """[{"number":3,"merged_at":null},{"number":2,"merged_at":"2026-12-01T00:00:00Z"}]"""
        val wire = Fake(mapOf("GET /repos/a/b/contents" to "[]", "GET /repos/a/b/dependabot/alerts?state=open&severity=critical,high&per_page=30" to 403, "GET /notifications?per_page=1" to 403,
            "POST /repos/a/b/issues" to 422, "POST /repos/a/b/actions/runs/1/rerun-failed-jobs" to 403, "GET /repos/a/b/pulls?state=closed&per_page=30" to closed, "PUT /repos/a/b/pulls/2/merge" to 405))
        assertEquals(mapOf(Ability.READ to true, Ability.ALERTS to false, Ability.INBOX to false, Ability.WRITE to true, Ability.RERUN to false, Ability.MERGE to true), wire.abilities("a/b", true))
        assertEquals("{}", wire.bodies.first())
        assertEquals("0".repeat(40), JSONObject(wire.bodies.last()).getString("sha"))
        val quiet = Fake(emptyMap())
        quiet.abilities("a/b", false)
        assertTrue(quiet.changes.isEmpty())
        assertNull(allowed(500, ""))
        assertNull(allowed(403, "API rate limit exceeded"))
    }

    @Test fun wordsForPeople() {
        assertEquals("March 1, 2027", tokenEnd("2027-03-01 06:00:00 UTC"))
        assertNull(tokenEnd(null))
        assertNull(tokenEnd("never"))
        assertEquals("Your token may not do this. It needs “Actions: write”.", changeError(GitHubHttpException(403, "Resource not accessible by personal access token"), Ability.RERUN))
        assertTrue(changeError(java.io.IOException(), Ability.MERGE).startsWith("No connection."))
        assertEquals("One\n\n• Two and link", plain("<!-- hidden -->\n# One\n\n\n\n- **Two** and [link](https://x.example) ![i](u)"))
        assertEquals(11, plain("x".repeat(50), 10).length)
    }

    @Test fun pathsRefuseStrangeTargets() {
        for (bad in listOf<() -> String>({ pullPath("a/b", 0) }, { issuePath("a/..", 1) }, { runPath("a/b", -1) }, { alertsPath("a") })) assertThrows(IllegalArgumentException::class.java) { bad() }
    }

    @Test fun failuresComeFirstAndStepNamesAreShort() {
        val steps = listOf(Step(Mark.PASSED, "a", ""), Step(Mark.FAILED, "b", ""), Step(Mark.QUIET, "c", ""), Step(Mark.FAILED, "d", ""))
        assertEquals(listOf("b", "d", "a", "c"), failedFirst(steps).map { it.name })
        assertEquals("Run actions/checkout", stepName("Run actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1"))
        assertEquals("Post Run gradle/actions/setup-gradle", stepName("Post Run gradle/actions/setup-gradle@v4.1"))
        assertEquals("Run npm install x@1.2", stepName("Run npm install x@1.2"))
        assertEquals("suite (ubuntu-24.04)", stepName("suite (ubuntu-24.04)"))
        assertEquals("Check", stepName(""))
    }
}
