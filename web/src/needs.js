// What waits for the owner: failed checks on default branches, and open pull requests that are ready.
// A draft is still being worked on. The rules are the same as in the Android app (NeedsYou.kt).
import {repoPath} from './api.js';

export const REPO_LIMIT=100,PULL_LIMIT=100;
const AT_ONCE=8,BAD=['failure','timed_out','startup_failure'];
const words=['No','One','Two','Three','Four','Five','Six','Seven','Eight','Nine','Ten'];
export const grouped=n=>n.toLocaleString('en-US');
export const numberWord=n=>words[n]??grouped(n);
export const shortName=repo=>repo.slice(repo.indexOf('/')+1);
export const pullKey=(repo,number)=>repo.toLowerCase()+'#'+number;

export function ago(raw,now=Date.now()){
 const then=Date.parse(raw??'');
 if(Number.isNaN(then))return 'Time unknown';
 const minutes=Math.floor((now-then)/60000),hours=Math.floor(minutes/60),days=Math.floor(hours/24);
 if(minutes<1)return 'just now';
 if(minutes<60)return minutes+' min ago';
 if(hours<24)return hours===1?'1 hr ago':hours+' hrs ago';
 return days===1?'yesterday':days+' days ago';
}

export function pullsQuery(account,which=null){
 if(!/^[A-Za-z0-9-]{1,39}$/.test(account))throw Error('Invalid account');
 const filter={ready:' draft:false',draft:' draft:true',success:' status:success',failure:' status:failure'}[which??'ready'];
 if(!filter)throw Error('Invalid filter');
 return '/search/issues?q='+encodeURIComponent('user:'+account+' is:open is:pr archived:false'+filter)+'&sort=updated&per_page='+(which==='draft'?1:PULL_LIMIT);
}
export function runsPath(repo,branch){
 if(typeof branch!=='string'||!branch||branch.length>255||/[\u0000-\u001f\u007f]/.test(branch))throw Error('Invalid branch');
 return repoPath(repo)+'/actions/runs?branch='+encodeURIComponent(branch)+'&status=completed&per_page=20';
}
export function repoOfIssue(issue){
 const start='https://api.github.com/repos/',url=String(issue?.repository_url??'');
 const name=url.startsWith(start)?url.slice(start.length):'';
 repoPath(name);
 return name;
}

/** The newest finished run of each workflow decides. An older failure that was fixed does not count. */
export function repoHealth(repo,runs){
 const seen=new Set(),latest=[...runs].sort((a,b)=>String(b.created_at).localeCompare(String(a.created_at))).filter(r=>!seen.has(r.workflow_id)&&seen.add(r.workflow_id));
 return {repo,passed:latest.some(r=>r.conclusion==='success'),failed:latest.filter(r=>BAD.includes(r.conclusion)).map(r=>({
  key:'run/'+repo+'/'+r.id,kind:'run',mark:'failed',title:(r.name||'Workflow')+' failed',repo,run:r.id,branch:r.head_branch??'',note:shortName(repo),at:r.created_at,url:r.html_url,
 }))};
}
/** passed and failed are null when GitHub did not say. Then no result is shown, and never a guess. */
export function pullItem(issue,passed,failed){
 const repo=repoOfIssue(issue),key=pullKey(repo,issue.number),broken=Boolean(failed?.has(key));
 const checks=broken?' · checks failed':passed?.has(key)?' · checks passed':'';
 return {key:'pull/'+repo+'/'+issue.number,kind:'pull',mark:broken?'failed':'waiting',title:issue.title||'Pull request #'+issue.number,repo,number:issue.number,
  note:shortName(repo)+' #'+issue.number+checks+(issue.draft?' · draft':''),at:issue.updated_at,url:issue.html_url};
}
/** Only critical and high alerts are asked for. */
export function alertItem(repo,a){
 const fix=a.security_vulnerability?.first_patched_version?.identifier;
 return {key:'alert/'+repo+'/'+a.number,kind:'alert',alert:true,mark:'failed',title:(a.security_advisory?.summary||'A dependency has a known weakness').slice(0,160),repo,note:[shortName(repo),a.security_advisory?.severity,fix?'fixed in '+fix:'no fix yet'].filter(Boolean).join(' · '),at:a.created_at,url:a.html_url};
}
/** Null when the token may not see alerts. Repositories that turned them off are passed over. */
export async function loadAlerts(request,repos){
 const read=repo=>request(repoPath(repo)+'/dependabot/alerts?state=open&severity=critical,high&per_page=30').then(list=>list.map(a=>alertItem(repo,a)),e=>{if(e?.status===401||(e?.status===403&&/not accessible/i.test(e.reason??'')))throw e;return []});
 try{
  const found=[];
  for(const repo of repos.slice(0,2))found.push(...await read(repo));
  for(let i=2;i<repos.length;i+=4)found.push(...(await Promise.all(repos.slice(i,i+4).map(read))).flat());
  return found;
 }catch(e){if(e?.status===401)throw e;return null}
}
export function assembleNeeds({pulls,total=0,incomplete=false,health,eligible,drafts=null,checks=new Map(),alerts=null}){
 const known=health.filter(Boolean),failed=i=>i.mark==='failed'?0:1;
 const items=[...known.flatMap(h=>h.failed),...(alerts??[]),...(pulls??[])].sort((a,b)=>failed(a)-failed(b)||String(b.at).localeCompare(String(a.at)));
 const unlisted=pulls?Math.max(0,total-pulls.length):0;
 return {items,well:known.filter(h=>!h.failed.length&&h.passed).map(h=>h.repo),checked:known.length,eligible,pullsKnown:Boolean(pulls),morePulls:incomplete||unlisted>0,unlisted,drafts,checks};
}

