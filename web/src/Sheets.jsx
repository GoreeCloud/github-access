import React,{useState} from 'react';
import {Mark,Sheet} from './parts.jsx';
import {shortName} from './needs.js';
import {STAGES,stageOf} from './pages.js';

const Buttons=({no='Not now',yes,working,busy,off,close,bad})=><div className="sheet-buttons"><button type="button" className="quiet" disabled={busy} onClick={close}>{no}</button><button type="submit" className={bad?'main bad':'main'} disabled={busy||off}>{busy?working:yes}</button></div>;
const Form=({act,children})=><form onSubmit={e=>{e.preventDefault();act()}}>{children}</form>;
const Failed=({children})=>children?<p className="error" role="alert">{children}</p>:null;
const readers=repo=>repo?.private?'Only people who can open this repository can read this.':'Everyone on the internet can read this.';

/** Every change asks first, in the words of what will happen. */
export default function Sheets({asked,repo,busy,error,close,act,create}){
 const [title,setTitle]=useState(''),[text,setText]=useState(''),[stage,setStage]=useState(repo?stageOf(repo):null),[hidden,setHidden]=useState(true),[typed,setTyped]=useState('');
 const {sheet,page}=asked,name=repo?shortName(repo.full_name):'',shared={busy,close},kind=page?.kind==='pull'?'pull request':'issue';
 if(sheet==='merge'){
  const c=page.checks,passed=c?.filter(x=>x.mark==='passed').length??0;
  const checks=!c?['quiet','The checks are not known']:!c.length?['quiet','No checks ran for this']:[c.some(x=>x.mark==='failed')?'failed':passed===c.length?'passed':'quiet',`${passed} of ${c.length} checks passed${passed<c.length&&!c.some(x=>x.mark==='failed')?' so far':''}`];
  return <Sheet title={`Merge into ${name}?`} {...shared}><Form act={()=>act('merge',{kind:'merge',number:page.number,sha:page.sha},`Merged into ${page.base}.`)}><p>The change joins {page.base} as one commit. GitHub’s own rules still apply.</p>
   <ul className="steps"><li><Mark mark={checks[0]} size={22}/><span>{checks[1]}</span></li><li><Mark mark={page.conflicts===false?'passed':'quiet'} size={22}/><span>{page.conflicts===false?`No conflicts with ${page.base}`:'GitHub is still looking for conflicts'}</span></li></ul>
   <Failed>{error}</Failed><Buttons {...shared} yes="Merge" working="Merging…"/></Form></Sheet>;
 }
 if(sheet==='comment')return <Sheet title={`Comment on #${page.number}`} {...shared}><Form act={()=>act('write',{kind:'comment',number:page.number,text},'Your comment is on GitHub.')}><label>Your comment<textarea data-first rows={5} maxLength={10000} value={text} onChange={e=>setText(e.target.value)}/></label><p>{readers(repo)}</p><Failed>{error}</Failed><Buttons {...shared} no="Cancel" yes="Send" working="Sending…" off={!text.trim()}/></Form></Sheet>;
 if(sheet==='issue')return <Sheet title={`New issue in ${name}`} {...shared}><Form act={()=>act('write',{kind:'issue',title,text},'The issue is open.')}><label>Title<input data-first maxLength={256} value={title} onChange={e=>setTitle(e.target.value)}/></label><label>What happens, and what should happen<textarea rows={5} maxLength={10000} value={text} onChange={e=>setText(e.target.value)}/></label><p>{readers(repo)}</p><Failed>{error}</Failed><Buttons {...shared} no="Cancel" yes="Send" working="Sending…" off={!title.trim()}/></Form></Sheet>;
 if(sheet==='close'||sheet==='open'){
  const open=sheet==='open';
  return <Sheet title={open?`Open this ${kind} again?`:`Close this ${kind}?`} {...shared}><Form act={()=>act('write',{kind:'state',number:page.number,open},open?'Open again.':'Closed.')}><p>{open?'It goes back to the open ones.':page.kind==='pull'?'Nothing is merged. You can open it again later.':'You can open it again later.'}</p><Failed>{error}</Failed><Buttons {...shared} yes={open?'Open it':'Close it'} working="Sending…"/></Form></Sheet>;
 }
 if(sheet==='again')return <Sheet title="Run the failed jobs again?" {...shared}><Form act={()=>act('rerun',{kind:'rerun',run:page.run},'GitHub started it again.')}><p>GitHub starts them on {page.branch} in {name}. This uses your GitHub minutes.</p><Failed>{error}</Failed><Buttons {...shared} yes="Run again" working="Starting…"/></Form></Sheet>;
 if(sheet==='stage')return <Sheet title={`Stage of ${name}`} {...shared}><Form act={()=>act('stage',{kind:'stage',stage},`The stage is now ${stage}.`)}><p>{repo.private?'Saved as a topic on GitHub.':'Saved as a topic on GitHub that everyone can see.'}</p>
  <fieldset><legend className="hidden">Stage</legend>{STAGES.map(s=><label className="pick" key={s}><input type="radio" name="stage" checked={stage===s} onChange={()=>setStage(s)}/>{s}</label>)}</fieldset>
  {['Candidate','Stable','Anchor'].includes(stage)&&<p>Your rules ask for evidence before a product is called {stage}.</p>}<Failed>{error}</Failed><Buttons {...shared} no="Cancel" yes="Save" working="Saving…" off={!stage||stage===stageOf(repo)}/></Form></Sheet>;
 if(sheet==='archive')return <Sheet title={`Archive ${name}?`} {...shared}><Form act={()=>create.archive(repo)}><p>It becomes read only on GitHub for everyone. You can undo this on GitHub.</p><Failed>{error}</Failed><Buttons {...shared} yes="Archive" working="Archiving…"/></Form></Sheet>;
 if(sheet==='delete')return <Sheet title="Delete this repository?" {...shared}><Form act={()=>create.remove(repo,typed)}><p>This removes {repo.full_name} from GitHub for good, with its code, issues and pull requests. Archive it instead if you may need it.</p><label>Type {repo.full_name}<input data-first autoComplete="off" autoCapitalize="none" spellCheck={false} value={typed} onChange={e=>setTyped(e.target.value)}/></label><Failed>{error}</Failed><Buttons {...shared} no="Keep it" yes="Delete for good" working="Deleting…" off={typed!==repo.full_name} bad/></Form></Sheet>;
 if(sheet==='token')return <Sheet title="Use another token?" {...shared}><Form act={create.disconnect}><p>This disconnects GitHub from this browser. Have the new token ready.</p><Failed>{error}</Failed><Buttons {...shared} yes="Disconnect" working="Disconnecting…"/></Form></Sheet>;
 if(sheet==='create')return <Sheet title="New repository" {...shared}><Form act={()=>create.make(title,text,hidden)}><label>Name<input data-first required pattern="[A-Za-z0-9_.\-]+" autoCapitalize="none" autoComplete="off" spellCheck={false} maxLength={100} value={title} onChange={e=>setTitle(e.target.value)}/></label><label>Description, if you like<input maxLength={350} value={text} onChange={e=>setText(e.target.value)}/></label>
  <fieldset className="choices"><legend className="hidden">Who can see it</legend>{[['Private',true],['Public',false]].map(([l,v])=><button type="button" key={l} className="choice" aria-pressed={hidden===v} onClick={()=>setHidden(v)}>{l}</button>)}</fieldset><p>{hidden?'Only people you allow can see it.':'Everyone on the internet can see it.'}</p><Failed>{error}</Failed><Buttons {...shared} no="Cancel" yes="Create" working="Creating…" off={!/^[A-Za-z0-9_.-]+$/.test(title)}/></Form></Sheet>;
 return null;
}
