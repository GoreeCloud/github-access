import React,{useEffect,useState} from 'react';
import {createApi} from './api.js';
import {Panel} from './Detail.jsx';
import {Icon} from './parts.jsx';
const size=n=>!Number.isFinite(n)?'':n<1024?n+' bytes':n<1048576?Math.round(n/1024)+' KB':(n/1048576).toFixed(1)+' MB';
export default function CodeExplorer({token,repo,back,profile}){
 const [sha,setSha]=useState(''),[parts,setParts]=useState([]),[result,setResult]=useState(null),[error,setError]=useState(''),[loading,setLoading]=useState(true),[attempt,setAttempt]=useState(0);
 useEffect(()=>{let active=true;setLoading(true);setError('');setSha('');createApi(token).snapshot(repo.full_name,repo.default_branch).then(s=>{if(active)setSha(s)}).catch(e=>{if(active){setError(e.message);setLoading(false)}});return()=>{active=false}},[token,repo.full_name,repo.default_branch,attempt]);
 useEffect(()=>{if(!sha)return;let active=true;setResult(null);setError('');setLoading(true);createApi(token).browse(repo.full_name,parts,sha).then(r=>{if(active)setResult(r)}).catch(e=>{if(active)setError(e.message)}).finally(()=>{if(active)setLoading(false)});return()=>{active=false}},[token,repo.full_name,sha,parts]);
 const lines=result?.kind==='file'?result.text.split('\n'):[];
 return <Panel deep over={[repo.name,repo.default_branch,sha.slice(0,7)].filter(Boolean).join(' · ')} title={parts.at(-1)??'Files'} back={parts.length?()=>setParts(parts.slice(0,-1)):back} profile={profile} facts={parts.length>0&&<p className="path">{parts.join(' / ')}</p>}
  foot={<><button type="button" className="quiet" disabled={loading} onClick={()=>{setParts([]);setResult(null);setAttempt(a=>a+1)}}>Read again</button>{parts.length>0&&<button type="button" className="quiet" onClick={back}>Back to repository</button>}</>}>
  {loading&&<p className="soft" role="status">Reading files…</p>}{error&&<p role="alert" className="error">{error}</p>}
  {result?.kind==='directory'&&(result.entries.length?<ul className="files">{result.entries.map(e=><li key={e.name}><button type="button" disabled={!['dir','file'].includes(e.type)||loading} onClick={()=>setParts([...parts,e.name])}><Icon name={e.type==='dir'?'folder':'file'}/><span>{e.name}</span><small>{e.type==='dir'?'':e.type==='file'?size(e.size):e.type}</small></button></li>)}</ul>:<p className="soft">This folder is empty.</p>)}
  {lines.length>0&&<pre className="code numbered" tabIndex={0} aria-label="File contents">{lines.slice(0,5000).map((line,i)=><span key={i}><i aria-hidden="true">{i+1}</i>{line||' '}</span>)}</pre>}
  {lines.length>5000&&<p className="soft">Only the first 5,000 lines are shown.</p>}
 </Panel>;
}
