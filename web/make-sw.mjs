// make-sw.mjs: after a build, write dist/sw.js with the checksum of every file that the app needs without a connection.
import {createHash} from 'node:crypto';
import {readFile,readdir,writeFile} from 'node:fs/promises';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';

const checksum=data=>createHash('sha256').update(data).digest('hex');
export async function makeWorker(dist,source){
 const names=['favicon.ico','favicon.svg','icon-180.png','icon-192.png','icon-512.png','icon-maskable.png','app.webmanifest',...(await readdir(join(dist,'assets'))).sort().map(f=>'assets/'+f)];
 const files={'/':checksum(await readFile(join(dist,'index.html')))};
 for(const name of names)files['/'+name]=checksum(await readFile(join(dist,name)));
 const list=JSON.stringify(files);
 return (await readFile(source,'utf8')).replace("'__VERSION__'",()=>`'${checksum(list).slice(0,16)}'`).replace('__FILES__',()=>list);
}
if(process.argv[1]===fileURLToPath(import.meta.url)){
 const here=fileURLToPath(new URL('.',import.meta.url));
 await writeFile(join(here,'dist/sw.js'),await makeWorker(join(here,'dist'),join(here,'sw.js')));
}
