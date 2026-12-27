import React,{useCallback,useEffect,useMemo,useRef,useState} from 'react';
import {createRoot} from 'react-dom/client';
import {createApi,SERVER_SESSION,serverCall,sessionRequest} from './api.js';
import {loadTheme,saveTheme,applyTheme} from './theme.js';
import {ago,coverage,complete,draftLine,grouped,headline,loadNeeds,ownedRepos,shortName,summary} from './needs.js';
import {eventRow,placeHash,readPlace,repoFacts,stageOf} from './pages.js';
import {AppMark,Avatar,Icon,IdentityMark,Mark,Notice,Outside,Pass,Row,Rows,State} from './parts.jsx';
import {FilesPage,ItemPage,RepoPage,TokenPage} from './Detail.jsx';
import Sheets from './Sheets.jsx';
import './style.css';

const places=[['home','Home','Home'],['repos','Repos','Repositories'],['activity','Activity','Activity'],['inbox','Inbox','Inbox'],['settings','Settings','Settings']];
const LIST='/user/repos?sort=updated&affiliation=owner,collaborator,organization_member',STALE=10*60*1000;
const connectErrors={400:'That is not a GitHub token. Copy it again.',401:'GitHub did not accept this token. Check it and try again.',403:'This GitHub account may not use this server.',429:'Too many tries. Wait a minute, then try again.'};
const endWords=raw=>{const d=/^\d{4}-\d\d-\d\d/.exec(raw??'')?.[0];return d?new Date(d+'T00:00:00Z').toLocaleDateString('en-US',{year:'numeric',month:'long',day:'numeric',timeZone:'UTC'}):null};

function usePlace(){
 const [at,setAt]=useState(()=>readPlace(location.hash));
 useEffect(()=>{const read=()=>setAt(readPlace(location.hash));addEventListener('hashchange',read);return()=>removeEventListener('hashchange',read)},[]);
 return [at,useCallback(next=>{const hash=placeHash(next);if(location.hash!==hash)location.hash=hash;setAt(readPlace(hash))},[])];
}
const wideNow=()=>matchMedia('(min-width:1100px)').matches;
function useWide(){
 const [wide,setWide]=useState(wideNow);
 useEffect(()=>{const m=matchMedia('(min-width:1100px)'),read=()=>setWide(m.matches);m.addEventListener('change',read);return()=>m.removeEventListener('change',read)},[]);
 return wide;
}

