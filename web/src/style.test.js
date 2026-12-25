import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
const css=readFileSync(new URL('./style.css',import.meta.url),'utf8');
test('the page stays still below the desktop layout, so the bottom bar cannot move',()=>{
 const frame=css.match(/@media screen and \(max-width:849\.98px\)\{\.shell\{([^}]*)\}\}/)?.[1]??'';
 for(const rule of ['position:fixed','inset:0','overflow-y:auto','overscroll-behavior:none'])assert.ok(frame.includes(rule),rule);
 assert.ok(css.includes('@media(min-width:850px)'),'the desktop layout starts where the frame ends');
});
