// What the pages for one repository, pull request, issue and run show. The same rules as Actions.kt on Android.
import {repoPath} from './api.js';

export const STAGES=['Planning','Development','Alpha','Beta','Candidate','Stable','Anchor'];
export const licenseOf=repo=>{const id=repo.license?.spdx_id;return !repo.license?'None':id&&id!=='NOASSERTION'?id:'Not recognized'};
/** Null when no topic says it, or when topics disagree. The app never guesses a stage. */
export function stageOf(repo){const found=STAGES.filter(s=>(repo.topics??[]).includes('stage-'+s.toLowerCase()));return found.length===1?found[0]:null}
export const newestRelease=releases=>!releases?'Not shared':releases.find(r=>!r.draft)?.tag_name??'None yet';
export const repoFacts=repo=>[repo.private?'Private':'Public',repo.language,repo.archived?'Archived':null].filter(Boolean).join(' · ');

/** GitHub text without its markup. The links stay on GitHub. */
export function plain(markdown,limit=3000){
 const text=String(markdown??'').replaceAll('\r','').replace(/<!--[\s\S]*?-->/g,'').replace(/!\[[^\]]*\]\([^)]*\)/g,'').replace(/\[([^\]]+)\]\([^)]*\)/g,'$1')
  .replace(/^ {0,3}#{1,6}\s+/gm,'').replace(/^(\s*)[-*+]\s+/gm,'$1• ').replaceAll('**','').replaceAll('`','').replace(/<\/?[A-Za-z][^>]*>/g,'').replace(/\n{3,}/g,'\n\n').trim();
 return text.length<=limit?text:text.slice(0,limit).trimEnd()+'…';
}
export const resultMark=c=>c==='success'?'passed':['failure','timed_out','startup_failure'].includes(c)?'failed':'quiet';
export function resultWords(conclusion,status){
 if(conclusion==='success')return 'Passed';
 if(resultMark(conclusion)==='failed')return 'Failed';
 const word=(conclusion||status||'running').replaceAll('_',' ');
 return word[0].toUpperCase()+word.slice(1);
}
/** GitHub names a borrowed step after its exact version: "Run actions/checkout@3d3c42e…". The version says nothing to a person. */
export const stepName=name=>(name??'').replace(/^((?:Post )?Run [\w.-]+\/[\w./-]+)@[\w.-]+$/,'$1')||'Check';
/** What failed comes first. Everything else keeps its order. */
export const failedFirst=steps=>[...steps].sort((a,b)=>(b.mark==='failed')-(a.mark==='failed'));
const step=i=>({mark:resultMark(i.conclusion),name:stepName(i.name),note:resultWords(i.conclusion,i.status)});
const said=(c,extra='')=>({who:(c.user?.login||'Someone')+extra,at:c.created_at,text:plain(c.body)});
const positive=n=>{if(!Number.isSafeInteger(n)||n<=0)throw Error('Invalid number');return n};
/** A refused part stays null, so that it is never shown as an empty one. Only a lost sign-in ends the page. */
const optional=promise=>promise.catch(e=>{if(e?.status===401)throw e;return null});
const comments=(request,repo,n)=>optional(request(`${repoPath(repo)}/issues/${n}/comments?per_page=100`).then(list=>list.map(c=>said(c))));

