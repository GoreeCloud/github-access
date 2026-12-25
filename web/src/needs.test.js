import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {ago,assembleNeeds,coverage,draftLine,headline,loadNeeds,ownedRepos,pullItem,pullsQuery,repoHealth,repoOfIssue,runsPath,summary} from './needs.js';
import {allowedPath} from '../session.mjs';

const run=(name,workflow_id,conclusion,created_at)=>({id:workflow_id*10,name,workflow_id,conclusion,created_at,head_branch:'main',html_url:'https://github.com/a/b/actions/runs/1'});
const pull=(repo,number,extra={})=>({repository_url:'https://api.github.com/repos/'+repo,number,title:'Change '+number,updated_at:'2026-12-24T12:00:00Z',html_url:`https://github.com/${repo}/pull/${number}`,...extra});
const needs=(failed,waiting,extra={})=>({items:[...Array(failed).fill({mark:'failed'}),...Array(waiting).fill({mark:'waiting'})],well:[],checked:2,eligible:2,pullsKnown:true,morePulls:false,unlisted:0,drafts:null,...extra});

test('only the newest run of each workflow counts',()=>{
 const fixed=repoHealth('a/b',[run('CI',1,'failure','2026-12-23T10:00:00Z'),run('CI',1,'success','2026-12-24T10:00:00Z')]);
 assert.deepEqual([fixed.failed.length,fixed.passed],[0,true]);
 const broken=repoHealth('a/b',[run('CI',1,'success','2026-12-24T10:00:00Z'),run('Nightly build',2,'timed_out','2026-12-24T11:00:00Z')]);
 assert.deepEqual(broken.failed.map(f=>f.title),['Nightly build failed']);
 assert.equal(repoHealth('a/b',[run('CI',1,'cancelled','2026-12-24T10:00:00Z')]).passed,false);
});
test('checks are never guessed',()=>{
 assert.equal(pullItem(pull('a/b',3),null,null).note,'b #3');
 assert.equal(pullItem(pull('a/b',3),new Set(['a/b#3']),new Set()).note,'b #3 · checks passed');
 const failed=pullItem(pull('A/B',3),new Set(),new Set(['a/b#3']));
 assert.deepEqual([failed.mark,failed.note],['failed','B #3 · checks failed']);
});
test('wording matches what GitHub counted, not only what is listed',()=>{
 assert.equal(headline(needs(1,3)),'Four things need you');
 assert.equal(summary(needs(1,3)),'One failed check, three pull requests');
 assert.equal(headline(needs(0,1)),'One thing needs you');
 assert.equal(headline(needs(0,0)),'Nothing needs you');
 assert.equal(coverage(needs(0,0)),null);
 const many=needs(1,100,{unlisted:1150,morePulls:true});
 assert.equal(headline(many),'1,251 things need you');
 assert.equal(summary(many),'One failed check, 1,250 pull requests');
 assert.equal(coverage(many),'Only the 100 newest pull requests are listed.');
 assert.equal(summary(needs(0,0,{drafts:1})),'All checks passed. One draft is still being worked on.');
 assert.equal(draftLine(needs(0,0,{drafts:133})),'133 drafts are still being worked on.');
});
test('missing answers are said and never called quiet',()=>{
 const partial=assembleNeeds({pulls:null,health:[repoHealth('a/b',[run('CI',1,'success','2026-12-24T10:00:00Z')]),null],eligible:2});
 assert.equal(headline(partial),'Nothing found so far');
 assert.equal(summary(partial),'Not everything could be checked.');
 assert.equal(coverage(partial),'Checks were read for 1 of 2 repositories. Pull requests could not be read.');
 assert.deepEqual(partial.well,['a/b']);
});
test('loading stays in bounds, reports progress and goes through the server allowlist',async()=>{
 const asked=[],steps=[],fail=status=>Promise.reject(Object.assign(Error('x'),{status}));
 const request=path=>{
  asked.push(path);
  if(path.includes('/dependabot/'))return Promise.resolve([]);
  const q=new URL(path,'https://x').searchParams.get('q');
  if(q)return q.includes('draft:true')?Promise.resolve({total_count:133,items:[pull('a/r9',90)]}):q.includes('draft:false')?Promise.resolve({total_count:2,items:[pull('a/r0',7),pull('a/r1',8)]}):q.includes('success')?Promise.resolve({total_count:1,items:[pull('a/r0',7)]}):fail(403);
  const repo=path.split('/')[3];
  return repo==='r3'?fail(403):Promise.resolve({workflow_runs:[run('CI',1,repo==='r2'?'failure':'success','2026-12-24T10:00:00Z')]});
 };
 const repos=Array.from({length:120},(_,i)=>({full_name:'a/r'+i,default_branch:'main'}));
 const n=await loadNeeds(request,'a',repos,(done,all)=>steps.push([done,all]));
 assert.equal(asked.filter(p=>p.includes('/actions/runs')).length,100);
 assert.deepEqual([steps[0],steps.at(-1)],[[0,100],[100,100]]);
 assert.deepEqual([n.checked,n.eligible,n.drafts],[99,120,133]);
 assert.deepEqual(n.items.map(i=>i.title),['CI failed','Change 7','Change 8']);
 assert.equal(n.items[1].note,'r0 #7 · checks passed');
 for(const path of asked)assert.ok(allowedPath(path,'GET'),path);
 await assert.rejects(loadNeeds(path=>path.startsWith('/search')?fail(403):fail(401),'a',repos),e=>e.status===401);
});
test('alerts are read only when the token allows them',async()=>{
 const alert={number:1,created_at:'2026-12-24T10:00:00Z',security_advisory:{summary:'Uses all memory',severity:'high'}},repos=Array.from({length:9},(_,i)=>({full_name:'a/r'+i,default_branch:'main'}));
 const run=async answer=>{const asked=[];const n=await loadNeeds(path=>{if(path.startsWith('/search'))return Promise.resolve({total_count:0,items:[]});if(!path.includes('/dependabot/'))return Promise.resolve({workflow_runs:[]});asked.push(path);assert.ok(allowedPath(path,'GET'),path);return answer(path)},'a',repos);return [n,asked.length]};
 const no=reason=>Promise.reject(Object.assign(Error('x'),{status:403,reason}));
 const [refused,once]=await run(()=>no('Resource not accessible by personal access token'));
 assert.deepEqual([headline(refused),once],['Nothing needs you',1]);
 const [open,all]=await run(p=>p.includes('/r1/')?Promise.resolve([alert]):p.includes('/r0/')?no('Dependabot alerts are disabled for this repository.'):Promise.resolve([]));
 assert.deepEqual([all,headline(open),summary(open),open.items[0].note],[9,'One thing needs you','One alert','r1 · high · no fix yet']);
});
test('requests are encoded and scoped',()=>{
 assert.ok(decodeURIComponent(pullsQuery('GoreeCloud','failure')).includes('user:GoreeCloud is:open is:pr archived:false status:failure&'));
 assert.ok(decodeURIComponent(pullsQuery('a')).includes('archived:false draft:false&'));
 assert.ok(pullsQuery('a','draft').endsWith('&per_page=1'));
 assert.equal(runsPath('a/b','feature/x&y'),'/repos/a/b/actions/runs?branch=feature%2Fx%26y&status=completed&per_page=20');
 for(const bad of [()=>pullsQuery('a b'),()=>pullsQuery('a','pending'),()=>runsPath('a/b/c','main'),()=>runsPath('a/b',''),()=>repoOfIssue({repository_url:'https://evil.example/repos/a/b'})])assert.throws(bad);
});
test('only repositories that the owner looks after are checked',()=>{
 const r=(name,extra)=>({name,owner:{login:'me'},default_branch:'main',pushed_at:'2026-01-01',...extra});
 assert.deepEqual(ownedRepos([r('old'),r('new',{pushed_at:'2026-12-01'}),r('other',{owner:{login:'x'}}),r('archived',{archived:true}),r('empty',{default_branch:null})],'me').map(x=>x.name),['new','old']);
});
test('ages read naturally',()=>{
 const now=Date.parse('2026-12-24T14:00:00Z');
 for(const [at,text] of [['2026-12-24T13:59:40Z','just now'],['2026-12-24T13:40:00Z','20 min ago'],['2026-12-24T12:50:00Z','1 hr ago'],['2026-12-23T10:00:00Z','yesterday'],['2026-12-05T10:00:00Z','19 days ago'],['bad','Time unknown'],[undefined,'Time unknown']])assert.equal(ago(at,now),text);
});

