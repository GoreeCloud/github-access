import React,{useEffect,useRef,useState} from 'react';

const paths={
 home:'M4 11l8-7 8 7v9h-5v-6H9v6H4z',repos:'M6 4h12v16H8a2 2 0 0 1-2-2zM6 17a2 2 0 0 1 2-2h10',activity:'M3 12h4l3-7 4 14 3-7h4',inbox:'M4 5h16v14H4zM4 13h5l1.5 2.5h3L15 13h5',settings:'M4 7h9M17 7h3M4 17h3M11 17h9M15 4.8v4.4M9 14.8v4.4',
 search:'M4 10.8a6.8 6.8 0 1 0 13.6 0a6.8 6.8 0 1 0-13.6 0M16 16l5 5',plus:'M12 5v14M5 12h14',refresh:'M20 7v5h-5M4 17v-5h5M5 9a8 8 0 0 1 13-3l2 1M4 17l2 1a8 8 0 0 0 13-3',back:'M19 12H5M11 6l-6 6 6 6',close:'M6 6l12 12M18 6L6 18',
 file:'M6 2h8l5 5v15H6zM14 2v5h5M9 12h7M9 16h7',folder:'M3 6a2 2 0 0 1 2-2h5l2 3h7a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z',lock:'M7 10h10q2 0 2 2v7q0 2-2 2H7q-2 0-2-2v-7q0-2 2-2zM8 10V7a4 4 0 0 1 8 0v3',external:'M13 4h7v7M20 4l-9 9M20 14v6H4V4h6',edit:'m4 16-1 5 5-1L20 8l-4-4L4 16zM13 7l4 4',alert:'M12 3 2.5 20h19zM12 10v4M12 17v.1',
};
export const Icon=({name,size=22})=><svg aria-hidden="true" className="icon" viewBox="0 0 24 24" width={size} height={size} fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d={paths[name]}/></svg>;
export const Dots=()=><svg aria-hidden="true" className="icon" viewBox="0 0 24 24" width="24" height="24" fill="currentColor"><circle cx="5" cy="12" r="2"/><circle cx="12" cy="12" r="2"/><circle cx="19" cy="12" r="2"/></svg>;

export const AppMark=({size})=><img className="app-mark" src="/favicon.svg" width={size} height={size} alt=""/>;

/** The approved icon of GoreeCloud Identity, from brand-assets. */
export const IdentityMark=()=><svg className="identity-mark" viewBox="0 0 128 128" width="30" height="30" aria-hidden="true"><rect x="4" y="4" width="120" height="120" rx="30" fill="#0C1222"/><g fill="none" strokeWidth="9" strokeLinecap="round"><path stroke="#5EF2C0" d="M24.5 63V60A39.5 39.5 0 0 1 103.5 60V63M40 63V60A24 24 0 0 1 88 60V63M64 60V63"/><path stroke="#4A7480" d="M24.5 79V84M40 79V104M64 79V106M88 79V98M103.5 79V92"/></g></svg>;

/** Shape and color together say the state, so color is never the only sign. */
const words={failed:'Failed',waiting:'Waiting for you',passed:'Passed',locked:'Not allowed'};
export function Mark({mark,size=28}){
 const label=words[mark];
 return <svg className={'mark is-'+mark} width={size} height={size} viewBox="0 0 28 28" {...(label?{role:'img','aria-label':label}:{'aria-hidden':true})}>
  {mark==='failed'?<><circle cx="14" cy="14" r="13"/><path d="M9.5 9.5l9 9M18.5 9.5l-9 9"/></>
  :mark==='passed'?<><circle cx="14" cy="14" r="13"/><path d="M8.2 14.4l4 4 7.6-8.6"/></>
  :mark==='waiting'?<circle cx="14" cy="14" r="11"/>
  :mark==='locked'?<><circle cx="14" cy="14" r="13"/><rect x="8.5" y="12.5" width="11" height="8" rx="2"/><path d="M10.8 13v-2.7a3.2 3.2 0 0 1 6.4 0V13"/></>
  :<><circle className="gap" cx="14" cy="14" r="11"/><circle cx="14" cy="14" r="7"/></>}
 </svg>;
}

/** The access pass from the app icon. badge: check, cross or lock. */
export function Pass({badge='check'}){
 return <svg className={'pass '+badge} viewBox="0 0 390 540" role="img" aria-label={badge==='check'?'An access pass with a yellow check':badge==='lock'?'An access pass with a lock':'A faded access pass with a cross'}>
  <g><path className="strap" d="M53.2 -420H102.8L199 230H165ZM336.8 -420H287.2L191 230H225Z"/><rect className="card" x="98" y="216" width="194" height="216" rx="34"/><rect className="slot" x="163" y="236" width="64" height="20" rx="10"/>
  <path className="glyph" d="M168 296L145 318L168 340M222 296L245 318L222 340M204 291L186 345"/><rect className="line" x="130" y="382" width="78" height="20" rx="10"/><circle className="badge" cx="280" cy="398" r="50"/>
  <g transform="translate(280 398)">{badge==='check'?<path className="sign" d="M-20 2L-5 17L21 -14"/>:badge==='cross'?<path className="sign" d="M-16 -16L16 16M16 -16L-16 16"/>:<><rect className="shut" x="-21" y="-6" width="42" height="31" rx="8"/><path className="shackle" d="M-12 -8V-14Q-12 -26 0 -26Q12 -26 12 -14V-8"/></>}</g></g>
 </svg>;
}

