import assert from 'node:assert/strict';
import test from 'node:test';
import vm from 'node:vm';
import {mkdtemp,mkdir,writeFile} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {makeWorker} from './make-sw.mjs';

const source=fileURLToPath(new URL('./sw.js',import.meta.url)),origin='https://app.example.org';
async function build(page){
 const dist=await mkdtemp(join(tmpdir(),'gca-sw-'));await mkdir(join(dist,'assets'));
 for(const f of ['favicon.ico','favicon.svg','icon-180.png','icon-192.png','icon-512.png','icon-maskable.png','app.webmanifest'])await writeFile(join(dist,f),f);
 await writeFile(join(dist,'index.html'),page);await writeFile(join(dist,'assets/'+page+'.js'),'code of '+page);
 return {worker:await makeWorker(dist,source),files:{'/':page,['/assets/'+page+'.js']:'code of '+page,...Object.fromEntries(['favicon.ico','favicon.svg','icon-180.png','icon-192.png','icon-512.png','icon-maskable.png','app.webmanifest'].map(f=>['/'+f,f]))}};
}
const store=new Map();
const caches={open:async name=>{if(!store.has(name))store.set(name,new Map());const c=store.get(name);return {put:async(k,v)=>{c.set(k,v)},match:async k=>c.get(k)?.clone()}},keys:async()=>[...store.keys()],delete:async name=>store.delete(name)};
function start(worker,net){
 const on={},preload={on:false,enable:async()=>{preload.on=true}};
 vm.runInNewContext(worker,{self:{addEventListener:(n,f)=>{on[n]=f},clients:{claim:async()=>{}},registration:{navigationPreload:preload},location:{origin}},caches,crypto,URL,Uint8Array,Error,Object,Promise,fetch:async r=>net(typeof r==='string'?r:new URL(r.url).pathname)});
 const wait=async name=>{let p;on[name]({waitUntil:x=>{p=x}});await p};
 const ask=async(path,mode='no-cors',method='GET',preloadResponse)=>{let p;on.fetch({preloadResponse,request:{url:new URL(path,origin).href,mode,method},respondWith:x=>{p=x}});return p===undefined?null:(await p).text()};
 return {wait,ask,preload};
}
const from=files=>async path=>path in files?new Response(files[path]):new Response('missing',{status:404});
const away=async()=>{throw new TypeError('no connection')};

test('the app opens without a connection, and private answers are never kept',async()=>{
 store.clear();const one=await build('one');let net=from(one.files);
 const w=start(one.worker,p=>net(p));await w.wait('install');await w.wait('activate');
 net=away;
 assert.equal(await w.ask('/','navigate'),'one');
 assert.equal(await w.ask('/anything','navigate'),'one');
 assert.equal(await w.ask('/assets/one.js'),'code of one');
 for(const path of ['/api/session','/api/github/user','/api/picture','/sign-in/start?to=/','/sign-in/callback?code=x'])assert.equal(await w.ask(path),null,path);
 assert.equal(await w.ask('/','navigate','POST'),null);
 assert.equal(await w.ask('https://other.example.org/assets/one.js'),null);
 assert.deepEqual([...[...store.values()][0].keys()].filter(k=>k.startsWith('/api')||k.startsWith('/sign-in')),[]);
});
test('online, the page comes from the server, and a server fault shows the kept page',async()=>{
 store.clear();const one=await build('one');let net=from(one.files);
 const w=start(one.worker,p=>net(p));await w.wait('install');
 net=async()=>new Response('newer page');assert.equal(await w.ask('/','navigate'),'newer page');
 net=async()=>new Response('fault',{status:503});assert.equal(await w.ask('/','navigate'),'one');
});
test('the browser\'s own request for a page is used first, so that a sign-in gate can recognise it',async()=>{
 store.clear();const one=await build('one');let asked=0;const w=start(one.worker,async p=>{asked++;return from(one.files)(p)});
 await w.wait('install');assert.equal(w.preload.on,false);await w.wait('activate');assert.equal(w.preload.on,true);asked=0;
 assert.equal(await w.ask('/','navigate','GET',Promise.resolve(new Response('own request'))),'own request');assert.equal(asked,0);
 assert.equal(await w.ask('/','navigate','GET',Promise.reject(new TypeError('no connection'))),'one');assert.equal(asked,0);
 assert.equal(await w.ask('/','navigate','GET',Promise.resolve(undefined)),'one');assert.equal(asked,1);
 asked=0;assert.equal(await w.ask('/sign-in/callback?code=x','navigate','GET',Promise.resolve(new Response('once'))),'once');assert.equal(asked,0,'a sign-in answer is sent once');
});
test('a version that did not arrive whole is not kept, and the earlier one stays until the new one is active',async()=>{
 store.clear();const one=await build('one'),two=await build('two');
 const first=start(one.worker,from(one.files));await first.wait('install');await first.wait('activate');
 const mixed=start(two.worker,from({...two.files,'/':'one'}));await assert.rejects(mixed.wait('install'),/not complete/);
 assert.equal(store.size,1);assert.equal(await start(one.worker,away).ask('/','navigate'),'one');
 const next=start(two.worker,from(two.files));await next.wait('install');assert.equal(store.size,2);
 await next.wait('activate');assert.equal(store.size,1);assert.equal(await start(two.worker,away).ask('/','navigate'),'two');
});
test('the same files always give the same version',async()=>{
 const version=w=>/VERSION='([a-f0-9]{16})'/.exec(w)[1];
 const [a,b,c]=[await build('one'),await build('one'),await build('two')].map(x=>version(x.worker));
 assert.equal(a,b);assert.notEqual(a,c);
});
