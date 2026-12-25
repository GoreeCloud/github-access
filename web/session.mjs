import {createCipheriv,createDecipheriv,createHash,randomBytes} from 'node:crypto';
import {mkdir,readFile,writeFile,rename,unlink,stat,readdir} from 'node:fs/promises';
import {join} from 'node:path';

export const LIFETIME=365*24*60*60;
const cookieName='__Host-gca';
const tokenPattern=/^[A-Za-z0-9_]{8,4096}$/;
const hash=id=>createHash('sha256').update(id).digest('hex');
const now=()=>Math.floor(Date.now()/1000);
const cookie=(id,maxAge)=>cookieName+'='+id+'; Path=/; Secure; HttpOnly; SameSite=Strict; Max-Age='+maxAge;
function cookieId(req){
 const values=(req.headers.cookie||'').split(';').map(x=>x.trim()).filter(x=>x.startsWith(cookieName+'='));
 const id=values.length===1?values[0].slice(cookieName.length+1):'';
 return /^[a-f0-9]{64}$/.test(id)?id:null;
}
export class UnreadableSession extends Error{constructor(){super('Saved session cannot be read')}}
export class SessionStore{
 constructor(dir,key){if(!Buffer.isBuffer(key)||key.length!==32)throw Error('Session key must contain exactly 32 bytes');this.dir=dir;this.key=key;this.queue=Promise.resolve()}
 async init(){
  await mkdir(this.dir,{mode:0o700,recursive:true});
  const info=await stat(this.dir);if(!info.isDirectory()||(info.mode&0o077)!==0)throw Error('Session directory must be private (0700)');
 }
 file(id){if(!/^[a-f0-9]{64}$/.test(id))throw Error('Invalid session identity');return join(this.dir,hash(id)+'.sealed')}
 async save(id,record){
  const iv=randomBytes(12),cipher=createCipheriv('aes-256-gcm',this.key,iv);
  cipher.setAAD(Buffer.from(hash(id)));
  const sealed=Buffer.concat([iv,cipher.update(JSON.stringify(record),'utf8'),cipher.final(),cipher.getAuthTag()]);
  const path=this.file(id),tmp=path+'.'+randomBytes(8).toString('hex')+'.tmp';
  try{await writeFile(tmp,sealed,{mode:0o600,flag:'wx'});await rename(tmp,path)}finally{await unlink(tmp).catch(()=>{})}
 }
 serial(operation){
  const result=this.queue.then(operation);this.queue=result.catch(()=>{});return result
 }
 async create(token){return this.serial(async()=>{
  const files=await readdir(this.dir);
  for(const file of files.filter(f=>/^[a-f0-9]{64}\.sealed$/.test(f))){
   const path=join(this.dir,file);const info=await stat(path);
   if(info.mtimeMs/1000+LIFETIME<now())await unlink(path);
  }
  if((await readdir(this.dir)).length>=200)throw Error('Session capacity reached; administrator review needed');
  const id=randomBytes(32).toString('hex');await this.save(id,{token,expires:now()+LIFETIME});return id
 })}
 async renew(id){return this.serial(async()=>{
  const record=await this.load(id);if(!record)return null;
  record.expires=now()+LIFETIME;await this.save(id,record);return record
 })}
 async load(id){
  if(!id)return null;
  let sealed,record;
  try{sealed=await readFile(this.file(id))}catch(e){if(e.code==='ENOENT')return null;throw e}
  try{
   if(sealed.length<29||sealed.length>8192)throw Error('Invalid session');
   const cipher=createDecipheriv('aes-256-gcm',this.key,sealed.subarray(0,12));
   cipher.setAAD(Buffer.from(hash(id)));cipher.setAuthTag(sealed.subarray(-16));
   record=JSON.parse(Buffer.concat([cipher.update(sealed.subarray(12,-16)),cipher.final()]).toString('utf8'));
   if(!tokenPattern.test(record.token)||!Number.isSafeInteger(record.expires))throw Error('Invalid session');
  }catch{throw new UnreadableSession()}
  return record.expires<=now()?null:record
 }
 async remove(id){return this.serial(async()=>{if(id)await unlink(this.file(id)).catch(e=>{if(e.code!=='ENOENT')throw e})})}
}
export function allowedPath(raw,method){
 if(typeof raw!=='string'||raw.length>4096||!raw.startsWith('/')||raw.startsWith('//')||/[\\\u0000-\u001f\u007f#]/.test(raw))return false;
 const [pathname,query='']=raw.split('?');
 if(raw.split('?').length>2)return false;
 let parts;try{parts=pathname.split('/').slice(1).map(decodeURIComponent)}catch{return false}
 if(parts.some(p=>!p||p==='.'||p==='..'||/[\\\u0000-\u001f\u007f]/.test(p)))return false;
 const params=new URLSearchParams(query);
 if([...params.keys()].some(k=>!['sort','affiliation','per_page','page','q','ref','branch','status','state','direction'].includes(k)||params.getAll(k).length!==1))return false;
 const simple=/^[A-Za-z0-9_.-]+$/;
 if(method==='POST')return pathname==='/user/repos'&&!query;
 if(parts[0]==='repos'&&parts.length>=3&&simple.test(parts[1])&&simple.test(parts[2])){
  if(method==='DELETE'||method==='PATCH')return parts.length===3&&!query&&pathname==='/repos/'+parts[1]+'/'+parts[2];
  if(method!=='GET')return false;
  return parts.length===3||(parts.length===4&&['branches','commits','contents','pulls'].includes(parts[3]))||(parts.length===5&&parts[3]==='commits')||(parts.length>=5&&parts[3]==='contents'&&parts.slice(4).every(p=>!p.includes('/')))||(parts.length===5&&parts[3]==='actions'&&parts[4]==='runs')
   // One pull request, the checks of one commit, and the jobs of one run. Nothing below them.
   ||(parts.length===5&&parts[3]==='pulls'&&/^[1-9][0-9]{0,9}$/.test(parts[4]))
   ||(parts.length===6&&parts[3]==='commits'&&/^[a-f0-9]{40}$/.test(parts[4])&&parts[5]==='check-runs')
   ||(parts.length===7&&parts[3]==='actions'&&parts[4]==='runs'&&/^[1-9][0-9]{0,15}$/.test(parts[5])&&parts[6]==='jobs');
 }
 return method==='GET'&&(['/user','/user/repos','/notifications','/search/issues'].includes(pathname)||(parts.length===3&&parts[0]==='users'&&/^[A-Za-z0-9-]+$/.test(parts[1])&&parts[2]==='events'));
}
async function body(req){
 let bytes=0;const chunks=[];
 for await(const c of req){bytes+=c.length;if(bytes>16384)throw Error('Body too large');chunks.push(c)}
 return JSON.parse(Buffer.concat(chunks).toString('utf8')||'{}')
}
async function provider(path,method,token,data,fetcher){
 const response=await fetcher(new URL(path,'https://api.github.com'),{method,redirect:'error',cache:'no-store',signal:AbortSignal.timeout(20000),headers:{Authorization:'Bearer '+token,Accept:'application/vnd.github+json','X-GitHub-Api-Version':'2022-11-28',...(data?{'Content-Type':'application/json'}:{})},...(data?{body:JSON.stringify(data)}:{})});
 if(!response.ok||response.status===204)return {status:response.status,data:null};
 const reader=response.body.getReader();const chunks=[];let total=0;
 try{while(true){const {done,value}=await reader.read();if(done)break;total+=value.length;if(total>4*1024*1024)throw Error('Response too large');chunks.push(value)}}finally{await reader.cancel().catch(()=>{})}
 return {status:response.status,data:JSON.parse(Buffer.concat(chunks).toString('utf8'))}
}
export function sessionHandler({store,origin,allowedLogin,fetcher=fetch,report=console.error}){
 let loginWindow=0,attempts=0,reported=false;
 // A changed key or damaged file must lead back to sign-in, not to an endless error. The file and cookie are kept so
 // that restoring the right key restores the session; signing in again replaces both.
 const readable=async pending=>{try{return {record:await pending}}catch(e){
  if(!(e instanceof UnreadableSession))throw e;
  if(!reported){reported=true;report('A saved session could not be read. Check that GCA_SESSION_KEY has not changed.')}
  return {record:null,unreadable:true}
 }};
 const send=(res,status,data,extra={})=>{res.writeHead(status,{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff',...extra});res.end(status===204?undefined:JSON.stringify(data))};
 return async(req,res)=>{
  const path=req.url;
  if(path!=='/api/session'&&!path.startsWith('/api/github/'))return false;
  if(!store){send(res,503,{error:'Persistent web sessions not configured'});return true}
  if(req.headers['x-gc-client']!=='1'||(req.headers.origin&&req.headers.origin!==origin)||(req.method!=='GET'&&req.headers.origin!==origin)){send(res,403,{error:'Request origin denied'});return true}
  const id=cookieId(req);
  try{
   if(path==='/api/session'){
    if(req.method==='POST'){
     if(now()-loginWindow>=60){loginWindow=now();attempts=0}
     if(++attempts>12){send(res,429,{error:'Too many sign-in attempts'});return true}
     const {token}=await body(req);if(typeof token!=='string'||!tokenPattern.test(token)){send(res,400,{error:'Invalid token format'});return true}
     const check=await provider('/user','GET',token,undefined,fetcher);
     if(check.status!==200||!check.data?.login){send(res,check.status===401?401:502,{error:'GitHub did not validate sign-in'});return true}
     if(allowedLogin&&check.data.login.toLowerCase()!==allowedLogin.toLowerCase()){send(res,403,{error:"Account not authorized for this instance"});return true}
     const newId=await store.create(token);await store.remove(id);
     send(res,200,{connected:true},{'Set-Cookie':cookie(newId,LIFETIME)});return true
    }
    if(req.method==='DELETE'){await store.remove(id);send(res,204,null,{'Set-Cookie':cookie('',0)});return true}
    if(req.method==='GET'){
     const {record,unreadable}=await readable(store.renew(id));
     if(!record){send(res,200,{connected:false},unreadable?{}:{'Set-Cookie':cookie('',0)});return true}
     // Renew the cookie and encrypted session only when the app is reopened.
     send(res,200,{connected:true},{'Set-Cookie':cookie(id,LIFETIME)});return true
    }
    send(res,405,{error:'Method denied'});return true
   }
   const {record}=await readable(store.load(id));if(!record){send(res,401,{error:'Sign in again'});return true}
   const target=path.slice('/api/github'.length);
   if(!allowedPath(target,req.method)){send(res,403,{error:'Endpoint denied'});return true}
   let data;
   if(req.method==='POST'){
    const v=await body(req);if(typeof v.name!=='string'||!/^[A-Za-z0-9_.-]+$/.test(v.name)||['.','..'].includes(v.name)||v.name.length>100||typeof v.description!=='string'||v.description.length>350||typeof v.private!=='boolean'){send(res,400,{error:'Invalid repository fields'});return true}
    data={name:v.name,description:v.description,private:v.private,auto_init:true}
   }else if(req.method==='PATCH'||req.method==='DELETE'){
    const v=await body(req);const expected=target.slice('/repos/'.length);
    if(!Number.isSafeInteger(v.expectedId)||v.expectedId<=0||(req.method==='DELETE'&&v.confirmation!==expected)){send(res,400,{error:'Repository confirmation required'});return true}
    const check=await provider(target,'GET',record.token,undefined,fetcher);
    if(check.status!==200||check.data?.id!==v.expectedId||check.data?.full_name!==expected||check.data?.permissions?.admin!==true){send(res,409,{error:'Repository identity or permission changed'});return true}
    if(req.method==='PATCH')data={archived:true}
   }
   const result=await provider(target,req.method,record.token,data,fetcher);
   if(result.status===401){await store.remove(id);send(res,401,{error:'GitHub sign-in expired or revoked'},{'Set-Cookie':cookie('',0)});return true}
   send(res,result.status,result.data);return true
  }catch{send(res,502,{error:'Session or GitHub request failed; verify state before retrying'});return true}
 }
}
