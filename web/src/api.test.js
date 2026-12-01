import test from 'node:test';
import assert from 'node:assert/strict';
import {createApi,repoPath} from './api.js';
test('repository path rejects traversal and origin injection',()=>{for(const p of ['a/..','a/b/c','a/','a/https:','a/..%2f'])assert.throws(()=>repoPath(p));assert.equal(repoPath('GoreeCloud/github-access'),'/repos/GoreeCloud/github-access')});
test('deletion requires exact name, fresh identity and admin permission',async()=>{
 const requests=[];let target={id:42,full_name:'a/b',permissions:{admin:true}};
 const api=createApi('fixture',async(u,o)=>{requests.push(o.method);assert.equal(u.origin,'https://api.github.com');assert.equal(o.redirect,'error');return o.method==='GET'?{ok:true,status:200,json:async()=>target}:{ok:true,status:204}});
 assert.throws(()=>api.remove('a/b','b',42));assert.deepEqual(requests,[]);
 await assert.rejects(api.remove('a/b','a/b',41),/identity/);assert.deepEqual(requests,['GET']);
 target={...target,permissions:{admin:false}};await assert.rejects(api.remove('a/b','a/b',42),/permission/);
 target={...target,permissions:{admin:true}};await api.remove('a/b','a/b',42);assert.deepEqual(requests,['GET','GET','GET','DELETE']);
});
test('archive fails closed on identity mismatch',async()=>{
 const calls=[];const api=createApi('fixture',async(u,o)=>{calls.push(o.method);return {ok:true,status:200,json:async()=>({id:42,full_name:'a/other',permissions:{admin:true}})}});
 await assert.rejects(api.archive('a/b',42),/identity/);assert.deepEqual(calls,['GET']);
});
test('repository inspection isolates denied sections and bounds reads',async()=>{
 const calls=[];const api=createApi('fixture',async(u,o)=>{calls.push(u.pathname+u.search);assert.equal(o.method,'GET');return u.pathname.endsWith('/actions/runs')?{ok:false,status:403}:{ok:true,status:200,json:async()=>[{name:'main'}]}});
 assert.deepEqual(await api.inspect('a/b'),{branches:[{name:'main'}],commits:[{name:'main'}],runs:null});assert.deepEqual(calls,['/repos/a/b/branches?per_page=20','/repos/a/b/commits?per_page=10','/repos/a/b/actions/runs?per_page=10']);
});
test('pagination and failure handling',async()=>{let n=0;const api=createApi('fixture',async()=>({ok:true,status:200,json:async()=>++n===1?Array(100).fill({}):[{}]}));assert.equal((await api.pages('/user/repos')).length,101);const bad=createApi('fixture',async()=>({ok:false,status:403}));await assert.rejects(bad.request('/user'),/403/);await assert.rejects(bad.request('//bad.example'),/Invalid/)});
