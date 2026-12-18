"use strict";
// ---- KlickDock core: helpers, saved data, the Android bridge, dialogs ----
// The js/ files load in number order and share one scope.
const $ = id => document.getElementById(id);
const esc = s => String(s == null ? "" : s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
const now = () => Date.now();
const sleep = ms => new Promise(r => setTimeout(r, ms));
function lsGet(k, d){ try { const v = localStorage.getItem(k); return v == null ? d : v; } catch (e) { return d; } }
function lsSet(k, v){ try { localStorage.setItem(k, v); } catch (e) {} }

// ---- icons (24px line icons) ----
const svg = p => '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + p + '</svg>';
const IC = {
  search: svg('<circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/>'),
  plus: svg('<path d="M12 5v14M5 12h14"/>'),
  menu: svg('<path d="M4 7h16M4 12h16M4 17h16"/>'),
  x: svg('<path d="M6 6l12 12M18 6L6 18"/>'),
  dots: svg('<circle cx="12" cy="5" r="1.4" fill="currentColor"/><circle cx="12" cy="12" r="1.4" fill="currentColor"/><circle cx="12" cy="19" r="1.4" fill="currentColor"/>'),
  more: svg('<path d="M4 7h16M4 12h16M4 17h10"/>'),
  pin: svg('<path d="M9 4h6l-1 6 3 3H7l3-3-1-6zM12 13v7"/>'),
  later: svg('<path d="M6 4h12v17l-6-4-6 4V4z"/>'),
  folder: svg('<path d="M3 7a2 2 0 012-2h4l2 2h8a2 2 0 012 2v8a2 2 0 01-2 2H5a2 2 0 01-2-2V7z"/>'),
  lock: svg('<rect x="5" y="11" width="14" height="9" rx="2"/><path d="M8 11V8a4 4 0 018 0v3"/>'),
  folderPlus: svg('<path d="M3 7a2 2 0 012-2h4l2 2h8a2 2 0 012 2v8a2 2 0 01-2 2H5a2 2 0 01-2-2V7zM12 11v5M9.5 13.5h5"/>'),
  tag: svg('<path d="M3 12V4h8l10 10-8 8L3 12z"/><circle cx="7.5" cy="8.5" r="1.2" fill="currentColor"/>'),
  cards: svg('<rect x="3" y="4" width="8" height="7" rx="1.5"/><rect x="13" y="4" width="8" height="7" rx="1.5"/><rect x="3" y="13" width="8" height="7" rx="1.5"/><rect x="13" y="13" width="8" height="7" rx="1.5"/>'),
  list: svg('<path d="M8 6h13M8 12h13M8 18h13"/><circle cx="3.5" cy="6" r="1" fill="currentColor"/><circle cx="3.5" cy="12" r="1" fill="currentColor"/><circle cx="3.5" cy="18" r="1" fill="currentColor"/>'),
  grid: svg('<rect x="4" y="4" width="4" height="4" rx="1"/><rect x="10" y="4" width="4" height="4" rx="1"/><rect x="16" y="4" width="4" height="4" rx="1"/><rect x="4" y="10" width="4" height="4" rx="1"/><rect x="10" y="10" width="4" height="4" rx="1"/><rect x="16" y="10" width="4" height="4" rx="1"/><rect x="4" y="16" width="4" height="4" rx="1"/><rect x="10" y="16" width="4" height="4" rx="1"/><rect x="16" y="16" width="4" height="4" rx="1"/>'),
  ext: svg('<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 01-1 1H5a1 1 0 01-1-1V7a1 1 0 011-1h5"/>'),
  globe: svg('<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c3 3.2 3 14.8 0 18M12 3c-3 3.2-3 14.8 0 18"/>'),
  tabs: svg('<rect x="3" y="6" width="18" height="14" rx="2.5"/><path d="M3 10h18M8 6V3.5M13 6V3.5"/>'),
  check: svg('<path d="M5 12.5l4.5 4.5L19 7.5"/>'),
  trash: svg('<path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"/>'),
  edit: svg('<path d="M4 20h4L19 9a2.8 2.8 0 00-4-4L4 16v4zM13.5 6.5l4 4"/>'),
  copy: svg('<rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V6a2 2 0 00-2-2H6a2 2 0 00-2 2v8a2 2 0 002 2h2"/>'),
  share: svg('<circle cx="6" cy="12" r="2.5"/><circle cx="18" cy="6" r="2.5"/><circle cx="18" cy="18" r="2.5"/><path d="M8.2 10.8l7.6-3.6M8.2 13.2l7.6 3.6"/>'),
  refresh: svg('<path d="M20 11a8 8 0 10-2.3 6M20 4v7h-7"/>'),
  alert: svg('<path d="M12 4l9.5 16h-19L12 4zM12 10v4.5M12 17.2v.2"/>'),
  download: svg('<path d="M12 4v11M7 11l5 5 5-5M5 20h14"/>'),
  moveto: svg('<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><path d="M9 14h6M13 11l3 3-3 3"/>'),
  upload: svg('<path d="M12 16V5M7 9l5-5 5 5M5 20h14"/>'),
  gear: svg('<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 00.3 1.9l.1.1a2 2 0 11-2.8 2.8l-.1-.1a1.7 1.7 0 00-1.9-.3 1.7 1.7 0 00-1 1.5V21a2 2 0 11-4 0v-.1a1.7 1.7 0 00-1.1-1.5 1.7 1.7 0 00-1.9.3l-.1.1a2 2 0 11-2.8-2.8l.1-.1a1.7 1.7 0 00.3-1.9 1.7 1.7 0 00-1.5-1H3a2 2 0 110-4h.1a1.7 1.7 0 001.5-1.1 1.7 1.7 0 00-.3-1.9l-.1-.1a2 2 0 112.8-2.8l.1.1a1.7 1.7 0 001.9.3h.1a1.7 1.7 0 001-1.5V3a2 2 0 114 0v.1a1.7 1.7 0 001 1.5 1.7 1.7 0 001.9-.3l.1-.1a2 2 0 112.8 2.8l-.1.1a1.7 1.7 0 00-.3 1.9v.1a1.7 1.7 0 001.5 1H21a2 2 0 110 4h-.1a1.7 1.7 0 00-1.5 1z"/>'),
  clock: svg('<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>'),
  inbox: svg('<path d="M3 13l3-8h12l3 8v6a1 1 0 01-1 1H4a1 1 0 01-1-1v-6zM3 13h5l1 3h6l1-3h5"/>'),
  layers: svg('<path d="M12 3l9 5-9 5-9-5 9-5zM3 13l9 5 9-5M3 17.5l9 5 9-5" />'),
  full: svg('<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/>'),
  link: svg('<path d="M10 14a4 4 0 005.7 0l3-3a4 4 0 00-5.7-5.7l-1 1M14 10a4 4 0 00-5.7 0l-3 3a4 4 0 005.7 5.7l1-1"/>'),
  linkoff: svg('<path d="M10 14a4 4 0 005.7 0l3-3a4 4 0 00-5.7-5.7l-1 1M14 10a4 4 0 00-5.7 0l-3 3a4 4 0 005.7 5.7l1-1M4 4l16 16"/>'),
  select: svg('<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M8.5 12.5l2.5 2.5 4.5-5"/>'),
  merge: svg('<path d="M6 4v6a4 4 0 004 4h4a4 4 0 014 4v2M18 4v6M6 20v-2"/>'),
  clip: svg('<rect x="6" y="5" width="12" height="16" rx="2"/><path d="M9 5V4a1 1 0 011-1h4a1 1 0 011 1v1M9 12h6M9 16h4"/>'),
  note: svg('<path d="M5 4h14v12l-5 5H5V4zM14 21v-5h5M8.5 9h7M8.5 13h4"/>'),
  info: svg('<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7.5v.2"/>'),
  moon: svg('<path d="M20 14.5A8.5 8.5 0 119.5 4a7 7 0 0010.5 10.5z"/>')
};
const LOGO = '<svg viewBox="0 0 32 32" aria-hidden="true"><rect x=".5" y=".5" width="31" height="31" rx="9" fill="#fff" stroke="#dfe3ea"/><g fill="none" stroke-width="4.4" stroke-linecap="round" stroke-linejoin="round"><path d="M11.5 8.3v15.4" stroke="#3b6cf4"/><path d="M16 16.6L21.8 9" stroke="#ffb224"/><path d="M16 16.6l5.8 7.1" stroke="#ef5b5b"/></g></svg>';
const EMPTY_ART = '<svg class="big" viewBox="0 0 96 96" fill="none" aria-hidden="true"><path d="M48 12l34 17.5L48 47 14 29.5 48 12z" fill="currentColor" opacity=".95"/><path d="M14 44l34 17.5L82 44" stroke="currentColor" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" opacity=".6"/><path d="M14 59l34 17.5L82 59" stroke="currentColor" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" opacity=".3"/></svg>';

// ---- addresses ----
function cleanUrl(raw){
  let s = String(raw || "").trim();
  if (!s || /\s/.test(s)) return "";
  const hasScheme = /^[a-z][a-z0-9+.-]*:\/\//i.test(s);
  if (!hasScheme) {
    if (/^[a-z][a-z0-9+.-]*:/i.test(s) && !/^[^\/:]+:\d+(\/|$)/.test(s)) return "";   // mailto:, tel:, javascript: ...
    s = "https://" + s;
  }
  try {
    const u = new URL(s);
    if (u.protocol !== "http:" && u.protocol !== "https:") return "";
    if (!hasScheme && !u.hostname.includes(".") && u.hostname !== "localhost") return "";
    return u.href;
  } catch (e) { return ""; }
}
function domain(url){ try { return new URL(url).hostname.replace(/^www\./i, ""); } catch (e) { return String(url || ""); } }
// A key that is the same for two addresses that lead to the same page (used to spot duplicates).
const TRACK = /^(utm_|mc_|fbclid$|gclid$|igshid$|ref_?$|yclid$|msclkid$|_hsenc$|_hsmi$)/i;
function normKey(url){
  try {
    const u = new URL(url);
    let port = u.port; if ((u.protocol === "http:" && port === "80") || (u.protocol === "https:" && port === "443")) port = "";
    const ps = [...u.searchParams.entries()].filter(([k]) => !TRACK.test(k)).sort((a, b) => a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0);
    const qs = ps.map(([k, v]) => k + "=" + v).join("&");
    let path = u.pathname.replace(/\/+$/, "").replace(/\/index\.(html?|php)$/i, "");
    return u.hostname.toLowerCase().replace(/^www\./, "") + (port ? ":" + port : "") + path + (qs ? "?" + qs : "");
  } catch (e) { return String(url).toLowerCase(); }
}
function hue(s){ let h = 0; s = String(s); for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0; return h % 360; }
// Colours a new link can get. Older links without one keep the colour of their site.
const PALETTE = [8, 28, 48, 90, 130, 160, 190, 215, 245, 275, 305, 335];
const randomHue = () => PALETTE[Math.floor(Math.random() * PALETTE.length)];
function linkHue(l){ return l && l.hue != null ? l.hue : hue(domain(l.url)); }
function letter(l){ const t = (l.title || domain(l.url) || "?").trim(); return (t[0] || "?").toUpperCase(); }
function ago(ts){
  if (!ts) return "";
  const s = Math.max(0, (now() - ts) / 1000);
  if (s < 60) return "just now";
  if (s < 3600) return Math.floor(s / 60) + "m ago";
  if (s < 86400) return Math.floor(s / 3600) + "h ago";
  if (s < 86400 * 7) return Math.floor(s / 86400) + "d ago";
  if (s < 86400 * 60) return Math.floor(s / 604800) + "w ago";
  return new Date(ts).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });
}
const plural = (n, a, b) => n + " " + (n === 1 ? a : (b || a + "s"));