/** One entry on the line that runs through the lists. */
export function Row({mark,title,note,when,chosen,onClick,href}){
 const inner=<><span className="row-mark"><Mark mark={mark}/></span><span className="row-text"><strong>{title}</strong><small>{note}</small></span>{when&&<span className="row-when">{when}</span>}</>;
 const name='row'+(chosen?' chosen':'');
 return <li>{onClick?<button type="button" className={name} aria-current={chosen||undefined} onClick={onClick}>{inner}</button>:href?<a className={name} href={href} target="_blank" rel="noreferrer">{inner}</a>:<div className={name}>{inner}</div>}</li>;
}
export const Rows=({children,label})=><ul className="rows" aria-label={label}>{children}</ul>;

/** A whole screen for one situation: quiet, offline, or not allowed. */
export const State=({badge,title,text,children})=><section className={'state '+badge}><Pass badge={badge}/><h1>{title}</h1><p>{text}</p><div className="state-actions">{children}</div></section>;
export const Notice=({children,action,onAction,good})=><div className="notice" role="status">{good?<Mark mark="passed" size={22}/>:<Icon name="alert"/>}<span>{children}</span>{action&&<button type="button" className="link" onClick={onAction}>{action}</button>}</div>;
export const Outside=({href,children,className='quiet'})=><a className={className} href={href} target="_blank" rel="noreferrer">{children}</a>;

export function Avatar({login,size=40}){
 const [failed,setFailed]=useState(false);
 useEffect(()=>setFailed(false),[login]);
 return <span className={'face face-'+size}>{login&&!failed?<img src="/api/picture" alt="" width={size} height={size} onError={()=>setFailed(true)}/>:(login?.[0]??'G').toUpperCase()}</span>;
}

/** A menu behind three dots. Escape and a click elsewhere close it. */
export function More({entries}){
 const [open,setOpen]=useState(false),box=useRef(null);
 useEffect(()=>{
  if(!open)return;
  box.current?.querySelector('[role=menuitem]')?.focus();
  const away=e=>{if(!box.current?.contains(e.target))setOpen(false)};
  const keys=e=>{
   if(e.key==='Escape'){e.preventDefault();setOpen(false);box.current?.querySelector('button')?.focus();return}
   if(e.key!=='ArrowDown'&&e.key!=='ArrowUp')return;
   const all=[...box.current.querySelectorAll('[role=menuitem]')],at=all.indexOf(document.activeElement);
   e.preventDefault();all[(at+(e.key==='ArrowDown'?1:all.length-1))%all.length]?.focus();
  };
  document.addEventListener('pointerdown',away);document.addEventListener('keydown',keys);
  return()=>{document.removeEventListener('pointerdown',away);document.removeEventListener('keydown',keys)};
 },[open]);
 if(!entries.length)return null;
 return <div className="more" ref={box}><button type="button" className="round plain" aria-label="More options" aria-haspopup="menu" aria-expanded={open} onClick={()=>setOpen(!open)}><Dots/></button>
  {open&&<div role="menu" className="menu">{entries.map(([label,act,bad])=><button type="button" role="menuitem" key={label} className={bad?'bad':undefined} onClick={()=>{setOpen(false);act()}}>{label}</button>)}</div>}</div>;
}

/** Focus moves in, Tab stays inside, Escape closes, and focus returns to the control that opened it. */
export function Sheet({title,busy,close,children}){
 const dialog=useRef(null),state=useRef({busy,close});state.current={busy,close};
 useEffect(()=>{
  const opener=document.activeElement;(dialog.current?.querySelector('[data-first]')??dialog.current)?.focus();
  const keys=e=>{
   if(e.key==='Escape'&&!state.current.busy){e.preventDefault();state.current.close();return}
   if(e.key!=='Tab'||!dialog.current)return;
   const stops=[...dialog.current.querySelectorAll('a[href],button:not(:disabled),input:not(:disabled),textarea:not(:disabled),[tabindex="0"]')],first=stops[0],last=stops.at(-1),at=document.activeElement;
   if(!first){e.preventDefault();dialog.current.focus()}
   else if(!dialog.current.contains(at)||(e.shiftKey?at===first||at===dialog.current:at===last)){e.preventDefault();(e.shiftKey?last:first).focus()}
  };
  document.addEventListener('keydown',keys);
  return()=>{document.removeEventListener('keydown',keys);if(opener?.isConnected)opener.focus()};
 },[]);
 return <div className="overlay" onPointerDown={e=>{if(e.target===e.currentTarget&&!busy)close()}}><section ref={dialog} tabIndex={-1} role="dialog" aria-modal="true" aria-label={title} className="sheet"><h2>{title}</h2>{children}</section></div>;
}
