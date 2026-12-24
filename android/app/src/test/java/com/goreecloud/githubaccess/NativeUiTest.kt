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
 @Test fun onlineSearchIsScopedAndEncoded(){
  val path=repositorySearchPath("GoreeCloud"," GoreeCloud/github-access ")
  val query=java.net.URLDecoder.decode(path.substringAfter("q=").substringBefore("&"),"UTF-8")
  assertEquals("user:GoreeCloud in:name,description fork:true "+'"'+"github-access"+'"',query)
  assertTrue(path.endsWith("&per_page=100"))
  assertTrue(repositorySearchPath("GoreeCloud","native android").contains("native%20android"))
  for(term in listOf("user:other","other/repo","foo & bar","", "x".repeat(101))){
   assertThrows(IllegalArgumentException::class.java){repositorySearchPath("GoreeCloud",term)}
  }
  assertThrows(IllegalArgumentException::class.java){repositorySearchPath("bad/login","test")}
 }
 @Test fun onlineSearchErrorsAreActionable(){
  assertTrue(repositorySearchError(401).contains("sign-in"))
  assertTrue(repositorySearchError(429).contains("rate"))
  assertTrue(repositorySearchError(422).contains("permissions"))
 }
 @Test fun notificationFailureClassification(){
  assertEquals("Permission unavailable",notificationAccessStatus(403))
  assertEquals("Permission unavailable",notificationAccessStatus(404))
  assertEquals("Authentication required",notificationAccessStatus(401))
  assertEquals("Rate limited",notificationAccessStatus(429))
  assertEquals("Could not load",notificationAccessStatus(null))
  assertEquals("Could not load",notificationAccessStatus(500))
 }
 @Test fun pullRequestCommentsHaveAccurateLabels(){
  assertEquals("Commented on a pull request",eventTitle("IssueCommentEvent","created",true))
  assertEquals("Commented on an issue",eventTitle("IssueCommentEvent","created",false))
 }
 @Test fun filters(){
  assertTrue(visibilityMatches("Public",false,false));assertFalse(visibilityMatches("Public",true,false));assertFalse(visibilityMatches("Private",true,true));assertTrue(visibilityMatches("Archived",true,true));assertTrue(visibilityMatches("All",true,true))
 }
}
