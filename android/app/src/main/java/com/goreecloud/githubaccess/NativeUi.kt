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
internal fun eventTitle(type:String,action:String=""):String=when(type){
 "PushEvent"->"Pushed commits"
 "PullRequestEvent"->when(action){"opened"->"Opened pull request";"closed"->"Closed pull request";"reopened"->"Reopened pull request";else->"Pull request updated"}
 "IssuesEvent"->when(action){"opened"->"Opened issue";"closed"->"Closed issue";"reopened"->"Reopened issue";else->"Issue updated"}
 "IssueCommentEvent"->"Commented on an issue"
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
@Composable internal fun RepositorySearchRow(repo:JSONObject,open:()->Unit){
 val c=MaterialTheme.colorScheme
 val description=repo.optString("description","").takeUnless{it=="null"}.orEmpty()
 Surface(onClick=open,modifier=Modifier.fillMaxWidth(),color=c.surface,shape=RoundedCornerShape(14.dp)){
  Column{
   Row(Modifier.fillMaxWidth().heightIn(min=64.dp).padding(horizontal=10.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    GlyphTile(if(repo.optBoolean("private"))R.drawable.gc_lock else R.drawable.gc_folder,selected=true)
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
     Text(repo.optString("name"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
     Text(repo.optJSONObject("owner")?.optString("login").orEmpty()+" · "+(if(repo.optBoolean("private"))"Private" else "Public")+(if(repo.optBoolean("archived"))" · Archived" else ""),style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant)
     if(description.isNotBlank())Text(description,style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
    Glyph(R.drawable.gc_chevron_right,modifier=Modifier.size(20.dp))
   }
   HorizontalDivider(color=c.outlineVariant)
  }
 }
}
@Composable internal fun RepositoryCard(repo:JSONObject,open:()->Unit){
 val c=MaterialTheme.colorScheme
 Surface(onClick=open,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),color=c.surface,border=BorderStroke(1.dp,c.outlineVariant)){
  Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    GlyphTile(if(repo.optBoolean("private"))R.drawable.gc_lock else R.drawable.gc_folder)
    Column(Modifier.weight(1f)){
     Text(repo.optString("name"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text(repo.optJSONObject("owner")?.optString("login").orEmpty(),style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
    }
    Glyph(R.drawable.gc_chevron_right,modifier=Modifier.size(20.dp))
   }
   val desc=repo.optString("description","").takeUnless{it=="null"}.orEmpty()
   if(desc.isNotBlank())Text(desc,style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
    Surface(shape=RoundedCornerShape(8.dp),color=c.surfaceVariant){Text(if(repo.optBoolean("archived"))"Archived" else if(repo.optBoolean("private"))"Private" else "Public",Modifier.padding(horizontal=8.dp,vertical=4.dp),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant)}
    Text(repo.optString("language","").takeUnless{it=="null"||it.isBlank()}?:"Unspecified",style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
    Text("Open items "+repo.optInt("open_issues_count"),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant)
   }
  }
 }
}
@Composable internal fun EventCard(event:JSONObject,open:(()->Unit)?=null){
 val type=event.optString("type")
 val payload=event.optJSONObject("payload")
 val title=eventTitle(type,payload?.optString("action").orEmpty())
 val repo=event.optJSONObject("repo")?.optString("name").orEmpty()
 val detail=payload?.optJSONObject("pull_request")?.optString("title")?:payload?.optJSONObject("issue")?.optString("title")?:payload?.optString("ref","")?.removePrefix("refs/heads/").orEmpty()
 val icon=when(type){"PushEvent"->R.drawable.gc_sync;"PullRequestEvent","PullRequestReviewEvent"->R.drawable.gc_share;"IssuesEvent","IssueCommentEvent"->R.drawable.gc_info;"CreateEvent"->R.drawable.gc_plus;else->R.drawable.gc_clock}
 val content:@Composable ()->Unit={Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(12.dp)){
  GlyphTile(icon)
  Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
   Text(title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
   Text(repo,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
   if(detail.isNotBlank()&&detail!="null")Text(detail,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
   Text(dateLabel(event.optString("created_at")),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
  if(open!=null)Glyph(R.drawable.gc_chevron_right,modifier=Modifier.size(20.dp))
 }}
 if(open==null)Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface,content=content)
 else Surface(onClick=open,shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface,content=content)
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
 NavigationBar(modifier=Modifier.navigationBarsPadding().padding(horizontal=12.dp,vertical=8.dp).heightIn(min=64.dp).clip(RoundedCornerShape(26.dp)),containerColor=MaterialTheme.colorScheme.surface,tonalElevation=3.dp,windowInsets=WindowInsets(0,0,0,0)){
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
