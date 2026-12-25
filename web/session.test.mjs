import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,readFile,readdir,rm,writeFile,mkdir} from 'node:fs/promises';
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
test('allowlist opens only the reads that the new screens need',()=>{
 const sha='a'.repeat(40);
 for(const path of ['/repos/a/b/pulls?state=open&sort=updated&direction=desc&per_page=30','/repos/a/b/pulls/46','/repos/a/b/commits/'+sha+'/check-runs?per_page=50','/repos/a/b/actions/runs/123/jobs?per_page=50','/repos/a/b/actions/runs?branch=main&status=completed&per_page=20']){
  assert.equal(allowedPath(path,'GET'),true,path);
  for(const method of ['POST','PUT','PATCH','DELETE'])assert.equal(allowedPath(path,method),false,method+' '+path);
 }
 for(const path of ['/repos/a/b/pulls/46/merge','/repos/a/b/pulls/46/files','/repos/a/b/pulls/0','/repos/a/b/pulls/x','/repos/a/b/commits/main/check-runs','/repos/a/b/commits/'+sha+'/status','/repos/a/b/actions/runs/123','/repos/a/b/actions/runs/123/logs','/repos/a/b/actions/runs/x/jobs','/repos/a/b/actions/secrets','/repos/a/b/actions/runs/123/jobs/4','/repos/a/b/pulls?state=open&state=all','/repos/a/b/pulls?creator=x'])assert.equal(allowedPath(path,'GET'),false,path);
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

test('unreadable saved session returns to sign-in, keeps the file and is replaced on reconnect',async()=>{
 const dir=await mkdtemp(join(tmpdir(),'gca-test-'));const oldKey=randomBytes(32);const reported=[];
 const provider=async url=>url.pathname==='/user'?Response.json({login:'fixture'}):Response.json([]);
 const origin='https://fixture.invalid';let server;
 try{
  const before=new SessionStore(dir,oldKey);await before.init();const id=await before.create(fixture);const [file]=await readdir(dir);
  const store=new SessionStore(dir,randomBytes(32));await store.init();
  const handler=sessionHandler({store,origin,allowedLogin:'fixture',fetcher:provider,report:m=>reported.push(m)});
  server=createServer(async(req,res)=>{if(!await handler(req,res)){res.statusCode=404;res.end()}});
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  const base='http://127.0.0.1:'+server.address().port;
  const request=(path,method='GET',data)=>fetch(base+path,{method,headers:{'X-GC-Client':'1',Origin:origin,Cookie:'__Host-gca='+id},...(data?{body:JSON.stringify(data)}:{})});
  const restore=await request('/api/session');assert.equal(restore.status,200);assert.deepEqual(await restore.json(),{connected:false});
  assert.equal(restore.headers.get('set-cookie'),null,'cookie survives so a corrected key restores the session');
  assert.equal((await request('/api/github/user')).status,401);
  assert.deepEqual(await readdir(dir),[file]);assert.equal((await before.load(id)).token,fixture);
  assert.equal(reported.length,1);assert.ok(!reported[0].includes(id)&&!reported[0].includes(fixture)&&!reported[0].includes(file));
  await writeFile(join(dir,file),'short');assert.deepEqual(await (await request('/api/session')).json(),{connected:false});
  const login=await request('/api/session','POST',{token:fixture});assert.equal(login.status,200);
  const files=await readdir(dir);assert.equal(files.length,1);assert.notEqual(files[0],file);
 }finally{if(server)await new Promise(resolve=>server.close(resolve));await rm(dir,{recursive:true,force:true})}
});
test('storage faults are not mistaken for a signed-out session',async()=>{
 const dir=await mkdtemp(join(tmpdir(),'gca-test-'));
 try{
  const store=new SessionStore(dir,randomBytes(32));await store.init();const id=await store.create(fixture);const [file]=await readdir(dir);
  await rm(join(dir,file));await mkdir(join(dir,file));
  await assert.rejects(store.load(id),e=>e.code==='EISDIR');
  let status;const res={writeHead:s=>{status=s},end(){}};
  await sessionHandler({store,origin:'https://fixture.invalid',report(){}})({url:'/api/session',method:'GET',headers:{'x-gc-client':'1',cookie:'__Host-gca='+id}},res);
  assert.equal(status,502);
 }finally{await rm(dir,{recursive:true,force:true})}
});
