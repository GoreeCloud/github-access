package com.goreecloud.githubaccess

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

@Composable internal fun CodeExplorer(token:String,repo:String,branch:String,close:()->Unit){
 var sha by remember(repo,branch){mutableStateOf("")}
 var parts by remember(repo,branch){mutableStateOf(listOf<String>())}
 var result by remember{mutableStateOf<BrowseResult?>(null)}
 var error by remember{mutableStateOf("")}
 var loading by remember{mutableStateOf(true)}
 var attempt by remember{mutableIntStateOf(0)}
 LaunchedEffect(repo,branch,token,attempt){
  loading=true;error="";sha="";result=null
  try{sha=withContext(Dispatchers.IO){GitHubApi(token).snapshot(repo,branch)}}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Unable to resolve branch";loading=false}
 }
 LaunchedEffect(repo,token,sha,parts){
  if(sha.isEmpty())return@LaunchedEffect
  loading=true;error="";result=null
  try{result=withContext(Dispatchers.IO){GitHubApi(token).browse(repo,parts,sha)}}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Unable to load files"}finally{loading=false}
 }
 androidx.activity.compose.BackHandler{if(parts.isEmpty())close() else parts=parts.dropLast(1)}
 val current=result
 val lines=remember(current){(current as? BrowseResult.File)?.text?.lineSequence()?.take(5001)?.toList()}
 FilesScreen(if(parts.isEmpty())"Files" else parts.last(),(listOf(repo.substringAfter('/'))+parts).joinToString(" / ")+" · "+branch+if(sha.isEmpty())"" else " · "+sha.take(7),parts.isNotEmpty(),loading,error,close,{parts=parts.dropLast(1)},{parts=emptyList();attempt++}){
  if(current is BrowseResult.Directory){
   if(current.entries.isEmpty())item{Note("This folder is empty.")}
   items(current.entries){entry->FileRow(entry,!loading&&entry.type in listOf("dir","file")){parts=parts+entry.name}}
  }
  if(lines!=null){
   if(lines.size>5000)item{Note("Only the first 5,000 lines are shown.")}
   items(minOf(lines.size,5000)){i->CodeLine(i+1,lines[i])}
  }
 }
}
