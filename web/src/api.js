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
 return {request,pages,create:(name,description,isPrivate)=>request('/user/repos','POST',{name,description,private:isPrivate,auto_init:true}),archive:(name)=>request(repoPath(name),'PATCH',{archived:true}),remove:(name,confirmation)=>{if(name!==confirmation)throw Error('Repository name must match exactly');return request(repoPath(name),'DELETE')}};
}
