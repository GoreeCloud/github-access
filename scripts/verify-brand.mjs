// Checks that every icon in the apps comes from the approved drawing, "Access pass" in blue.
// Source: GoreeCloud/brand-assets products/github-access/app-icon.svg at 24754f852e02e7c2136594503273126f3f53f062.
// Run with --write after a newly approved drawing has replaced web/public/favicon.svg and its checksum here.
import assert from 'node:assert/strict';
import {mkdirSync,readFileSync,writeFileSync} from 'node:fs';
import {createHash} from 'node:crypto';
const root=new URL('../',import.meta.url);
const get=p=>readFileSync(new URL(p,root),'utf8');
const source=get('web/public/favicon.svg');
assert.equal(createHash('sha256').update(source).digest('hex'),'7949e97e5c09f0227bfe71f0981f3dbe8c50bfe59b85c8d5a59efe8e1cb95a41');
assert.ok(!/<(?:script|image|foreignObject|use)\b|\bhref\s*=/i.test(source));

const n=v=>String(Math.round(v*100)/100);
const box=(x,y,w,h,r)=>`M${n(x+r)},${n(y)}h${n(w-2*r)}a${r},${r} 0,0 1,${r} ${r}v${n(h-2*r)}a${r},${r} 0,0 1,${-r} ${r}h${n(2*r-w)}a${r},${r} 0,0 1,${-r} ${-r}v${n(2*r-h)}a${r},${r} 0,0 1,${r} ${-r}z`;
const ring=(x,y,r)=>`M${n(x-r)},${n(y)}a${r},${r} 0,1 1,${2*r} 0a${r},${r} 0,1 1,${-2*r} 0z`;
const shapes=[...source.matchAll(/<(rect|path|circle) ([^>]+)\/>/g)].map(([,kind,raw])=>{
 const a=Object.fromEntries([...raw.matchAll(/([\w-]+)="([^"]+)"/g)].map(([,k,v])=>[k,v]));const f=k=>Number(a[k]);
 return {d:kind==='rect'?box(f('x'),f('y'),f('width'),f('height'),f('rx')):kind==='circle'?ring(f('cx'),f('cy'),f('r')):a.d,fill:a.fill,stroke:a.stroke,width:a['stroke-width']};
});
assert.equal(shapes.length,8);
const [tile,straps]=shapes;
assert.equal(straps.d,'M40 4H53L66 32H53ZM88 4H75L62 32H75Z');
const path=s=>`    <path android:pathData="${s.d}" android:fillColor="${!s.fill||s.fill==='none'?'#00000000':s.fill}"${s.stroke?` android:strokeColor="${s.stroke}" android:strokeWidth="${s.width}" android:strokeLineCap="round" android:strokeLineJoin="round"`:''} />`;
const vector=(size,view,body)=>`<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="${size}dp" android:height="${size}dp" android:viewportWidth="${view}" android:viewportHeight="${view}">\n${body}\n</vector>\n`;
// A launcher shows the middle 72 of 108 dp, so the 120 unit tile becomes 72 dp and the lanyard runs on past the mask.
const place=body=>`    <group android:translateX="26" android:translateY="26">\n${body}\n    </group>`;
const longStraps='M26.07 -26H39.07L66 32H53ZM101.93 -26H88.93L62 32H75Z';
const foreground=vector(108,180,place([{...straps,d:longStraps},...shapes.slice(2)].map(path).join('\n')));

// One color: gaps have to be real holes. Every hole runs against its shape, so the default fill rule leaves it open.
const add=(p,v,k)=>[p[0]+v[0]*k,p[1]+v[1]*k];
const unit=(a,b)=>{const l=Math.hypot(b[0]-a[0],b[1]-a[1]);return [(b[0]-a[0])/l,(b[1]-a[1])/l]};
function corner(a,b,c,r){ // outline of the round line a-b-c, wound against the shapes around it
 const u=unit(a,b),v=unit(b,c),turn=Math.sign(u[0]*v[1]-u[1]*v[0]),out=w=>[w[1]*turn,-w[0]*turn];
 const o1=out(u),o2=out(v),cos=o1[0]*o2[0]+o1[1]*o2[1],inner=add(b,[o1[0]+o2[0],o1[1]+o2[1]],-r/(1+cos));
 const pt=p=>n(p[0])+','+n(p[1]),arc=(s,p)=>`A${r},${r} 0,0 ${s} ${pt(p)}`,s=turn>0?1:0;
 const d=[`M${pt(add(a,o1,r))}L${pt(add(b,o1,r))}${arc(s,add(b,o2,r))}L${pt(add(c,o2,r))}${arc(s,add(c,o2,-r))}L${pt(inner)}L${pt(add(a,o1,-r))}${arc(s,add(a,o1,r))}Z`];
 return {d:d[0],clockwise:turn>0};
}
const mark=(a,b,c,r)=>{const q=corner(a,b,c,r);return q.clockwise?corner(c,b,a,r).d:q.d};
function bar(a,b,r){const u=unit(a,b),o=[u[1],-u[0]],pt=p=>n(p[0])+','+n(p[1]);return `M${pt(add(a,o,-r))}L${pt(add(b,o,-r))}A${r},${r} 0,0 0 ${pt(add(b,o,r))}L${pt(add(a,o,r))}A${r},${r} 0,0 0 ${pt(add(a,o,-r))}Z`}
const hole=(x,y,w,h,r)=>`M${n(x+r)},${n(y)}a${r},${r} 0,0 0,${-r} ${r}v${n(h-2*r)}a${r},${r} 0,0 0,${r} ${r}h${n(w-2*r)}a${r},${r} 0,0 0,${r} ${-r}v${n(2*r-h)}a${r},${r} 0,0 0,${-r} ${-r}z`;
const bite=(x,y,r)=>`M${n(x-r)},${n(y)}a${r},${r} 0,1 0,${2*r} 0a${r},${r} 0,1 0,${-2*r} 0z`;
const pass=box(28,30,72,80,13)+hole(52,37,24,8,4)+mark([53.5,58],[45,66],[53.5,74],3.5)+mark([74.5,58],[83,66],[74.5,74],3.5)+bar([67.5,56],[60.5,76],3.5)+hole(40,90,30,8,4);
const check=ring(96,96,17)+mark([87.5,96.5],[94,103],[105,90.5],3);
const white=d=>`        <path android:pathData="${d}" android:fillColor="#FFFFFF" />`;
const monochrome=vector(108,180,place([white('M28.86 -20H41.86L62.5 26H50ZM99.14 -20H86.14L65.5 26H78Z'),
 `        <group>\n            <clip-path android:pathData="M0,0h128v128h-128z${bite(96,96,23)}" />\n    ${white(pass)}\n        </group>`,white(check)].join('\n')));

const adaptive='<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@color/launcher_background" />\n    <foreground android:drawable="@drawable/launcher_foreground" />\n    <monochrome android:drawable="@drawable/launcher_monochrome" />\n</adaptive-icon>\n';
const res='android/app/src/main/res/';
for(const [p,expected] of Object.entries({
 [res+'drawable/app_icon.xml']:vector(128,128,shapes.map(path).join('\n')),
 [res+'drawable/launcher_foreground.xml']:foreground,
 [res+'drawable/launcher_monochrome.xml']:monochrome,
 [res+'values/launcher_colors.xml']:`<resources><color name="launcher_background">${tile.fill}</color><color name="launch_ground">#1E3A8A</color></resources>\n`,
 [res+'mipmap-anydpi-v26/ic_launcher.xml']:adaptive,[res+'mipmap-anydpi-v26/ic_launcher_round.xml']:adaptive})){
 if(process.argv.includes('--write')){mkdirSync(new URL('./',new URL(p,root)),{recursive:true});writeFileSync(new URL(p,root),expected)}
 assert.equal(get(p),expected,p);
}
assert.match(get('android/app/src/main/AndroidManifest.xml'),/android:icon="@mipmap\/ic_launcher"/);
assert.match(get('android/app/src/main/AndroidManifest.xml'),/android:roundIcon="@mipmap\/ic_launcher_round"/);
assert.match(get('web/index.html'),/href="\/favicon.svg"/);
assert.match(get('web/Dockerfile'),/COPY public \.\/public/);
console.log('PASS approved drawing, launcher icons, one-color icon, in-app icon and web favicon');
