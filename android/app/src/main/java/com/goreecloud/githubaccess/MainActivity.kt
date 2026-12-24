package com.goreecloud.githubaccess

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import java.time.Instant
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val bg:Color @Composable get()=MaterialTheme.colorScheme.background
private val surface:Color @Composable get()=MaterialTheme.colorScheme.surface
private val border:Color @Composable get()=MaterialTheme.colorScheme.outlineVariant
private val accent:Color @Composable get()=MaterialTheme.colorScheme.primary
private val muted:Color @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  setCaptureProtection(window,true)
  val prefs=getSharedPreferences("appearance",MODE_PRIVATE)
  val privacy=getSharedPreferences("privacy",MODE_PRIVATE)
  setContent{
   var appearance by remember{mutableStateOf(normalizedAppearance(prefs.getString("mode",null)))}
   SideEffect{
    val bar=if(appearance=="dark")SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT,AndroidColor.BLACK)
    enableEdgeToEdge(statusBarStyle=bar,navigationBarStyle=bar)
   }
   MaterialTheme(colorScheme=appearanceScheme(appearance)){
    Dashboard(appearance,{mode->appearance=normalizedAppearance(mode);prefs.edit().putString("mode",appearance).apply()},privacy.getBoolean("protect_all_screens",false),{protect->privacy.edit().putBoolean("protect_all_screens",protect).apply()},{protect->setCaptureProtection(window,protect)})
   }
  }
 }
}

