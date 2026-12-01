package com.goreecloud.githubaccess

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 AlertDialog(onDismissRequest=close,title={Text("Files")},text={
  Column(Modifier.heightIn(max=480.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text("Read-only snapshot · "+branch+" · "+sha.take(7),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
    OutlinedButton(onClick={parts=parts.dropLast(1)},enabled=parts.isNotEmpty()&&!loading){Glyph(R.drawable.gc_arrow_left,modifier=Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text("Up")}
    OutlinedButton(onClick={parts=emptyList();attempt++},enabled=!loading){Glyph(R.drawable.gc_sync,modifier=Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text("Refresh")}
   }
   Text("/"+parts.joinToString("/"),fontSize=12.sp)
   if(loading){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Loading files…")}
   if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
   when(val current=result){
    is BrowseResult.Directory->{
     if(current.entries.isEmpty())Text("Empty directory.")
     LazyColumn(Modifier.weight(1f,fill=false)){items(current.entries){entry->
      TextButton(onClick={parts=parts+entry.name},enabled=!loading&&entry.type in listOf("dir","file"),modifier=Modifier.fillMaxWidth()){
       Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Glyph(if(entry.type=="dir")R.drawable.gc_folder else R.drawable.gc_file);Column(Modifier.weight(1f)){Text(entry.name);Text(if(entry.type=="file")entry.size.toString()+" B" else entry.type,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};Glyph(R.drawable.gc_chevron_right,modifier=Modifier.size(18.dp))}
      };HorizontalDivider()
     }}
    }
    is BrowseResult.File->{
     val lines=remember(current){current.text.lineSequence().take(5001).toList()}
     if(lines.size>5000)Text("Preview limited to first 5,000 lines.")
     LazyColumn(Modifier.weight(1f,fill=false)){items(minOf(lines.size,5000)){i->
      Text((i+1).toString().padStart(4)+"  "+lines[i],fontFamily=FontFamily.Monospace,fontSize=12.sp,softWrap=false,modifier=Modifier.horizontalScroll(rememberScrollState()).padding(vertical=2.dp))
     }}
    }
    null->{}
   }
  }
 },confirmButton={TextButton(onClick=close){Text("Back to repository")}})
}
