"use strict";
// ---- tools: menu, backup and import, link checker, duplicates ----
function toolsMenu(){
  const dead = db.links.filter(l => isDead(l)).length;
  menuSheet("KlickDepot", [
    privOpen ? { icon: IC.folder, label: "Lock private folder", fn: lockPriv } : { icon: IC.folder, label: "Private folder", fn: openPrivate },
    { icon: IC.select, label: "Select links", fn: () => { if (!db.links.length) return toast("Nothing to select yet"); startSel(""); selecting = true; render(); } },
    "-",
    { icon: IC.refresh, label: "Check links", small: dead ? dead + " dead" : "", fn: () => checkDialog(visibleLinks()) },
    { icon: IC.merge, label: "Find duplicates", fn: dupesDialog },
    { icon: IC.download, label: "Backup and restore", fn: backupDialog },
    { icon: IC.upload, label: "Import bookmarks", fn: importDialog },
    "-",
    { icon: IC.gear, label: "Settings", fn: settingsDialog }
  ]);
}

// ---- export ----
function stamp(){ return new Date().toISOString().slice(0, 10); }
function exportJson(){ return JSON.stringify({ app: "KlickDepot", v: 1, saved: now(), folders: db.folders.filter(f => f.id !== PRIV), links: db.links.filter(l => !isPrivLink(l)), settings: db.settings }, null, 1); }
function exportHtml(){
  const out = ["<!DOCTYPE NETSCAPE-Bookmark-file-1>", '<META HTTP-EQUIV="Content-Type" CONTENT="text/html; charset=UTF-8">', "<TITLE>Bookmarks</TITLE>", "<H1>Bookmarks</H1>", "<DL><p>"];
  const one = (l, pad) => out.push(pad + '<DT><A HREF="' + esc(l.url) + '" ADD_DATE="' + Math.floor(l.added / 1000) + '"' + (l.tags.length ? ' TAGS="' + esc(l.tags.join(",")) + '"' : "") + ">" + esc(l.title || domain(l.url)) + "</A>");
  (function walk(pid, pad){
    childrenOf(pid).filter(f => f.id !== PRIV).forEach(f => { out.push(pad + "<DT><H3>" + esc(f.name) + "</H3>", pad + "<DL><p>"); walk(f.id, pad + "    "); db.links.filter(l => l.folder === f.id).forEach(l => one(l, pad + "    ")); out.push(pad + "</DL><p>"); });
  })(null, "    ");
  db.links.filter(l => !l.folder).forEach(l => one(l, "    "));
  out.push("</DL><p>");
  return out.join("\n");
}
async function doBackup(){
  const name = await saveTextFile("KlickDepot-backup-" + stamp() + ".json", "application/json", exportJson());
  if (name) { db.settings.lastBackup = now(); persist(); toast("Backup saved"); return true; }
  return false;
}

