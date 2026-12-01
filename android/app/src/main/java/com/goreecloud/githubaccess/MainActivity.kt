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
 var tab by remember{mutableStateOf("Home")}
 val context=LocalContext.current
 val store=remember{SessionStore(context)}
 var token by remember{mutableStateOf("")}
 var restored by remember{mutableStateOf(false)}
 var protectAll by remember{mutableStateOf(initialProtectAll)}
 SideEffect{applyProtection(captureProtected(restored,token.isNotBlank(),protectAll))}
 var retry by remember{mutableIntStateOf(0)}
 var draft by remember{mutableStateOf("")}
 var query by remember{mutableStateOf("")}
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
 val tabs=listOf("Home","Repos","Activity","Inbox","Settings")
 val symbols=listOf("⌂","▤","〰","▣","⚙")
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
    val n=runCatching{a.notifications()}.getOrNull()
    val i=runCatching{a.count(u.getString("login"),"issue")}.getOrNull()
    val p=runCatching{a.count(u.getString("login"),"pr")}.getOrNull()
    listOf(e,n,i,p)
   }.let { @Suppress("UNCHECKED_CAST") val activity=it[0] as? List<JSONObject>; @Suppress("UNCHECKED_CAST") val notices=it[1] as? List<JSONObject>;events=activity;inbox=notices;issueCount=it[2] as? Int;prCount=it[3] as? Int }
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
   creating=false;selected=null
   try{repos=withContext(Dispatchers.IO){a.repos()}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){repos=emptyList();login="";accountId=0;avatarUrl="";error="GitHub accepted the change, but refreshing failed. Disconnect and reconnect before further changes."}
  }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=(e.message?:"Request failed")+". Verify the current repository state before retrying."}finally{busy=false}
 }}
 fun newRepo(){if(!manage||busy)return;name="";description="";privateRepo=true;creating=true}
 val filtered=repos.filter{it.optString("full_name").contains(query,true)||it.optString("description").contains(query,true)}
 Scaffold(containerColor=bg,bottomBar={
  NavigationBar(containerColor=bg){tabs.forEachIndexed{index,t->NavigationBarItem(selected=tab==t,onClick={tab=t},icon={Text(symbols[index],fontSize=21.sp)},label={Text(t,fontSize=10.sp)},colors=NavigationBarItemDefaults.colors(indicatorColor=MaterialTheme.colorScheme.primaryContainer,selectedIconColor=MaterialTheme.colorScheme.onPrimaryContainer,selectedTextColor=accent,unselectedIconColor=muted,unselectedTextColor=muted))}}
 },floatingActionButton={if(login.isNotBlank()&&manage&&!busy)FloatingActionButton(onClick={newRepo()},containerColor=accent,contentColor=MaterialTheme.colorScheme.onPrimary,shape=RoundedCornerShape(14.dp)){Text("+",fontSize=28.sp)}}){padding->
  LazyColumn(modifier=Modifier.fillMaxSize().padding(padding).padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   item{Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Text("GitHub Access",fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));ProfileAvatar(photo,login,Modifier.size(48.dp).clickable{tab="Settings"}.semantics{contentDescription="Profile settings"})}}
   item{OutlinedTextField(value=query,onValueChange={query=it;if(tab !in listOf("Home","Repos"))tab="Repos"},modifier=Modifier.fillMaxWidth(),singleLine=true,placeholder={Text("Search your repositories")},leadingIcon={Text("⌕",fontSize=22.sp)},shape=RoundedCornerShape(12.dp),colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=MaterialTheme.colorScheme.surfaceVariant,focusedContainerColor=MaterialTheme.colorScheme.surfaceVariant,unfocusedBorderColor=MaterialTheme.colorScheme.outlineVariant))}
   if(error.isNotBlank())item{Text(error,color=MaterialTheme.colorScheme.error);if(token.isNotBlank()&&!busy)TextButton(onClick={retry++}){Text("Retry connection")}}
   if(!restored||busy)item{LinearProgressIndicator(modifier=Modifier.fillMaxWidth())}
   if(restored&&token.isBlank())item{Column(Modifier.fillMaxWidth().background(surface,RoundedCornerShape(12.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Connect GitHub",fontWeight=FontWeight.Bold,fontSize=18.sp);Text("Connect once with a scoped GitHub token. Sign-in is encrypted on this device and restored until you disconnect or GitHub rejects it.",color=muted,fontSize=13.sp);OutlinedTextField(draft,{draft=it},label={Text("Personal access token")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth());Button(onClick={token=draft.trim();draft=""},enabled=draft.isNotBlank()){Text("Connect")}}}
   when(tab){
    "Home"->{
     item{Heading("Overview")}
     item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Repositories",if(login.isBlank())null else repos.size,Modifier.weight(1f));Stat("Open issues",issueCount,Modifier.weight(1f))}}
     item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Stat("Pull requests",prCount,Modifier.weight(1f));Stat("Workflow runs",null,Modifier.weight(1f))}}
     item{Row(verticalAlignment=Alignment.CenterVertically){Text("Your repositories",fontWeight=FontWeight.Bold,fontSize=17.sp,modifier=Modifier.weight(1f));TextButton(onClick={tab="Repos"}){Text("View all")}}}
     items(filtered.take(6),key={it.optLong("id")}){r->RepoRow(r){confirmation="";codeOpen=false;selected=r}}
     item{Text("Issue and PR totals cover owned repositories. Workflow totals are not available yet.",fontSize=12.sp,color=muted)}
    }
    "Repos"->{item{Heading("Repositories")};items(filtered,key={it.optLong("id")}){r->RepoRow(r){confirmation="";codeOpen=false;selected=r}}}
    "Activity"->{item{Heading("Recent activity")};if(events==null)item{Text("Activity unavailable or not connected.",color=muted)}else items(events.orEmpty()){e->InfoRow(e.optString("type"),e.optJSONObject("repo")?.optString("name").orEmpty()+" · "+e.optString("created_at"))}}
    "Inbox"->{item{Heading("Notifications")};if(inbox==null)item{Text("Notifications unavailable or not connected.",color=muted)}else items(inbox.orEmpty()){n->InfoRow(n.optJSONObject("subject")?.optString("title").orEmpty(),n.optJSONObject("repository")?.optString("full_name").orEmpty())}}
    "Settings"->{item{Heading("Settings");if(accountId>0){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){ProfileAvatar(photo,login,Modifier.size(64.dp));Column(Modifier.weight(1f)){Text(login,fontWeight=FontWeight.SemiBold);Text(if(customPhoto)"Device-only profile photo" else "GitHub profile photo",color=muted,fontSize=12.sp)}};TextButton(enabled=!photoBusy,onClick={pendingPickerAccount=accountId;picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))}){Text("Change profile photo")};TextButton(enabled=!photoBusy,onClick={useGitHubPhoto()}){Text(if(customPhoto)"Use GitHub profile picture" else "Refresh GitHub profile picture")};if(photoError.isNotBlank())Text(photoError,color=MaterialTheme.colorScheme.error);Text("Custom photos stay on this device; your GitHub account picture is not changed.",fontSize=12.sp,color=muted);HorizontalDivider(Modifier.padding(vertical=8.dp))};Text("Appearance",fontWeight=FontWeight.SemiBold);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(selected=appearance=="light",onClick={changeAppearance("light")},label={Text("Light (default)")});FilterChip(selected=appearance=="dark",onClick={changeAppearance("dark")},label={Text("Dark")})};Text("Saved on this device.",color=muted);Text("Privacy",fontWeight=FontWeight.SemiBold);Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=protectAll,onCheckedChange={value->if(value)applyProtection(true);protectAll=value;saveProtectAll(value)});Spacer(Modifier.width(8.dp));Text("Block screenshots")};Text("Screenshots are allowed on connected screens by default. Token entry is always protected. Screenshots may contain private repository data.",color=muted);Text(if(login.isBlank())"Not connected" else "Connected as "+login,color=muted);if(token.isNotBlank())Button(onClick={disconnect()},enabled=!busy){Text("Disconnect")};Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=manage,onCheckedChange={manage=it},enabled=login.isNotBlank()&&!busy);Spacer(Modifier.width(8.dp));Text("Repository management")};Text(if(manage)"Management enabled. GitHub permissions still apply." else "Read-only mode. Enable management to create or delete repositories.",color=muted);Text("Encrypted device-local sign-in. Disconnect removes the saved session. GitHub token expiry and revocation still apply.",color=muted)}}
   }
  }
 }
 if(creating)AlertDialog(onDismissRequest={if(!busy)creating=false},title={Text("Create repository")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(name,{name=it},label={Text("Name")},singleLine=true);OutlinedTextField(description,{description=it},label={Text("Description")});Row(verticalAlignment=Alignment.CenterVertically){Checkbox(privateRepo,{privateRepo=it});Text("Private repository")};if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)}},confirmButton={Button(onClick={change{it.create(name,description,privateRepo)}},enabled=!busy&&name.matches(Regex("[A-Za-z0-9_.-]+"))){Text("Create")}},dismissButton={TextButton(onClick={creating=false},enabled=!busy){Text("Cancel")}})
 selected?.let{r->val full=r.optString("full_name");val admin=manage&&r.optJSONObject("permissions")?.optBoolean("admin")==true
  if(codeOpen)CodeExplorer(token,r.optString("full_name"),r.optString("default_branch")){codeOpen=false}
  else AlertDialog(onDismissRequest={if(!busy)selected=null},title={Text(full)},text={
   Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text(r.optString("description","No description"),color=muted)
    Button(onClick={codeOpen=true},enabled=!busy){Text("Browse files")}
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
     OutlinedTextField(confirmation,{confirmation=it},label={Text("Type "+full)})
     if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
   }
  },confirmButton={if(admin)TextButton(enabled=!busy&&confirmation==full,onClick={change{it.remove(full,confirmation,r.optLong("id"))}}){Text("Delete permanently",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(enabled=!busy,onClick={selected=null}){Text("Close")}})
 }
}
@Composable private fun Heading(title:String){Text(title,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=10.dp,bottom=5.dp))}
@Composable private fun Stat(label:String,value:Int?,modifier:Modifier){Column(modifier.heightIn(min=76.dp).background(surface,RoundedCornerShape(10.dp)).border(1.dp,border,RoundedCornerShape(10.dp)).padding(12.dp)){Text(label,color=muted,fontSize=12.sp);Text(value?.toString()?:"—",fontWeight=FontWeight.Bold,fontSize=26.sp)}}
@Composable private fun InfoRow(title:String,subtitle:String){Row(Modifier.fillMaxWidth().background(surface,RoundedCornerShape(12.dp)).border(1.dp,border,RoundedCornerShape(12.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically){Text("▤",color=accent,fontSize=20.sp,modifier=Modifier.padding(end=12.dp));Column{Text(title,fontWeight=FontWeight.SemiBold);Text(subtitle,color=muted,fontSize=12.sp)}}}
@Composable private fun RepoRow(r:JSONObject,open:()->Unit){Row(Modifier.fillMaxWidth().background(surface,RoundedCornerShape(12.dp)).border(1.dp,border,RoundedCornerShape(12.dp)).clickable(onClick=open).padding(12.dp),verticalAlignment=Alignment.CenterVertically){Text("▤",color=accent,fontSize=20.sp,modifier=Modifier.padding(end=12.dp));Column(Modifier.weight(1f)){Text(r.optString("name"),fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis);Text(r.optJSONObject("owner")?.optString("login").orEmpty()+" · "+r.optString("language","Unspecified")+" · "+if(r.optBoolean("private"))"Private" else "Public",color=muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)};Text("›",color=muted,fontSize=22.sp)}}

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
