import test from 'node:test';
import assert from 'node:assert/strict';
import {Readable} from 'node:stream';
import {abilities,act,allowed,lastBytes,logAddress,logEnd,pictureAddress,Refused} from './actions.mjs';

const sha='a'.repeat(40),denied={status:403,message:'Resource not accessible by personal access token'};
const repo=(extra={})=>({id:7,full_name:'a/b',allow_squash_merge:true,topics:[],...extra});
const pull=(extra={})=>({state:'open',draft:false,mergeable:true,head:{sha},base:{ref:'main'},...extra});
/** Answers from a table and remembers every request. */
function fake(answers){
 const asked=[],bodies=[];
 const github=async(path,method='GET',body)=>{asked.push(method+' '+path);if(body)bodies.push(body);const a=answers[method+' '+path];return a===undefined?{status:404,message:''}:a.status?a:{status:200,data:a}};
 return {github,asked,bodies,changes:()=>asked.filter(a=>!a.startsWith('GET'))};
}
const every=[{kind:'merge',number:5,sha},{kind:'comment',number:5,text:'Hi'},{kind:'state',number:5,open:false},{kind:'issue',title:'T',text:''},{kind:'rerun',run:9},{kind:'stage',stage:'Alpha'}].map(x=>({repo:'a/b',id:7,...x}));