// ---- import ----
function parseBookmarkHtml(text){
  const doc = new DOMParser().parseFromString(text, "text/html");
  const folders = [], links = [];
  function walkDl(dl, parent){
    for (const el of dl.children) {
      if (el.tagName !== "DT") { if (el.tagName === "DL") walkDl(el, parent); continue; }
      const h3 = [...el.children].find(c => c.tagName === "H3");
      if (h3) {
        const f = { id: uid(), name: h3.textContent.trim() || "Folder", parent };
        folders.push(f);
        const sub = [...el.children].find(c => c.tagName === "DL") || (el.nextElementSibling && el.nextElementSibling.tagName === "DL" ? el.nextElementSibling : null);
        if (sub) walkDl(sub, f.id);
        continue;
      }
      const a = [...el.children].find(c => c.tagName === "A");
      if (a && a.getAttribute("href")) {
        const tags = (a.getAttribute("tags") || "").split(",").map(s => s.trim()).filter(Boolean);
        const added = +a.getAttribute("add_date");
        links.push({ url: a.getAttribute("href"), title: a.textContent.trim(), folder: parent, tags, added: added ? added * 1000 : now() });
      }
    }
  }
  const root = doc.querySelector("dl");
  if (root) walkDl(root, null);
  return { folders, links };
}
function parseAnyImport(text, name){
  const t = text.trim();
  if (t[0] === "{" || t[0] === "[") {
    const j = JSON.parse(t);
    if (Array.isArray(j)) return { folders: [], links: j.map(x => typeof x === "string" ? { url: x } : { url: x.url || x.href || x.link, title: x.title || x.name, tags: x.tags, note: x.note, added: x.added || x.created || x.date }) };
    if (Array.isArray(j.links)) return { folders: Array.isArray(j.folders) ? j.folders : [], links: j.links, settings: j.settings, own: j.app === "KlickDepot" };
    if (Array.isArray(j.bookmarks)) return { folders: [], links: j.bookmarks.map(x => ({ url: x.url || x.href, title: x.title || x.name })) };
    throw new Error("unknown json");
  }
  if (/<a\s/i.test(t)) return parseBookmarkHtml(t);
  const urls = t.split(/\s+/).map(cleanUrl).filter(Boolean);
  if (urls.length) return { folders: [], links: urls.map(u => ({ url: u })) };
  throw new Error("nothing found");
}
// Adds what isn't there yet. Folders with the same name in the same place are reused.
function mergeImport(data, replace){
  const before = JSON.stringify({ links: db.links, folders: db.folders });
  if (replace) { db.links = db.links.filter(isPrivLink); db.folders = db.folders.filter(f => f.id === PRIV); }
  const clean = fixData({ folders: data.folders, links: data.links });
  const fmap = new Map();
  const srcFolders = (Array.isArray(data.folders) ? data.folders : []).filter(f => f && f.id && f.name);
  const srcById = new Map(srcFolders.map(f => [String(f.id), f]));
  function mapFolder(id){
    if (!id) return null; id = String(id);
    if (fmap.has(id)) return fmap.get(id);
    const f = srcById.get(id); if (!f) return null;
    const parent = mapFolder(f.parent);
    let ex = db.folders.find(x => (x.parent || null) === (parent || null) && x.name.toLowerCase() === String(f.name).toLowerCase());
    if (!ex) { ex = { id: uid(), name: String(f.name).slice(0, 80), parent }; db.folders.push(ex); }
    fmap.set(id, ex.id); return ex.id;
  }
  let added = 0, skipped = 0;
  const seen = new Set(db.links.map(l => normKey(l.url)));
  clean.links.forEach(l => {
    const k = normKey(l.url);
    if (seen.has(k)) { skipped++; return; }
    seen.add(k);
    l.id = uid();
    l.folder = l.folder ? mapFolder(l.folder) : null;
    db.links.push(l); added++;
  });
  if (replace && data.own && data.settings) db.settings = { ...DEFAULTS, ...data.settings };
  persist(); render();
  return { added, skipped, before };
}
function importDialog(){
  const m = modal({ title: "Import bookmarks", body:
    '<p class="muted" style="margin:6px 0 4px">Choose a KlickDepot backup, a bookmarks file exported from Chrome, Firefox or Edge (.html), a JSON list, or a text file with one link per line.</p>' +
    '<div class="fld"><button class="btn pri" id="impFile" type="button">' + IC.upload + 'Choose a file</button><input type="file" id="impIn" accept=".json,.html,.htm,.txt,application/json,text/html,text/plain" hidden></div>' +
    '<div class="fld"><label for="impPaste">Or paste links</label><textarea class="field" id="impPaste" placeholder="One link per line" spellcheck="false"></textarea><button class="btn" id="impGo" type="button">Add pasted links</button></div>',
    actions: [{ label: "Close" }] });
  const inp = m.body.querySelector("#impIn");
  m.body.querySelector("#impFile").onclick = () => inp.click();
  inp.onchange = async () => {
    const f = inp.files && inp.files[0]; if (!f) return;
    let text = ""; try { text = await f.text(); } catch (e) { toast("Couldn’t read that file"); return; }
    runImport(text, f.name, m);
  };
  m.body.querySelector("#impGo").onclick = () => { const t = m.body.querySelector("#impPaste").value; if (!t.trim()) return; runImport(t, "pasted", m); };
}
function pickLinks(links){
  return new Promise(res => {
    const have = new Set(db.links.map(l => normKey(l.url)));
    let h = '<div class="imp-top"><span class="muted" id="impCount"></span><button class="btn" id="impAll" type="button">None</button></div><div class="imp-list">';
    links.forEach((l, i) => {
      const dup = have.has(normKey(l.url));
      h += '<label class="imp-row' + (dup ? ' dup' : '') + '"><input type="checkbox" data-i="' + i + '"' + (dup ? '' : ' checked') + (dup ? ' disabled' : '') + '><span class="imp-t"><b>' + esc(l.title || domain(l.url)) + '</b><i>' + esc(domain(l.url)) + (dup ? ' (already saved)' : '') + '</i></span></label>';
    });
    h += '</div>';
    let chosen = null;
    const m = modal({ title: "Choose links to import", wide: true, body: h, cancelValue: null, onClose: () => res(chosen),
      actions: [{ label: "Cancel", value: null }, { id: "impAdd", label: "Add", cls: "pri", fn: () => { chosen = boxes().filter(c => c.checked).map(c => links[+c.dataset.i]); if (!chosen.length) { chosen = null; toast("Nothing ticked"); return false; } } }] });
    const boxes = () => [...m.body.querySelectorAll('input[type=checkbox]:not(:disabled)')];
    const upd = () => { const on = boxes().filter(c => c.checked).length; m.body.querySelector("#impCount").textContent = on + " of " + links.length + " ticked"; m.body.querySelector("#impAll").textContent = on ? "None" : "All"; m.foot.querySelector("#impAdd").disabled = !on; };
    m.body.addEventListener("change", upd);
    m.body.querySelector("#impAll").onclick = () => { const on = boxes().some(c => c.checked); boxes().forEach(c => c.checked = !on); upd(); };
    upd();
  });
}
async function runImport(text, name, m){
  let data;
  try { data = parseAnyImport(text, name); } catch (e) { toast("No links found in that file"); return; }
  if (!data.links.length) { toast("No links found in that file"); return; }
  let replace = false;
  if (data.own && db.links.length) {
    const r = await new Promise(res => modal({ title: "Restore this backup", body: '<p class="muted" style="margin:6px 0">The backup has ' + plural(data.links.length, "link") + ' and ' + plural(data.folders.length, "folder") + '. Add them to what you have, or replace everything with the backup?</p>', cancelValue: "no", onClose: res,
      actions: [{ label: "Cancel", value: "no" }, { label: "Replace all", value: "replace", cls: "danger" }, { label: "Add to mine", value: "merge", cls: "pri" }] }));
    if (r === "no" || r === undefined) return;
    replace = r === "replace";
  }
  if (!replace) {
    if (m && !m.closed) m.close();
    const pick = await pickLinks(data.links);
    if (!pick) return;
    data = { ...data, links: pick };
  }
  const res = mergeImport(data, replace);
  if (m && !m.closed) m.close();
  toast(plural(res.added, "link") + " added" + (res.skipped ? ", " + res.skipped + " already saved" : ""), { action: "Undo", fn: () => { const j = JSON.parse(res.before); db.links = j.links; db.folders = j.folders; persist(); render(); } });
  // fetch titles and icons for the new ones, a few at a time
  if (NATIVE) { const todo = db.links.filter(l => !l.title || !l.icon).slice(0, 60); (async () => { let i = 0; await Promise.all([0, 1, 2].map(async () => { while (i < todo.length) await enrich(todo[i++]); })); })(); }
}
function backupDialog(){
  const last = db.settings.lastBackup;
  const m = modal({ title: "Backup and restore", body:
    '<p class="muted" style="margin:6px 0 0">' + plural(db.links.length, "link") + ' and ' + plural(db.folders.length, "folder") + '. ' + (last ? "Last backup " + ago(last) + "." : "You haven’t made a backup yet.") + '</p>' +
    '<div class="menu-list" style="margin-top:10px">' +
    '<button class="mi" data-b="json">' + IC.download + '<span>Save a backup file</span><small>.json</small></button>' +
    '<button class="mi" data-b="html">' + IC.download + '<span>Export as browser bookmarks</span><small>.html</small></button>' +
    '<button class="mi" data-b="restore">' + IC.upload + '<span>Restore or import a file</span></button></div>',
    actions: [{ label: "Close" }] });
  m.body.addEventListener("click", async e => {
    const b = e.target.closest("[data-b]"); if (!b) return;
    if (b.dataset.b === "json") { if (await doBackup()) m.close(); }
    else if (b.dataset.b === "html") { const n = await saveTextFile("KlickDepot-bookmarks-" + stamp() + ".html", "text/html", exportHtml()); if (n) { toast("Bookmarks exported"); m.close(); } }
    else { m.close(); importDialog(); }
  });
}

