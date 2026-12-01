package com.goreecloud.githubaccess

import android.os.Bundle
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
 val store=remember{SessionStore(context)}
 var token by remember{mutableStateOf("")}
 var restored by remember{mutableStateOf(false)}
 var protectAll by remember{mutableStateOf(initialProtectAll)}
 SideEffect{applyProtection(captureProtected(restored,token.isNotBlank(),protectAll))}
 var retry by remember{mutableIntStateOf(0)}
 var draft by remember{mutableStateOf("")}
 var query by remember{mutableStateOf("")}
 var visibility by rememberSaveable{mutableStateOf("All")}
 var alphabetical by rememberSaveable{mutableStateOf(false)}
 var inboxStatus by remember{mutableStateOf("Not loaded")}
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
   }.let { @Suppress("UNCHECKED_CAST") val activity=it[0] as? List<JSONObject>; @Suppress("UNCHECKED_CAST") val notices=it[1] as Result<List<JSONObject>>;events=activity;inbox=notices.getOrNull();inboxStatus=if(notices.isSuccess)"Ready" else when((notices.exceptionOrNull() as? GitHubHttpException)?.status){403,404->"Permission unavailable";401->"Authentication required";else->"Could not load"};issueCount=it[2] as? Int;prCount=it[3] as? Int }
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){
   if(e is GitHubHttpException && e.status==401){
    try{withContext(Dispatchers.IO){store.clear()};applyProtection(true);token="";login="";accountId=0;avatarUrl="";photoError="";repos=emptyList();events=null;inbox=null;issueCount=null;prCount=null;error="GitHub sign-in expired or was revoked. Connect again."}catch(c:kotlinx.coroutines.CancellationException){throw c}catch(c:Exception){error="Sign-in rejected; saved session could not be cleared. Disconnect to retry."}
   }else error=e.message?:"Unable to connect. Retry without entering your token again."
  }finally{busy=false}
 }
 fun disconnect(){if(busy)return;scope.launch{
  busy=true
  try{withContext(Dispatchers.IO){store.clear()};applyProtection(true);manage=true;codeOpen=false;token="";draft="";login="";accountId=0;avatarUrl="";photoError="";repos=emptyList();events=null;inbox=null;issueCount=null;prCount=null;error="";selected=null;creating=false}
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
 val matched=repos.filter{it.optString("full_name").contains(query,true)||it.optString("description").contains(query,true)}
 val filtered=matched.filter{visibilityMatches(visibility,it.optBoolean("private"),it.optBoolean("archived"))}.let{if(alphabetical)it.sortedBy{r->r.optString("name").lowercase()}else it}
 fun openRepo(r:JSONObject){confirmation="";deleting=false;codeOpen=false;selected=r}
 val listState=rememberLazyListState()
 LaunchedEffect(tab){listState.scrollToItem(0)}
 Scaffold(containerColor=bg,
  topBar={
   Surface(color=bg){
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
     Column(Modifier.weight(1f)){
      Text("GoreeCloud / GitHub Access",style=MaterialTheme.typography.labelMedium,color=muted)
      Text(when(tab){"Home"->"Home";"Repos"->"Repositories";"Inbox"->"Inbox";else->tab},style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
     }
     if(token.isNotBlank())IconButton(onClick={retry++},enabled=!busy){Glyph(R.drawable.gc_sync,"Refresh")}
     ProfileAvatar(photo,login,Modifier.size(44.dp).clickable{tab="Settings"}.semantics{contentDescription="Profile settings"})
    }
   }
  },
  bottomBar={FloatingTabs(tab){tab=it}},
  floatingActionButton={
   if(showRepositoryCreate(tab,login.isNotBlank(),manage,busy))ExtendedFloatingActionButton(onClick={newRepo()},icon={Glyph(R.drawable.gc_plus,tint=MaterialTheme.colorScheme.onPrimary)},text={Text("New repo")},containerColor=accent,contentColor=MaterialTheme.colorScheme.onPrimary)
  }
 ){padding->
  LazyColumn(state=listState,modifier=Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(start=16.dp,end=16.dp,top=8.dp,bottom=if(showRepositoryCreate(tab,login.isNotBlank(),manage,busy))88.dp else 20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   if(error.isNotBlank())item{StatusPanel(R.drawable.gc_alert,"Connection notice",error,if(token.isNotBlank()&&!busy)"Retry" else null){retry++}}
   if(!restored||busy)item{LinearProgressIndicator(modifier=Modifier.fillMaxWidth())}
   if(restored&&token.isBlank())item{Panel{
    GlyphTile(R.drawable.gc_lock)
    Text("Connect GitHub",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
    Text("Your sign-in is encrypted and saved on this device.",style=MaterialTheme.typography.bodyMedium,color=muted)
    OutlinedTextField(draft,{draft=it},label={Text("Personal access token")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth())
    Button(onClick={token=draft.trim();draft=""},enabled=draft.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Connect")}
   }}
   if(tab in listOf("Home","Repos"))item{
    OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,placeholder={Text("Find a repository")},leadingIcon={Glyph(R.drawable.gc_search)},trailingIcon={if(query.isNotBlank())IconButton(onClick={query=""}){Glyph(R.drawable.gc_close,"Clear search")}},shape=RoundedCornerShape(18.dp),colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=surface,focusedContainerColor=surface,unfocusedBorderColor=border))
   }
   when(tab){
    "Home"->{
     if(login.isNotBlank())item{Panel(tonal=true){
      Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
       ProfileAvatar(photo,login,Modifier.size(48.dp))
       Column(Modifier.weight(1f)){Text(login,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold);Text(if(manage)"Repository management enabled" else "Read-only mode",style=MaterialTheme.typography.bodySmall,color=muted)}
      }
     }}
     item{SectionTitle("Workspace overview")}
     item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Metric("Repositories",if(login.isBlank())null else repos.size,R.drawable.gc_folder,Modifier.weight(1f),highlight=true,onClick={tab="Repos"});Metric("Open issues",issueCount,R.drawable.gc_info,Modifier.weight(1f))}}
     item{Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Metric("Pull requests",prCount,R.drawable.gc_share,Modifier.weight(1f));Metric("Workflow runs",null,R.drawable.gc_sync,Modifier.weight(1f))}}
     item{Text("Issue and pull request totals cover owned repositories. Workflow totals are not available yet.",style=MaterialTheme.typography.bodySmall,color=muted)}
     item{SectionTitle("Recent repositories","View all"){tab="Repos"}}
     items(matched.take(5),key={it.optLong("id")}){r->RepositoryCard(r){openRepo(r)}}
     if(login.isNotBlank()&&matched.isEmpty())item{StatusPanel(R.drawable.gc_folder,"No matching repositories","Try another search or create a repository.")}
    }
    "Repos"->{
     item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("${filtered.size} repositories",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f));TextButton(onClick={alphabetical=!alphabetical}){Glyph(R.drawable.gc_list,modifier=Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(if(alphabetical)"Name" else "Updated")}}}
     item{Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
      listOf("All","Public","Private","Archived").forEach{f->FilterChip(selected=visibility==f,onClick={visibility=f},label={Text(f)})}
     }}
     items(filtered,key={it.optLong("id")}){r->RepositoryCard(r){openRepo(r)}}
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
     if(notifications==null)item{StatusPanel(R.drawable.gc_bell,if(busy)"Loading inbox" else if(inboxStatus=="Permission unavailable")"Notification access unavailable" else if(login.isBlank())"Connect your account" else "Could not load inbox",if(inboxStatus=="Permission unavailable")"Your GitHub credential may not support the notifications API. Repository access is unaffected." else "No notifications could be retrieved. Refresh to try again.",if(token.isNotBlank()&&!busy)"Retry" else null){retry++}}
     else if(notifications.isEmpty())item{StatusPanel(R.drawable.gc_check,"You're all caught up","No notifications were returned by GitHub.")}
     else items(notifications){n->Panel{Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){GlyphTile(R.drawable.gc_bell,selected=n.optBoolean("unread"));Column(Modifier.weight(1f)){Text(n.optJSONObject("subject")?.optString("title").orEmpty(),style=MaterialTheme.typography.titleMedium);Text(n.optJSONObject("repository")?.optString("full_name").orEmpty(),style=MaterialTheme.typography.bodySmall,color=muted);Text(if(n.optBoolean("unread"))"Unread" else "Read",style=MaterialTheme.typography.labelSmall,color=muted)}}}}
    }
    "Settings"->{
     item{Panel{
      Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){ProfileAvatar(photo,login,Modifier.size(64.dp));Column(Modifier.weight(1f)){Text(login.ifBlank{"Not connected"},style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold);Text(if(customPhoto)"Local profile photo" else "GitHub account",style=MaterialTheme.typography.bodySmall,color=muted)}}
      if(accountId>0){
       OutlinedButton(enabled=!photoBusy,onClick={pendingPickerAccount=accountId;picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},modifier=Modifier.fillMaxWidth()){Glyph(R.drawable.gc_edit,modifier=Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text("Change profile photo")}
       TextButton(enabled=!photoBusy,onClick={useGitHubPhoto()}){Text(if(customPhoto)"Use GitHub picture" else "Refresh GitHub picture")}
       if(photoError.isNotBlank())Text(photoError,color=MaterialTheme.colorScheme.error)
       Text("Custom pictures stay on this device.",style=MaterialTheme.typography.bodySmall,color=muted)
      }
     }}
     item{SectionTitle("Appearance");Panel{
      Text("Theme",style=MaterialTheme.typography.titleMedium)
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
       FilterChip(selected=appearance=="light",onClick={changeAppearance("light")},label={Text("Light")},leadingIcon={Glyph(R.drawable.gc_sun,modifier=Modifier.size(18.dp))})
       FilterChip(selected=appearance=="dark",onClick={changeAppearance("dark")},label={Text("Dark")},leadingIcon={Glyph(R.drawable.gc_moon,modifier=Modifier.size(18.dp))})
      }
      Text("Light is the default. Your choice is saved.",style=MaterialTheme.typography.bodySmall,color=muted)
     }}
     item{SectionTitle("Privacy & security");Panel{
      SettingSwitch(R.drawable.gc_shield,"Block screenshots","Protect connected screens. Token entry is always protected.",protectAll){value->if(value)applyProtection(true);protectAll=value;saveProtectAll(value)}
      HorizontalDivider(color=border)
      Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){Glyph(R.drawable.gc_lock);Column{Text("Encrypted sign-in",style=MaterialTheme.typography.titleSmall);Text("Your token stays encrypted on this device.",style=MaterialTheme.typography.bodySmall,color=muted)}}
     }}
     item{SectionTitle("Repository access");Panel{
      SettingSwitch(R.drawable.gc_folder,"Repository management",if(manage)"Enabled. GitHub permissions still apply." else "Read-only mode.",manage,login.isNotBlank()&&!busy){manage=it}
     }}
     item{SectionTitle("Account");Panel{
      Text("GitHub Access · 0.1.8-dev",style=MaterialTheme.typography.bodySmall,color=muted)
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
  else AlertDialog(onDismissRequest={if(!busy)selected=null},title={Text(full)},text={
   Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(r.optString("description","No description"),color=muted)
    Button(onClick={codeOpen=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Glyph(R.drawable.gc_file,tint=MaterialTheme.colorScheme.onPrimary);Spacer(Modifier.width(8.dp));Text("Browse files")}
    Text("Default branch: "+r.optString("default_branch","Unknown"),fontWeight=FontWeight.Medium)
    Text("Stars "+r.optInt("stargazers_count")+" · Forks "+r.optInt("forks_count"),color=muted)
    val details=inspection
    if(details==null && !inspectionFailed){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Loading repository details…",color=muted)}
    else{
     InspectionSection("Branches · first 20",details?.branches){b->b.optString("name")+if(b.optBoolean("protected"))" · Protected" else ""}
     InspectionSection("Recent commits · latest 10",details?.commits){c->c.optString("sha").take(7)+" · "+c.optJSONObject("commit")?.optString("message").orEmpty().lineSequence().firstOrNull().orEmpty()}
     InspectionSection("Workflow runs · latest 10",details?.runs){run->run.optString("name")+" · "+run.optString("status")+" · "+run.optString("conclusion","Pending")}
    }
    if(admin){
     Text("Danger zone",color=MaterialTheme.colorScheme.error)
     Text("Permanent deletion can destroy code and associated records. Archive instead if possible. Identity and permissions are rechecked, but deletion is not atomic.")
     OutlinedButton(onClick={confirmation="";deleting=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Delete repository",color=MaterialTheme.colorScheme.error)}
     if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
   }
  },confirmButton={TextButton(enabled=!busy,onClick={selected=null}){Text("Done")}})
 }
}
@Composable private fun InspectionSection(label:String,items:List<JSONObject>?,format:(JSONObject)->String){
 Text(label,fontWeight=FontWeight.SemiBold)
 if(items==null)Text("Unavailable or insufficient permissions.",color=muted,fontSize=12.sp)
 else if(items.isEmpty())Text("No results returned.",color=muted,fontSize=12.sp)
 else items.forEach{item->Text(format(item),fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(vertical=4.dp));HorizontalDivider(color=border)}
}

@Composable private fun ProfileAvatar(photo:Bitmap?,login:String,modifier:Modifier){
 Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer,modifier=modifier){
  Box(contentAlignment=Alignment.Center){
   if(photo!=null)Image(photo.asImageBitmap(),contentDescription=null,modifier=Modifier.fillMaxSize().clip(CircleShape),contentScale=ContentScale.Crop)
   else Text(login.take(1).uppercase().ifEmpty{"G"},color=MaterialTheme.colorScheme.onPrimaryContainer,fontWeight=FontWeight.SemiBold)
  }
 }
}