export const complete=n=>n.pullsKnown&&!n.morePulls&&n.checked===n.eligible;
export function headline(n){
 const total=n.items.length+n.unlisted;
 if(!total)return complete(n)?'Nothing needs you':'Nothing found so far';
 return total===1?'One thing needs you':numberWord(total)+' things need you';
}
export const draftLine=n=>!n.drafts?null:n.drafts===1?'One draft is still being worked on.':numberWord(n.drafts)+' drafts are still being worked on.';
export function summary(n){
 const alerts=n.items.filter(i=>i.alert).length,failed=n.items.filter(i=>i.mark==='failed'&&!i.alert).length,waiting=n.items.length-failed-alerts+n.unlisted,parts=[];
 if(failed)parts.push(failed===1?'one failed check':numberWord(failed).toLowerCase()+' failed checks');
 if(waiting)parts.push(waiting===1?'one pull request':numberWord(waiting).toLowerCase()+' pull requests');
 if(alerts)parts.push(alerts===1?'one alert':numberWord(alerts).toLowerCase()+' alerts');
 if(!parts.length)return complete(n)?'All checks passed. '+(draftLine(n)??'No pull requests are waiting.'):'Not everything could be checked.';
 const text=parts.join(', ');
 return text[0].toUpperCase()+text.slice(1);
}
/** Said out loud whenever the answer is not the whole answer. */
export function coverage(n){
 const parts=[];
 if(n.checked<n.eligible)parts.push(`Checks were read for ${n.checked} of ${n.eligible} repositories.`);
 if(!n.pullsKnown)parts.push('Pull requests could not be read.');
 if(n.morePulls)parts.push(`Only the ${PULL_LIMIT} newest pull requests are listed.`);
 return parts.join(' ')||null;
}

/** Repositories that the owner looks after: owned, not archived, with a default branch; newest first. */
export const ownedRepos=(repos,login)=>repos.filter(r=>r.owner?.login===login&&!r.archived&&r.default_branch).sort((a,b)=>String(b.pushed_at??'').localeCompare(String(a.pushed_at??'')));

export async function loadNeeds(request,login,repos,progress=()=>{}){
 // A person who is no longer signed in must not see an empty list. Every other failure is said as missing coverage.
 const orNull=promise=>promise.catch(e=>{if(e?.status===401)throw e;return null});
 const chosen=repos.slice(0,REPO_LIMIT);
 progress(0,chosen.length);
 const searches=Promise.all(['ready','success','failure','draft'].map(which=>orNull(request(pullsQuery(login,which)))));
 searches.catch(()=>{});
 const alerts=loadAlerts(request,chosen.map(r=>r.full_name));
 alerts.catch(()=>{});
 const health=[];
 for(let i=0;i<chosen.length;i+=AT_ONCE){
  health.push(...await Promise.all(chosen.slice(i,i+AT_ONCE).map(r=>orNull(request(runsPath(r.full_name,r.default_branch)).then(d=>repoHealth(r.full_name,d.workflow_runs))))));
  progress(health.length,chosen.length);
 }
 const [ready,success,failure,draft]=await searches;
 const keys=found=>found&&new Set(found.items.map(i=>pullKey(repoOfIssue(i),i.number)));
 const passed=keys(success),failed=keys(failure);
 return assembleNeeds({
  pulls:ready&&ready.items.map(i=>pullItem(i,passed,failed)),total:ready?.total_count,incomplete:Boolean(ready?.incomplete_results),health,eligible:repos.length,alerts:await alerts,
  drafts:draft&&!draft.incomplete_results?draft.total_count:null,
  checks:new Map([...[...passed??[]].map(k=>[k,true]),...[...failed??[]].map(k=>[k,false])]),
 });
}
