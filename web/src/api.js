const base = 'https://api.github.com';
export function repoPath(fullName) {
 const parts = fullName.split('/');
 if(parts.length !== 2 || parts.some(p=>!p || p==='.' || p==='..' || !/^[A-Za-z0-9_.-]+$/.test(p))) throw Error('Invalid repository name');
 return '/repos/'+parts.map(encodeURIComponent).join('/');
}
export function createApi(token, fetcher=fetch) {
 async function request(path, method='GET', data) {
  if(!path.startsWith('/') || path.startsWith('//') || path.includes('\\')) throw Error('Invalid API path');
  const url = new URL(path,base);
  if(url.origin!==base) throw Error('Invalid API origin');
  const res = await fetcher(url,{method,redirect:'error',cache:'no-store',headers:{Authorization:'Bearer '+token,Accept:'application/vnd.github+json','X-GitHub-Api-Version':'2022-11-28',...(data?{'Content-Type':'application/json'}:{})},...(data?{body:JSON.stringify(data)}:{})});
  if(!res.ok) throw Error('GitHub request failed ('+res.status+'). Check permissions and rate limits.');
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
 return {request,pages,inspect,create:(name,description,isPrivate)=>request('/user/repos','POST',{name,description,private:isPrivate,auto_init:true}),archive:async(name,id)=>{await verifyTarget(name,id);return request(repoPath(name),'PATCH',{archived:true})},remove:(name,confirmation,id)=>{if(name!==confirmation)throw Error('Repository name must match exactly');return verifyTarget(name,id).then(()=>request(repoPath(name),'DELETE'))}};
}
