import React,{useEffect,useRef,useState} from 'react';
import {Avatar,Icon,Mark,More,Notice,Outside,Row,Rows} from './parts.jsx';
import {ago,grouped,pullKey,shortName} from './needs.js';
import {changedFiles,issuePage,licenseOf,newestRelease,pullPage,repoDetails,repoFacts,resultMark,resultWords,runPage,stageOf} from './pages.js';
import CodeExplorer from './CodeExplorer.jsx';

const visit=url=>window.open(url,'_blank','noopener,noreferrer');
const refused='GitHub did not share this. Your token may not allow it.';
/** Reads one page, keeps the old one while it is read again, and forgets answers that come too late. */
function useRead(read,key,again,onLost){
 const [state,setState]=useState({key:null,value:null,error:null});
 useEffect(()=>{
  let active=true;
  read().then(value=>active&&setState({key,value,error:null}),e=>{if(!active)return;if(e?.status===401)onLost();setState(s=>({key,value:s.key===key?s.value:null,error:e?.status?'GitHub did not share this. It may be gone, or your token may not allow it.':'No connection. Try again when you are back online.'}))});
  return()=>{active=false};
 },[key,again]);
 return state.key===key?state:{value:null,error:null};
}
const Steps=({steps,none})=>!steps?<p className="soft">{refused}</p>:!steps.length?<p className="soft">{none}</p>:<ul className="steps">{steps.map((s,i)=><li key={i}><Mark mark={s.mark} size={22}/><span>{s.name}</span><small>{s.note}</small></li>)}</ul>;
const Talk=({said,none})=>!said?<p className="soft">GitHub did not share the comments.</p>:!said.length?<p className="soft">{none}</p>:<ul className="talk">{said.map((s,i)=><li key={i}><strong>{s.who}</strong> <small>{ago(s.at)}</small><p>{s.text}</p></li>)}</ul>;

/** The frame around every page at the right: a way back, the menu, the picture, the title, the content and the actions. */
export function Panel({label,over,title,facts,back,menu=[],profile,children,foot,message,wrong,deep}){
 const head=useRef(null);
 useEffect(()=>{if(!matchMedia('(min-width:850px)').matches)head.current?.focus()},[]);
 return <section className="panel" aria-label={label??title}>
  <div className="panel-top"><button type="button" className={'round plain back'+(deep?' deep':'')} aria-label="Back" onClick={back}><Icon name="back" size={24}/></button><span className="grow"/><More entries={menu}/>{profile}</div>
  <div className="panel-head">{over&&<p className="over">{over}</p>}<h2 ref={head} tabIndex={-1}>{title}</h2>{facts}</div>
  <div className="panel-body">{message&&<Notice good={!wrong}>{message}</Notice>}{children}</div>
  {foot&&<div className="foot">{foot}</div>}
 </section>;
}

function Files({request,at,back,profile,again,onLost}){
 const {value,error}=useRead(()=>changedFiles(request,at.repo,at.number),at.repo+'/'+at.number+'/files',again,onLost);
 const [open,setOpen]=useState(null);
 const lines=open?.patch?.split('\n')??[];
 return <Panel deep over={shortName(at.repo)+' #'+at.number} title={open?open.name.split('/').at(-1):'Changed files'} back={open?()=>setOpen(null):back} profile={profile} facts={open&&<p className="path">{open.name}</p>}>
  {error&&<p className="error" role="alert">{error}</p>}{!value&&!error&&<p className="soft" role="status">Reading from GitHub…</p>}
  {open?open.patch?<pre className="code" tabIndex={0} aria-label="The change">{lines.slice(0,3000).map((l,i)=><span key={i} className={l[0]==='+'?'plus':l[0]==='-'?'minus':l.startsWith('@@')?'place':undefined}>{l||' '}</span>)}</pre>:<p className="soft">GitHub does not show this change as text.</p>
  :value&&(value.length?<ul className="files">{value.map(f=><li key={f.name}><button type="button" onClick={()=>setOpen(f)}><Icon name="file"/><span>{f.name}</span><small aria-label={`${f.added} lines added, ${f.removed} removed`}>+{grouped(f.added)} −{grouped(f.removed)}</small></button></li>)}</ul>:<p className="soft">No files changed.</p>)}
  {!open&&value?.length===100&&<p className="soft">Only the first 100 files are shown.</p>}{lines.length>3000&&<p className="soft">Only the first 3,000 lines are shown.</p>}
 </Panel>;
}