@Composable private fun Dashboard(appearance:String,changeAppearance:(String)->Unit,initialProtectAll:Boolean,saveProtectAll:(Boolean)->Unit,applyProtection:(Boolean)->Unit){
 var tab by rememberSaveable{mutableStateOf("Home")}
 val context=LocalContext.current
 val versionName=remember(context){runCatching{context.packageManager.getPackageInfo(context.packageName,0).versionName}.getOrNull().orEmpty()}
 val focusManager=LocalFocusManager.current
 val store=remember{SessionStore(context)}
 var token by remember{mutableStateOf("")}
 var restored by remember{mutableStateOf(false)}
 var protectAll by remember{mutableStateOf(initialProtectAll)}
 SideEffect{applyProtection(captureProtected(restored,token.isNotBlank(),protectAll))}
 var retry by remember{mutableIntStateOf(0)}
 var draft by remember{mutableStateOf("")}
 var query by remember{mutableStateOf("")}
 var searchRetry by remember{mutableIntStateOf(0)}
 var visibility by rememberSaveable{mutableStateOf("All")}
 var alphabetical by rememberSaveable{mutableStateOf(false)}
 var inboxStatus by remember{mutableStateOf("Not loaded")}
 var inboxBrowserError by remember{mutableStateOf(false)}
 var login by remember{mutableStateOf("")}
 var accountId by remember{mutableLongStateOf(0)}
 var avatarUrl by remember{mutableStateOf("")}
 var photoRefresh by remember{mutableIntStateOf(0)}
 var photoError by remember{mutableStateOf("")}
 var photoBusy by remember{mutableStateOf(false)}
 var pendingPickerAccount by remember{mutableLongStateOf(0)}
 val photoStore=remember{ProfilePhotoStore(context)}
 var photo by remember(accountId){mutableStateOf<Bitmap?>(null)}
 var customPhoto by remember(accountId){mutableStateOf(false)}
 var repos by remember{mutableStateOf<List<JSONObject>>(emptyList())}
 var events by remember{mutableStateOf<List<JSONObject>?>(null)}
 var inbox by remember{mutableStateOf<List<JSONObject>?>(null)}
 var issueCount by remember{mutableStateOf<Int?>(null)}
 var prCount by remember{mutableStateOf<Int?>(null)}
 var workflow by remember{mutableStateOf<WorkflowOverview?>(null)}
 var workflowLoading by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf("")}
 var creating by remember{mutableStateOf(false)}
 var selected by remember{mutableStateOf<JSONObject?>(null)}
 var manage by remember{mutableStateOf(true)}
 var codeOpen by remember{mutableStateOf(false)}
 val inspectedName=selected?.optString("full_name")
 var inspection by remember(inspectedName){mutableStateOf<RepoInspection?>(null)}
 var inspectionFailed by remember(inspectedName){mutableStateOf(false)}
 LaunchedEffect(inspectedName,token){
  if(inspectedName!=null && token.isNotBlank()){
   try{inspection=withContext(Dispatchers.IO){GitHubApi(token).inspect(inspectedName)}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){inspectionFailed=true}
  }
 }
 var name by remember{mutableStateOf("")}
 var description by remember{mutableStateOf("")}
 var privateRepo by remember{mutableStateOf(true)}
 var confirmation by remember{mutableStateOf("")}
 var deleting by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 LaunchedEffect(accountId,avatarUrl,photoRefresh){
  if(accountId<=0)return@LaunchedEffect
  val id=accountId
  photoError=""
  try{
   val local=withContext(Dispatchers.IO){photoStore.local(id)}
   customPhoto=local!=null
   photo=local?:withContext(Dispatchers.IO){photoStore.remote(id,avatarUrl)}
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){photoError="Profile photo unavailable. You can choose a local photo."}
 }
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){uri->
  val id=pendingPickerAccount;pendingPickerAccount=0
  if(uri!=null&&id>0&&id==accountId){
   scope.launch{
    photoBusy=true;photoError=""
    try{
     val image=withContext(Dispatchers.IO){photoStore.choose(id,uri)}
     if(accountId==id){photo=image;customPhoto=true;photoRefresh++}
    }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){photoError="Could not use that photo. Choose a JPEG, PNG or WebP under 8 MiB."}
    finally{photoBusy=false}
   }
  }
 }
 fun useGitHubPhoto(){
  val id=accountId;if(id<=0||photoBusy)return
  scope.launch{
   photoBusy=true;photoError=""
   try{withContext(Dispatchers.IO){photoStore.reset(id)};if(accountId==id){photo=null;customPhoto=false;photoRefresh++}}
   catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){photoError="Could not reset your photo. Try again."}
   finally{photoBusy=false}
  }
 }

 LaunchedEffect(Unit){
  try{token=withContext(Dispatchers.IO){store.load()}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error="Saved sign-in could not be restored. Connect again."}
  finally{restored=true}
 }
 LaunchedEffect(token,retry,restored){
  if(token.isBlank()||!restored)return@LaunchedEffect
  busy=true;error=""
  try{
   val a=GitHubApi(token)
   val u=withContext(Dispatchers.IO){a.user()}
   try{withContext(Dispatchers.IO){store.save(token)}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error="Connected, but encrypted sign-in could not be saved."}
   val r=withContext(Dispatchers.IO){a.repos()}
   login=u.getString("login");accountId=u.optLong("id");avatarUrl=u.optString("avatar_url");repos=r
   withContext(Dispatchers.IO){
    val e=runCatching{a.events(u.getString("login"))}.getOrNull()
    val n=runCatching{a.notifications()}
    val i=runCatching{a.count(u.getString("login"),"issue")}.getOrNull()
    val p=runCatching{a.count(u.getString("login"),"pr")}.getOrNull()
    listOf(e,n,i,p)
   }.let { @Suppress("UNCHECKED_CAST") val activity=it[0] as? List<JSONObject>; @Suppress("UNCHECKED_CAST") val notices=it[1] as Result<List<JSONObject>>;events=activity;inbox=notices.getOrNull();inboxStatus=if(notices.isSuccess)"Ready" else notificationAccessStatus((notices.exceptionOrNull() as? GitHubHttpException)?.status);issueCount=it[2] as? Int;prCount=it[3] as? Int }
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){
   if(e is GitHubHttpException && e.status==401){
    try{withContext(Dispatchers.IO){store.clear()};applyProtection(true);token="";query="";login="";accountId=0;avatarUrl="";photoError="";repos=emptyList();events=null;inbox=null;issueCount=null;prCount=null;error="GitHub sign-in expired or was revoked. Connect again."}catch(c:kotlinx.coroutines.CancellationException){throw c}catch(c:Exception){error="Sign-in rejected; saved session could not be cleared. Disconnect to retry."}
   }else error=e.message?:"Unable to connect. Retry without entering your token again."
  }finally{busy=false}
 }
 LaunchedEffect(token,login,repos){
  workflow=null;workflowLoading=false
  if(token.isBlank()||login.isBlank())return@LaunchedEffect
  workflowLoading=true
  try{
   val names=repos.filter{it.optJSONObject("owner")?.optString("login")==login}.map{it.optString("full_name")}
   val api=GitHubApi(token)
   val now=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
   workflow=loadWorkflowOverview(names){api.workflowCount(it,now)}
  }finally{workflowLoading=false}
 }
 fun disconnect(){if(busy)return;scope.launch{
  busy=true
  try{withContext(Dispatchers.IO){store.clear()};applyProtection(true);manage=true;codeOpen=false;token="";draft="";query="";login="";accountId=0;avatarUrl="";photoError="";repos=emptyList();events=null;inbox=null;issueCount=null;prCount=null;error="";selected=null;creating=false}
  catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error="Could not clear saved sign-in. Retry disconnect."}finally{busy=false}
 }}
 fun change(action:(GitHubApi)->Unit){if(!manage||busy)return;val a=GitHubApi(token,true);scope.launch{
  busy=true;error=""
  try{
   withContext(Dispatchers.IO){action(a)}
   creating=false;deleting=false;selected=null
   try{repos=withContext(Dispatchers.IO){a.repos()}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){repos=emptyList();login="";accountId=0;avatarUrl="";error="GitHub accepted the change, but refreshing failed. Disconnect and reconnect before further changes."}
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=(e.message?:"Request failed")+". Verify the current repository state before retrying."}finally{busy=false}
 }}
 fun newRepo(){if(!manage||busy)return;name="";description="";privateRepo=true;creating=true}
 val searchTerm=query.trim()
 val searchActive=login.isNotBlank()&&tab in listOf("Home","Repos")&&searchTerm.isNotEmpty()
 var searchResult by remember(token,login,searchTerm,searchRetry,searchActive){mutableStateOf<RepositorySearchResult?>(null)}
 var searchError by remember(token,login,searchTerm,searchRetry,searchActive){mutableStateOf<String?>(null)}
 LaunchedEffect(token,login,searchTerm,searchRetry,searchActive){
  if(!searchActive||token.isBlank())return@LaunchedEffect
  try{
   repositorySearchPath(login,searchTerm)
   delay(650)
   searchResult=withContext(Dispatchers.IO){GitHubApi(token).searchRepositories(login,searchTerm)}
  }catch(e:kotlinx.coroutines.CancellationException){throw e}
  catch(e:GitHubHttpException){searchError=repositorySearchError(e.status)}
  catch(e:IllegalArgumentException){searchError="Enter a repository name or description. Use letters, numbers, spaces, dots, hyphens or underscores."}
  catch(e:Exception){searchError="GitHub search is unavailable. Check your connection and try again."}
 }
 val showCreate=showRepositoryCreate(tab,login.isNotBlank(),manage,busy)&&!searchActive
 val filtered=repos.filter{visibilityMatches(visibility,it.optBoolean("private"),it.optBoolean("archived"))}.let{if(alphabetical)it.sortedBy{r->r.optString("name").lowercase()}else it}
 fun openRepo(r:JSONObject){confirmation="";deleting=false;codeOpen=false;selected=r}
 val listState=rememberLazyListState()
 LaunchedEffect(tab,searchActive){listState.scrollToItem(0)}
 Scaffold(containerColor=bg,
  topBar={
   Surface(color=bg){
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
     Column(Modifier.weight(1f)){
      Text("GoreeCloud / GitHub Access",style=MaterialTheme.typography.labelMedium,color=muted)
      Text(if(searchActive)"Search" else when(tab){"Home"->"Home";"Repos"->"Repositories";"Inbox"->"Inbox";else->tab},style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
     }
     if(showCreate)IconButton(onClick={newRepo()}){Glyph(R.drawable.gc_plus,"New repository",tint=accent)}
     if(token.isNotBlank())IconButton(onClick={if(searchActive)searchRetry++ else retry++},enabled=searchActive||!busy){Glyph(R.drawable.gc_sync,"Refresh")}
     ProfileAvatar(photo,login,Modifier.size(44.dp).clickable{tab="Settings"}.semantics{contentDescription="Profile settings"})
    }
   }
  },
  bottomBar={FloatingTabs(tab){focusManager.clearFocus();tab=it}}
 ){padding->
  LazyColumn(state=listState,modifier=Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(start=16.dp,end=16.dp,top=8.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   if(error.isNotBlank())item{StatusPanel(R.drawable.gc_alert,"Connection notice",error,if(token.isNotBlank()&&!busy)"Retry" else null){retry++}}
   if(!restored||busy)item{LinearProgressIndicator(modifier=Modifier.fillMaxWidth())}
   if(restored&&token.isBlank())item{Panel{
    GlyphTile(R.drawable.gc_lock)
    Text("Connect GitHub",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
    Text("Your sign-in is encrypted and saved on this device.",style=MaterialTheme.typography.bodyMedium,color=muted)
    OutlinedTextField(draft,{draft=it},label={Text("Personal access token")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth())
    Button(onClick={token=draft.trim();draft=""},enabled=draft.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Connect")}
   }}
   if(login.isNotBlank()&&tab in listOf("Home","Repos"))item(key="repository-search"){
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
     OutlinedTextField(value=query,onValueChange={query=it.take(100)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("Search GitHub")},placeholder={Text("Repository name or description")},keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={focusManager.clearFocus();if(searchActive)searchRetry++}),leadingIcon={IconButton(onClick={focusManager.clearFocus();if(searchActive)searchRetry++},enabled=searchActive){Glyph(R.drawable.gc_search,"Search GitHub")}},trailingIcon={if(query.isNotBlank())IconButton(onClick={query=""}){Glyph(R.drawable.gc_close,"Clear search")}},shape=RoundedCornerShape(24.dp),colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=surface,focusedContainerColor=surface,unfocusedBorderColor=border))
     Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
      Glyph(R.drawable.gc_lock,modifier=Modifier.size(16.dp),tint=muted)
      Text("Online · Your GitHub repositories",style=MaterialTheme.typography.labelMedium,color=muted)
     }
    }
   }
   if(searchActive){
    val result=searchResult
    val failure=searchError
    item(key="search-heading"){
     Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
      Text("Results",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
      when{
       failure!=null->Text("Search unavailable",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)
       result==null->{LinearProgressIndicator(Modifier.fillMaxWidth());Text("Searching GitHub…",style=MaterialTheme.typography.bodyMedium,color=muted)}
       else->Text(if(result.incomplete)"Showing ${result.items.size} of ${result.total} reported matches · results may be incomplete" else "${result.items.size} matching repositories",style=MaterialTheme.typography.bodyMedium,color=muted)
      }
     }
    }
    if(failure!=null)item{StatusPanel(R.drawable.gc_alert,"Could not search GitHub",failure,"Retry"){searchRetry++}}
    else if(result!=null){
     if(result.items.isEmpty())item{StatusPanel(R.drawable.gc_search,if(result.incomplete)"No complete result yet" else "No matching repositories","Try another name or description. GitHub permissions determine which repositories are visible.","Clear search"){query=""}}
     else items(result.items,key={it.optLong("id")}){r->RepositorySearchRow(r){focusManager.clearFocus();openRepo(r)}}
     if(result.incomplete)item{Text("Refine your search to see more specific matches. GitHub indexing and access restrictions apply.",color=muted,style=MaterialTheme.typography.bodySmall)}
    }
   }else when(tab){
    "Home"->{
     if(login.isNotBlank())item{Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
       Glyph(R.drawable.gc_user,modifier=Modifier.size(20.dp),tint=accent)
       Column(Modifier.weight(1f)){Text(login,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold);Text(if(manage)"Repository management enabled" else "Read-only mode",style=MaterialTheme.typography.labelMedium,color=muted)}
     }}
     item{SectionTitle("Workspace overview")}
     item{Column(Modifier.fillMaxWidth()){
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
       CompactMetric("Repositories",if(login.isBlank())null else repos.size,R.drawable.gc_folder,Modifier.weight(1f),onClick={tab="Repos"})
       CompactMetric("Open issues",issueCount,R.drawable.gc_info,Modifier.weight(1f))
      }
      HorizontalDivider(color=border)
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
       CompactMetric("Pull requests",prCount,R.drawable.gc_share,Modifier.weight(1f))
       CompactMetric("Workflow runs · 7d",workflow?.total,R.drawable.gc_sync,Modifier.weight(1f))
      }
      HorizontalDivider(color=border)
     }}
     item{Text("Issue and pull request totals cover owned repositories. "+if(workflowLoading)"Checking workflow runs…" else workflow?.coverage().orEmpty(),style=MaterialTheme.typography.bodySmall,color=muted)}
     item{SectionTitle("Recent repositories","View all"){tab="Repos"}}
     items(repos.take(5),key={it.optLong("id")}){r->RepositorySearchRow(r){openRepo(r)}}
     if(login.isNotBlank()&&repos.isEmpty())item{StatusPanel(R.drawable.gc_folder,"No repositories available","Refresh or check your GitHub repository permissions.")}
    }
    "Repos"->{
     item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("${filtered.size} repositories",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f));TextButton(onClick={alphabetical=!alphabetical}){Glyph(R.drawable.gc_list,modifier=Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(if(alphabetical)"Name" else "Updated")}}}
     item{Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
      listOf("All","Public","Private","Archived").forEach{f->FilterChip(selected=visibility==f,onClick={visibility=f},label={Text(f)})}
     }}
     items(filtered,key={it.optLong("id")}){r->RepositorySearchRow(r){openRepo(r)}}
     if(login.isNotBlank()&&filtered.isEmpty())item{StatusPanel(R.drawable.gc_search,"No repositories match","Change the filter or search.", "Clear filters"){visibility="All";query=""}}
    }
    "Activity"->{
     item{Text("Recent GitHub activity",style=MaterialTheme.typography.bodyMedium,color=muted)}
     val activity=events
     if(activity==null)item{StatusPanel(R.drawable.gc_clock,if(busy)"Loading activity" else "Activity unavailable","Refresh to check for recent events.",if(token.isNotBlank()&&!busy)"Refresh" else null){retry++}}
     else if(activity.isEmpty())item{StatusPanel(R.drawable.gc_clock,"You're all caught up","No recent events were returned.")}
     else items(activity.sortedByDescending{it.optString("created_at")}){e->
      val r=repos.find{it.optString("full_name")==e.optJSONObject("repo")?.optString("name")}
      EventCard(e,if(r!=null)({openRepo(r)})else null)
     }
    }
    "Inbox"->{
     item{Text("GitHub notifications",style=MaterialTheme.typography.bodyMedium,color=muted)}
     val notifications=inbox
     if(notifications==null)item{
      Column(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
       GlyphTile(R.drawable.gc_bell)
       Text(when{
        busy->"Loading inbox"
        login.isBlank()->"Connect your account"
        inboxStatus=="Permission unavailable"->"GitHub Inbox unavailable"
        inboxStatus=="Authentication required"->"Notification authentication required"
        inboxStatus=="Rate limited"->"GitHub rate limit reached"
        else->"Could not load inbox"
       },style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
       Text(when(inboxStatus){
        "Permission unavailable"->"GitHub's notifications API requires a compatible classic personal access token. Fine-grained tokens are not supported. Your repository access is unchanged."
        "Authentication required"->"GitHub rejected this notification request. Your repository connection may still work."
        "Rate limited"->"GitHub is limiting requests. Try again later."
        else->if(busy)"Retrieving notifications from GitHub." else "No notifications could be retrieved."
       },style=MaterialTheme.typography.bodyMedium,color=muted)
       if(login.isNotBlank()&&!busy){
        Button(onClick={
         inboxBrowserError=false
         try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/notifications")).addCategory(Intent.CATEGORY_BROWSABLE))}
         catch(e:android.content.ActivityNotFoundException){inboxBrowserError=true}
         catch(e:SecurityException){inboxBrowserError=true}
        },modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp)){Text("Open GitHub notifications")}
        Text("Opens your browser. No app token is shared.",style=MaterialTheme.typography.bodySmall,color=muted)
        if(inboxBrowserError)Text("No compatible browser could be opened.",color=MaterialTheme.colorScheme.error)
        OutlinedButton(onClick={retry++},shape=RoundedCornerShape(24.dp)){Text("Retry connection")}
        HorizontalDivider(color=border)
        TextButton(onClick={tab="Activity"}){Text("View repository activity instead")}
        Text("Activity is separate from your notification inbox.",style=MaterialTheme.typography.bodySmall,color=muted)
       }
      }
     }
     else if(notifications.isEmpty())item{StatusPanel(R.drawable.gc_check,"You're all caught up","No notifications were returned by GitHub.")}
     else items(notifications){n->Panel{Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){GlyphTile(R.drawable.gc_bell,selected=n.optBoolean("unread"));Column(Modifier.weight(1f)){Text(n.optJSONObject("subject")?.optString("title").orEmpty(),style=MaterialTheme.typography.titleMedium);Text(n.optJSONObject("repository")?.optString("full_name").orEmpty(),style=MaterialTheme.typography.bodySmall,color=muted);Text(if(n.optBoolean("unread"))"Unread" else "Read",style=MaterialTheme.typography.labelSmall,color=muted)}}}}
    }
    "Settings"->{
     item{SettingsSection{
      Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){ProfileAvatar(photo,login,Modifier.size(64.dp));Column(Modifier.weight(1f)){Text(login.ifBlank{"Not connected"},style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold);Text(if(customPhoto)"Local profile photo" else "GitHub account",style=MaterialTheme.typography.bodySmall,color=muted)}}
      if(accountId>0){
       OutlinedButton(enabled=!photoBusy,onClick={pendingPickerAccount=accountId;picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp)){Glyph(R.drawable.gc_edit,modifier=Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text("Change profile photo")}
       TextButton(enabled=!photoBusy,onClick={useGitHubPhoto()}){Text(if(customPhoto)"Use GitHub picture" else "Refresh GitHub picture")}
       if(photoError.isNotBlank())Text(photoError,color=MaterialTheme.colorScheme.error)
       Text("Custom pictures stay on this device.",style=MaterialTheme.typography.bodySmall,color=muted)
      }
     }}
     item{SectionTitle("Appearance");SettingsSection{
      Text("Theme",style=MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
       FilterChip(selected=appearance=="light",onClick={changeAppearance("light")},label={Text("Light")},leadingIcon={Glyph(R.drawable.gc_sun,modifier=Modifier.size(18.dp))})
       FilterChip(selected=appearance=="dark",onClick={changeAppearance("dark")},label={Text("Dark")},leadingIcon={Glyph(R.drawable.gc_moon,modifier=Modifier.size(18.dp))})
      }
      Text("Light is the default. Your choice is saved.",style=MaterialTheme.typography.bodySmall,color=muted)
     }}
     item{SectionTitle("Privacy & security");SettingsSection{
      SettingSwitch(R.drawable.gc_shield,"Block screenshots","Protect connected screens. Token entry is always protected.",protectAll){value->if(value)applyProtection(true);protectAll=value;saveProtectAll(value)}
      HorizontalDivider(color=border)
      Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){Glyph(R.drawable.gc_lock);Column{Text("Encrypted sign-in",style=MaterialTheme.typography.titleSmall);Text("Your token stays encrypted on this device.",style=MaterialTheme.typography.bodySmall,color=muted)}}
     }}
     item{SectionTitle("Repository access");SettingsSection{
      SettingSwitch(R.drawable.gc_folder,"Repository management",if(manage)"Enabled. GitHub permissions still apply." else "Read-only mode.",manage,login.isNotBlank()&&!busy){manage=it}
     }}
     item{SectionTitle("Account");SettingsSection{
      Text("GitHub Access · "+versionName.ifBlank{"Version unavailable"},style=MaterialTheme.typography.bodySmall,color=muted)
      if(token.isNotBlank())OutlinedButton(enabled=!busy,onClick={disconnect()},modifier=Modifier.fillMaxWidth()){Text("Disconnect")}
     }}
    }
   }
  }
 }
 if(creating)AlertDialog(onDismissRequest={if(!busy)creating=false},title={Text("Create repository")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(name,{name=it},label={Text("Name")},singleLine=true);OutlinedTextField(description,{description=it},label={Text("Description")});Row(verticalAlignment=Alignment.CenterVertically){Checkbox(privateRepo,{privateRepo=it});Text("Private repository")};if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)}},confirmButton={Button(onClick={change{it.create(name,description,privateRepo)}},enabled=!busy&&name.matches(Regex("[A-Za-z0-9_.-]+"))){Text("Create")}},dismissButton={TextButton(onClick={creating=false},enabled=!busy){Text("Cancel")}})
 selected?.let{r->val full=r.optString("full_name");val admin=manage&&r.optJSONObject("permissions")?.optBoolean("admin")==true
  if(deleting)AlertDialog(onDismissRequest={if(!busy)deleting=false},title={Text("Delete repository?")},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){Text("This permanently removes "+full+". Type the full repository name to confirm.");OutlinedTextField(confirmation,{confirmation=it},label={Text(full)},singleLine=true);if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)}},confirmButton={TextButton(enabled=!busy&&confirmation==full,onClick={change{it.remove(full,confirmation,r.optLong("id"))}}){Text("Delete permanently",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(enabled=!busy,onClick={deleting=false}){Text("Cancel")}})
  else if(codeOpen)CodeExplorer(token,r.optString("full_name"),r.optString("default_branch")){codeOpen=false}
  else RepositoryWorkspace(r,inspection,inspectionFailed,admin,busy,close={selected=null},browse={codeOpen=true},delete={confirmation="";deleting=true})

 }
}
@Composable private fun ProfileAvatar(photo:Bitmap?,login:String,modifier:Modifier){
 Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer,modifier=modifier){
  Box(contentAlignment=Alignment.Center){
   if(photo!=null)Image(photo.asImageBitmap(),contentDescription=null,modifier=Modifier.fillMaxSize().clip(CircleShape),contentScale=ContentScale.Crop)
   else Text(login.take(1).uppercase().ifEmpty{"G"},color=MaterialTheme.colorScheme.onPrimaryContainer,fontWeight=FontWeight.SemiBold)
  }
 }
}
