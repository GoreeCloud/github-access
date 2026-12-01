import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,readFile,readdir,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {randomBytes} from 'node:crypto';
import {createServer} from 'node:http';
import {SessionStore,sessionHandler,allowedPath} from './session.mjs';
const fixture='synthetic_fixture_only';
test('encrypted session survives store recreation, rejects wrong key, and clears on logout',async()=>{
 const dir=await mkdtemp(join(tmpdir(),'gca-test-'));const key=randomBytes(32);
 try{
  const first=new SessionStore(dir,key);await first.init();const id=await first.create(fixture);
  const files=await readdir(dir);assert.equal(files.length,1);assert.ok(!files[0].includes(id));
  assert.ok(!(await readFile(join(dir,files[0]))).includes(Buffer.from(fixture)));
  const second=new SessionStore(dir,key);await second.init();assert.equal((await second.load(id)).token,fixture);
  await assert.rejects(new SessionStore(dir,randomBytes(32)).load(id));
  await Promise.all([second.renew(id),second.remove(id)]);assert.equal(await second.load(id),null);
 }finally{await rm(dir,{recursive:true,force:true})}
});
test('allowlist rejects external paths, traversal and unapproved operations',()=>{
 for(const p of ['//evil.test','/repos/a/b/../c','/repos/a/b/contents/%2e%2e','/repos/a/b/contents/a%2fb','/user?unexpected=x','/repos/a/b/hooks'])assert.equal(allowedPath(p,'GET'),false,p);
 assert.equal(allowedPath('/repos/a/b/contents/a%20b?ref='+'a'.repeat(40),'GET'),true);
 assert.equal(allowedPath('/repos/a/b','DELETE'),true);
 assert.equal(allowedPath('/repos/a/b/hooks','POST'),false);
});
test('HTTP session cookie, CSRF, restart restoration, write checks and logout',async()=>{
 const dir=await mkdtemp(join(tmpdir(),'gca-test-'));const key=randomBytes(32);let calls=[];
 const provider=async(url,options)=>{
  calls.push([url.pathname,options.method]);assert.equal(url.origin,'https://api.github.com');assert.equal(options.headers.Authorization,'Bearer '+fixture);assert.equal(options.redirect,'error');
  if(url.pathname==='/user')return Response.json({login:'fixture'});
  if(url.pathname==='/repos/a/b'&&options.method==='GET')return Response.json({id:42,full_name:'a/b',permissions:{admin:true}});
  if(options.method==='DELETE')return new Response(null,{status:204});
  return Response.json([]);
 };
 let server;
 async function start(){
  const store=new SessionStore(dir,key);await store.init();const handler=sessionHandler({store,origin:'https://fixture.invalid',allowedLogin:'fixture',fetcher:provider});
  server=createServer(async(req,res)=>{if(!await handler(req,res)){res.statusCode=404;res.end()}});
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  return 'http://127.0.0.1:'+server.address().port;
 }
 let base;
 const request=(path,method='GET',data,id='',origin='https://fixture.invalid')=>fetch(base+path,{method,headers:{'X-GC-Client':'1',Origin:origin,...(id?{Cookie:id}:{}),...(data?{'Content-Type':'application/json'}:{})},...(data?{body:JSON.stringify(data)}:{})});
 try{
  base=await start();
  assert.equal((await request('/api/session','POST',{token:fixture},'','https://other.invalid')).status,403);assert.equal(calls.length,0);
  const login=await request('/api/session','POST',{token:fixture});assert.equal(login.status,200);
  const cookie=login.headers.get('set-cookie');assert.match(cookie,/Secure; HttpOnly; SameSite=Strict/);assert.ok(!cookie.includes(fixture));
  const id=cookie.split(';')[0];assert.deepEqual(await login.json(),{connected:true});
  await new Promise(resolve=>server.close(resolve));base=await start();
  assert.deepEqual(await (await request('/api/session','GET',undefined,id)).json(),{connected:true});
  assert.equal((await request('/api/github/user','GET',undefined,id)).status,200);
  assert.equal((await request('/api/github/repos/a/b','DELETE',{expectedId:42,confirmation:'wrong'},id)).status,400);
  assert.equal((await request('/api/github/repos/a/b','DELETE',{expectedId:41,confirmation:'a/b'},id)).status,409);
  assert.equal(calls.filter(x=>x[1]==='DELETE').length,0);
  assert.equal((await request('/api/github/repos/a/b','DELETE',{expectedId:42,confirmation:'a/b'},id)).status,204);
  assert.equal((await request('/api/session','DELETE',undefined,id)).status,204);
  assert.deepEqual(await (await request('/api/session','GET',undefined,id)).json(),{connected:false});
  assert.equal((await request('/api/github/user','GET',undefined,id)).status,401);
 }finally{if(server)await new Promise(resolve=>server.close(resolve));await rm(dir,{recursive:true,force:true})}
});
