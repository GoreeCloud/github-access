// Every change the web app can make on GitHub, except creating, archiving and deleting repositories (session.mjs).
// The rules are the same as in the Android app (Actions.kt): each change reads its target again first.
// github(path, method, body) answers {status, data, message}. It never throws for a refused request.
const repoName=/^(?!\.{1,2}\/)[A-Za-z0-9_.-]+\/(?!\.{1,2}$)[A-Za-z0-9_.-]+$/;
export const STAGES=['Planning','Development','Alpha','Beta','Candidate','Stable','Anchor'];
export const TEXT_LIMIT=10000;
export class Refused extends Error{constructor(status,message){super(message);this.status=status}}
const need=(ok,status,message)=>{if(!ok)throw new Refused(status,message)};
const count=n=>Number.isSafeInteger(n)&&n>0;
const text=(v,min,max)=>typeof v==='string'&&v.trim().length>=min&&v.length<=max;

/** true: allowed, false: the token may not, null: the answer says nothing about the token. */
export function allowed(status,message=''){
 if(status>=200&&status<300)return true;
 if(status===403&&(/not accessible/i.test(message)||/must have admin/i.test(message)))return false;
 return [404,405,409,422].includes(status)?true:null;
}
const NEEDS={merge:'Contents: write and Pull requests: write',comment:'Issues: write and Pull requests: write',state:'Issues: write and Pull requests: write',issue:'Issues: write and Pull requests: write',rerun:'Actions: write',stage:'Administration: write'};
function explain(kind,{status,message=''}){
 if(allowed(status,message)===false)return new Refused(403,`Your token may not do this. It needs “${NEEDS[kind]}”.`);
 if(status===405)return new Refused(409,('GitHub’s rules do not allow this merge yet. '+message.slice(0,200)).trim());
 if(status===409)return new Refused(409,'It changed on GitHub meanwhile. Read it again first.');
 if(status===401)return new Refused(401,'GitHub ended this sign-in.');
 if(status===403||status===429)return new Refused(429,'GitHub refused this for now. Try again in a few minutes.');
 if(status===422)return new Refused(422,('GitHub did not accept this. '+message.slice(0,200)).trim());
 return new Refused(502,'GitHub did not answer as expected. Check on GitHub whether it still happened before you try again.');
}

export async function act(input,github){
 const {kind,repo,id}=input??{};
 need(Object.hasOwn(NEEDS,kind??'')&&typeof repo==='string'&&repo.length<=200&&repoName.test(repo)&&count(id),400,'Invalid request');
 const {number,sha,run,stage,open,title}=input,base='/repos/'+repo;
 if(kind==='merge')need(count(number)&&/^[a-f0-9]{40}$/.test(sha??''),400,'Invalid request');
 if(kind==='comment')need(count(number)&&text(input.text,1,TEXT_LIMIT),400,'Write something first.');
 if(kind==='state')need(count(number)&&typeof open==='boolean',400,'Invalid request');
 if(kind==='issue')need(text(title,1,256)&&text(input.text,0,TEXT_LIMIT),400,'Give it a title of up to 256 letters.');
 if(kind==='rerun')need(count(run),400,'Invalid request');
 if(kind==='stage')need(STAGES.includes(stage),400,'Unknown stage');
 const ask=async(path,method='GET',body)=>{const r=await github(path,method,body);if(r.status<200||r.status>299)throw explain(kind,r);return r.data};
 const now=await ask(base);
 need(now?.id===id&&now.full_name===repo,409,'This repository changed on GitHub. Open it again.');
 if(kind==='merge'){
  const p=await ask(`${base}/pulls/${number}`);
  need(p.state==='open'&&!p.draft,409,'This pull request is not ready to merge.');
  need(p.head?.sha===sha,409,'The pull request changed since you opened it. Read it again first.');
  need(p.mergeable!==false,409,`It has conflicts with ${p.base?.ref??'its target'}.`);
  await ask(`${base}/pulls/${number}/merge`,'PUT',{sha,merge_method:now.allow_squash_merge!==false?'squash':now.allow_merge_commit?'merge':'rebase'});
  return {};
 }
 if(kind==='comment'){await ask(`${base}/issues/${number}/comments`,'POST',{body:input.text.trim()});return {}}
 if(kind==='state'){await ask(`${base}/issues/${number}`,'PATCH',{state:open?'open':'closed'});return {}}
 if(kind==='issue'){const made=await ask(base+'/issues','POST',{title:title.trim(),body:input.text.trim()});return {number:made.number}}
 if(kind==='rerun'){await ask(`${base}/actions/runs/${run}/rerun-failed-jobs`,'POST');return {}}
 const names=[...(now.topics??[]).filter(t=>!t.startsWith('stage-')),'stage-'+stage.toLowerCase()];
 need(names.length<=20,409,'GitHub allows 20 topics, and this repository already has 20.');
 return {topics:(await ask(base+'/topics','PUT',{names})).names};
}

