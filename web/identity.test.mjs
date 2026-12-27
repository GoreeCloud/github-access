import test from 'node:test';
import assert from 'node:assert/strict';
import {spawn} from 'node:child_process';
import {createServer,request} from 'node:http';
import {mkdtemp,readdir,rm,stat,writeFile} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {randomBytes} from 'node:crypto';
import {fileURLToPath} from 'node:url';
import {SessionStore,peopleOf,placeOf,sessionHandler} from './session.mjs';

const origin='https://app.example.org',one='1b4e28ba-2fa1-41d2-883f-0016d3cca427',two='6ba7b810-9dad-41d1-80b4-00c04fd430c8',stranger='7c9e6679-7425-40de-944b-e07fc1f90ae7';
const github=async(url,init)=>{
 const token=init.headers.Authorization.slice(7);
 return token.startsWith('refused')?new Response('{}',{status:401}):Response.json({login:token.split('_')[0],id:1});
};
async function serve(run,options={}){
 const dir=await mkdtemp(join(tmpdir(),'gca-identity-'));const store=new SessionStore(dir,randomBytes(32));await store.init();
 const handler=sessionHandler({store,origin,people:peopleOf(one+','+two),fetcher:github,report:()=>{},...options});
 const server=createServer(async(q,s)=>{if(!await handler(q,s)){s.writeHead(404);s.end()}});await new Promise(r=>server.listen(0,'127.0.0.1',r));
 const base='http://127.0.0.1:'+server.address().port;
 const ask=async(person,path='/api/session',method='GET',data,more={})=>{
  const r=await fetch(base+path,{method,headers:{'X-GC-Client':'1',Origin:origin,...(person?{'X-GoreeCloud-Account':person}:{}),...more},...(data?{body:JSON.stringify(data)}:{})});
  return {status:r.status,cookie:r.headers.get('set-cookie'),data:r.status===204?null:await r.json()};
 };
 try{await run({ask,store,dir})}finally{server.closeAllConnections();server.close();await rm(dir,{recursive:true,force:true})}
}

