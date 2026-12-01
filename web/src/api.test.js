import test from 'node:test';
import assert from 'node:assert/strict';
import {createApi,repoPath} from './api.js';
test('repository path rejects traversal and origin injection',()=>{for(const p of ['a/..','a/b/c','a/','a/https:','a/..%2f'])assert.throws(()=>repoPath(p));assert.equal(repoPath('GoreeCloud/github-access'),'/repos/GoreeCloud/github-access')});
test('deletion requires exact name; no request on mismatch',async()=>{let calls=0;const api=createApi('fixture',async(u,o)=>{calls++;assert.equal(u.origin,'https://api.github.com');assert.equal(o.redirect,'error');assert.equal(o.method,'DELETE');return {ok:true,status:204}});assert.throws(()=>api.remove('a/b','b'));assert.equal(calls,0);await api.remove('a/b','a/b');assert.equal(calls,1)});
test('pagination and failure handling',async()=>{let n=0;const api=createApi('fixture',async()=>({ok:true,status:200,json:async()=>++n===1?Array(100).fill({}):[{}]}));assert.equal((await api.pages('/user/repos')).length,101);const bad=createApi('fixture',async()=>({ok:false,status:403}));await assert.rejects(bad.request('/user'),/403/);await assert.rejects(bad.request('//bad.example'),/Invalid/)});