export function ItemPage({request,readLog,at,again,needs,canChange,busy,message,back,go,ask,profile,onLost}){
 const read=()=>at.kind==='pull'?pullPage(request,at.repo,at.number):at.kind==='issue'?issuePage(request,at.repo,at.number):runPage(request,at.repo,at.number);
 if(at.kind==='changes')return <Files request={request} at={at} back={()=>go({...at,kind:'pull'})} profile={profile} again={again} onLost={onLost}/>;
 return <Loaded key={at.repo+at.kind+at.number} {...{read,readLog,at,again,needs,canChange,busy,message,back,go,ask,profile,onLost}}/>;
}
function LastLines({read,name,again,onLost}){
 const {value,error}=useRead(read,name,again,onLost);
 if(value?.length)return <><h3>Last lines</h3><pre className="code log" tabIndex={0} aria-label="The end of the log">{value.map((l,i)=><span key={i}>{l}</span>)}</pre></>;
 return <p className="soft" role="status">{value||error?'GitHub did not share the log.':'Reading the last lines…'}</p>;
}
function Loaded({read,readLog,at,again,needs,canChange,busy,message,back,go,ask,profile,onLost}){
 const {value:page,error}=useRead(read,at.repo+'/'+at.kind+'/'+at.number,again,onLost);
 const name=shortName(at.repo),common={back,profile,message,deep:at.place!=='home'};
 if(!page)return <Panel {...common} title={at.kind==='pull'?'Pull request #'+at.number:at.kind==='issue'?'Issue #'+at.number:'Check'} over={name} foot={error&&<Outside href={`https://github.com/${at.repo}/${at.kind==='pull'?'pull':at.kind==='issue'?'issues':'actions/runs'}/${at.number}`}>Open on GitHub</Outside>}>{error?<p className="error" role="alert">{error}</p>:<p className="soft" role="status">Reading from GitHub…</p>}</Panel>;
 if(page.kind==='pull'){
  const open=page.state==='ready'||page.state==='draft',ready=page.state==='ready'&&page.conflicts!==true,known=needs?.checks.get(pullKey(page.repo,page.number));
  return <Panel {...common} over={`${name} · pull request ${page.number} · ${page.state}`} title={page.title} facts={<p className="path">{page.from} → {page.base}</p>}
   menu={[['Open on GitHub',()=>visit(page.url)],...(!canChange||page.state==='merged'?[]:open?[['Close without merging',()=>ask({sheet:'close',page})]]:[['Open again',()=>ask({sheet:'open',page})]])]}
   foot={<>{canChange&&ready&&<button type="button" className="main" disabled={busy} onClick={()=>ask({sheet:'merge',page})}>Merge</button>}{canChange&&<button type="button" className={ready?'quiet':'main'} disabled={busy} onClick={()=>ask({sheet:'comment',page})}>Comment</button>}<Outside href={page.url} className={canChange?'text':'main'}>Open on GitHub</Outside></>}>
   {page.conflicts&&open&&<Notice>This has conflicts with {page.base}. They have to be solved before it can be merged.</Notice>}
   {page.state==='draft'&&<p className="soft">This is a draft. It is still being worked on.</p>}
   <h3>Checks</h3>{!page.checks&&known!==undefined?<Steps steps={[{mark:known?'passed':'failed',name:'All checks together',note:known?'Passed':'Failed'}]}/>:<Steps steps={page.checks} none="No checks ran for this."/>}
   <h3>What it does</h3><p className="body">{page.body||'No description.'}</p>
   <button type="button" className="link" onClick={()=>go({...at,kind:'changes'})}>{page.files===1?'Read the changed file':`Read the ${grouped(page.files)} changed files`}</button>
   <h3>Comments</h3><Talk said={page.comments} none="No comments yet."/>
  </Panel>;
 }
 if(page.kind==='issue')return <Panel {...common} over={[`${name} · issue ${page.number}`,page.open?'open':'closed',...page.labels].join(' · ')} title={page.title} menu={[['Open on GitHub',()=>visit(page.url)]]}
  foot={<>{canChange&&<button type="button" className="main" disabled={busy} onClick={()=>ask({sheet:'comment',page})}>Comment</button>}{canChange&&<button type="button" className="quiet" disabled={busy} onClick={()=>ask({sheet:page.open?'close':'open',page})}>{page.open?'Close issue':'Open again'}</button>}<Outside href={page.url} className={canChange?'text':'main'}>Open on GitHub</Outside></>}><Talk said={page.said}/></Panel>;
 return <Panel {...common} over={[name,page.branch,ago(page.at)].filter(Boolean).join(' · ')} title={page.title}
  foot={<>{canChange&&page.mark==='failed'&&<button type="button" className="main" disabled={busy} onClick={()=>ask({sheet:'again',page})}>Run again</button>}<Outside href={page.url}>Open on GitHub</Outside></>}>
  <h3>{page.mark==='failed'?'Steps':'Jobs'}</h3><Steps steps={page.steps} none="GitHub lists no steps."/>
  {page.job?<LastLines read={()=>readLog(page.repo,page.job)} name={page.repo+'/log/'+page.job} again={again} onLost={onLost}/>:page.mark==='failed'&&<p className="soft">GitHub did not share the log.</p>}
 </Panel>;
}

