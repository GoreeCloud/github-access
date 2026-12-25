package com.goreecloud.githubaccess

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ScreensTest {
    private fun bar(b: Blue) = if (b.dark) b.quietAction else b.bar
    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + .05f) / (low + .05f)
    }

    @Test fun textAndMarksHaveEnoughContrastInBothLooks() {
        for (b in listOf(LightBlue, DarkBlue)) {
            val text = mapOf(
                "text" to (b.text to b.ground), "muted" to (b.muted to b.ground), "muted on bar" to (b.muted to bar(b)), "text on field" to (b.text to b.bar),
                "title" to (b.onTop to b.top), "subtitle" to (b.softTop to b.top), "icon button" to (b.onTop to b.chip), "link" to (b.link to b.ground), "link on bar" to (b.link to bar(b)),
                "button" to (b.onAction to b.action), "quiet button" to (b.onQuietAction to b.quietAction), "state title" to (b.text to b.stateGround), "state text" to (b.stateText to b.stateGround),
                "state link" to (b.link to b.stateGround), "error" to (appearanceScheme(b).error to b.ground), "delete button" to (appearanceScheme(b).error to b.quietAction),
            )
            for ((name, pair) in text) assertTrue("$name dark=${b.dark} ${contrast(pair.first, pair.second)}", contrast(pair.first, pair.second) >= 4.5f)
            val shapes = mapOf("ring" to (b.ring to b.ground), "failed" to (b.failed to b.ground), "passed" to (b.passed to b.ground), "field" to (b.field to b.ground), "cross" to (Color.White to b.failed), "tick" to (Color.White to b.passed))
            for ((name, pair) in shapes) assertTrue("$name dark=${b.dark} ${contrast(pair.first, pair.second)}", contrast(pair.first, pair.second) >= 3f)
        }
    }

    @Test fun refusedSectionsAreNotEmptyLists() {
        assertNull(repoRows("Checks", RepoInspection(emptyList(), emptyList(), null, null), "a/b", emptyMap()))
        assertEquals(emptyList<RepoLine>(), repoRows("Branches", RepoInspection(emptyList(), null, null, null), "a/b", emptyMap()))
    }

    @Test fun pullRequestsShowOnlyKnownResults() {
        val pulls = listOf(1, 2, 3).map { JSONObject().put("number", it).put("title", "Change $it").put("draft", it == 3) }
        val rows = repoRows("Pull requests", RepoInspection(null, null, null, pulls), "A/b", mapOf("a/b#1" to true, "a/b#2" to false))!!
        assertEquals(listOf("#1 · checks passed", "#2 · checks failed", "#3 · draft"), rows.map { it.note })
        assertEquals(listOf(Mark.WAITING, Mark.FAILED, Mark.WAITING), rows.map { it.mark })
    }

    @Test fun runsSayWhatHappened() {
        fun run(result: Any, status: String = "completed") = JSONObject().put("name", "CI").put("conclusion", result).put("status", status).put("head_branch", "main")
        val rows = repoRows("Checks", RepoInspection(null, null, listOf(run("success"), run("timed_out"), run(JSONObject.NULL, "in_progress"), run("cancelled")), null), "a/b", emptyMap())!!
        assertEquals(listOf("CI passed", "CI failed", "CI in progress", "CI cancelled"), rows.map { it.title })
        assertEquals(listOf(Mark.PASSED, Mark.FAILED, Mark.QUIET, Mark.QUIET), rows.map { it.mark })
    }

    @Test fun totalsSayWhenTheyAreNotComplete() {
        assertNull(activityTotals(null, WorkflowOverview(null, 0, 2, 2, false)))
        assertEquals("7 workflow runs in 7 days · 1 open issue", activityTotals(1, WorkflowOverview(7, 2, 2, 2, false)))
        assertEquals("1,367 workflow runs in 7 days · 1,061 open issues", activityTotals(1061, WorkflowOverview(1367, 2, 2, 2, false)))
        assertEquals("7 workflow runs in 7 days (1 of 2 repositories)", activityTotals(null, WorkflowOverview(7, 1, 2, 2, false)))
    }

    @Test fun onlyAnOldAnswerIsReadAgainOnReturn() {
        assertFalse(isStale(0, STALE_AFTER_MS * 5))
        assertFalse(isStale(1000, 1000 + STALE_AFTER_MS - 1))
        assertTrue(isStale(1000, 1000 + STALE_AFTER_MS))
    }

    @Test fun eventsWithoutATitleStillHaveTheirNumber() {
        assertEquals(" #46", eventNumber(JSONObject().put("number", 46)))
        assertEquals(" #7", eventNumber(JSONObject().put("issue", JSONObject().put("number", 7))))
        assertEquals("", eventNumber(JSONObject()))
        assertEquals("", eventNumber(null))
    }

    @Test fun eventsOpenTheRightPage() {
        fun event(type: String, payload: JSONObject) = JSONObject().put("type", type).put("repo", JSONObject().put("name", "a/b")).put("payload", payload)
        assertEquals(Item.Pull("a/b", 5), itemOf(event("PullRequestEvent", JSONObject().put("number", 5))))
        assertEquals(Item.Issue("a/b", 6), itemOf(event("IssuesEvent", JSONObject().put("issue", JSONObject().put("number", 6)))))
        assertEquals(Item.Pull("a/b", 7), itemOf(event("IssueCommentEvent", JSONObject().put("issue", JSONObject().put("number", 7).put("pull_request", JSONObject())))))
        assertNull(itemOf(event("PushEvent", JSONObject())))
    }

    @Test fun issuesAndReleasesHaveTheirOwnRows() {
        val d = RepoInspection(null, null, null, null, listOf(JSONObject().put("number", 31).put("title", "Back").put("updated_at", "bad")), listOf(JSONObject().put("tag_name", "v1").put("prerelease", true).put("published_at", "bad")))
        assertEquals(listOf(31), repoRows("Issues", d, "a/b", emptyMap())!!.map { it.number })
        assertEquals("v1 · test release · Time unknown", repoRows("Releases", d, "a/b", emptyMap())!!.single().note)
    }

    @Test fun onlyTheEndOfALongLogIsKept() {
        assertEquals("tail", lastBytes(("x".repeat(100_000) + "tail").byteInputStream(), 4))
        assertEquals("short", lastBytes("short".byteInputStream()))
    }

    @Test fun sizesReadNaturally() {
        assertEquals("512 bytes", fileSize(512))
        assertEquals("34 KB", fileSize(34523))
        assertEquals("2.5 MB", fileSize(2621440))
    }
}