// ---- saved data ----
const KEY = "kd1";
const DEFAULTS = { lockWhen: "away", theme: "system", openMode: "internal", chooser: false, clip: true, showPriv: true, pinCards: true, desktop: true, adblock: true, privPins: false, fullscreen: false, view: "cards", sort: "new", engine: "ddg", lastBackup: 0, splash: "on", splashUntil: 0 };
let db = { v: 1, links: [], folders: [], settings: { ...DEFAULTS }, trash: [] };
// A link has one main folder (folder) and any number of extra ones (xf). It shows up in every one of them.
const fids = l => l.folder ? [l.folder].concat(l.xf || []) : [];
const inFolders = (l, set) => fids(l).some(i => set.has(i));
function setFolders(l, ids){ ids = [...new Set(ids.filter(Boolean))]; l.folder = ids[0] || null; l.xf = ids.slice(1); }
function fixLink(l){
  if (!l || typeof l !== "object") return null;
  const url = cleanUrl(l.url); if (!url) return null;
  const st = l.st && typeof l.st === "object" ? { ok: !!l.st.ok, c: +l.st.c || 0, t: +l.st.t || 0, to: typeof l.st.to === "string" ? l.st.to : "", e: typeof l.st.e === "string" ? l.st.e : "" } : null;
  return {
    id: String(l.id || uid()), url, title: String(l.title || "").slice(0, 300), desc: String(l.desc || "").slice(0, 600),
    img: String(l.img || ""), icon: String(l.icon || ""), folder: l.folder ? String(l.folder) : null,
    xf: l.folder && l.folder !== PRIV && Array.isArray(l.xf) ? [...new Set(l.xf.map(String).filter(x => x && x !== String(l.folder) && x !== PRIV))].slice(0, 60) : [],
    tags: [...new Set((Array.isArray(l.tags) ? l.tags : []).map(t => String(t).trim()).filter(Boolean))].slice(0, 30),
    pin: !!l.pin, later: !!l.later, read: !!l.read, note: String(l.note || "").slice(0, 4000),
    ico: typeof l.ico === "string" && l.ico.startsWith("data:image/") && l.ico.length < 100000 ? l.ico : "",
    pic: typeof l.pic === "string" && l.pic.startsWith("data:image/") && l.pic.length < 400000 ? l.pic : "",
    hue: l.hue != null && l.hue !== "" && isFinite(+l.hue) ? ((+l.hue % 360) + 360) % 360 : null,
    openIn: ["internal", "external", "ask"].includes(l.openIn) ? l.openIn : "default",
    added: +l.added || now(), opened: +l.opened || 0, n: +l.n || 0, st
  };
}
function fixData(j){
  const folders = (Array.isArray(j.folders) ? j.folders : []).filter(f => f && f.id && f.name).map(f => ({ id: String(f.id), name: String(f.name).slice(0, 80), parent: f.parent ? String(f.parent) : null }));
  const ids = new Set(folders.map(f => f.id));
  folders.forEach(f => { if (f.parent && (!ids.has(f.parent) || f.parent === f.id)) f.parent = null; });
  const links = (Array.isArray(j.links) ? j.links : []).map(fixLink).filter(Boolean);
  links.forEach(l => { if (l.folder && !ids.has(l.folder)) setFolders(l, fids(l).filter(i => ids.has(i))); else l.xf = l.xf.filter(i => ids.has(i)); });
  return { links, folders };
}
// Safety net for the saved links. BAK holds the last good copy, and nothing is ever written over data that could not be read.
const BAK = "kd1b";
let dbUnsafe = false, allowEmpty = false;
function rawGet(k){ try { return localStorage.getItem(k); } catch (e) { dbUnsafe = true; return null; } }
function loadDb(){
  const raw = rawGet(KEY);
  if (raw) {
    try {
      const j = JSON.parse(raw);
      if (j && Array.isArray(j.links)) {
        const d = fixData(j);
        db = { v: 1, links: d.links, folders: d.folders, settings: { ...DEFAULTS, ...(j.settings || {}) }, trash: Array.isArray(j.trash) ? j.trash.map(x => { const l = x && fixLink(x.l); return l ? { at: +x.at || Date.now(), l } : null; }).filter(Boolean) : [] };
        if (d.links.length && raw.length < 1500000 && rawGet(BAK) !== raw) lsSet(BAK, raw);
      } else dbUnsafe = true;
    } catch (e) { dbUnsafe = true; }
    if (dbUnsafe) lsSet("kd1x", raw);
  }
}
function mirrorRaw(){ try { const r = nat("loadMirror"); return typeof r === "string" ? r : ""; } catch (e) { return ""; } }
function countOf(raw){ try { const j = JSON.parse(raw || ""); return j && Array.isArray(j.links) ? fixData(j).links.length : 0; } catch (e) { return 0; } }
// the copy with the most links, from the in-storage copy or the file copy
function bestCopy(){ const a = rawGet(BAK) || "", b = mirrorRaw(); const na = countOf(a), nb = countOf(b); return nb > na ? { raw: b, n: nb } : { raw: a, n: na }; }
// Called once at start: explains an unreadable library, or offers the safety copy when the library came up empty.
function checkSafety(){
  if (!dbUnsafe && db.links.some(l => !isPrivLink(l))) flush();   // makes sure the file copy exists after an update
  if (dbUnsafe) { modal({ title: "Your links couldn’t be read", body: '<p class="muted" style="margin:6px 0 8px">Android didn’t let KlickDock read its saved links this time. Nothing has been changed or saved over them. Close KlickDock fully and open it again. If they’re still missing, restore your backup from Backup and restore.</p>', actions: [{ label: "OK", cls: "pri" }] }); return; }
  const best = bestCopy(), n = best.n;
  if (!n || db.links.some(l => !isPrivLink(l)) || db.folders.length) return;
  modal({ title: "Restore your links?", body: '<p class="muted" style="margin:6px 0 8px">' + esc("Your library is empty, but KlickDock kept a safety copy with " + plural(n, "link") + ". Restore it?") + '</p>', cancelValue: false,
    actions: [{ label: "Not now" }, { label: "Restore", cls: "pri", fn: () => { try { const j = JSON.parse(best.raw); const d = fixData(j); db.links = d.links; db.folders = d.folders; db.settings = { ...DEFAULTS, ...(j.settings || {}) }; db.trash = Array.isArray(j.trash) ? j.trash.map(x => { const l = x && fixLink(x.l); return l ? { at: +x.at || Date.now(), l } : null; }).filter(Boolean) : []; persist(); render(); toast("Links restored"); } catch (e) { toast("The safety copy couldn’t be read"); } } }] });
}
let saveT = 0;
function persist(){ clearTimeout(saveT); saveT = setTimeout(flush, 200); }
// ---- the private folder ----
// Its links live in their own storage and only join the library in memory while it is unlocked.
// They are left out of the main save, out of backups and out of exports.
const PRIV = "__priv", PKEY = "kd1p";
let privOpen = false;
const isPrivLink = l => l.folder === PRIV;
// On the phone the saved private links are locked with a key Android keeps (PrivBox.kt), so a copy of the app's files can't be read.
// If this phone's key can't open them (restored from a cloud backup onto another phone, say) they are left exactly as they are and never written over.
let privBad = false;
function privRead(){
  privBad = false;
  const raw = lsGet(PKEY, "");
  if (!raw) return [];
  let txt = raw;
  if (raw.slice(0, 3) === "k1.") {
    txt = NATIVE ? String(nat("privOpen", raw) || "") : "";
    if (!txt) { privBad = true; return []; }
  }
  try { const j = JSON.parse(txt); return j && Array.isArray(j.links) ? j.links : []; } catch (e) { return []; }
}
function privWrite(links){
  if (privBad) return false;
  let out = JSON.stringify({ links });
  if (NATIVE) { const s = nat("privSeal", out); if (typeof s === "string" && s) out = s; }
  lsSet(PKEY, out);
  return true;
}
// Links saved by an older version are plain text. Lock them once at start-up.
function lockPrivStore(){
  try { const raw = lsGet(PKEY, ""); if (raw && raw.slice(0, 3) !== "k1." && NATIVE) { const arr = privRead(); if (!privBad && arr.length) privWrite(arr); } } catch (e) {}
}
function loadPriv(){
  return privRead().map(fixLink).filter(Boolean).map(l => Object.assign(l, { folder: PRIV }));
}
function flush(){
  clearTimeout(saveT);
  if (dbUnsafe) return;   // the saved links could not be read, so never write over them
  if (!db.links.some(l => !isPrivLink(l))) {
    if (allowEmpty) lsSet(BAK, "");
    else { const prev = rawGet(KEY); if (prev && prev.length < 1500000) { try { const p = JSON.parse(prev); if (p && Array.isArray(p.links) && p.links.length) lsSet(BAK, prev); } catch (e) {} } }
  } else allowEmpty = false;
  if (privOpen) privWrite(db.links.filter(isPrivLink));
  const out = JSON.stringify(Object.assign({}, db, { links: db.links.filter(l => !isPrivLink(l)), folders: db.folders.filter(f => f.id !== PRIV) }));
  lsSet(KEY, out);
  nat("saveMirror", out, allowEmpty);   // plain file copy outside the WebView storage
  pushHues();
}
// The built-in browser colours each tab letter the same as that link in the library.
let lastHues = "";
let lastStart = "";
// The pinned links the built-in browser's new tab page shows. Icons for the private folder's pins are only ones kept inside the link, nothing is fetched.
function pinItems(list, own){
  return list.filter(l => l.pin).sort((a, b) => a.added - b.added).slice(0, 60).map(l => ({ d: l.id, u: l.url, t: (l.title || domain(l.url) || "").slice(0, 60), i: l.ico && l.ico.length < 60000 ? l.ico : (!own && l.icon && l.icon.length < 20000 ? l.icon : ""), o: l.ico ? 1 : 0, h: linkHue(l), c: (l.title || domain(l.url) || "?").trim().charAt(0).toUpperCase() }));
}
// Called by the browser when private mode is entered (the lock has just been passed).
window.__setFull = on => { db.settings.fullscreen = !!on; persist(); };
window.__privStart = () => {
  if (!NATIVE) return;
  if (!db.settings.privPins) { nat("setStartPriv", ""); return; }
  const arr = privOpen ? db.links.filter(isPrivLink) : loadPriv();
  nat("setStartPriv", JSON.stringify({ pins: pinItems(arr, true) }));
};
function pushStart(){ try {
  const pins = pinItems((db.links || []).filter(l => !isPrivLink(l)), false);
  const s = JSON.stringify({ logo: LOGO, pins }); if (s !== lastStart) { lastStart = s; nat("setStart", s); }
} catch (e) {} }
let lastSug = "";
function pushSuggest(){ try { const s = JSON.stringify((db.links || []).filter(l => !isPrivLink(l)).map(l => [l.url, (l.title || "").slice(0, 120)])); if (s !== lastSug) { lastSug = s; nat("setSuggest", s); } } catch (e) {} }
function pushHues(){ pushSuggest(); pushStart(); try { const s = JSON.stringify((db.links || []).map(l => [l.url, domain(l.url), linkHue(l)])); if (s !== lastHues) { lastHues = s; nat("setHues", s); } } catch (e) {} }
window.addEventListener("pagehide", flush);
document.addEventListener("visibilitychange", () => { if (document.hidden) flush(); });
const byId = id => db.links.find(l => l.id === id);
const folderById = id => db.folders.find(f => f.id === id);
const folderName = id => { const f = folderById(id); return f ? f.name : ""; };
function childrenOf(pid){ const l = db.folders.filter(f => (f.parent || null) === (pid || null)); return db.settings.folderMine ? l : l.sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: "base" })); }
function folderTree(){ const out = []; (function walk(pid, depth){ childrenOf(pid).forEach(f => { out.push({ f, depth }); walk(f.id, depth + 1); }); })(null, 0); return out; }
function folderIds(id){ const s = new Set([id]); let grew = true; while (grew) { grew = false; db.folders.forEach(f => { if (f.parent && s.has(f.parent) && !s.has(f.id)) { s.add(f.id); grew = true; } }); } return s; }
function folderPath(id){ const out = []; let f = folderById(id), n = 0; while (f && n++ < 20) { out.unshift(f.name); f = f.parent ? folderById(f.parent) : null; } return out.join(" / "); }
function allTags(){ const m = new Map(); db.links.forEach(l => isPrivLink(l) || l.tags.forEach(t => { const k = t.toLowerCase(); const e = m.get(k); if (e) e.n++; else m.set(k, { name: t, n: 1 }); })); return [...m.values()].sort((a, b) => b.n - a.n || a.name.localeCompare(b.name)); }
function canonTag(t){ t = String(t).trim().replace(/^#/, ""); const k = t.toLowerCase(); const e = allTags().find(x => x.name.toLowerCase() === k); return e ? e.name : t; }
const hasTag = (l, t) => l.tags.some(x => x.toLowerCase() === String(t).toLowerCase());
function findByUrl(url){ const k = normKey(url); return db.links.find(l => normKey(l.url) === k); }

// Undo for bigger changes: keeps the data from before and puts it back.
// Deleted links wait in the trash (the last 200) until they are restored or deleted for good. The private folder's links never go there.
function trashLinks(list){
  const t = (list || []).filter(l => l && !isPrivLink(l)).map(l => ({ at: Date.now(), l }));
  if (!t.length) return;
  db.trash = t.concat(db.trash || []).slice(0, 200);
}
function withUndo(label, fn){
  const before = JSON.stringify({ links: db.links, folders: db.folders, trash: db.trash || [] });
  fn();
  persist(); render();
  toast(label, { action: "Undo", fn: () => { const j = JSON.parse(before); db.links = j.links; db.folders = j.folders; db.trash = j.trash || []; persist(); render(); } });
}

// ---- the Android bridge ----
const NATIVE = !!(window.Android && typeof window.Android.openInternal === "function");
const pending = {};
let nid = 0;
window.__kdReply = (id, json) => { const f = pending[id]; if (!f) return; delete pending[id]; let v; try { v = JSON.parse(json); } catch (e) { v = {}; } f(v); };
// Asks the app to do something that needs the network or the file system and waits for its answer.
function ask(method, args, fallback, timeout){
  return new Promise(res => {
    if (!NATIVE || typeof Android[method] !== "function") { Promise.resolve(fallback ? fallback() : {}).then(res, () => res({})); return; }
    const id = "n" + (++nid);
    const t = setTimeout(() => { if (pending[id]) { delete pending[id]; res({ err: "timeout" }); } }, timeout || 25000);
    pending[id] = v => { clearTimeout(t); res(v); };
    try { Android[method](id, ...args); } catch (e) { delete pending[id]; clearTimeout(t); res({ err: String(e) }); }
  });
}
function nat(method, ...args){ try { if (NATIVE && typeof Android[method] === "function") return Android[method](...args); } catch (e) {} }
function openExternal(url){
  if (NATIVE) { nat("openExternal", url, !!db.settings.chooser); return; }
  window.open(url, "_blank", "noopener");
}
function openInternal(url, title){
  if (NATIVE) { nat("openInternal", url, title || ""); return; }
  window.open(url, "_blank", "noopener");
}
function copyText(text, msg){
  const done = () => toast(msg || "Copied");
  if (NATIVE && typeof Android.copyText === "function") { nat("copyText", text); done(); return; }
  try { navigator.clipboard.writeText(text).then(done, () => toast("Couldn’t copy")); } catch (e) { toast("Couldn’t copy"); }
}
function shareLink(l){
  if (NATIVE) { nat("shareText", l.url, l.title || domain(l.url)); return; }
  if (navigator.share) navigator.share({ url: l.url, title: l.title || domain(l.url) }).catch(() => {}); else copyText(l.url, "Link copied");
}
// Saves a text file: through Android's file picker in the app, as a normal download elsewhere.
// Opens Android's share list so the file can go to Google Drive, Dropbox, OneDrive or any other app.
async function shareTextFile(name, mime, text){
  if (!NATIVE) return saveTextFile(name, mime, text);
  const r = await ask("shareFile", [name, mime, text], null, 600000);
  if (r && r.ok) return name;
  toast("Couldn’t open the share list"); return null;
}
async function saveTextFile(name, mime, text){
  if (NATIVE) {
    const r = await ask("saveFile", [name, mime, text], null, 600000);
    if (r && r.cancelled) return null;
    if (r && r.ok) return r.name || name;
    toast("Couldn’t save the file"); return null;
  }
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([text], { type: mime }));
  a.download = name; document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 4000);
  return name;
}