const tabs=['Pull requests','Issues','Checks','Releases','Branches','Commits'];
export function RepoPage({request,repo,again,needs,canChange,canManage,message,back,go,ask,at,profile,onLost}){
 const [tab,setTab]=useState(tabs[0]),full=repo.full_name,{value:d,error}=useRead(()=>repoDetails(request,full),full,again,onLost);
 useEffect(()=>setTab(tabs[0]),[full]);
 const open=(kind,number)=>()=>go({place:at.place,repo:full,kind,number});
 const rows={
  'Pull requests':[d?.pulls,'No pull requests are open.',p=>{const k=needs?.checks.get(pullKey(full,p.number));return {key:p.number,mark:k===false?'failed':'waiting',title:p.title,note:'#'+p.number+(k===undefined?'':k?' · checks passed':' · checks failed')+(p.draft?' · draft':''),onClick:open('pull',p.number)}}],
  Issues:[d?.issues,'No issues are open.',i=>({key:i.number,mark:'waiting',title:i.title,note:`#${i.number} · ${ago(i.updated_at)}`,onClick:open('issue',i.number)})],
  Checks:[d?.runs,'No checks have run yet.',r=>({key:r.id,mark:resultMark(r.conclusion),title:`${r.name||'Workflow'} ${resultWords(r.conclusion,r.status).toLowerCase()}`,note:[r.head_branch,ago(r.created_at)].filter(Boolean).join(' · '),onClick:open('run',r.id)})],
  Releases:[d?.releases,'Nothing has been released yet.',r=>({key:r.id,mark:r.draft?'quiet':'passed',title:r.name||r.tag_name,note:[r.tag_name,r.draft?'draft':r.prerelease?'test release':'released',ago(r.published_at??r.created_at)].join(' · '),href:r.html_url})],
  Branches:[d?.branches,'Nothing here yet.',b=>({key:b.name,mark:'quiet',title:b.name,note:b.protected?'Protected':'Not protected'})],
  Commits:[d?.commits,'Nothing here yet.',c=>({key:c.sha,mark:'quiet',title:(c.commit?.message??'').split('\n')[0],note:`${c.sha?.slice(0,7)} · ${ago(c.commit?.author?.date)}`,href:c.html_url})],
 };
 const [list,none,row]=rows[tab];
 const stage=stageOf(repo)??'Not set';
 return <Panel title={repo.name} back={back} profile={profile} message={message}
  menu={[...(canChange&&repo.has_issues!==false?[['New issue',()=>ask({sheet:'issue'})]]:[]),...(canManage?[['Set the stage',()=>ask({sheet:'stage'})],['Archive repository',()=>ask({sheet:'archive'})],['Delete repository',()=>ask({sheet:'delete'}),true]]:[])]}
  facts={<><p className="about">{repo.description||'No description yet.'}</p><dl className="facts"><div><dt>License</dt><dd>{licenseOf(repo)}</dd></div><div><dt>Stage</dt><dd>{canManage?<button type="button" onClick={()=>ask({sheet:'stage'})} aria-label={`Stage: ${stage}. Change`}>{stage}<Icon name="edit" size={15}/></button>:stage}</dd></div><div><dt>Release</dt><dd>{d||error?newestRelease(d?.releases):'Reading…'}</dd></div></dl></>}
  foot={<><button type="button" className="main" onClick={()=>go({place:at.place,repo:full,kind:'files'})}>Browse files</button><Outside href={'https://github.com/'+full}>Open on GitHub</Outside></>}>
  <div className="tabs" role="tablist" aria-label="Parts of the repository" onKeyDown={e=>{const move={ArrowRight:1,ArrowLeft:-1}[e.key];if(!move)return;e.preventDefault();const next=tabs[(tabs.indexOf(tab)+move+tabs.length)%tabs.length];setTab(next);e.currentTarget.querySelector(`[data-tab="${next}"]`)?.focus()}}>{tabs.map(t=><button type="button" role="tab" key={t} data-tab={t} aria-selected={t===tab} tabIndex={t===tab?0:-1} onClick={()=>setTab(t)}>{t}</button>)}</div>
  {!d?<p className={error?'error':'soft'} role={error?'alert':'status'}>{error??'Reading from GitHub…'}</p>:!list?<p className="soft">{refused}</p>:!list.length?<p className="soft">{none}</p>:<Rows label={tab}>{list.map(x=>{const {key,...r}=row(x);return <Row key={key} {...r}/>})}</Rows>}
  <p className="soft">{repoFacts(repo)}{repo.default_branch?' · '+repo.default_branch:''}</p>
 </Panel>;
}
export const FilesPage=({token,repo,back,profile})=><CodeExplorer key={repo.full_name} token={token} repo={repo} back={back} profile={profile}/>;