test('strange requests are refused before anything is asked',async()=>{
 const f=fake({});
 const bad=[null,{},{kind:'delete',repo:'a/b',id:7},{kind:'__proto__',repo:'a/b',id:7},...every.flatMap(x=>[{...x,repo:'a/..'},{...x,repo:'../b'},{...x,repo:'a/b/c'},{...x,repo:'a/b?x=1'},{...x,repo:['a/b']},{...x,id:0},{...x,id:'7'}]),
  {...every[0],sha:'main'},{...every[0],number:-1},{...every[1],text:'  '},{...every[1],text:'x'.repeat(10001)},{...every[2],open:'no'},{...every[3],title:''},{...every[3],title:'x'.repeat(257)},{...every[4],run:1.5},{...every[5],stage:'Finished'}];
 for(const x of bad)await assert.rejects(act(x,f.github),e=>e instanceof Refused&&e.status===400,JSON.stringify(x));
 assert.deepEqual(f.asked,[]);
});
test('every change stops when the repository is another one or cannot be read',async()=>{
 for(const answers of [{'GET /repos/a/b':repo({id:8})},{'GET /repos/a/b':repo({full_name:'a/c'})},{}]){
  const f=fake(answers);
  for(const x of every)await assert.rejects(act(x,f.github),Refused);
  assert.deepEqual(f.changes(),[]);
 }
});
test('merging needs an open, ready and unchanged pull request',async()=>{
 for(const bad of [{state:'closed'},{draft:true},{head:{sha:'b'.repeat(40)}},{mergeable:false}]){
  const f=fake({'GET /repos/a/b':repo(),'GET /repos/a/b/pulls/5':pull(bad)});
  await assert.rejects(act(every[0],f.github),e=>e.status===409);
  assert.deepEqual(f.changes(),[]);
 }
 const f=fake({'GET /repos/a/b':repo(),'GET /repos/a/b/pulls/5':pull(),'PUT /repos/a/b/pulls/5/merge':{merged:true}});
 await act(every[0],f.github);
 assert.deepEqual(f.bodies,[{sha,merge_method:'squash'}]);
 const m=fake({'GET /repos/a/b':repo({allow_squash_merge:false,allow_merge_commit:true}),'GET /repos/a/b/pulls/5':pull({mergeable:null}),'PUT /repos/a/b/pulls/5/merge':{}});
 await act(every[0],m.github);
 assert.equal(m.bodies[0].merge_method,'merge');
});
test('comments, issues and runs send only what they need',async()=>{
 const f=fake({'GET /repos/a/b':repo(),'POST /repos/a/b/issues/5/comments':{},'PATCH /repos/a/b/issues/5':{},'POST /repos/a/b/issues':{number:12},'POST /repos/a/b/actions/runs/9/rerun-failed-jobs':{status:201}});
 await act({...every[1],text:' Looks good ',extra:'x'},f.github);await act(every[2],f.github);
 assert.deepEqual(await act(every[3],f.github),{number:12});await act(every[4],f.github);
 assert.deepEqual(f.bodies,[{body:'Looks good'},{state:'closed'},{title:'T',body:''}]);
});
test('a stage replaces only the old stage',async()=>{
 const f=fake({'GET /repos/a/b':repo({topics:['android','stage-alpha','linux']}),'PUT /repos/a/b/topics':{names:['android','linux','stage-beta']}});
 assert.deepEqual(await act({...every[5],stage:'Beta'},f.github),{topics:['android','linux','stage-beta']});
 assert.deepEqual(f.bodies,[{names:['android','linux','stage-beta']}]);
 const full=fake({'GET /repos/a/b':repo({topics:Array.from({length:20},(_,i)=>'t'+i)})});
 await assert.rejects(act(every[5],full.github),/20 topics/);assert.deepEqual(full.changes(),[]);
});
test('a refused change says what the token needs',async()=>{
 const f=fake({'GET /repos/a/b':repo(),'POST /repos/a/b/actions/runs/9/rerun-failed-jobs':denied});
 await assert.rejects(act(every[4],f.github),e=>e.status===403&&e.message.includes('Actions: write'));
 assert.equal(allowed(403,'API rate limit exceeded'),null);assert.equal(allowed(500),null);assert.equal(allowed(422),true);
});
test('abilities come from requests that cannot change anything',async()=>{
 const f=fake({'GET /repos/a/b/contents':[],'GET /repos/a/b/dependabot/alerts?state=open&severity=critical,high&per_page=30':denied,'GET /notifications?per_page=1':{status:403,message:''},'POST /repos/a/b/issues':{status:422,message:''},'POST /repos/a/b/actions/runs/1/rerun-failed-jobs':denied,'GET /repos/a/b/pulls?state=closed&per_page=30':[{number:3,merged_at:null},{number:2,merged_at:'2026-12-01'}],'PUT /repos/a/b/pulls/2/merge':{status:405,message:''}});
 assert.deepEqual(await abilities('a/b',true,f.github),{read:true,alerts:false,inbox:false,write:true,rerun:false,merge:true});
 assert.deepEqual(f.bodies,[{},{sha:'0'.repeat(40)}]);
 const q=fake({});await abilities('a/b',false,q.github);assert.deepEqual(q.changes(),[]);
 await assert.rejects(abilities('a/b',true,async()=>({status:401})),e=>e.status===401);
});
test('logs come from GitHub storage only and are short and readable',async()=>{
 assert.equal(logAddress('https://results.blob.core.windows.net/x?sig=1').hostname,'results.blob.core.windows.net');
 for(const bad of [undefined,'http://a.blob.core.windows.net/x','https://evil.example/x','https://a.blob.core.windows.net.evil.example/x','https://me@a.blob.core.windows.net/x','https://a.blob.core.windows.net:8443/x'])assert.throws(()=>logAddress(bad),Refused);
 const raw='2026-12-25T10:00:00.1234567Z ##[group]Run\n2026-12-25T10:00:01.0Z \u001B[31mCould not find signing key\u001B[0m\n\n2026-12-25T10:00:02.0Z ##[error]Process completed with exit code 1.\n2026-12-25T10:00:03.0Z Post job cleanup.';
 assert.deepEqual(logEnd(raw),['Could not find signing key','Process completed with exit code 1.']);
 assert.equal(await lastBytes(Readable.from([Buffer.from('x'.repeat(100000)),Buffer.from('tail')]),4),'tail');
});
test('only the picture of the account itself is fetched',()=>{
 assert.equal(pictureAddress({id:9,avatar_url:'https://avatars.githubusercontent.com/u/9?v=4'}).href,'https://avatars.githubusercontent.com/u/9?s=96');
 for(const avatar_url of [undefined,'https://avatars.githubusercontent.com/u/8?v=4','https://evil.example/u/9','http://avatars.githubusercontent.com/u/9'])assert.equal(pictureAddress({id:9,avatar_url}),null);
});