/**
 * Asks GitHub what the token may do, with requests that cannot change anything: an issue without a title, a run that
 * does not exist, and a pull request that is already merged. While the app is read only, only the reads are asked.
 */
export async function abilities(repo,changes,github){
 need(typeof repo==='string'&&repo.length<=200&&repoName.test(repo),400,'Invalid request');
 const base='/repos/'+repo,found={};
 const ask=async(ability,path,method='GET',body)=>{
  const {status,message}=await github(path,method,body);
  if(status===401)throw new Refused(401,'GitHub ended this sign-in.');
  const may=method==='GET'&&status===404?null:ability==='inbox'&&status===403?false:allowed(status,message);
  if(may!==null)found[ability]=may;
 };
 await ask('read',base+'/contents');
 await ask('alerts',base+'/dependabot/alerts?state=open&severity=critical,high&per_page=30');
 await ask('inbox','/notifications?per_page=1');
 if(changes){
  await ask('write',base+'/issues','POST',{});
  await ask('rerun',base+'/actions/runs/1/rerun-failed-jobs','POST');
  const closed=await github(base+'/pulls?state=closed&per_page=30','GET'),merged=Array.isArray(closed.data)?closed.data.find(p=>p.merged_at):null;
  if(count(merged?.number))await ask('merge',`${base}/pulls/${merged.number}/merge`,'PUT',{sha:'0'.repeat(40)});
 }
 return found;
}

/** The log is on another server. It gets no token, and only GitHub's own two storage names are allowed. */
export function logAddress(location){
 let url;try{url=new URL(location)}catch{throw new Refused(502,'No log')}
 need(url.protocol==='https:'&&!url.username&&!url.password&&!url.port&&/\.(blob\.core\.windows\.net|actions\.githubusercontent\.com)$/.test(url.hostname),502,'Unexpected log address');
 return url;
}
/** The lines around the last error, without times and colors. */
export function logEnd(raw,most=10){
 const lines=raw.split(/\r?\n/).map(l=>l.replace(/^\uFEFF?\d{4}-\d\d-\d\dT[\d:.]+Z ?/,'').replace(/\u001B\[[0-9;]*[A-Za-z]/g,'').trimEnd()).filter(Boolean);
 const error=lines.findLastIndex(l=>l.startsWith('##[error]')),end=error<0?lines.length:error+1;
 return lines.slice(Math.max(0,end-most),end).filter(l=>!/^##\[(end)?group\]/.test(l)).map(l=>l.replace(/^##\[error\]/,'').slice(0,400));
}
/** Only the end is kept, however long the log is. Reading stops at 64 MiB. */
export async function lastBytes(stream,keep=64*1024){
 let kept=Buffer.alloc(0),total=0;
 for await(const part of stream){total+=part.length;kept=Buffer.concat([kept,part]);if(kept.length>keep*2)kept=kept.subarray(-keep);if(total>64*1024*1024)break}
 return kept.subarray(-keep).toString('utf8');
}
/** The account's own picture, and nothing else from that host. */
export function pictureAddress(user){
 let url;try{url=new URL(user?.avatar_url)}catch{return null}
 return url.protocol==='https:'&&url.hostname==='avatars.githubusercontent.com'&&!url.port&&!url.username&&url.pathname==='/u/'+user.id?new URL(url.origin+url.pathname+'?s=96'):null;
}