export const ABILITIES=[['read','Read code and files','Used by Repositories','Contents: read'],['merge','Merge pull requests','Used by Home','Contents: write and Pull requests: write'],['write','Write comments and issues','Used by Home','Issues: write and Pull requests: write'],['rerun','Run checks again','Used by Home','Actions: write'],['stage','Set the stage of a repository','Used by Repositories','Administration: write'],['alerts','See security alerts','Used by Home','Dependabot alerts: read'],['inbox','Read your inbox','Used by Inbox',null]];
export function TokenPage({may,ends,busy,error,manage,back,check,change,profile}){
 useEffect(()=>{if(!Object.keys(may).length)check()},[]);
 return <Panel deep title="What your token can do" facts={<p className="about">{ends?'Ends on '+ends:'GitHub gives no end date'}</p>} back={back} profile={profile} message={error} wrong
  foot={<><button type="button" className="main" onClick={change}>Change the token</button><button type="button" className="quiet" disabled={busy} onClick={check}>{busy?'Checking…':'Check again'}</button></>}>
  <ul className="able">{ABILITIES.map(([id,label,used,needs])=><li key={id}><Mark mark={may[id]===true?'passed':may[id]===false?'locked':'quiet'} size={26}/><span><strong>{label}</strong><small>{may[id]===true?used:may[id]===false?needs?`Needs “${needs}”`:'Needs a classic token':busy?'Checking…':'Not known yet'}</small></span></li>)}</ul>
  <p className="soft">{manage?'The app asks GitHub with requests that cannot change anything.':'The app is read only, so only reading was checked. You can allow changes in Settings.'}</p>
 </Panel>;
}
export {Avatar};
