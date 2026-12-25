import test from 'node:test';
import assert from 'node:assert/strict';
import {failedFirst,stepName,changedFiles,eventRow,issuePage,licenseOf,newestRelease,placeHash,plain,pullPage,readPlace,repoDetails,runPage,stageOf} from './pages.js';
import {allowedPath} from '../session.mjs';

const sha='a'.repeat(40),refuse=status=>Promise.reject(Object.assign(Error('x'),{status}));
const table=answers=>{const asked=[];return {asked,request:path=>{asked.push(path);const a=answers[path];return typeof a==='number'?refuse(a):a===undefined?refuse(404):Promise.resolve(a)}}};

test('facts are said and never guessed',()=>{
 assert.deepEqual([{},{license:null},{license:{spdx_id:'NOASSERTION'}},{license:{spdx_id:'AGPL-3.0'}}].map(licenseOf),['None','None','Not recognized','AGPL-3.0']);
 assert.deepEqual([['android','stage-alpha'],['android'],['stage-alpha','stage-stable'],['stage-finished'],undefined].map(topics=>stageOf({topics})),['Alpha',null,null,null,null]);
 assert.deepEqual([null,[{draft:true,tag_name:'v9'}],[{draft:true,tag_name:'v9'},{tag_name:'v1'}]].map(newestRelease),['Not shared','None yet','v1']);
});
test('refused parts stay apart from empty ones, and every read is on the server list',async()=>{
 const pull={title:'Change',state:'open',head:{sha,ref:'fix/x'},base:{ref:'main'},mergeable:null,changed_files:4,body:'## What\nIt **works**.'};
 const p=table({'/repos/a/b/pulls/5':pull,[`/repos/a/b/commits/${sha}/check-runs?per_page=50`]:403,'/repos/a/b/issues/5/comments?per_page=100':[]});
 const page=await pullPage(p.request,'a/b',5);
 assert.deepEqual([page.checks,page.comments,page.body,page.state,page.conflicts],[null,[],'What\nIt works.','ready',null]);
 const i=table({'/repos/a/b/issues/6':{title:'Back',state:'open',labels:[{name:'bug'}],user:{login:'me'},body:null},'/repos/a/b/issues/6/comments?per_page=100':[{user:{login:'you'},body:'Yes'}]});
 assert.deepEqual((await issuePage(i.request,'a/b',6)).said.map(s=>[s.who,s.text]),[['me opened this','No description.'],['you','Yes']]);
 const r=table({'/repos/a/b/actions/runs/9':{name:'CI',conclusion:'failure',head_branch:'main'},'/repos/a/b/actions/runs/9/jobs?per_page=50':{jobs:[{id:1,name:'Web',conclusion:'success'},{id:2,name:'Android',conclusion:'failure',steps:[{name:'Set up',conclusion:'success'},{name:'Cache',conclusion:'skipped'},{name:'Package',conclusion:'failure'}]}]}});
 const logs=[],run=await runPage(r.request,'a/b',9,async(...a)=>{logs.push(a);return ['BUILD FAILED']});
 assert.deepEqual([run.title,run.steps.map(s=>s.name),run.log,logs],['CI failed',['Package','Set up'],['BUILD FAILED'],[['a/b',2]]]);
 const d=table({'/repos/a/b/issues?state=open&sort=updated&direction=desc&per_page=50':[{number:1},{number:2,pull_request:{}}],'/repos/a/b/releases?per_page=20':[]});
 const details=await repoDetails(d.request,'a/b');
 assert.deepEqual([details.pulls,details.issues.map(x=>x.number),details.releases],[null,[1],[]]);
 const f=table({'/repos/a/b/pulls/5/files?per_page=100':[{filename:'x',additions:1,deletions:2}]});
 assert.deepEqual(await changedFiles(f.request,'a/b',5),[{name:'x',added:1,removed:2,patch:null}]);
 for(const path of [p,i,r,d,f].flatMap(t=>t.asked))assert.ok(allowedPath(path,'GET'),path);
 await assert.rejects(pullPage(table({'/repos/a/b/pulls/5':pull,[`/repos/a/b/commits/${sha}/check-runs?per_page=50`]:401}).request,'a/b',5),e=>e.status===401);
 for(const n of [0,-1,1.5,'5'])await assert.rejects(pullPage(p.request,'a/b',n));
});
test('text loses its markup and nothing else',()=>{
 assert.equal(plain('<!-- hidden -->\n# One\n\n\n\n- **Two** and [link](https://x.example) ![i](u)'),'One\n\n• Two and link');
 assert.equal(plain('x'.repeat(50),10).length,11);assert.equal(plain(null),'');
});
test('the address says where the person is, and strange ones lead home',()=>{
 for(const at of [{place:'home',repo:null,kind:null,number:null},{place:'repos',repo:'a/b',kind:null,number:null},{place:'home',repo:'a/b',kind:'pull',number:5},{place:'repos',repo:'a/b',kind:'files',number:null},{place:'settings',repo:null,kind:'token',number:null}])assert.deepEqual(readPlace(placeHash(at)),at);
 assert.deepEqual(readPlace('#nowhere/a/b/pull/5').place,'home');
 for(const bad of ['#repos/../b','#repos/a/b%2fc','#repos/a/..'])assert.equal(readPlace(bad).repo,null,bad);
 for(const bad of ['#repos/a/b/pull/x','#repos/a/b/pull/-1','#repos/a/b/steal/5'])assert.equal(readPlace(bad).kind,null,bad);
});
test('events open the right page and keep their number',()=>{
 const e=(type,payload)=>eventRow({type,payload,repo:{name:'a/b'},created_at:'x'});
 assert.deepEqual([e('PullRequestEvent',{action:'opened',number:5}).title,e('PullRequestEvent',{number:5}).item.kind],['Opened pull request #5','pull']);
 assert.equal(e('IssuesEvent',{action:'closed',issue:{number:6,title:'Back'}}).what,'Closed issue #6');
 assert.equal(e('IssueCommentEvent',{issue:{number:7,pull_request:{}}}).item.kind,'pull');
 assert.deepEqual([e('PushEvent',{}).title,e('PushEvent',{}).item],['Pushed commits',null]);
});
test('failures come first and step names are short',()=>{
 assert.deepEqual(failedFirst([{mark:'passed',name:'a'},{mark:'failed',name:'b'},{mark:'quiet',name:'c'},{mark:'failed',name:'d'}]).map(s=>s.name),['b','d','a','c']);
 assert.equal(stepName('Run actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1'),'Run actions/checkout');
 assert.equal(stepName('Post Run gradle/actions/setup-gradle@v4.1'),'Post Run gradle/actions/setup-gradle');
 assert.equal(stepName('Run npm install x@1.2'),'Run npm install x@1.2');
 assert.equal(stepName(null),'Check');
});
