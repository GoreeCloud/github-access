import {createServer} from 'node:http';
import {SessionStore,sessionHandler} from './session.mjs';
import {readFile,stat} from 'node:fs/promises';
import {resolve,extname,sep} from 'node:path';
const root=resolve('dist');
let store=null;
const origin=process.env.GCA_ORIGIN;
const allowedLogin=process.env.GCA_ALLOWED_LOGIN;
if(process.env.GCA_SESSION_KEY||process.env.GCA_SESSION_DIR||origin){
 if(!allowedLogin||!/^[A-Za-z0-9-]+$/.test(allowedLogin)||!origin||new URL(origin).origin!==origin||!origin.startsWith('https://')||!process.env.GCA_SESSION_DIR||!process.env.GCA_SESSION_KEY)throw Error('Persistent session configuration requires exact HTTPS origin, private directory and key');
 store=new SessionStore(process.env.GCA_SESSION_DIR,Buffer.from(process.env.GCA_SESSION_KEY,'base64'));await store.init();
}
const handleSession=sessionHandler({store,origin,allowedLogin});
const types={'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.css':'text/css; charset=utf-8','.svg':'image/svg+xml'};
const headers={'Content-Security-Policy':"default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self'; font-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",'X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer','Cache-Control':'no-store','Permissions-Policy':'camera=(), microphone=(), geolocation=()'};
createServer(async(req,res)=>{
 try{
  if(await handleSession(req,res))return;
  if(!['GET','HEAD'].includes(req.method)){res.writeHead(405,headers);return res.end()}
  const path=decodeURIComponent(new URL(req.url,'http://localhost').pathname);
  const file=resolve(root,'.'+(path==='/'?'/index.html':path));
  if(!file.startsWith(root+sep)||!types[extname(file)]||!(await stat(file)).isFile())throw Error('not found');
  const data=await readFile(file);
  res.writeHead(200,{...headers,'Content-Type':types[extname(file)],'Content-Length':data.length});res.end(req.method==='HEAD'?undefined:data);
 }catch{res.writeHead(404,headers);res.end('Not found')}
}).listen(8780,'0.0.0.0');