export async function pullPage(request,repo,number){
 const p=await request(repoPath(repo)+'/pulls/'+positive(number)),sha=p.head?.sha??'';
 if(!/^[a-f0-9]{40}$/.test(sha))throw Error('Invalid commit identity');
 const [checks,talk]=await Promise.all([optional(request(`${repoPath(repo)}/commits/${sha}/check-runs?per_page=50`).then(d=>failedFirst(d.check_runs.map(step)))),comments(request,repo,number)]);
 return {kind:'pull',repo,number,title:p.title||'Pull request #'+number,state:p.merged?'merged':p.state!=='open'?'closed':p.draft?'draft':'ready',sha,from:p.head.ref??'',base:p.base?.ref??'',files:p.changed_files??0,body:plain(p.body),conflicts:p.mergeable==null?null:!p.mergeable,checks,comments:talk,url:p.html_url};
}
export async function issuePage(request,repo,number){
 const i=await request(repoPath(repo)+'/issues/'+positive(number)),talk=await comments(request,repo,number);
 const first=said(i,' opened this');if(!first.text)first.text='No description.';
 return {kind:'issue',repo,number,title:i.title||'Issue #'+number,open:i.state==='open',labels:(i.labels??[]).map(l=>l.name).slice(0,3),said:talk&&[first,...talk],url:i.html_url};
}
/** Without the log. The page asks for it afterwards with `job`, so that the steps show at once. */
export async function runPage(request,repo,run){
 const path=`${repoPath(repo)}/actions/runs/${positive(run)}`;
 const [r,jobs]=await Promise.all([request(path),optional(request(path+'/jobs?per_page=50').then(d=>d.jobs))]);
 const failed=jobs?.find(j=>resultMark(j.conclusion)==='failed');
 return {kind:'run',repo,run,title:(r.name||'Workflow')+' '+resultWords(r.conclusion,r.status).toLowerCase(),branch:r.head_branch??'',at:r.created_at,mark:resultMark(r.conclusion),
  steps:jobs&&failedFirst((failed?(failed.steps??[]).filter(s=>s.conclusion!=='skipped'):jobs).map(step)),job:failed?.id??null,url:r.html_url};
}
export const changedFiles=async(request,repo,number)=>(await request(`${repoPath(repo)}/pulls/${positive(number)}/files?per_page=100`)).map(f=>({name:f.filename,added:f.additions,removed:f.deletions,patch:f.patch||null}));

/** Everything the repository page lists. Each part is null when GitHub refuses it. */
export async function repoDetails(request,repo){
 const path=repoPath(repo);
 const list=(end,pick=d=>d)=>optional(request(path+end).then(d=>{const v=pick(d);if(!Array.isArray(v))throw Error('Invalid list');return v}));
 const [pulls,issues,runs,releases,branches,commits]=await Promise.all([
  list('/pulls?state=open&sort=updated&direction=desc&per_page=30'),
  // GitHub lists pull requests as issues too.
  list('/issues?state=open&sort=updated&direction=desc&per_page=50',d=>d.filter(i=>!i.pull_request)),
  list('/actions/runs?per_page=10',d=>d.workflow_runs),list('/releases?per_page=20'),list('/branches?per_page=20'),list('/commits?per_page=10'),
 ]);
 return {pulls,issues,runs,releases,branches,commits};
}

// ---- Where the person is. It stands in the address, so Back and bookmarks work.
export const PLACES=['home','repos','activity','inbox','settings'];
const KINDS=['pull','issue','run','changes','files'];
export function readPlace(hash){
 const [place,owner,name,kind,number]=String(hash??'').replace(/^#/,'').split('/');
 const at={place:PLACES.includes(place)?place:'home',repo:null,kind:null,number:null};
 if(place==='settings'&&owner==='token')return {...at,kind:'token'};
 if(!owner||!name)return at;
 try{repoPath(owner+'/'+name)}catch{return at}
 at.repo=owner+'/'+name;
 if(kind==='files')return {...at,kind};
 const n=Number(number);
 return KINDS.includes(kind)&&Number.isSafeInteger(n)&&n>0?{...at,kind,number:n}:at;
}
export const placeHash=({place,repo,kind,number})=>'#'+[place,repo,kind,number].filter(Boolean).join('/');

const events={PushEvent:'Pushed commits',CreateEvent:'Created a branch, tag or repository',DeleteEvent:'Deleted a branch or tag',ReleaseEvent:'Release updated',ForkEvent:'Forked repository',WatchEvent:'Starred repository',PullRequestReviewEvent:'Reviewed pull request',PullRequestReviewCommentEvent:'Commented on pull request'};
const did={opened:'Opened',closed:'Closed',reopened:'Reopened'};
export function eventRow(e){
 const p=e.payload??{},part=p.pull_request??p.issue,number=part?.number??p.number,isPull=/^PullRequest/.test(e.type)||Boolean(p.issue?.pull_request),isIssue=/^Issue/.test(e.type)&&!isPull;
 const what=(e.type==='PullRequestEvent'?did[p.action]?did[p.action]+' pull request':'Pull request updated':e.type==='IssuesEvent'?did[p.action]?did[p.action]+' issue':'Issue updated':e.type==='IssueCommentEvent'?(isPull?'Commented on a pull request':'Commented on an issue'):events[e.type]??'Repository activity')+(number>0?' #'+number:'');
 return {title:part?.title||what,what:part?.title?what:null,repo:e.repo?.name??'',at:e.created_at,item:number>0&&(isPull||isIssue)?{repo:e.repo?.name,kind:isPull?'pull':'issue',number}:null};
}
