const base = 'https://api.github.com';
export const SERVER_SESSION='server-session';
export async function sessionRequest(method='GET',data){
 const res=await fetch('/api/session',{method,credentials:'same-origin',cache:'no-store',redirect:'error',headers:{'X-GC-Client':'1',...(data?{'Content-Type':'application/json'}:{})},...(data?{body:JSON.stringify(data)}:{})});
 if(!res.ok)throw Object.assign(Error('Session request failed ('+res.status+'). Check GitHub credentials or server availability.'),{status:res.status});
 return res.status===204?null:res.json();
}
/** The server's own actions: /api/act, /api/abilities and /api/log. It checks every one of them again. */
export async function serverCall(path,data){
 const res=await fetch(path,{method:data?'POST':'GET',credentials:'same-origin',cache:'no-store',redirect:'error',headers:{'X-GC-Client':'1',...(data?{'Content-Type':'application/json'}:{})},...(data?{body:JSON.stringify(data)}:{})});
 const answer=await res.json().catch(()=>null);
 if(!res.ok)throw Object.assign(Error(typeof answer?.error==='string'?answer.error:'The server could not finish this.'),{status:res.status});
 return answer;
}
export function repoPath(fullName) {
 const parts = fullName.split('/');
 if(parts.length !== 2 || parts.some(p=>!p || p==='.' || p==='..' || !/^[A-Za-z0-9_.-]+$/.test(p))) throw Error('Invalid repository name');
 return '/repos/'+parts.map(encodeURIComponent).join('/');
}
export const FILE_LIMIT=128*1024;
export function contentPath(name,parts,sha){
 if(!Array.isArray(parts)||parts.length>40||parts.some(p=>typeof p!=='string'||!p||p==='.'||p==='..'||/[\\/\u0000-\u001f\u007f]/.test(p)||p.length>255))throw Error('Invalid file path');
 if(!/^[a-f0-9]{40}$/i.test(sha))throw Error('Invalid commit identity');
 return repoPath(name)+'/contents'+(parts.length?'/'+parts.map(encodeURIComponent).join('/'):'')+'?ref='+sha;
}
export function decodeFile(file){
 if(file?.type!=='file'||file.encoding!=='base64'||!Number.isInteger(file.size)||file.size<0||file.size>FILE_LIMIT||typeof file.content!=='string'||file.content.length>FILE_LIMIT*2)throw Error('Only small UTF-8 text files are supported.');
 const bytes=Uint8Array.from(atob(file.content.replace(/\s/g,'')),c=>c.charCodeAt(0));
 if(bytes.length!==file.size||bytes.includes(0))throw Error('Binary or incomplete file');
 return new TextDecoder('utf-8',{fatal:true}).decode(bytes);
}
export function createApi(token, fetcher=fetch, allowWrites=false) {
 async function request(path, method='GET', data) {
  if(method!=='GET'&&!allowWrites)throw Error('Read-only session. Enable repository management in Settings.');
  if(!path.startsWith('/') || path.startsWith('//') || path.includes('\\')) throw Error('Invalid API path');
  const url = new URL(path,base);
  if(url.origin!==base) throw Error('Invalid API origin');
  const server=token===SERVER_SESSION;
  const res = await fetcher(server?'/api/github'+url.pathname+url.search:url,{method,redirect:'error',cache:'no-store',credentials:'same-origin',headers:{...(server?{'X-GC-Client':'1'}:{Authorization:'Bearer '+token,Accept:'application/vnd.github+json','X-GitHub-Api-Version':'2022-11-28'}),...(data?{'Content-Type':'application/json'}:{})},...(data?{body:JSON.stringify(data)}:{})});
  if(!res.ok){const reason=await Promise.resolve(res.json?.()).then(d=>d?.error??d?.message,()=>'').catch(()=>'');throw Object.assign(Error('GitHub request failed ('+res.status+'). Check permissions and rate limits.'),{status:res.status,reason:typeof reason==='string'?reason:''})}
  return res.status===204 ? null : res.json();
 }
 async function pages(path) {
  const results=[];
  for(let page=1;page<=100;page++){
   const items=await request(path+(path.includes('?')?'&':'?')+'per_page=100&page='+page);
   if(!Array.isArray(items)) throw Error('Invalid list response');
   results.push(...items);
   if(items.length<100)return results;
  }
  throw Error('List exceeds preview pagination limit');
 }
 async function snapshot(name,branch){
  if(typeof branch!=='string'||!branch||branch.length>255||/[\u0000-\u001f\u007f]/.test(branch)||branch==='.'||branch==='..')throw Error('Invalid branch');
  const commit=await request(repoPath(name)+'/commits/'+encodeURIComponent(branch));
  if(!/^[a-f0-9]{40}$/i.test(commit.sha))throw Error('Invalid commit identity');
  return commit.sha;
 }
 async function browse(name,parts,sha){
  const data=await request(contentPath(name,parts,sha));
  if(Array.isArray(data)){
   if(data.length>=1000)throw Error('Directory exceeds preview limit; browse on GitHub.');
   return {kind:'directory',entries:data.filter(e=>e&&typeof e.name==='string').map(e=>({name:e.name,type:e.submodule_git_url?'submodule':e.type,size:e.size})).sort((a,b)=>Number(b.type==='dir')-Number(a.type==='dir')||a.name.localeCompare(b.name))};
  }
  if(data?.submodule_git_url||data?.target)throw Error('Linked files are not supported');
  return {kind:'file',text:decodeFile(data)};
 }
 async function verifyTarget(name,expectedId) {
  if(!Number.isSafeInteger(expectedId)||expectedId<=0)throw Error('Invalid repository identity');
  const current=await request(repoPath(name));
  if(current.id!==expectedId||current.full_name!==name||current.permissions?.admin!==true)throw Error('Repository identity or administrative permission changed. Reconnect before trying again.');
 }
 async function inspect(name) {
  const path=repoPath(name);
  const sections=await Promise.allSettled([
   request(path+'/branches?per_page=20'),
   request(path+'/commits?per_page=10'),
   request(path+'/actions/runs?per_page=10')
  ]);
  return {branches:sections[0].status==='fulfilled'&&Array.isArray(sections[0].value)?sections[0].value:null,commits:sections[1].status==='fulfilled'&&Array.isArray(sections[1].value)?sections[1].value:null,runs:sections[2].status==='fulfilled'&&Array.isArray(sections[2].value.workflow_runs)?sections[2].value.workflow_runs:null};
 }
 return {request,pages,inspect,snapshot,browse,create:(name,description,isPrivate)=>request('/user/repos','POST',{name,description,private:isPrivate,auto_init:true}),archive:async(name,id)=>{if(!allowWrites)throw Error('Read-only session');await verifyTarget(name,id);return request(repoPath(name),'PATCH',token===SERVER_SESSION?{expectedId:id}:{archived:true})},remove:(name,confirmation,id)=>{if(!allowWrites)throw Error('Read-only session');if(name!==confirmation)throw Error('Repository name must match exactly');return verifyTarget(name,id).then(()=>request(repoPath(name),'DELETE',token===SERVER_SESSION?{expectedId:id,confirmation}:undefined))}};
}