test('nobody gets anything before signing in, and a stranger is told so',()=>serve(async({ask})=>{
 assert.deepEqual((await ask(null)).data,{identity:true,signedIn:false,allowed:false,connected:false});
 assert.deepEqual((await ask(stranger)).data,{identity:true,signedIn:true,allowed:false,connected:false});
 for(const [person,status] of [[null,401],[stranger,403],['x',403],[one+','+two,403]])for(const [path,method,data] of [['/api/session','POST',{token:'one_fixture_token'}],['/api/session','DELETE'],['/api/github/user','GET'],['/api/act','POST',{}],['/api/abilities','POST',{}],['/api/log/a/b/1','GET']])
  assert.equal((await ask(person,path,method,data)).status,status,`${person} ${method} ${path}`);
}));
test('each account keeps its own GitHub connection, on every device, without a browser cookie',()=>serve(async({ask,dir})=>{
 assert.deepEqual((await ask(one)).data,{identity:true,signedIn:true,allowed:true,connected:false});
 const made=await ask(one,'/api/session','POST',{token:'one_fixture_token'});assert.equal(made.status,200);assert.equal(made.cookie,null);
 assert.equal((await ask(one)).data.connected,true);assert.equal((await ask(two)).data.connected,false);
 assert.equal((await ask(one,'/api/github/user')).data.login,'one');assert.equal((await ask(two,'/api/github/user')).status,401);
 await ask(two,'/api/session','POST',{token:'two_fixture_token'});assert.equal((await ask(two,'/api/github/user')).data.login,'two');
 assert.ok((await readdir(dir)).every(f=>!f.includes(one)&&!f.includes(two)));
 await ask(two,'/api/session','DELETE');assert.equal((await ask(two)).data.connected,false);assert.equal((await ask(one)).data.connected,true);
 await ask(one,'/api/session','POST',{token:'new_fixture_token'});assert.equal((await ask(one,'/api/github/user')).data.login,'new');assert.equal((await readdir(dir)).length,1);
}));
test('a connection from before moves to the first allowed person with that browser, once',()=>serve(async({ask,store})=>{
 const old=await store.create('old_fixture_token'),Cookie='__Host-gca='+old;
 assert.equal((await ask(null,'/api/session','GET',undefined,{Cookie})).data.connected,false);
 assert.equal((await ask(stranger,'/api/session','GET',undefined,{Cookie})).data.connected,false);
 assert.equal((await ask(null,'/api/github/user','GET',undefined,{Cookie})).status,401);
 const moved=await ask(one,'/api/session','GET',undefined,{Cookie});assert.equal(moved.data.connected,true);assert.match(moved.cookie,/^__Host-gca=;.*Max-Age=0/);
 assert.equal(await store.load(old),null);assert.equal((await ask(two,'/api/session','GET',undefined,{Cookie})).data.connected,false);
 assert.equal((await ask(one,'/api/github/user')).data.login,'old');
}));
test('without GoreeCloud Identity, the header of the gate means nothing',()=>serve(async({ask,store})=>{
 await store.create('one_fixture_token',placeOf(one));
 assert.deepEqual((await ask(one)).data,{connected:false});assert.equal((await ask(one,'/api/github/user')).status,401);
},{people:undefined}));
test('the list of people is exact',()=>{
 assert.deepEqual([...peopleOf(` ${one}, ${two} `)],[one,two]);
 for(const list of ['','short',one+',',one+','+one,one+' '+two,'*'])assert.throws(()=>peopleOf(list),/account IDs/);
});
test('with GoreeCloud Identity, the server listens on a private socket and nowhere else',async()=>{
 const dir=await mkdtemp(join(tmpdir(),'gca-socket-')),here=fileURLToPath(new URL('.',import.meta.url)),socket=join(dir,'app.sock');
 const env={PATH:process.env.PATH,GCA_ORIGIN:origin,GCA_SESSION_DIR:join(dir,'sessions'),GCA_SESSION_KEY:randomBytes(32).toString('base64')};
 const start=more=>{const p=spawn(process.execPath,[join(here,'server.mjs')],{cwd:dir,env:{...env,...more},stdio:['ignore','ignore','pipe']});let words='';p.stderr.on('data',d=>{words+=d});return {p,ended:new Promise(r=>p.on('exit',code=>r({code,words})))}};
 try{
  for(const more of [{GCA_PEOPLE:one},{GCA_SOCKET:socket,GCA_ALLOWED_LOGIN:'me'},{GCA_PEOPLE:one,GCA_SOCKET:'app.sock'},{GCA_PEOPLE:'me',GCA_SOCKET:socket}])assert.notEqual((await start(more).ended).code,0,JSON.stringify(more));
  await writeFile(socket,'not a socket');assert.match((await start({GCA_PEOPLE:one,GCA_SOCKET:socket}).ended).words,/taken by another file/);await rm(socket);
  for(let run=0;run<2;run++){ // The second start finds the socket that a killed run left behind.
   const {p,ended}=start({GCA_PEOPLE:one,GCA_SOCKET:socket});
   const talk=()=>new Promise((r,j)=>{let text='';request({socketPath:socket,path:'/api/session',headers:{'X-GC-Client':'1','X-GoreeCloud-Account':one}},s=>{s.on('data',d=>{text+=d});s.on('end',()=>r(JSON.parse(text)))}).on('error',j).end()});
   let answer;for(let i=0;i<100&&!answer;i++)answer=await talk().catch(()=>new Promise(r=>setTimeout(r,50)));
   assert.equal((await stat(socket)).mode&0o777,0o660);
   assert.deepEqual(answer,{identity:true,signedIn:true,allowed:true,connected:false});
   if(run===0){await assert.rejects(fetch('http://127.0.0.1:8780/',{signal:AbortSignal.timeout(1000)}));p.kill('SIGKILL')}else p.kill('SIGTERM');
   assert.equal((await ended).code,run===0?null:0);
  }
 }finally{await rm(dir,{recursive:true,force:true})}
});
