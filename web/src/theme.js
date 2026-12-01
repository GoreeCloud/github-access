export const normalizeTheme=value=>value==='dark'?'dark':'light';
const key='gca.appearance.v1';
export function loadTheme(){try{return normalizeTheme(localStorage.getItem(key))}catch{return 'light'}}
export function saveTheme(theme){try{localStorage.setItem(key,normalizeTheme(theme))}catch{/* private browsing storage may be unavailable */}}
export function applyTheme(theme){const mode=normalizeTheme(theme);document.documentElement.dataset.theme=mode;document.querySelector('meta[name="theme-color"]')?.setAttribute('content',mode==='dark'?'#0D121D':'#F6F7FB')}
