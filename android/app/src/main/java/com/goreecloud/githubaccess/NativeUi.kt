package com.goreecloud.githubaccess

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// Original GC UI line glyphs, derived from gc-ui 605bfb2. MIT notice in docs/GC-UI-LICENSE.txt.
internal val destinations=listOf("Home","Repos","Activity","Inbox","Settings")
internal val destinationIcons=listOf(R.drawable.gc_home,R.drawable.gc_folder,R.drawable.gc_clock,R.drawable.gc_bell,R.drawable.gc_settings)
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
@Composable internal fun Glyph(id:Int,label:String?=null,tint:Color=MaterialTheme.colorScheme.onSurfaceVariant,modifier:Modifier=Modifier.size(24.dp)){
 Icon(painterResource(id),contentDescription=label,tint=tint,modifier=modifier)
}
@Composable internal fun GlyphTile(id:Int,modifier:Modifier=Modifier,selected:Boolean=false){
 Surface(modifier.size(40.dp),shape=RoundedCornerShape(12.dp),color=if(selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer){
  Box(contentAlignment=Alignment.Center){Glyph(id,tint=if(selected)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer)}
 }
}
@Composable internal fun Panel(modifier:Modifier=Modifier,tonal:Boolean=false,content:@Composable ColumnScope.()->Unit){
 Surface(modifier=modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),color=if(tonal)MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){
  Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
 }
}
@Composable internal fun SectionTitle(title:String,action:String?=null,onAction:()->Unit={}){
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
  Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
  if(action!=null)TextButton(onClick=onAction){Text(action)}
 }
}
@Composable internal fun Metric(label:String,value:Int?,icon:Int,modifier:Modifier,highlight:Boolean=false,onClick:(()->Unit)?=null){
 val c=MaterialTheme.colorScheme
 val body:@Composable ()->Unit={
  Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Glyph(icon,tint=if(highlight)c.onPrimaryContainer else c.primary,modifier=Modifier.size(22.dp))
   Text(value?.toString()?:"—",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
   Text(label,style=MaterialTheme.typography.labelMedium,color=if(highlight)c.onPrimaryContainer else c.onSurfaceVariant)
  }
 }
 val shape=RoundedCornerShape(18.dp)
 val bg=if(highlight)c.primaryContainer else c.surface
 if(onClick!=null)Surface(onClick=onClick,modifier=modifier,shape=shape,color=bg,contentColor=if(highlight)c.onPrimaryContainer else c.onSurface,border=BorderStroke(1.dp,c.outlineVariant)){body()}
 else Surface(modifier=modifier,shape=shape,color=bg,contentColor=if(highlight)c.onPrimaryContainer else c.onSurface,border=BorderStroke(1.dp,c.outlineVariant)){body()}
}
@Composable internal fun SettingsSection(content:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
 HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
}
@Composable internal fun CompactMetric(label:String,value:Int?,icon:Int,modifier:Modifier,onClick:(()->Unit)?=null){
 val c=MaterialTheme.colorScheme
 val content:@Composable ()->Unit={Column(Modifier.padding(vertical=10.dp,horizontal=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
   Glyph(icon,tint=c.primary,modifier=Modifier.size(18.dp))
   Text(value?.let{java.text.NumberFormat.getIntegerInstance().format(it)}?:"—",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
  }
  Text(label,style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant)
 }}
 if(onClick!=null)Surface(onClick=onClick,modifier=modifier,shape=RoundedCornerShape(16.dp),color=c.primaryContainer,content=content)
 else Surface(modifier=modifier,shape=RoundedCornerShape(16.dp),color=c.background,content=content)
}
@Composable internal fun RepositorySearchRow(repo:JSONObject,open:()->Unit){
 val c=MaterialTheme.colorScheme
 val description=repo.optString("description","").takeUnless{it=="null"}.orEmpty()
 val language=repo.optString("language","").takeUnless{it.isBlank()||it=="null"}.orEmpty()
 val visibility=(if(repo.optBoolean("private"))"Private" else "Public")+(if(repo.optBoolean("archived"))" · Archived" else "")
 Surface(onClick=open,modifier=Modifier.fillMaxWidth(),color=c.background,shape=RoundedCornerShape(14.dp)){
  Column{
   Row(Modifier.fillMaxWidth().heightIn(min=64.dp).padding(horizontal=4.dp,vertical=8.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(10.dp)){
    GlyphTile(if(repo.optBoolean("private"))R.drawable.gc_lock else R.drawable.gc_folder)
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
     Text(repo.optString("name"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
     Text(listOf(repo.optJSONObject("owner")?.optString("login").orEmpty(),visibility,language).filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant)
     if(description.isNotBlank())Text(description,style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
     if(repo.has("open_issues_count")&&!repo.isNull("open_issues_count"))Text("Open items "+repo.optInt("open_issues_count"),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant)
    }
    Glyph(R.drawable.gc_chevron_right,modifier=Modifier.padding(top=8.dp).size(20.dp))
   }
   HorizontalDivider(color=c.outlineVariant)
  }
 }
}
@Composable internal fun EventCard(event:JSONObject,open:(()->Unit)?=null){
 val type=event.optString("type")
 val payload=event.optJSONObject("payload")
 val title=eventTitle(type,payload?.optString("action").orEmpty(),payload?.optJSONObject("issue")?.optJSONObject("pull_request")!=null)
 val repo=event.optJSONObject("repo")?.optString("name").orEmpty()
 val detail=payload?.optJSONObject("pull_request")?.optString("title")?:payload?.optJSONObject("issue")?.optString("title")?:payload?.optString("ref","")?.removePrefix("refs/heads/").orEmpty()
 val icon=when(type){"PushEvent"->R.drawable.gc_sync;"PullRequestEvent","PullRequestReviewEvent"->R.drawable.gc_share;"IssuesEvent","IssueCommentEvent"->R.drawable.gc_info;"CreateEvent"->R.drawable.gc_plus;else->R.drawable.gc_clock}
 val content:@Composable ()->Unit={Row(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=8.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(12.dp)){
  GlyphTile(icon)
  Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
   Text(title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
   Text(repo,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
   if(detail.isNotBlank()&&detail!="null")Text(detail,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
   Text(dateLabel(event.optString("created_at")),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
  if(open!=null)Glyph(R.drawable.gc_chevron_right,modifier=Modifier.size(20.dp))
 }}
 if(open==null)Surface(shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.background,content=content)
 else Surface(onClick=open,shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.background,content=content)
 HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
}
@Composable internal fun StatusPanel(icon:Int,title:String,description:String,action:String?=null,onAction:()->Unit={}){
 Panel(tonal=true){
  GlyphTile(icon)
  Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
  Text(description,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
  if(action!=null)OutlinedButton(onClick=onAction){Text(action)}
 }
}
@Composable internal fun SettingSwitch(icon:Int,title:String,description:String,checked:Boolean,enabled:Boolean=true,onChange:(Boolean)->Unit){
 Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
  Glyph(icon,tint=MaterialTheme.colorScheme.primary)
  Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
   Text(title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
   Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
  Switch(checked=checked,onCheckedChange=onChange,enabled=enabled)
 }
}
@Composable internal fun FloatingTabs(selected:String,onSelect:(String)->Unit){
 NavigationBar(modifier=Modifier.navigationBarsPadding().padding(horizontal=12.dp,vertical=4.dp).heightIn(min=64.dp).clip(RoundedCornerShape(26.dp)),containerColor=MaterialTheme.colorScheme.surface,tonalElevation=3.dp,windowInsets=WindowInsets(0,0,0,0)){
  destinations.forEachIndexed{index,t->
   NavigationBarItem(selected=selected==t,onClick={if(selected!=t)onSelect(t)},icon={Glyph(destinationIcons[index],tint=if(selected==t)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)},label={Text(t,style=MaterialTheme.typography.labelSmall,maxLines=1)},colors=NavigationBarItemDefaults.colors(indicatorColor=MaterialTheme.colorScheme.primaryContainer,selectedTextColor=MaterialTheme.colorScheme.primary,unselectedTextColor=MaterialTheme.colorScheme.onSurfaceVariant))
  }
 }
}

@Composable internal fun RepositoryWorkspace(repo:JSONObject,details:RepoInspection?,failed:Boolean,admin:Boolean,busy:Boolean,close:()->Unit,browse:()->Unit,delete:()->Unit){
 var section by androidx.compose.runtime.remember{androidx.compose.runtime.mutableStateOf("Overview")}
 androidx.compose.ui.window.Dialog(onDismissRequest={if(!busy)close()},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
  Surface(Modifier.fillMaxSize().padding(horizontal=8.dp,vertical=8.dp),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.background){
   Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
     IconButton(onClick=close,enabled=!busy){Glyph(R.drawable.gc_arrow_left,"Back to repositories")}
     Column(Modifier.weight(1f)){
      Text(repo.optJSONObject("owner")?.optString("login").orEmpty(),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
      Text(repo.optString("name"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
     }
     GlyphTile(if(repo.optBoolean("private"))R.drawable.gc_lock else R.drawable.gc_folder)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     listOf("Overview","Branches","Commits","Actions").forEach{tab->FilterChip(selected=section==tab,onClick={section=tab},label={Text(tab)})}
    }
    if(details==null&&!failed)LinearProgressIndicator(Modifier.fillMaxWidth())
    val sectionScroll=rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(section){sectionScroll.scrollTo(0)}
    Column(Modifier.weight(1f).verticalScroll(sectionScroll),verticalArrangement=Arrangement.spacedBy(12.dp)){
     when(section){
      "Overview"->{
       Panel{
        Text(repo.optString("description","").takeUnless{it.isBlank()||it=="null"}?:"No description",style=MaterialTheme.typography.bodyLarge)
        Text(if(repo.optBoolean("archived"))"Archived repository" else if(repo.optBoolean("private"))"Private repository" else "Public repository",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Default branch: "+repo.optString("default_branch","Unknown"),style=MaterialTheme.typography.bodyMedium)
        Button(onClick=browse,enabled=!busy,modifier=Modifier.fillMaxWidth()){Glyph(R.drawable.gc_file,tint=MaterialTheme.colorScheme.onPrimary);Spacer(Modifier.width(8.dp));Text("Browse files")}
       }
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Metric("Stars",repo.optInt("stargazers_count"),R.drawable.gc_sparkle,Modifier.weight(1f));Metric("Forks",repo.optInt("forks_count"),R.drawable.gc_share,Modifier.weight(1f))}
       if(admin)Panel{
        Text("Danger zone",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        Text("Permanent deletion removes code and associated records. Identity and permissions are rechecked before deletion.",style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick=delete,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Delete repository",color=MaterialTheme.colorScheme.error)}
       }
      }
      "Branches"->DetailRecords("Branches · first 20",details?.branches,details==null&&!failed){b->Pair(b.optString("name"),if(b.optBoolean("protected"))"Protected branch" else "Branch")}
      "Commits"->DetailRecords("Commits · latest 10",details?.commits,details==null&&!failed){c->Pair(c.optJSONObject("commit")?.optString("message").orEmpty().lineSequence().firstOrNull().orEmpty(),c.optString("sha").take(7)+" · "+dateLabel(c.optJSONObject("commit")?.optJSONObject("author")?.optString("date").orEmpty()))}
      "Actions"->DetailRecords("Workflow runs · latest 10",details?.runs,details==null&&!failed){r->Pair(r.optString("name"),listOf(r.optString("status"),r.optString("conclusion").takeUnless{it=="null"||it.isBlank()}.orEmpty(),dateLabel(r.optString("created_at"))).filter{it.isNotBlank()}.joinToString(" · "))}
     }
    }
   }
  }
 }
}
@Composable private fun DetailRecords(title:String,records:List<JSONObject>?,loading:Boolean,format:(JSONObject)->Pair<String,String>){
 SectionTitle(title)
 when{
  loading->StatusPanel(R.drawable.gc_sync,"Loading","Retrieving repository data.")
  records==null->StatusPanel(R.drawable.gc_alert,"Unavailable","GitHub did not return this section. Check token permissions.")
  records.isEmpty()->StatusPanel(R.drawable.gc_info,"No results","No records were returned.")
  else->records.forEach{record->val (name,subtitle)=format(record);Panel{Text(name,style=MaterialTheme.typography.titleMedium,maxLines=3,overflow=TextOverflow.Ellipsis);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
 }
}
