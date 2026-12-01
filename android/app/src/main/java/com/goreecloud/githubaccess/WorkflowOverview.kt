package com.goreecloud.githubaccess

import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException

internal const val WORKFLOW_REPO_LIMIT=30
internal data class WorkflowOverview(val total:Int?,val checked:Int,val attempted:Int,val eligible:Int,val capped:Boolean){
 val complete:Boolean get()=checked==eligible&&!capped
 fun coverage():String=when{
  eligible==0->"No owned repositories to check."
  checked==0->"Workflow counts unavailable; check Actions read access."
  complete->"Last 7 days · $checked owned repositories"
  else->"Partial count · $checked of $eligible owned repositories"+if(capped)" · provider result limit reached" else ""
 }
}
internal fun workflowWindow(now:Instant):String=now.minus(7,ChronoUnit.DAYS).toString()+".."+now.toString()
internal fun workflowCountPath(repo:String,now:Instant)=repoPath(repo)+"/actions/runs?per_page=1&created="+encodeSegment(workflowWindow(now))
internal fun summarizeWorkflowCounts(counts:List<Int?>,eligible:Int):WorkflowOverview{
 require(eligible>=counts.size&&counts.size<=WORKFLOW_REPO_LIMIT)
 require(counts.all{it==null||it>=0})
 val known=counts.filterNotNull()
 return WorkflowOverview(if(known.isEmpty()&&eligible>0)null else known.sumOf{it.coerceAtMost(1000)},known.size,counts.size,eligible,known.any{it>=1000})
}
internal suspend fun loadWorkflowOverview(names:List<String>,read:(String)->Int):WorkflowOverview=coroutineScope{
 val unique=names.distinct()
 val counts=mutableListOf<Int?>()
 // Only four parallel requests at a time, at most 30 repositories per explicit refresh.
 for(batch in unique.take(WORKFLOW_REPO_LIMIT).chunked(4)){
  counts+=batch.map{name->async(Dispatchers.IO){
   try{read(name).also{require(it>=0)}}catch(e:CancellationException){throw e}catch(e:Exception){null}
  }}.awaitAll()
 }
 summarizeWorkflowCounts(counts,unique.size)
}
