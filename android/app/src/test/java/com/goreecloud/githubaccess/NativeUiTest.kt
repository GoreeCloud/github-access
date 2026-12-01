package com.goreecloud.githubaccess
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.util.Locale
class NativeUiTest {
 @Test fun createActionOnlyOnRepositoryScreens(){
  assertTrue(showRepositoryCreate("Home",true,true,false));assertTrue(showRepositoryCreate("Repos",true,true,false))
  for(tab in listOf("Activity","Inbox","Settings"))assertFalse(showRepositoryCreate(tab,true,true,false))
  assertFalse(showRepositoryCreate("Home",false,true,false));assertFalse(showRepositoryCreate("Repos",true,false,false));assertFalse(showRepositoryCreate("Repos",true,true,true))
 }
 @Test fun eventPresentation(){
  assertEquals("Pushed commits",eventTitle("PushEvent"));assertEquals("Opened pull request",eventTitle("PullRequestEvent","opened"))
  assertEquals("Repository activity",eventTitle("unknown"))
  assertFalse(dateLabel("2026-12-01T12:00:00Z",ZoneId.of("America/Chicago"),Locale.US).contains("T12:"))
  assertEquals("Time unavailable",dateLabel("bad"))
 }
 @Test fun filters(){
  assertTrue(visibilityMatches("Public",false,false));assertFalse(visibilityMatches("Public",true,false));assertFalse(visibilityMatches("Private",true,true));assertTrue(visibilityMatches("Archived",true,true));assertTrue(visibilityMatches("All",true,true))
 }
}