// ---- messages ----
function toast(msg, o){
  o = o || {};
  const box = $("toasts"), t = document.createElement("div");
  t.className = "toast";
  t.innerHTML = "<span>" + esc(msg) + "</span>" + (o.action ? "<button>" + esc(o.action) + "</button>" : "");
  const kill = () => { if (t.parentNode) t.remove(); };
  if (o.action) t.querySelector("button").onclick = () => { kill(); try { o.fn(); } catch (e) {} };
  if (o.at) {
    // shown next to an element instead of at the bottom of the screen
    const r = o.at.getBoundingClientRect();
    t.style.cssText = "position:fixed;z-index:90;left:" + Math.max(8, r.left + 8) + "px;top:" + (r.bottom + 6) + "px;max-width:" + Math.max(180, Math.min(300, innerWidth - r.left - 16)) + "px";
    document.body.appendChild(t);
    setTimeout(kill, o.ms || 2600);
    return;
  }
  while (box.children.length > 2) box.firstChild.remove();
  box.appendChild(t);
  setTimeout(kill, o.ms || (o.action ? 6500 : 2600));
}

// ---- dialogs ----
const modals = [];
function modal(o){
  const wrap = document.createElement("div");
  wrap.className = "modal";
  wrap.innerHTML = '<div class="sheet' + (o.wide ? " wide" : "") + '" role="dialog" aria-modal="true"><div class="sh-head"><h2></h2><button class="icon-btn" data-x aria-label="Close">' + IC.x + '</button></div><div class="sh-body"></div><div class="sh-foot"></div></div>';
  wrap.querySelector("h2").textContent = o.title || "";
  const body = wrap.querySelector(".sh-body"), foot = wrap.querySelector(".sh-foot");
  if (typeof o.body === "string") body.innerHTML = o.body; else if (o.body) body.appendChild(o.body);
  const m = { el: wrap, body, foot, closed: false };
  m.close = v => { if (m.closed) return; m.closed = true; const i = modals.indexOf(m); if (i >= 0) modals.splice(i, 1); wrap.remove(); if (o.onClose) o.onClose(v); };
  m.setActions = list => {
    foot.innerHTML = "";
    (list || []).forEach(a => {
      const b = document.createElement("button");
      b.className = "btn " + (a.cls || ""); b.innerHTML = (a.icon || "") + "<span>" + esc(a.label) + "</span>";
      b.onclick = () => { const r = a.fn ? a.fn(m, b) : undefined; Promise.resolve(r).then(v => { if (v === false) return; if (!a.keep) m.close(a.value); }); };
      if (a.id) b.id = a.id;
      foot.appendChild(b);
    });
  };
  m.setActions(o.actions);
  wrap.querySelector("[data-x]").onclick = () => m.close(o.cancelValue);
  wrap.addEventListener("pointerdown", e => { if (e.target === wrap && !o.sticky) { m._down = true; } else m._down = false; });
  wrap.addEventListener("click", e => { if (e.target === wrap && m._down && !o.sticky) m.close(o.cancelValue); });
  try { const ae = document.activeElement; if (ae && ae !== document.body && ae.blur) ae.blur(); } catch (e) {}
  $("layer").appendChild(wrap);
  modals.push(m);
  return m;
}
function closeTopModal(){ const m = modals[modals.length - 1]; if (!m) return false; m.close(); return true; }
function confirmBox(title, text, okLabel, danger){
  return new Promise(res => modal({ title, body: '<p class="muted" style="margin:6px 0 8px">' + esc(text) + '</p>', cancelValue: false, onClose: v => res(!!v),
    actions: [{ label: "Cancel", value: false }, { label: okLabel || "OK", cls: danger ? "pri danger-pri" : "pri", value: true }] }));
}
function promptBox(title, label, value, okLabel, hint){
  return new Promise(res => {
    let out = null;
    const m = modal({ title, body: '<div class="fld"><label for="pbIn">' + esc(label) + '</label><input class="field" id="pbIn" autocomplete="off" autocapitalize="sentences" value="' + esc(value || "") + '">' + (hint ? '<span class="hint">' + esc(hint) + '</span>' : "") + '</div>',
      onClose: () => res(out), actions: [{ label: "Cancel" }, { label: okLabel || "Save", cls: "pri", fn: mm => { const v = mm.body.querySelector("#pbIn").value.trim(); if (!v) return false; out = v; } }] });
    const inp = m.body.querySelector("#pbIn");
    inp.addEventListener("keydown", e => { if (e.key === "Enter") { const v = inp.value.trim(); if (v) { out = v; m.close(); } } });
  });
}
// A list of actions in a sheet: items are { icon, label, fn, danger, small } or "-" for a divider.
function menuSheet(title, items, sub){
  const m = modal({ title, body: (sub ? '<div class="lnk-head">' + esc(sub) + '</div>' : "") + '<div class="menu-list"></div>' });
  const list = m.body.querySelector(".menu-list");
  items.forEach(it => {
    if (it === "-") { const d = document.createElement("div"); d.className = "mi-sep"; list.appendChild(d); return; }
    if (!it) return;
    if (typeof it === "string" && it.charAt(0) === "#") { const h = document.createElement("div"); h.className = "mi-h"; h.textContent = it.slice(1).trim(); list.appendChild(h); return; }
    const b = document.createElement("button");
    b.className = "mi" + (it.danger ? " danger" : "");
    b.innerHTML = (it.icon || "") + "<span>" + esc(it.label) + "</span>" + (it.small ? "<small>" + esc(it.small) + "</small>" : "");
    b.onclick = () => { m.close(); if (it.fn) setTimeout(it.fn, 0); };
    list.appendChild(b);
  });
  return m;
}
// The phone's own drop-down list can't be themed, so every select opens the app's own list instead.
function pickFromSelect(sel){
  const lab = sel.getAttribute("aria-label") || (sel.id && document.querySelector('label[for="' + sel.id + '"]') ? document.querySelector('label[for="' + sel.id + '"]').textContent : "") || "Choose";
  const items = [];
  Array.from(sel.options).forEach(o => {
    if (o.disabled || o.hidden) return;
    const on = o.value === sel.value;
    items.push({ icon: on ? IC.check : '<span class="mi-gap"></span>', label: o.textContent.replace(/\u00a0/g, " ").trim() || o.value, fn: () => {
      if (sel.value === o.value) return;
      sel.value = o.value;
      sel.dispatchEvent(new Event("change", { bubbles: true }));
    } });
  });
  menuSheet(lab, items);
}
["mousedown", "click"].forEach(t => document.addEventListener(t, e => {
  const sel = e.target && e.target.closest && e.target.closest("select");
  if (!sel || sel.disabled) return;
  e.preventDefault();
  if (t === "click") { e.stopImmediatePropagation(); pickFromSelect(sel); }
}, true));
function toggleHtml(id, title, sub, on){
  return '<div class="sw"><div class="st"><b>' + esc(title) + '</b>' + (sub ? '<span>' + esc(sub) + '</span>' : '') + '</div><button class="toggle' + (on ? " on" : "") + '" id="' + id + '" role="switch" aria-checked="' + (on ? "true" : "false") + '" aria-label="' + esc(title) + '"></button></div>';
}
function bindToggle(root, id, fn){
  const b = root.querySelector("#" + id);
  b.onclick = () => { const on = !b.classList.contains("on"); b.classList.toggle("on", on); b.setAttribute("aria-checked", on ? "true" : "false"); fn(on); };
}

// ---- theme ----
const darkQuery = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;
function applyTheme(){
  const t = db.settings.theme;
  const dark = t === "dark" || (t !== "light" && (!darkQuery || darkQuery.matches));
  document.documentElement.setAttribute("data-theme", dark ? "dark" : "light");
  nat("setThemeMode", t || "system");
  nat("setTheme", dark ? "dark" : "light");
}
if (darkQuery && darkQuery.addEventListener) darkQuery.addEventListener("change", () => { if (db.settings.theme === "system") applyTheme(); });

// Broken images (a preview or icon that fails to load) simply disappear, so the colour tile shows through.
document.addEventListener("error", e => { const t = e.target; if (t && t.tagName === "IMG" && t.classList.contains("fb")) { const ic = t.parentNode; t.remove(); if (ic && ic.classList && !ic.querySelector("img")) ic.classList.remove("hasimg"); } }, true);
