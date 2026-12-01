package com.goreecloud.githubaccess
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.io.ByteArrayInputStream
class WorkflowOverviewTest{
 @Test fun completeAndPartial(){
  val all=summarizeWorkflowCounts(listOf(5,0,7),3);assertEquals(12,all.total);assertTrue(all.complete)
  val partial=summarizeWorkflowCounts(listOf(8,null),4);assertEquals(8,partial.total);assertFalse(partial.complete);assertEquals(1,partial.checked)
  assertNull(summarizeWorkflowCounts(listOf(null),1).total)
  assertEquals(0,summarizeWorkflowCounts(emptyList(),0).total)
 }
 @Test fun providerCapIsVisible(){val v=summarizeWorkflowCounts(listOf(1400,2),2);assertEquals(1002,v.total);assertTrue(v.capped);assertFalse(v.complete)}
 @Test fun exactTimeWindowAndEndpoint(){
  val now=Instant.parse("2026-12-01T12:00:00Z")
  assertEquals("2026-11-24T12:00:00Z..2026-12-01T12:00:00Z",workflowWindow(now))
  assertTrue(workflowCountPath("a/b",now).startsWith("/repos/a/b/actions/runs?per_page=1&created="))
 }
 @Test fun boundedResponse(){
  assertEquals("test",boundedApiResponse(ByteArrayInputStream("test".toByteArray())))
  assertThrows(IllegalArgumentException::class.java){boundedApiResponse(ByteArrayInputStream(ByteArray(4*1024*1024+1)))}
 }
}
