import {createServer} from 'node:http';
import {SessionStore,peopleOf,sessionHandler} from './session.mjs';
import {chmod,lstat,readFile,stat,unlink} from 'node:fs/promises';
import {isAbsolute,resolve,extname,sep} from 'node:path';
const root=resolve('dist');
let store=null;
const origin=process.env.GCA_ORIGIN;
const allowedLogin=process.env.GCA_ALLOWED_LOGIN;
// GoreeCloud Identity: who may use this server, and the private socket that only the web server with the sign-in gate can reach.
const people=process.env.GCA_PEOPLE?peopleOf(process.env.GCA_PEOPLE):null,socket=process.env.GCA_SOCKET;
if(Boolean(people)!==Boolean(socket)||socket&&!isAbsolute(socket))throw Error('GoreeCloud Identity needs both GCA_PEOPLE and an absolute GCA_SOCKET');
if(process.env.GCA_SESSION_KEY||process.env.GCA_SESSION_DIR||origin){
 if((allowedLogin||!people)&&!/^[A-Za-z0-9-]+$/.test(allowedLogin??'')||!origin||new URL(origin).origin!==origin||!origin.startsWith('https://')||!process.env.GCA_SESSION_DIR||!process.env.GCA_SESSION_KEY)throw Error('Persistent session configuration requires exact HTTPS origin, private directory and key');
 store=new SessionStore(process.env.GCA_SESSION_DIR,Buffer.from(process.env.GCA_SESSION_KEY,'base64'));await store.init();
}
if(people&&!store)throw Error('GoreeCloud Identity needs the persistent session configuration');
const handleSession=sessionHandler({store,origin,allowedLogin,people});
const types={'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.css':'text/css; charset=utf-8','.svg':'image/svg+xml','.ttf':'font/ttf','.png':'image/png','.ico':'image/x-icon','.webmanifest':'application/manifest+json'};
const headers={'Content-Security-Policy':"default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self'; font-src 'self'; manifest-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",'X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer','Cache-Control':'no-store','Permissions-Policy':'camera=(), microphone=(), geolocation=()'};
const server=createServer(async(req,res)=>{
 try{
  if(await handleSession(req,res))return;
  if(!['GET','HEAD'].includes(req.method)){res.writeHead(405,headers);return res.end()}
  const path=decodeURIComponent(new URL(req.url,'http://localhost').pathname);
  const file=resolve(root,'.'+(path==='/'?'/index.html':path));
  if(!file.startsWith(root+sep)||!types[extname(file)]||!(await stat(file)).isFile())throw Error('not found');
  const data=await readFile(file);
  // Names under /assets/ hold a checksum of the content, so they never change.
  const lasting=path.startsWith('/assets/')?{'Cache-Control':'public, max-age=31536000, immutable'}:{};
  res.writeHead(200,{...headers,...lasting,'Content-Type':types[extname(file)],'Content-Length':data.length});res.end(req.method==='HEAD'?undefined:data);
 }catch{
  const page=req.headers.accept?.includes('text/html')?await readFile(resolve(root,'not-found.html')).catch(()=>null):null;
  res.writeHead(404,{...headers,'Content-Type':page?types['.html']:'text/plain; charset=utf-8'});res.end(req.method==='HEAD'?undefined:page??'Not found')
 }
});
if(socket){
 // Only a socket that an earlier run left behind is taken away.
 const old=await lstat(socket).catch(()=>null);if(old&&!old.isSocket())throw Error('GCA_SOCKET is taken by another file');if(old)await unlink(socket);
 server.listen(socket,()=>chmod(socket,0o660));
}else server.listen(8780,'0.0.0.0');
for(const signal of ['SIGTERM','SIGINT'])process.once(signal,()=>{server.close(()=>process.exit(0));server.closeIdleConnections();setTimeout(()=>process.exit(0),3000).unref()});