// ---- link checker ----
async function webCheck(url){
  const t0 = performance.now(), ctl = new AbortController(), timer = setTimeout(() => ctl.abort(), 9000);
  try { await fetch(url, { mode: "no-cors", signal: ctl.signal, cache: "no-store" }); return { code: 200, ms: Math.round(performance.now() - t0) }; }
  catch (e) { return { code: 0, err: "Couldn’t reach it" }; }
  finally { clearTimeout(timer); }
}
// Turns the app's answer into the saved status. A page that answers 401, 403 or 429 is alive, it just won't talk to a robot.
function applyCheck(l, r){
  const code = +r.code || 0;
  const alive = !!r.cert || (code >= 200 && code < 400) || code === 401 || code === 403 || code === 429 || code === 405 || code === 999;
  const st = { ok: alive, c: code, t: now(), to: "", e: alive ? "" : (r.err || (code ? "Answered " + code : "No answer")) };
  if (alive && r.final && normKey(r.final) !== normKey(l.url) && /^https?:/i.test(r.final)) {
    const a = new URL(l.url), b = new URL(r.final);
    // sign-in pages and the like count as a move only when the site itself stays the same
    if (a.hostname.replace(/^www\./, "") !== b.hostname.replace(/^www\./, "") || a.pathname.replace(/\/$/, "") !== b.pathname.replace(/\/$/, "")) st.to = r.final;
  }
  l.st = st;
  return st;
}
async function checkOne(l){
  toast("Checking…", { ms: 1500 });
  const r = await ask("checkLink", [l.url], () => webCheck(l.url), 30000);
  const st = applyCheck(l, r); persist(); render();
  toast(st.ok ? (st.to ? "It moved to " + domain(st.to) : "The link works") : "Dead: " + (st.e || "no answer"));
}
function checkDialog(list){
  list = list || db.links;
  const m = modal({ title: "Check links", sticky: true, body: '<p class="muted" style="margin:6px 0 4px" id="ckInfo"></p><div class="pgrow"><div class="bar"><i id="ckBar"></i></div><span id="ckN" class="muted" style="font-size:13px;min-width:62px;text-align:right"></span></div><div id="ckRes"></div>',
    actions: [{ label: "Close" }] });
  const info = m.body.querySelector("#ckInfo"), bar = m.body.querySelector("#ckBar"), nTxt = m.body.querySelector("#ckN"), resBox = m.body.querySelector("#ckRes");
  const startBtn = () => m.setActions([{ label: "Close" }, { label: "Start", cls: "pri", keep: true, fn: run }]);
  info.textContent = "Looks at " + plural(list.length, "link") + (query ? " in this search" : view.t !== "all" ? " in “" + viewTitle() + "”" : "") + " and marks the ones that no longer answer." + (NATIVE ? "" : " (In the browser a check only sees whether a site answers at all.)");
  if (!list.length) { info.textContent = "There are no links to check here."; return; }
  startBtn();
  let cancelled = false;
  async function run(){
    cancelled = false; resBox.innerHTML = ""; let done = 0; const total = list.length; const queue = [...list];
    m.setActions([{ label: "Stop", keep: true, fn: () => { cancelled = true; } }]);
    const worker = async () => {
      while (queue.length && !cancelled && !m.closed) {
        const l = queue.shift();
        const r = await ask("checkLink", [l.url], () => webCheck(l.url), 30000);
        if (!byId(l.id)) continue;
        applyCheck(l, r); done++;
        bar.style.width = Math.round(done / total * 100) + "%"; nTxt.textContent = done + " / " + total;
        if (done % 8 === 0) persist();
      }
    };
    await Promise.all(Array.from({ length: NATIVE ? 5 : 2 }, worker));
    persist(); render();
    if (m.closed) return;
    const bad = list.filter(l => byId(l.id) && isDead(l)), moved = list.filter(l => byId(l.id) && isMoved(l));
    info.textContent = cancelled ? "Stopped after " + done + " of " + total + "." : "Done. " + (bad.length ? plural(bad.length, "link") + " not working" : "Every link answered") + (moved.length ? ", " + moved.length + " moved." : ".");
    resBox.innerHTML = bad.concat(moved).slice(0, 150).map(l => '<div class="res" data-id="' + l.id + '"><div class="rb"><b>' + esc(l.title || domain(l.url)) + '</b><span>' + esc(isMoved(l) ? "Now at " + l.st.to : (l.st.e || domain(l.url))) + '</span></div>' + (isMoved(l) ? '<span class="pill moved">Moved</span><button class="btn sm" data-fix="' + l.id + '">Update</button>' : '<span class="pill bad">' + (l.st.c || "Dead") + '</span><button class="btn sm danger" data-del="' + l.id + '">Delete</button>') + '</div>').join("");
    m.setActions([{ label: "Close" }, bad.length ? { label: "Show dead links", cls: "pri", fn: () => { query = ""; setView("dead"); } } : { label: "Check again", cls: "pri", keep: true, fn: run }]);
  }
  m.body.addEventListener("click", e => {
    const f = e.target.closest("[data-fix]"), d = e.target.closest("[data-del]");
    if (f) { const l = byId(f.dataset.fix); if (l) { l.url = l.st.to; l.st = null; persist(); render(); f.closest(".res").remove(); } }
    if (d) { const l = byId(d.dataset.del); if (l) { db.links = db.links.filter(x => x.id !== l.id); persist(); render(); d.closest(".res").remove(); toast("Deleted"); } }
  });
}

