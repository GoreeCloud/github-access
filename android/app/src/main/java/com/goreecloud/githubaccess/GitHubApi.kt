package com.goreecloud.githubaccess

import java.net.URL
import java.net.HttpURLConnection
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
internal data class RepoInspection(val branches:List<JSONObject>?,val commits:List<JSONObject>?,val runs:List<JSONObject>?)
internal class GitHubApi(private val token:String) {
 private fun request(path:String, method:String="GET", body:JSONObject?=null):String {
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
   check(status in 200..299) { "GitHub request failed ("+status+"). Check permissions and rate limits." }
   return if(status==204) "" else conn.inputStream.bufferedReader().use{it.readText()}
  } finally { conn.disconnect() }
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
 private fun list(path:String):List<JSONObject>{val a=JSONArray(request(path));return List(a.length()){a.getJSONObject(it)}}
 fun events(login:String):List<JSONObject>{require(login.matches(Regex("[A-Za-z0-9-]+")));return list("/users/"+login+"/events?per_page=30")}
 fun notifications()=list("/notifications?per_page=50")
 fun inspect(name:String):RepoInspection {
  val paths=inspectionPaths(name)
  return RepoInspection(
   runCatching{list(paths[0])}.getOrNull(),
   runCatching{list(paths[1])}.getOrNull(),
   runCatching{val arr=JSONObject(request(paths[2])).getJSONArray("workflow_runs");List(arr.length()){arr.getJSONObject(it)}}.getOrNull()
  )
 }
 fun count(login:String, kind:String):Int{require(login.matches(Regex("[A-Za-z0-9-]+")));require(kind in listOf("issue","pr"));return JSONObject(request("/search/issues?q=user%3A"+login+"%20is%3Aopen%20is%3A"+kind+"&per_page=1")).getInt("total_count")}
 fun create(name:String,description:String,privateRepo:Boolean){require(name.matches(Regex("[A-Za-z0-9_.-]+")));request("/user/repos","POST",JSONObject().put("name",name).put("description",description).put("private",privateRepo).put("auto_init",true))}
 // HttpURLConnection does not reliably support PATCH; archive is deferred on Android.
 fun remove(name:String,confirmation:String,expectedId:Long){
  validateDeletion(name,confirmation)
  require(expectedId>0) { "Invalid repository identity" }
  val path=repoPath(name)
  val current=JSONObject(request(path))
  validateTarget(name,expectedId,current.optString("full_name"),current.optLong("id"),current.optJSONObject("permissions")?.optBoolean("admin")==true)
  request(path,"DELETE")
 }
}
