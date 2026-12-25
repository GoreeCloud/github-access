import test from 'node:test';
import assert from 'node:assert/strict';
import {createApi,repoPath,contentPath,decodeFile} from './api.js';
test('repository path rejects traversal and origin injection',()=>{for(const p of ['a/..','a/b/c','a/','a/https:','a/..%2f'])assert.throws(()=>repoPath(p));assert.equal(repoPath('GoreeCloud/github-access'),'/repos/GoreeCloud/github-access')});
test('deletion requires exact name, fresh identity and admin permission',async()=>{
 const requests=[];let target={id:42,full_name:'a/b',permissions:{admin:true}};
 const api=createApi('fixture',async(u,o)=>{requests.push(o.method);assert.equal(u.origin,'https://api.github.com');assert.equal(o.redirect,'error');return o.method==='GET'?{ok:true,status:200,json:async()=>target}:{ok:true,status:204}},true);
 assert.throws(()=>api.remove('a/b','b',42));assert.deepEqual(requests,[]);
 await assert.rejects(api.remove('a/b','a/b',41),/identity/);assert.deepEqual(requests,['GET']);
 target={...target,permissions:{admin:false}};await assert.rejects(api.remove('a/b','a/b',42),/permission/);
 target={...target,permissions:{admin:true}};await api.remove('a/b','a/b',42);assert.deepEqual(requests,['GET','GET','GET','DELETE']);
});
test('archive fails closed on identity mismatch',async()=>{
 const calls=[];const api=createApi('fixture',async(u,o)=>{calls.push(o.method);return {ok:true,status:200,json:async()=>({id:42,full_name:'a/other',permissions:{admin:true}})}},true);
 await assert.rejects(api.archive('a/b',42),/identity/);assert.deepEqual(calls,['GET']);
});
test('repository inspection isolates denied sections and bounds reads',async()=>{
 const calls=[];const api=createApi('fixture',async(u,o)=>{calls.push(u.pathname+u.search);assert.equal(o.method,'GET');return u.pathname.endsWith('/actions/runs')?{ok:false,status:403}:{ok:true,status:200,json:async()=>[{name:'main'}]}});
 assert.deepEqual(await api.inspect('a/b'),{branches:[{name:'main'}],commits:[{name:'main'}],runs:null});assert.deepEqual(calls,['/repos/a/b/branches?per_page=20','/repos/a/b/commits?per_page=10','/repos/a/b/actions/runs?per_page=10']);
});
test('pagination and failure handling',async()=>{let n=0;const api=createApi('fixture',async()=>({ok:true,status:200,json:async()=>++n===1?Array(100).fill({}):[{}]}));assert.equal((await api.pages('/user/repos')).length,101);const bad=createApi('fixture',async()=>({ok:false,status:403}));await assert.rejects(bad.request('/user'),/403/);await assert.rejects(bad.request('//bad.example'),/Invalid/)});
test('read-only API refuses every mutation before network',async()=>{
 let calls=0;const api=createApi('fixture',async()=>{calls++;throw Error('unexpected network')});
 await assert.rejects(api.create('name','',true),/Read-only/);await assert.rejects(api.archive('a/b',42),/Read-only/);assert.throws(()=>api.remove('a/b','a/b',42),/Read-only/);assert.equal(calls,0);
});
test('commit pinned paths encode names and reject traversal',()=>{
 const sha='a'.repeat(40);assert.equal(contentPath('a/b',['folder x','a#?.kt'],sha),'/repos/a/b/contents/folder%20x/a%23%3F.kt?ref='+sha);
 for(const p of ['..','a/b','a\\b',''])assert.throws(()=>contentPath('a/b',[p],sha));assert.throws(()=>contentPath('a/b',[],'main'));
});
test('text decoder rejects binary, oversized, incomplete and malformed data',()=>{
 assert.equal(decodeFile({type:'file',encoding:'base64',size:3,content:'YWJj'}),'abc');
 for(const f of [{size:131073,content:'YWJj'},{size:2,content:'YWJj'},{size:1,content:'AA=='},{size:1,content:'/w=='}])assert.throws(()=>decodeFile({type:'file',encoding:'base64',...f}));
});
test('browse resolves branch then pins reads to commit and does not follow returned URLs',async()=>{
 const sha='a'.repeat(40);const calls=[];const api=createApi('fixture',async(u,o)=>{calls.push(u.pathname+u.search);assert.equal(o.method,'GET');assert.equal(u.origin,'https://api.github.com');return {ok:true,status:200,json:async()=>u.pathname.includes('/commits/')?{sha}:[{name:'z',type:'file',download_url:'https://other.example/'},{name:'dir',type:'dir'},{name:'sub',type:'file',submodule_git_url:'https://other.example/'}]}});
 assert.equal(await api.snapshot('a/b','main'),sha);const r=await api.browse('a/b',[],sha);assert.equal(r.entries[0].type,'dir');assert.equal(r.entries.find(e=>e.name==='sub').type,'submodule');assert.deepEqual(calls,['/repos/a/b/commits/main','/repos/a/b/contents?ref='+sha]);
});
test('persistent web session uses only same-origin cookie transport',async()=>{
 const api=createApi('server-session',async(u,o)=>{assert.equal(u,'/api/github/user');assert.equal(o.headers.Authorization,undefined);assert.equal(o.headers['X-GC-Client'],'1');assert.equal(o.credentials,'same-origin');return {ok:true,status:200,json:async()=>({login:'fixture'})}});
 assert.equal((await api.request('/user')).login,'fixture');
});

test('appearance defaults to light and only explicit dark is retained',async()=>{
 const {normalizeTheme}=await import('./theme.js');
 for(const value of [undefined,null,'system','invalid','light'])assert.equal(normalizeTheme(value),'light');
 assert.equal(normalizeTheme('dark'),'dark');
});

test('one pull request and one run are read by number, and refused checks stay unknown',async()=>{
 const sha='b'.repeat(40),calls=[];
 const api=createApi('fixture',async u=>{calls.push(u.pathname+u.search);if(u.pathname.endsWith('/check-runs'))return {ok:false,status:403};return {ok:true,status:200,json:async()=>u.pathname.endsWith('/jobs')?{jobs:[{name:'Build'}]}:{body:null,head:{sha,ref:'fix/x'},base:{ref:'main'}}}});
 assert.deepEqual(await api.pull('a/b',46),{body:'',from:'fix/x',to:'main',checks:null});
 assert.deepEqual(await api.jobs('a/b',9),[{name:'Build'}]);
 assert.deepEqual(calls,['/repos/a/b/pulls/46','/repos/a/b/commits/'+sha+'/check-runs?per_page=50','/repos/a/b/actions/runs/9/jobs?per_page=50']);
 for(const n of [0,-1,1.5,'46',NaN])await assert.rejects(api.pull('a/b',n));
});
test('failed requests carry their status',async()=>{
 const api=createApi('fixture',async()=>({ok:false,status:401}));
 await assert.rejects(api.request('/user'),e=>e.status===401);
});
