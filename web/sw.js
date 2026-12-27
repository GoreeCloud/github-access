// Lets the app open without a connection. It keeps the app's own files and nothing else: no answer from GitHub,
// no sign-in page, no picture and no token. make-sw.mjs fills in the two values below at every build.
const VERSION='__VERSION__',FILES=__FILES__;
const NAME='github-access-',CACHE=NAME+VERSION;

const checksum=async data=>[...new Uint8Array(await crypto.subtle.digest('SHA-256',data))].map(b=>b.toString(16).padStart(2,'0')).join('');

// A version is kept only when every file of it arrived unchanged. Otherwise the earlier one stays.
async function keep(){
 const files=await Promise.all(Object.entries(FILES).map(async([path,want])=>{
  const answer=await fetch(path,{cache:'no-store',redirect:'error'});
  if(!answer.ok||await checksum(await answer.clone().arrayBuffer())!==want)throw Error('This version is not complete');
  return [path,answer];
 }));
 const cache=await caches.open(CACHE);
 await Promise.all(files.map(([path,answer])=>cache.put(path,answer)));
}
const kept=async path=>(await caches.open(CACHE)).match(path);

// Online, the page always comes from the server, so a new version or a withdrawn one counts at once.
// The browser's own request says that a person opens a page, and a sign-in gate in front of the server needs to know that.
// A request that is sent again from here does not say it, so it is only the second choice.
async function page(request,own){
 try{const answer=await own??await fetch(request);if(answer.status<500)return answer;return await kept('/')??answer}
 catch(e){const old=await kept('/');if(old)return old;throw e}
}

self.addEventListener('install',e=>e.waitUntil(keep()));
self.addEventListener('activate',e=>e.waitUntil((async()=>{
 for(const name of await caches.keys())if(name.startsWith(NAME)&&name!==CACHE)await caches.delete(name);
 await self.registration.navigationPreload?.enable();
 await self.clients.claim();
})()));
self.addEventListener('fetch',e=>{
 const to=new URL(e.request.url);
 if(e.request.method!=='GET'||to.origin!==self.location.origin)return;
 // Every page, sign-in pages too: the browser has already sent its own request, and would send a second one if this stepped
 // aside. A sign-in answer works only once.
 if(e.request.mode==='navigate')e.respondWith(page(e.request,e.preloadResponse));
 else if(!to.search&&Object.hasOwn(FILES,to.pathname))e.respondWith(kept(to.pathname).then(own=>own??fetch(e.request)));
});