const Entry=({children})=><div className="connect"><div className="connect-art"><Pass/></div><main><div className="connect-in"><div className="brand big"><AppMark size={52}/>GitHub Access</div>{children}</div></main></div>;
/** The first step. The gate in front of this server does the rest and leads back to the same place. */
const signInHref=()=>'/sign-in/start?to='+encodeURIComponent('/'+(/^#[A-Za-z0-9_.\-/]{1,600}$/.test(location.hash)?location.hash:''));
const SignIn=()=><Entry><h1>Your code is waiting</h1><p>Sign in with your GoreeCloud account to see what needs you.</p><a className="main with-identity" href={signInHref()} onClick={e=>{e.currentTarget.href=signInHref()}}><IdentityMark/>Continue with Identity</a></Entry>;

function Connect({mode,onConnected,message,identity}){
 const [draft,setDraft]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState(message);
 async function connect(){
  if(busy||!draft.trim())return;
  setBusy(true);setError(null);
  try{await sessionRequest('POST',{token:draft.trim()});setDraft('');onConnected()}
  catch(e){setError(connectErrors[e.status]??(e.status?'The server could not finish this. Try again in a minute.':'No connection. Try again when you are back online.'))}
  finally{setBusy(false)}
 }
 return <Entry>{identity&&<p className="step-done"><Mark mark="passed" size={22}/>Signed in with Identity</p>}<h1>Connect your GitHub</h1><p>You do this once. The server encrypts your token, and this browser never keeps it.</p>
  {mode==='unavailable'?<Notice>Sign-in is not set up on this server yet.</Notice>:<form onSubmit={e=>{e.preventDefault();connect()}}><label htmlFor="token">GitHub access token</label>{error&&<p id="token-error" className="error" role="alert">{error}</p>}<input id="token" type="password" autoComplete="off" placeholder="Paste your token" aria-describedby={error?'token-error':undefined} value={draft} onChange={e=>setDraft(e.target.value)}/><button className="main" disabled={busy||!draft.trim()}>{busy?'Connecting…':'Connect GitHub'}</button></form>}
  <p><Outside href="https://github.com/settings/tokens" className="text">Create a token on GitHub</Outside>{identity&&<a className="text" href="/sign-in/out">Sign out</a>}</p>
 </Entry>;
}

function App(){
 const [theme,setTheme]=useState(loadTheme);
 useEffect(()=>{applyTheme(theme);saveTheme(theme)},[theme]);
 const [mode,setMode]=useState('checking'),[token,setToken]=useState(''),[ended,setEnded]=useState(null),[identity,setIdentity]=useState(false);
 const [at,go]=usePlace(),wide=useWide();
 const [user,setUser]=useState(null),[repos,setRepos]=useState([]),[needs,setNeeds]=useState(null),[progress,setProgress]=useState([0,0]),[loading,setLoading]=useState(false),[error,setError]=useState(null),[refresh,setRefresh]=useState(0);
 const [events,setEvents]=useState(undefined),[issues,setIssues]=useState(null),[inbox,setInbox]=useState(undefined);
 const [query,setQuery]=useState(''),[filter,setFilter]=useState('All'),[byName,setByName]=useState(false);
 const [manage,setManage]=useState(true),[asked,setAsked]=useState(null),[busy,setBusy]=useState(false),[sheetError,setSheetError]=useState(null),[message,setMessage]=useState(null);
 const [may,setMay]=useState({}),[ends,setEnds]=useState(null),[mayBusy,setMayBusy]=useState(false),[mayError,setMayError]=useState(null);
 const search=useRef(null),readAt=useRef(0),connected=Boolean(token&&user);
 const request=useMemo(()=>token?createApi(token).request:null,[token]);
 const again=()=>setRefresh(n=>n+1);

 const enter=useCallback(r=>{setIdentity(r.identity===true);setMode(r.identity&&!r.signedIn?'sign-in':r.identity&&!r.allowed?'refused':'ready');if(r.connected)setToken(SERVER_SESSION);return r},[]);
 const check=useCallback(()=>{setMode('checking');sessionRequest().then(enter,e=>setMode(e.status===503?'unavailable':'offline'))},[]);
 useEffect(check,[]);
 const forget=useCallback(words=>{setToken('');setUser(null);setRepos([]);setNeeds(null);setProgress([0,0]);setEvents(undefined);setInbox(undefined);setIssues(null);setError(null);setQuery('');setManage(true);setAsked(null);setMessage(null);setMay({});setEnds(null);setMayError(null);setEnded(words)},[]);
 // Either GitHub ended the token or GoreeCloud Identity ended the sign-in. The server knows which one.
 const lost=useCallback(()=>{forget('GitHub ended this sign-in. Connect again.');sessionRequest().then(enter,()=>{})},[forget,enter]);

 useEffect(()=>{
  if(!token)return;let active=true;const api=createApi(token);
  setLoading(true);setError(null);readAt.current=Date.now();
  (async()=>{
   try{
    const u=await api.request('/user'),list=await api.pages(LIST);
    if(!active)return;setUser(u);setRepos(list);
    const n=await loadNeeds(api.request,u.login,ownedRepos(list,u.login),(...p)=>active&&setProgress(p));
    if(active)setNeeds(n);
   }catch(e){if(active){if(e?.status===401)lost();else setError(e?.status?'GitHub did not answer as expected. This may be out of date.':'No connection. This may be out of date.')}}
   finally{if(active)setLoading(false)}
  })();
  return()=>{active=false};
 },[token,refresh]);
 // The connection came back: look again without being asked.
 useEffect(()=>{if(mode!=='offline')return;addEventListener('online',check);return()=>removeEventListener('online',check)},[mode]);
 // Home answers "what needs me now", so an old answer is read again when the person comes back.
 useEffect(()=>{const back=()=>{if(document.visibilityState==='visible'&&token&&Date.now()-readAt.current>=STALE)again()};document.addEventListener('visibilitychange',back);return()=>document.removeEventListener('visibilitychange',back)},[token]);
 // Activity and inbox are read when they are opened, so that Home stays quick.
 useEffect(()=>{
  if(!connected)return;let active=true;const set=fn=>v=>active&&fn(v),fail=fn=>e=>{if(!active)return;if(e?.status===401)lost();else fn(e?.status??0)};
  if(at.place==='activity'){
   request('/users/'+encodeURIComponent(user.login)+'/events?per_page=30').then(set(setEvents),fail(()=>setEvents(null)));
   request('/search/issues?q='+encodeURIComponent('user:'+user.login+' is:open is:issue')+'&per_page=1').then(d=>active&&setIssues(d.total_count),()=>{});
  }
  if(at.place==='inbox')request('/notifications?per_page=50').then(set(setInbox),fail(setInbox));
  return()=>{active=false};
 },[at.place,connected,refresh]);
 useEffect(()=>setMessage(null),[at.repo,at.kind,at.number]);

 const repoNamed=name=>repos.find(r=>r.full_name.toLowerCase()===name?.toLowerCase());
 const first=wide&&at.place==='home'&&!at.repo?needs?.items.find(i=>!i.alert):null;
 const shown=first?{place:'home',repo:first.repo,kind:first.kind,number:first.number??first.run}:at,shownRepo=repoNamed(shown.repo);
 const canChange=manage&&Boolean(shownRepo)&&!shownRepo.archived,canManage=canChange&&shownRepo.permissions?.admin===true;
 const ask=next=>{setSheetError(null);setMessage(null);setAsked(next)};
 const closeSheet=()=>{setAsked(null);setSheetError(null)};
 async function work(run,done){
  if(!manage||busy)return;setBusy(true);setSheetError(null);
  try{await run();setAsked(null);setMessage(done??null);again()}
  catch(e){if(e?.status===401)lost();else setSheetError(e?.status?e.message:'No connection. Check on GitHub whether it still happened before you try again.')}
  finally{setBusy(false)}
 }
 const act=(ability,input,done)=>work(async()=>{
  try{
   const answer=await serverCall('/api/act',{...input,repo:shownRepo.full_name,id:shownRepo.id});
   setMay(m=>({...m,[ability]:true}));
   // GitHub's list needs a moment before it knows a new issue, so the issue itself is opened.
   if(input.kind==='issue'&&answer.number)go({place:shown.place,repo:shownRepo.full_name,kind:'issue',number:answer.number});
   if(answer.topics)setRepos(list=>list.map(r=>r.id===shownRepo.id?{...r,topics:answer.topics}:r));
  }catch(e){if(e?.status===403)setMay(m=>({...m,[ability]:false}));throw e}
 },done);
 const api=token?createApi(token,fetch,manage):null;
 const leave=()=>go({place:shown.place});
 const create={
  make:(name,about,hidden)=>work(()=>api.create(name,about,hidden)),
  archive:r=>work(()=>api.archive(r.full_name,r.id),r.name+' is archived.'),
  remove:(r,typed)=>work(async()=>{await api.remove(r.full_name,typed,r.id);setRepos(list=>list.filter(x=>x.id!==r.id));leave()}),
  disconnect:async()=>{if(busy)return;setBusy(true);setSheetError(null);try{await sessionRequest('DELETE');forget(null);go({place:'home'})}catch{setSheetError('Your sign-in could not be removed. Try again.')}finally{setBusy(false)}},
 };
 async function checkToken(){
  const target=ownedRepos(repos,user?.login)[0];
  if(mayBusy)return;if(!target){setMayError('There is no repository of yours to ask about.');return}
  setMayBusy(true);setMayError(null);
  try{const r=await serverCall('/api/abilities',{repo:target.full_name,changes:manage});setMay(m=>({...m,...r.may}));setEnds(endWords(r.ends))}
  catch(e){if(e?.status===401)lost();else setMayError(e?.status?'GitHub did not answer as expected.':'No connection. Try again when you are back online.')}
  finally{setMayBusy(false)}
 }

 if(mode==='checking')return <div className="opening" role="status" aria-label="Opening GitHub Access"><AppMark size={104}/></div>;
 if(mode==='offline')return <div className="alone"><State badge="cross" title="No connection" text="Your sign-in is safe on the server. Try again when you are back online."><button type="button" className="main" onClick={check}>Try again</button></State></div>;
 if(mode==='sign-in')return <SignIn/>;
 if(mode==='refused')return <div className="alone"><State badge="lock" title="Not for this account" text="This GoreeCloud account may not use GitHub Access here. The person who runs the server can allow it."><a className="main" href="/sign-in/out">Use another account</a></State></div>;
 if(!token)return <Connect identity={identity} mode={mode} message={ended} onConnected={()=>{setEnded(null);setToken(SERVER_SESSION)}}/>;
 if(!user&&!loading&&error)return <div className="alone"><State badge="cross" title={error.startsWith('No')?'No connection':'GitHub did not answer'} text="Your sign-in is safe on the server. Try again in a moment."><button type="button" className="main" onClick={again}>Try again</button><button type="button" className="text" onClick={create.disconnect}>Use another token</button></State></div>;

 const profile=<button type="button" className="profile" aria-label="Your profile and settings" onClick={()=>go({place:'settings'})}><Avatar login={user?.login}/></button>;
 const open=shown.repo||shown.kind==='token',quiet=at.place==='home'&&needs&&!needs.items.length&&complete(needs)&&!error;
 const found=repos.filter(r=>(filter==='All'||(filter==='Archived'?r.archived:!r.archived&&r.private===(filter==='Private')))&&(!query.trim()||(r.full_name+' '+(r.description??'')).toLowerCase().includes(query.trim().toLowerCase())));
 if(byName)found.sort((a,b)=>a.name.localeCompare(b.name));
 const field=(name,ref)=><label className={'field '+name}><Icon name="search" size={20}/><input ref={ref} type="search" aria-label="Search repositories" placeholder="Search repositories" value={query} onChange={e=>{setQuery(e.target.value);if(at.place!=='repos')go({place:'repos'})}}/></label>;
 const lockedInbox=typeof inbox==='number'&&[401,403].includes(inbox);
 const [title,sub]=at.place==='home'?needs?[headline(needs),summary(needs)]:['Checking your code',progress[1]?`${progress[0]} of ${progress[1]} repositories`:'Reading your repositories']
  :at.place==='repos'?['Repositories',grouped(repos.length)+' you can open']:at.place==='activity'?['Activity',issues===null?null:issues===1?'1 open issue':grouped(issues)+' open issues']
  :at.place==='inbox'?['Inbox',Array.isArray(inbox)?inbox.some(n=>n.unread)?inbox.filter(n=>n.unread).length+' not read yet':'Everything is read':'Reading your notifications']:['Settings','Connected as '+(user?.login??'…')];
 const back=()=>shown.kind&&shown.place==='repos'?go({place:'repos',repo:shown.repo}):leave();
 const common={again:refresh,needs,canChange,busy,message,back,go,ask,profile,onLost:lost};

 return <div className={'shell'+(open?' open':'')+(open||at.place==='home'?' split':'')}>
  <nav className="side" aria-label="Main"><div className="brand"><AppMark size={34}/>GitHub Access</div>{places.map(([id,,long])=><a key={id} href={'#'+id} aria-current={at.place===id?'page':undefined}><Icon name={id}/>{long}{id==='repos'&&repos.length>0&&<span className="count">{grouped(repos.length)}</span>}</a>)}<p>Signed in as<strong>{user?.login??'…'}</strong></p></nav>
  <div className="page"><main className={quiet||lockedInbox&&at.place==='inbox'?'whole':undefined}>
   <div className="tools"><span className="brand"><AppMark size={30}/><b>GitHub Access</b></span>{field('wide',null)}
    {at.place!=='repos'&&<button type="button" className="round narrow" aria-label="Search repositories" onClick={()=>{go({place:'repos'});setTimeout(()=>search.current?.focus(),0)}}><Icon name="search"/></button>}
    <button type="button" className="round" aria-label="Read everything again" disabled={loading} onClick={again}><Icon name="refresh"/></button>
    {manage&&connected&&<button type="button" className="main small wide" disabled={busy} onClick={()=>ask({sheet:'create'})}>New repository</button>}
    {manage&&connected&&at.place==='repos'&&<button type="button" className="round narrow" aria-label="New repository" disabled={busy} onClick={()=>ask({sheet:'create'})}><Icon name="plus"/></button>}{profile}</div>
   {quiet?<State badge="check" title={headline(needs)} text={summary(needs)}><button type="button" className="pale" onClick={()=>go({place:'repos'})}>Browse repositories</button></State>
   :at.place==='inbox'&&lockedInbox?<State badge="lock" title="This token can’t open your inbox" text="GitHub shares notifications only with classic tokens. The rest of the app works as usual."><Outside href="https://github.com/notifications" className="main">Open GitHub notifications</Outside><button type="button" className="text" onClick={()=>go({place:'settings',repo:null,kind:'token'})}>What your token can do</button></State>
   :<>
    <header><h1>{title}</h1>{sub&&<p>{sub}</p>}</header>
    {at.place==='home'&&!needs&&!error&&<progress aria-label="Repositories checked" max={progress[1]||1} value={progress[1]?progress[0]:0}/>}
    <div className="content">
     {error&&<Notice action="Try again" onAction={again}>{error}</Notice>}
     {at.place==='home'&&(needs?<>
      <Rows label="What needs you">{needs.items.map(i=>{const target={place:'home',repo:i.repo,kind:i.kind,number:i.number??i.run},on=shown.repo===i.repo&&shown.kind===i.kind&&shown.number===target.number;return i.alert?<Row key={i.key} mark={i.mark} title={i.title} note={i.note} when={ago(i.at)} href={i.url}/>:<Row key={i.key} mark={i.mark} title={i.title} note={i.note} when={ago(i.at)} chosen={on} onClick={()=>go(target)}/>})}</Rows>
      {draftLine(needs)&&<p className="soft">{draftLine(needs)}</p>}{coverage(needs)&&<p className="soft">{coverage(needs)}</p>}
      {needs.well.length>0&&<><h2>Running well</h2><div className="well">{needs.well.slice(0,8).map(r=><a key={r} href={'#repos/'+r}><svg width="20" height="20" viewBox="0 0 28 28" className="mark is-passed" aria-hidden="true"><circle cx="14" cy="14" r="13"/><path d="M8.2 14.4l4 4 7.6-8.6"/></svg>{shortName(r)}</a>)}</div></>}
     </>:!error&&<div className="ghosts" aria-hidden="true">{[1,2,3,4].map(n=><div key={n} className={'ghost g'+n}><i/><span/><span/></div>)}</div>)}
     {at.place==='repos'&&<>{field('narrow',search)}
      <div className="choices" role="group" aria-label="Show">{['All','Public','Private','Archived'].map(f=><button type="button" key={f} className="choice" aria-pressed={filter===f} onClick={()=>setFilter(f)}>{f}</button>)}</div>
      <button type="button" className="link" onClick={()=>setByName(!byName)}>{byName?'Sorted by name':'Newest first'}</button>
      <ul className="repos">{found.map(r=><li key={r.id}><button type="button" aria-current={shown.repo===r.full_name||undefined} onClick={()=>go({place:'repos',repo:r.full_name})}><Icon name={r.private?'lock':'repos'}/><span><strong>{r.name}</strong><small>{repoFacts(r)}</small></span><small className="stage">{stageOf(r)??''}</small></button></li>)}</ul>
      {!found.length&&!loading&&<p className="soft">{query?'No repository matches. Try another word.':'No repositories here. Choose another filter.'}</p>}</>}
     {at.place==='activity'&&(events===undefined?<p className="soft" role="status">Reading your activity…</p>:events===null?<p className="soft">GitHub did not share your activity.</p>:!events.length?<p className="soft">Nothing happened lately.</p>:<Rows label="Activity">{events.map(e=>{const r=eventRow(e),known=repoNamed(r.repo);return <Row key={e.id} mark="quiet" title={r.title} note={[r.what,shortName(r.repo),ago(r.at)].filter(Boolean).join(' · ')} onClick={r.item?()=>go({place:'activity',...r.item}):known?()=>go({place:'activity',repo:known.full_name}):undefined}/>})}</Rows>)}
     {at.place==='inbox'&&(inbox===undefined?<p className="soft" role="status">Reading your notifications…</p>:typeof inbox==='number'?<p className="soft">Your inbox did not load. {inbox===429?'GitHub is limiting requests. Wait a few minutes, then try again.':'Try again in a moment.'}</p>:!inbox.length?<p className="soft">New notifications from GitHub appear here.</p>:<Rows label="Notifications">{inbox.map(n=><Row key={n.id} mark={n.unread?'waiting':'quiet'} title={n.subject?.title} note={shortName(n.repository?.full_name??'')+' · '+ago(n.updated_at)}/>)}</Rows>)}
     {at.place==='settings'&&<div className="settings">
      <section><h2>Profile</h2><div className="who"><Avatar login={user?.login} size={68}/><span><strong>{user?.login}</strong><small>Picture from GitHub</small></span></div></section>
      <section><h2>Look</h2><div className="choices" role="group" aria-label="Look">{[['Light','light'],['Dark','dark']].map(([l,v])=><button type="button" key={v} className="choice" aria-pressed={theme===v} onClick={()=>setTheme(v)}>{l}</button>)}</div></section>
      <section><h2>Privacy</h2><a className="setting" href="#settings/token"><Icon name="lock"/><span><strong>What your token can do</strong><small>It is encrypted on the server. This browser never keeps it.</small></span></a></section>
      <section><h2>Repositories</h2><label className="setting"><Icon name="repos"/><span><strong>Allow changes</strong><small>{manage?'You can change things on GitHub, if your token and GitHub let you.':'Read only. Nothing on GitHub can be changed from here.'}</small></span><input type="checkbox" role="switch" checked={manage} disabled={busy} onChange={e=>setManage(e.target.checked)}/></label></section>
      <section><h2>Support</h2><a className="setting" href="https://github.com/GoreeCloud/github-access/issues/new" target="_blank" rel="noreferrer"><Icon name="external"/><span><strong>Report a problem</strong><small>Opens a public page on GitHub. Leave out private details.</small></span></a><button type="button" className="quiet wide-button bad" disabled={busy} onClick={()=>ask({sheet:'token'})}>Disconnect GitHub</button>{identity&&<a className="quiet wide-button" href="/sign-in/out">Sign out</a>}</section></div>}
    </div></>}
  </main></div>
  {open?shown.kind==='token'?<TokenPage {...{may,ends,manage,profile}} busy={mayBusy} error={mayError} back={leave} check={checkToken} change={()=>ask({sheet:'token'})}/>
   :!shownRepo&&!shown.kind?<section className="panel"><div className="panel-body"><p className="soft" role="status">{loading?'Reading your repositories…':'You cannot open this repository.'}</p><button type="button" className="quiet" onClick={leave}>Back</button></div></section>
   :shown.kind==='files'&&shownRepo?<FilesPage token={token} repo={shownRepo} back={()=>go({place:shown.place,repo:shown.repo})} profile={profile}/>
   :shown.kind&&shown.kind!=='files'?<ItemPage {...common} request={request} readLog={(repo,job)=>serverCall(`/api/log/${repo}/${job}`).then(r=>r.lines)} at={shown}/>
   :shownRepo?<RepoPage {...common} request={request} repo={shownRepo} canManage={canManage} at={shown}/>:null
  :at.place==='home'&&<aside className="panel empty" aria-hidden="true"/>}
  <nav className="bar" aria-label="Main">{places.map(([id,short])=><a key={id} href={'#'+id} aria-current={at.place===id?'page':undefined}><Icon name={id} size={24}/>{short}</a>)}</nav>
  {asked&&<Sheets key={asked.sheet} asked={asked} repo={shownRepo} busy={busy} error={sheetError} close={closeSheet} act={act} create={create}/>}
 </div>;
}
// Keeps the app's own files, so that it opens without a connection. See sw.js.
if('serviceWorker' in navigator&&import.meta.env.PROD)addEventListener('load',()=>navigator.serviceWorker.register('/sw.js',{updateViaCache:'none'}).catch(()=>{}));
applyTheme(loadTheme());
createRoot(document.getElementById('root')).render(<App/>);