// ---- duplicates ----
function dupGroups(){
  const m = new Map();
  db.links.forEach(l => { const k = normKey(l.url); if (!m.has(k)) m.set(k, []); m.get(k).push(l); });
  return [...m.values()].filter(g => g.length > 1);
}
function mergeGroup(g){
  const sorted = [...g].sort((a, b) => a.added - b.added), keep = sorted[0];
  sorted.slice(1).forEach(o => {
    o.tags.forEach(t => { if (!hasTag(keep, t)) keep.tags.push(t); });
    if (o.note && o.note !== keep.note) keep.note = keep.note ? keep.note + "\n\n" + o.note : o.note;
    if (!keep.title && o.title) keep.title = o.title;
    if (!keep.img && o.img) keep.img = o.img;
    if (!keep.icon && o.icon) keep.icon = o.icon;
    if (!keep.folder && o.folder) keep.folder = o.folder;
    keep.pin = keep.pin || o.pin; keep.later = keep.later || o.later; keep.read = keep.later ? (keep.read && (o.later ? o.read : true)) : false;
    keep.n += o.n; keep.opened = Math.max(keep.opened, o.opened);
    db.links = db.links.filter(x => x.id !== o.id);
  });
}
function dupesDialog(){
  const groups = dupGroups();
  if (!groups.length) { modal({ title: "Find duplicates", body: '<div class="empty" style="padding:30px 0 10px">' + EMPTY_ART + '<h2>No duplicates</h2><p>Every link in your depot is saved once. Addresses that differ only by tracking parts, a trailing slash or “www” count as the same.</p></div>', actions: [{ label: "Close", cls: "pri" }] }); return; }
  const m = modal({ title: "Find duplicates", wide: true, body: '', actions: [] });
  function draw(){
    const gs = dupGroups();
    if (!gs.length) { m.close(); toast("No duplicates left"); return; }
    m.body.innerHTML = '<p class="muted" style="margin:6px 0">' + plural(gs.length, "address") + ' saved more than once. Merging keeps the oldest copy and combines the tags and notes.</p>' + gs.map((g, i) => '<div class="group" data-g="' + i + '"><div class="gh"><span>' + esc(domain(g[0].url)) + '</span><button class="btn sm pri" data-merge="' + i + '">Merge ' + g.length + '</button></div>' +
      g.map(l => '<div class="res"><div class="rb"><b>' + esc(l.title || domain(l.url)) + '</b><span>' + esc(l.url) + '</span></div><span class="muted" style="font-size:12.5px">' + esc(ago(l.added)) + '</span></div>').join("") + '</div>').join("");
    m.setActions([{ label: "Close" }, { label: "Merge all", cls: "pri", fn: () => { const n = gs.length; withUndo("Merged " + plural(n, "duplicate"), () => gs.forEach(mergeGroup)); } }]);
    m._groups = gs;
  }
  draw();
  m.body.addEventListener("click", e => {
    const b = e.target.closest("[data-merge]"); if (!b) return;
    const g = m._groups[+b.dataset.merge]; if (!g) return;
    withUndo("Merged " + g.length + " copies", () => mergeGroup(g)); draw();
  });
}
