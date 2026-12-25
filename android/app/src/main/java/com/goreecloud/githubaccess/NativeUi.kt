package com.goreecloud.githubaccess

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// Glyphs: original GC UI line glyphs, derived from gc-ui 605bfb2. MIT notice in docs/GC-UI-LICENSE.txt.
internal fun showRepositoryCreate(tab:String,connected:Boolean,manage:Boolean,busy:Boolean)=tab in listOf("Home","Repos")&&connected&&manage&&!busy
internal fun notificationAccessStatus(status:Int?):String=when(status){
 403,404->"Permission unavailable"
 401->"Authentication required"
 429->"Rate limited"
 else->"Could not load"
}
internal fun eventTitle(type:String,action:String="",pullRequestComment:Boolean=false):String=when(type){
 "PushEvent"->"Pushed commits"
 "PullRequestEvent"->when(action){"opened"->"Opened pull request";"closed"->"Closed pull request";"reopened"->"Reopened pull request";else->"Pull request updated"}
 "IssuesEvent"->when(action){"opened"->"Opened issue";"closed"->"Closed issue";"reopened"->"Reopened issue";else->"Issue updated"}
 "IssueCommentEvent"->if(pullRequestComment)"Commented on a pull request" else "Commented on an issue"
 "PullRequestReviewEvent"->"Reviewed pull request"
 "PullRequestReviewCommentEvent"->"Commented on pull request"
 "CreateEvent"->"Created branch, tag or repository"
 "DeleteEvent"->"Deleted branch or tag"
 "ReleaseEvent"->"Release updated"
 "ForkEvent"->"Forked repository"
 "WatchEvent"->"Starred repository"
 else->"Repository activity"
}
internal fun dateLabel(raw:String,zone:ZoneId=ZoneId.systemDefault(),locale:Locale=Locale.getDefault()):String=runCatching{
 DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM,FormatStyle.SHORT).withLocale(locale).withZone(zone).format(Instant.parse(raw))
}.getOrDefault("Time unavailable")
internal fun visibilityMatches(filter:String,privateRepo:Boolean,archived:Boolean)=when(filter){
 "Public"->!privateRepo&&!archived
 "Private"->privateRepo&&!archived
 "Archived"->archived
 else->true
}
