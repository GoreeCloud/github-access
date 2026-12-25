package com.goreecloud.githubaccess

import java.time.Instant
import java.net.URL
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

internal fun repoPath(fullName: String): String {
 val parts=fullName.split("/")
 require(parts.size==2 && parts.all { it.matches(Regex("[A-Za-z0-9_.-]+")) && it!="." && it!=".." }) { "Invalid repository name" }
 return "/repos/"+parts.joinToString("/")
}
internal fun validateDeletion(name:String, confirmation:String) {
 require(name==confirmation) { "Repository name must match exactly" }
 repoPath(name)
}
internal fun validateTarget(name:String, expectedId:Long, actualName:String, actualId:Long, admin:Boolean) {
 require(expectedId>0 && expectedId==actualId && name==actualName && admin) { "Repository identity or administrative permission changed. Reconnect before trying again." }
}
internal fun inspectionPaths(name:String):List<String> {
 val path=repoPath(name)
 return listOf(path+"/branches?per_page=20",path+"/commits?per_page=10",path+"/actions/runs?per_page=10")
}
internal data class RepoInspection(val branches:List<JSONObject>?,val commits:List<JSONObject>?,val runs:List<JSONObject>?,val pulls:List<JSONObject>?=null,val issues:List<JSONObject>?=null,val releases:List<JSONObject>?=null)
internal fun pullsPath(name:String)=repoPath(name)+"/pulls?state=open&sort=updated&direction=desc&per_page=30"
internal const val FILE_LIMIT=128*1024
internal fun encodeSegment(value:String)=URLEncoder.encode(value, "UTF-8").replace("+","%20")
internal fun contentPath(name:String,parts:List<String>,sha:String):String{
 require(parts.size<=40 && parts.all{it.isNotEmpty() && it.length<=255 && it!="." && it!=".." && it.none{c->c=='/'||c.code==92||c.code<32||c.code==127}}){"Invalid file path"}
 require(sha.matches(Regex("[a-fA-F0-9]{40}"))){"Invalid commit identity"}
 return repoPath(name)+"/contents"+(if(parts.isEmpty())"" else "/"+parts.joinToString("/"){encodeSegment(it)})+"?ref="+sha
}
internal fun decodeFile(size:Int,encoding:String,content:String):String{
 require(size in 0..FILE_LIMIT && encoding=="base64" && content.length<=FILE_LIMIT*2){"Only small UTF-8 text files are supported."}
 val bytes=Base64.getDecoder().decode(content.filterNot{it.isWhitespace()})
 require(bytes.size==size && bytes.none{it.toInt()==0}){"Binary or incomplete file"}
 return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
}
internal fun boundedApiResponse(input:java.io.InputStream):String{
 val out=java.io.ByteArrayOutputStream()
 val buffer=ByteArray(8192)
 while(true){val n=input.read(buffer);if(n<0)break;if(n==0)continue;require(out.size()+n<=4*1024*1024){"GitHub response exceeds preview limit"};out.write(buffer,0,n)}
 return out.toString(Charsets.UTF_8.name())
}
/** Only the end is kept, however long the log is. Reading stops at 64 MiB. */
internal fun lastBytes(input:java.io.InputStream,keep:Int=64*1024):String{
 var kept=ByteArray(0);val buffer=ByteArray(16*1024);var total=0L
 while(total<64L*1024*1024){val n=input.read(buffer);if(n<0)break;total+=n;kept+=buffer.copyOf(n);if(kept.size>keep*2)kept=kept.copyOfRange(kept.size-keep,kept.size)}
 return String(if(kept.size>keep)kept.copyOfRange(kept.size-keep,kept.size) else kept,Charsets.UTF_8)
}
internal fun requireWrite(enabled:Boolean){check(enabled){"Read-only session. Enable repository management in Settings."}}
internal data class FileEntry(val name:String,val type:String,val size:Long)
internal sealed interface BrowseResult{
 data class Directory(val entries:List<FileEntry>):BrowseResult
 data class File(val text:String):BrowseResult
}
internal const val REPOSITORY_SEARCH_LIMIT=100
internal data class RepositorySearchResult(val items:List<JSONObject>,val total:Int,val incomplete:Boolean)
internal fun repositorySearchPath(login:String,raw:String):String{
 require(login.matches(Regex("[A-Za-z0-9-]{1,39}"))){"Invalid account"}
 val trimmed=raw.trim()
 val term=if(trimmed.startsWith("$login/",ignoreCase=true))trimmed.substringAfter('/') else trimmed
 require(term.length in 1..100 && term.matches(Regex("[\\p{L}\\p{N} ._-]+")) && term.any{it.isLetterOrDigit()}){"Enter a repository name or description (letters, numbers, spaces, dots, hyphens or underscores)."}
 val query="user:$login in:name,description fork:true "+'"'+term+'"'
 return "/search/repositories?q="+encodeSegment(query)+"&per_page="+REPOSITORY_SEARCH_LIMIT
}
internal fun repositorySearchError(status:Int)=when(status){
 401->"GitHub rejected your sign-in. Refresh or reconnect your account."
 403,429->"GitHub denied this search or limited its rate. Check permissions or try again later."
 422->"GitHub could not accept this search. Check the query and repository permissions."
 else->"GitHub search failed. Check your connection and try again."
}
/** reason is what GitHub says about it, cut short. It never holds the token. */
internal class GitHubHttpException(val status:Int,val reason:String=""):Exception("GitHub request failed ("+status+"). Check permissions and rate limits.")
internal class GitHubApi(private val token:String,private val allowWrites:Boolean=false):NeedsSource,Wire {
 /** When the token ends, as GitHub said with its last answer. */
 @Volatile var ends:String?=null
  private set
 override fun alerts(repo:String)=list(alertsPath(repo))
 override fun openPulls(account:String,which:String?):PullSearch{
  val found=JSONObject(request(openPullsPath(account,which)))
  val items=found.getJSONArray("items")
  return PullSearch(List(items.length()){items.getJSONObject(it)},found.getInt("total_count"),found.optBoolean("incomplete_results"))
 }
 override fun defaultBranchRuns(repo:String,branch:String):List<JSONObject>{
  val runs=JSONObject(request(defaultBranchRunsPath(repo,branch))).getJSONArray("workflow_runs")
  return List(runs.length()){runs.getJSONObject(it)}
 }
 override fun send(path:String,method:String,body:JSONObject?)=request(path,method,body)
 private fun request(path:String, method:String="GET", body:JSONObject?=null):String {
  if(method!="GET")requireWrite(allowWrites)
  require(path.startsWith("/") && !path.startsWith("//") && !path.contains('\\'))
  val conn=URL("https://api.github.com"+path).openConnection() as HttpURLConnection
  try {
   conn.instanceFollowRedirects=false
   conn.connectTimeout=15000; conn.readTimeout=20000
   conn.requestMethod=method
   conn.setRequestProperty("Authorization","Bearer "+token)
   conn.setRequestProperty("Accept","application/vnd.github+json")
   conn.setRequestProperty("X-GitHub-Api-Version","2022-11-28")
   if(body!=null){conn.doOutput=true;conn.setRequestProperty("Content-Type","application/json");conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
   val status=conn.responseCode
   conn.getHeaderField("github-authentication-token-expiration")?.let{ends=it}
   if(status !in 200..299)throw GitHubHttpException(status,runCatching{JSONObject(conn.errorStream.use{boundedApiResponse(it)}).optString("message").take(300)}.getOrDefault(""))
   return if(status==204) "" else conn.inputStream.use{boundedApiResponse(it)}
  } finally { conn.disconnect() }
 }
 /** The end of one job's log. GitHub answers with another address, which gets no token. */
 fun log(repo:String,job:Long):List<String>{
  require(job>0){"Invalid number"}
  val conn=URL("https://api.github.com"+repoPath(repo)+"/actions/jobs/"+job+"/logs").openConnection() as HttpURLConnection
  val location=try{
   conn.instanceFollowRedirects=false;conn.connectTimeout=15000;conn.readTimeout=20000
   conn.setRequestProperty("Authorization","Bearer "+token);conn.setRequestProperty("X-GitHub-Api-Version","2022-11-28")
   if(conn.responseCode!=302)throw GitHubHttpException(conn.responseCode)
   conn.getHeaderField("Location")
  }finally{conn.disconnect()}
  val stored=logAddress(location).openConnection() as HttpURLConnection
  try{
   stored.instanceFollowRedirects=false;stored.connectTimeout=15000;stored.readTimeout=20000
   if(stored.responseCode!=200)throw GitHubHttpException(stored.responseCode)
   return logEnd(stored.inputStream.use{lastBytes(it)})
  }finally{stored.disconnect()}
 }
 fun user()=JSONObject(request("/user"))
 fun repos():List<JSONObject>{
  val result=mutableListOf<JSONObject>()
  for(page in 1..100){
   val arr=JSONArray(request("/user/repos?sort=updated&affiliation=owner,collaborator,organization_member&per_page=100&page="+page))
   for(i in 0 until arr.length())result.add(arr.getJSONObject(i))
   if(arr.length()<100)return result
  }
  error("Repository list exceeds preview pagination limit")
 }
 fun searchRepositories(login:String,query:String):RepositorySearchResult{
  val response=JSONObject(request(repositorySearchPath(login,query)))
  val total=response.getInt("total_count"); check(total>=0)
  val entries=response.getJSONArray("items")
  check(entries.length()<=REPOSITORY_SEARCH_LIMIT)
  val results=List(entries.length()){i->
   val repo=entries.getJSONObject(i)
   val owner=repo.getJSONObject("owner").getString("login")
   val fullName=repo.getString("full_name")
   check(owner.equals(login,true)&&fullName.substringBefore('/').equals(login,true)&&repo.getLong("id")>0){"Search scope mismatch"}
   repoPath(fullName)
   repo
  }.distinctBy{it.getLong("id")}
  return RepositorySearchResult(results,total,response.getBoolean("incomplete_results")||total>results.size)
 }
 private fun list(path:String):List<JSONObject>{val a=JSONArray(request(path));return List(a.length()){a.getJSONObject(it)}}
 fun events(login:String):List<JSONObject>{require(login.matches(Regex("[A-Za-z0-9-]+")));return list("/users/"+login+"/events?per_page=30")}
 fun notifications()=list("/notifications?per_page=50")
 fun workflowCount(name:String,now:Instant):Int=JSONObject(request(workflowCountPath(name,now))).getInt("total_count").also{require(it>=0)}
 fun inspect(name:String):RepoInspection {
  val paths=inspectionPaths(name)
  return RepoInspection(
   runCatching{list(paths[0])}.getOrNull(),
   runCatching{list(paths[1])}.getOrNull(),
   runCatching{val arr=JSONObject(request(paths[2])).getJSONArray("workflow_runs");List(arr.length()){arr.getJSONObject(it)}}.getOrNull(),
   runCatching{list(pullsPath(name))}.getOrNull(),
   // GitHub lists pull requests as issues too.
   runCatching{list(repoPath(name)+"/issues?state=open&sort=updated&direction=desc&per_page=50").filter{it.isNull("pull_request")}}.getOrNull(),
   runCatching{list(repoPath(name)+"/releases?per_page=20")}.getOrNull()
  )
 }
 fun snapshot(name:String,branch:String):String{
  require(branch.isNotEmpty() && branch.length<=255 && branch!="." && branch!=".." && branch.none{it.code<32||it.code==127}){"Invalid branch"}
  val sha=JSONObject(request(repoPath(name)+"/commits/"+encodeSegment(branch))).optString("sha")
  require(sha.matches(Regex("[a-fA-F0-9]{40}"))){"Invalid commit identity"}
  return sha
 }
 fun browse(name:String,parts:List<String>,sha:String):BrowseResult{
  val body=request(contentPath(name,parts,sha)).trimStart()
  if(body.startsWith("[")){
   val a=JSONArray(body)
   require(a.length()<1000){"Directory exceeds preview limit; browse on GitHub."}
   val entries=List(a.length()){i->val e=a.getJSONObject(i);FileEntry(e.getString("name"),if(!e.isNull("submodule_git_url"))"submodule" else e.optString("type"),e.optLong("size"))}
   return BrowseResult.Directory(entries.sortedWith(compareBy<FileEntry>{it.type!="dir"}.thenBy{it.name.lowercase()}))
  }
  val f=JSONObject(body)
  require(f.optString("type")=="file" && f.isNull("submodule_git_url") && f.isNull("target")){"Linked or unsupported file"}
  return BrowseResult.File(decodeFile(f.getInt("size"),f.optString("encoding"),f.getString("content")))
 }
 fun count(login:String, kind:String):Int{require(login.matches(Regex("[A-Za-z0-9-]+")));require(kind in listOf("issue","pr"));return JSONObject(request("/search/issues?q=user%3A"+login+"%20is%3Aopen%20is%3A"+kind+"&per_page=1")).getInt("total_count")}
 fun create(name:String,description:String,privateRepo:Boolean){require(name.matches(Regex("[A-Za-z0-9_.-]+")));request("/user/repos","POST",JSONObject().put("name",name).put("description",description).put("private",privateRepo).put("auto_init",true))}
 // HttpURLConnection does not reliably support PATCH; archive is deferred on Android.
 fun remove(name:String,confirmation:String,expectedId:Long){
  requireWrite(allowWrites)
  validateDeletion(name,confirmation)
  require(expectedId>0) { "Invalid repository identity" }
  val path=repoPath(name)
  val current=JSONObject(request(path))
  validateTarget(name,expectedId,current.optString("full_name"),current.optLong("id"),current.optJSONObject("permissions")?.optBoolean("admin")==true)
  request(path,"DELETE")
 }
}