// The palette is the approved one, so a later change must keep it readable.
const css=readFileSync(new URL('./theme.css',import.meta.url),'utf8');
const looks=[...css.matchAll(/:root(?:\[data-theme="dark"\])?\{([^}]+)\}/g)].map(m=>Object.fromEntries([...m[1].matchAll(/--([\w-]+):(#[0-9A-Fa-f]{6})/g)].map(([,k,v])=>[k,v])));
const light=hex=>{const [r,g,b]=[1,3,5].map(i=>parseInt(hex.slice(i,i+2),16)/255).map(v=>v<=.04045?v/12.92:((v+.055)/1.055)**2.4);return .2126*r+.7152*g+.0722*b};
const contrast=(a,b)=>{const [low,high]=[light(a),light(b)].sort((x,y)=>x-y);return (high+.05)/(low+.05)};
test('text and marks have enough contrast in both looks',()=>{
 assert.equal(looks.length,2);
 for(const c of looks){
  for(const [front,back] of [['text','ground'],['muted','ground'],['text','panel'],['muted','panel'],['link','ground'],['link','panel'],['on-top','top'],['soft-top','top'],['on-top','chip'],['on-action','action'],['on-quiet','quiet'],['muted','bar'],['link','bar'],['text','state'],['state-text','state'],['link','state'],['error','ground'],['error','panel'],['passed-text','ground'],['text','chosen'],['muted','chosen']])
   assert.ok(contrast(c[front],c[back])>=4.5,`${front} on ${back}: ${contrast(c[front],c[back]).toFixed(2)}`);
  for(const [front,back] of [['ring','ground'],['failed','ground'],['passed','ground'],['field','ground'],['focus','ground']])assert.ok(contrast(c[front],c[back])>=3,`${front} on ${back}`);
 }
});
