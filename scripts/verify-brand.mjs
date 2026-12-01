import assert from 'node:assert/strict';
import {readFileSync,writeFileSync} from 'node:fs';
import {createHash} from 'node:crypto';
const root=new URL('../',import.meta.url);
const get=p=>readFileSync(new URL(p,root),'utf8');
const source=get('web/public/favicon.svg');
assert.equal(createHash('sha256').update(source).digest('hex'),'697d5a70e13f75f076bbb6697b0d1ec453ced1a4f65377a69d9714d69ac9eb4c');
assert.ok(!/<(?:script|image|foreignObject|use)\b|\bhref\s*=/i.test(source));
const paths=[...source.matchAll(/<path d="([^"]+)"([^>]+)\/>/g)];
assert.equal(paths.length,2);
function vector(mono){
 const body=paths.map(([,d,attrs])=>{
  const a=Object.fromEntries([...attrs.matchAll(/([\w-]+)="([^"]+)"/g)].map(([,k,v])=>[k,v]));
  return '    <path android:pathData="'+d+'" android:fillColor="'+(a.fill==='none'?'#00000000':mono?'#FFFFFF':a.fill)+'"'+(a.stroke?' android:strokeColor="'+(mono?'#FFFFFF':a.stroke)+'" android:strokeWidth="'+a['stroke-width']+'" android:strokeLineCap="'+a['stroke-linecap']+'" android:strokeLineJoin="'+a['stroke-linejoin']+'"':'')+' />';
 }).join('\n');
 return '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="128" android:viewportHeight="128">\n'+body+'\n</vector>\n';
}
const bg='<resources><color name="launcher_background">#1E3A8A</color></resources>\n';
const adaptive='<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@color/launcher_background" />\n    <foreground android:drawable="@drawable/launcher_foreground" />\n    <monochrome android:drawable="@drawable/launcher_monochrome" />\n</adaptive-icon>\n';
const res='android/app/src/main/res/';
for(const [p,expected] of Object.entries({[res+'drawable/launcher_foreground.xml']:vector(false),[res+'drawable/launcher_monochrome.xml']:vector(true),[res+'values/launcher_colors.xml']:bg,[res+'mipmap-anydpi-v26/ic_launcher.xml']:adaptive,[res+'mipmap-anydpi-v26/ic_launcher_round.xml']:adaptive})){
 if(process.argv.includes('--write'))writeFileSync(new URL(p,root),expected);
 assert.equal(get(p),expected,p);
}
assert.match(get('android/app/src/main/AndroidManifest.xml'),/android:icon="@mipmap\/ic_launcher"/);
assert.match(get('android/app/src/main/AndroidManifest.xml'),/android:roundIcon="@mipmap\/ic_launcher_round"/);
assert.match(get('web/index.html'),/href="\/favicon.svg"/);
assert.match(get('web/Dockerfile'),/COPY public \.\/public/);
console.log('PASS canonical SVG SHA-256, Android color and monochrome vectors, adaptive icons, manifest and web favicon');
