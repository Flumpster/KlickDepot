"use strict";
// ---- the library: sidebar, link list, selecting and opening ----
let view = { t: "all", id: "" };
let query = "";
let shown = 120;
const sel = new Set();
let selecting = false, selManual = false;

const VIEW_NAMES = { all: "All links", pinned: "Pinned", later: "Reading list", recent: "Recently opened", dead: "Dead links", moved: "Moved links", trash: "Trash", inbox: "No folder" };
const SORTS = { new: "Newest first", old: "Oldest first", az: "A to Z", most: "Most opened", recent: "Recently opened", mine: "My order" };
let reordering = false, folderReordering = false;
const GRIP = '<svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor"><circle cx="9" cy="6" r="1.8"/><circle cx="15" cy="6" r="1.8"/><circle cx="9" cy="12" r="1.8"/><circle cx="15" cy="12" r="1.8"/><circle cx="9" cy="18" r="1.8"/><circle cx="15" cy="18" r="1.8"/></svg>';
const sortFns = {
  new: (a, b) => b.added - a.added,
  old: (a, b) => a.added - b.added,
  az: (a, b) => (a.title || domain(a.url)).localeCompare(b.title || domain(b.url), undefined, { sensitivity: "base" }),
  most: (a, b) => (b.n - a.n) || (b.added - a.added),
  recent: (a, b) => (b.opened - a.opened) || (b.added - a.added),
  mine: () => 0
};
const isDead = l => !!(l.st && !l.st.ok);
const isMoved = l => !!(l.st && l.st.ok && l.st.to);

function inView(l){
  if (isPrivLink(l) && !(view.t === "folder" && view.id === PRIV)) return false;
  switch (view.t) {
    case "pinned": return l.pin;
    case "later": return l.later;
    case "recent": return l.opened > 0;
    case "dead": return isDead(l);
    case "moved": return isMoved(l);
    case "inbox": return !l.folder;
    case "folder": return inFolders(l, view.set);
    case "tag": return hasTag(l, view.id);
    default: return true;
  }
}
function matches(l, terms){
  if (!terms.length) return true;
  const hay = (l.title + " " + l.url + " " + l.desc + " " + l.note + " " + l.tags.join(" ") + " " + fids(l).map(folderPath).join(" ")).toLowerCase();
  return terms.every(t => hay.includes(t));
}
function visibleLinks(){
  const terms = query.toLowerCase().split(/\s+/).filter(Boolean);
  if (view.t === "folder") view.set = folderIds(view.id);
  const sortKey = view.t === "recent" ? (db.settings.recentSort || "recent") : db.settings.sort;
  return db.links.filter(l => (terms.length ? true : inView(l)) && matches(l, terms)).sort(sortFns[sortKey] || sortFns.new);
}
function viewTitle(){
  if (query) return "Search";
  if (view.t === "folder") return folderName(view.id) || "Folder";
  if (view.t === "tag") return "#" + view.id;
  return VIEW_NAMES[view.t] || "All links";
}
function setView(t, id){
  view = { t, id: id || "" };
  shown = 120; clearSel(); reordering = false;
  closeDrawer();
  render();
  $("content").scrollTop = 0;
}

// ---- sidebar ----
function sideItem(t, id, icon, name, count, extra){
  const on = !query && view.t === t && (t !== "folder" && t !== "tag" || view.id === id);
  return '<button class="side-item' + (on ? " on" : "") + (extra || "") + '" data-view="' + t + '" data-id="' + esc(id || "") + '">' + icon + '<span class="nm">' + esc(name) + '</span>' + (count != null ? '<span class="ct">' + count + '</span>' : "") + '</button>';
}
function renderSide(){
  const L = db.links.filter(l => !isPrivLink(l) || view.id === PRIV);
  const unread = L.filter(l => l.later && !l.read).length;
  const dead = L.filter(isDead).length, moved = L.filter(isMoved).length;
  let h = '<div class="side-h"><span>Library</span></div>';
  h += sideItem("all", "", IC.layers, "All links", L.length);
  h += sideItem("pinned", "", IC.pin, "Pinned", L.filter(l => l.pin).length);
  h += sideItem("later", "", IC.later, "Reading list", unread ? unread + " new" : L.filter(l => l.later).length);
  h += sideItem("recent", "", IC.clock, "Recently opened", L.filter(l => l.opened).length);
  if (db.folders.length) h += sideItem("inbox", "", IC.inbox, "No folder", L.filter(l => !l.folder).length);
  if (dead) h += sideItem("dead", "", IC.alert, "Dead links", dead, " bad");
  if (moved) h += sideItem("moved", "", IC.link, "Moved links", moved);
  h += sideItem("trash", "", IC.trash, "Trash", (db.trash || []).length);
  h += sideItem("vault", "", VIC.key, "Passwords", VAULT.open ? VAULT.data.items.length : vaultExists() ? "Locked" : "New");
  h += '<div class="side-h"><span>Folders</span><span class="side-btns">' + (folderReordering ? "" : '<button class="addbtn" data-act="newFolder" aria-label="New folder">' + IC.folderPlus + '<span>New folder</span></button>') + '<button class="fre' + (folderReordering ? ' on' : '') + '" data-act="reorderFolders" aria-label="' + (folderReordering ? 'Done' : 'Reorder folders') + '">' + GRIP + (folderReordering ? '<span>Done</span>' : '') + '</button></span></div>';
  const tree = folderTree().filter(x => x.f.id !== PRIV);
  // The private folder is always last in the list and can't be moved.
  const showP = db.settings.showPriv !== false;
  const privHtml = () => {
    // while folders are being moved the Private folder does nothing when tapped, it just sits there greyed with a pin to show it is fixed
    if (folderReordering) return '<button class="side-item fixedrow" disabled data-id="' + PRIV + '">' + IC.lock + '<span class="nm">Private folder</span><span class="ct">' + (privOpen ? db.links.filter(isPrivLink).length : "Locked") + '</span><span class="fixed">' + IC.pin + '</span></button>';
    if (privOpen) return sideItem("folder", PRIV, IC.lock, "Private folder", db.links.filter(isPrivLink).length).replace('<span class="ct">', '<span class="plock" data-act="lockPrivate" role="button" aria-label="Lock the private folder">' + IC.lock + '</span><span class="ct">');
    return '<button class="side-item" data-act="openPrivate">' + IC.lock + '<span class="nm">Private folder</span><span class="ct">Locked</span></button>';
  };
  if (!tree.length && !showP) h += '<div class="muted" style="padding:2px 12px 6px;font-size:13.5px">No folders yet</div>';
  tree.forEach(({ f, depth }) => {
    const ids = folderIds(f.id);
    const n = L.filter(l => inFolders(l, ids)).length;
    h += sideItem("folder", f.id, IC.folder, f.name, n).replace('class="side-item', 'data-depth="' + depth + '" data-par="' + esc(f.parent || "") + '" style="padding-left:' + (10 + depth * 18) + 'px" class="side-item').replace(/<\/button>$/, (folderReordering ? '<span class="grip fgrip" aria-label="Drag to move">' + GRIP + '</span>' : "") + '</button>');
  });
  if (showP) h += privHtml();
  const tags = allTags();
  if (tags.length) {
    h += '<div class="side-h"><span>Tags</span></div><div class="tagcloud">';
    tags.slice(0, 40).forEach(t => { h += '<button class="tagpill' + (!query && view.t === "tag" && view.id.toLowerCase() === t.name.toLowerCase() ? " on" : "") + '" data-view="tag" data-id="' + esc(t.name) + '">' + esc(t.name) + ' <i>' + t.n + '</i></button>'; });
    h += '</div>';
  }
  $("side").innerHTML = h;
  document.body.classList.toggle("freordering", folderReordering);
}

// ---- cards, rows and tiles ----
function faviconHtml(l, cls){
  return l.icon ? '<img class="fb" decoding="sync" src="' + esc(l.icon) + '" alt="" referrerpolicy="no-referrer">' : "";
}
function flagsHtml(l){
  let f = "";
  if (l.pin) f += '<span class="flag pin" title="Pinned">' + IC.pin + '</span>';
  if (l.note) f += '<span class="flag noteflag" role="button" title="Has a note">' + IC.note + '</span>';
  if (l.later && !l.read) f += '<span class="flag unread">' + IC.later + 'Unread</span>';
  else if (l.later) f += '<span class="flag" title="In the reading list">' + IC.later + 'Read</span>';
  if (isDead(l)) f += '<span class="flag dead">' + IC.linkoff + 'Dead</span>';
  else if (isMoved(l)) f += '<span class="flag moved">' + IC.link + 'Moved</span>';
  return f;
}
// the main folder, and a +n button for the others
function foldHtml(l){
  if (!l.folder) return "";
  const n = (l.xf || []).length;
  return '<span class="dot"></span><span class="fold">' + IC.folder + esc(folderName(l.folder)) + '</span>' + (n ? '<span class="foldx" role="button" tabindex="0" data-fx="' + esc(l.id) + '" aria-label="' + n + ' more folders">+' + n + '</span>' : "");
}
function cardHtml(l){
  const d = domain(l.url), h = linkHue(l);
  const fold = foldHtml(l);
  const st = isDead(l) || isMoved(l) ? "" : (l.st ? '<span class="dotst ok" title="Working"></span>' : "");
  return '<article class="card' + (sel.has(l.id) ? " sel" : "") + '" data-id="' + l.id + '">' +
    '<div class="prev" style="--h:' + h + '"><div class="ph"><span>' + esc(letter(l)) + '</span></div>' +
    ((l.pic || l.img) ? '<img class="pv fb" loading="lazy" src="' + esc(l.pic || l.img) + '" alt="" referrerpolicy="no-referrer">' : "") +
    '<div class="flags">' + flagsHtml(l) + '</div>' +
    (st ? '<span class="cst">' + st + '</span>' : "") +
    '<div class="fav"><b>' + esc(letter(l)) + '</b>' + (l.icon ? '<img class="fb" decoding="sync" src="' + esc(l.icon) + '" alt="" referrerpolicy="no-referrer" style="position:absolute;background:#fff;width:100%;height:100%;padding:5px">' : "") + '</div>' +
    '<button class="more" data-act="menu" aria-label="More">' + IC.dots + '</button></div>' +
    '<div class="cbody"><div class="ttl">' + esc(l.title || d) + '</div>' +
    '<div class="meta"><span class="dm">' + esc(d) + '</span>' + fold + '</div>' +
    (l.tags.length ? '<div class="tags">' + l.tags.map(t => '<span class="tg">' + esc(t) + '</span>').join("") + '</div>' : "") +
    (l.note ? '<div class="note">' + esc(l.note) + '</div>' : "") + '</div></article>';
}
function rowHtml(l){
  const d = domain(l.url), h = linkHue(l);
  const st = isDead(l) ? '<span class="dotst bad" title="Offline"></span>' : isMoved(l) ? '<span class="dotst moved" title="Moved"></span>' : (l.st ? '<span class="dotst ok" title="Working"></span>' : "");
  return '<div class="row' + (sel.has(l.id) ? " sel" : "") + '" data-id="' + l.id + '" style="--h:' + h + '">' +
    '<div class="ric"><b>' + esc(letter(l)) + '</b>' + (l.icon ? '<img class="fb" decoding="sync" src="' + esc(l.icon) + '" alt="" referrerpolicy="no-referrer" style="position:absolute">' : "") + '</div>' +
    '<div class="rb"><div class="ttl">' + (st || '<span class="dotst none" title="Not checked yet"></span>') + esc(l.title || d) + '</div><div class="meta"><span class="dm">' + esc(d) + '</span>' +
    foldHtml(l) +
    (l.tags.length ? '<span class="dot"></span><span class="dm">' + esc(l.tags.slice(0, 3).join(", ")) + '</span>' : "") + '</div></div>' +
    '<div class="rt">' + (l.pin ? '<span style="color:var(--accent)">' + IC.pin.replace('<svg', '<svg width="17" height="17"') + '</span>' : "") + (l.later && !l.read ? '<span style="color:var(--accent)">' + IC.later.replace('<svg', '<svg width="17" height="17"') + '</span>' : "") + '</div>' +
    '<button class="more" data-act="menu" aria-label="More">' + IC.dots + '</button></div>';
}
// a launcher tile is wider than its icon. A tap counts when it lands on the icon or name, or within a few pixels of them.
function nearTileContent(e, tile){
  const pad = 7;
  return [".ic", ".nm"].some(sel => {
    const el = tile.querySelector(sel); if (!el) return false;
    const r = el.getBoundingClientRect();
    return e.clientX >= r.left - pad && e.clientX <= r.right + pad && e.clientY >= r.top - pad && e.clientY <= r.bottom + pad;
  });
}
function tileHtml(l){
  const d = domain(l.url);
  return '<div class="tile' + (sel.has(l.id) ? " sel" : "") + '" data-id="' + l.id + '" style="--h:' + linkHue(l) + '" role="button" tabindex="0"><div class="ic' + ((l.ico || l.pic || l.img || l.icon) ? " hasimg" : "") + '"><span class="ltr">' + esc(letter(l)) + '</span>' +
    (l.ico ? '<img class="fb" decoding="sync" src="' + esc(l.ico) + '" alt="" style="position:absolute;inset:0;width:100%;height:100%;object-fit:cover;border-radius:0">' : (l.pic || l.img) ? '<img class="fb" decoding="sync" src="' + esc(l.pic || l.img) + '" alt="" referrerpolicy="no-referrer" style="position:absolute;inset:0;width:100%;height:100%;object-fit:cover;border-radius:0">' : l.icon ? '<img class="fb" decoding="sync" src="' + esc(l.icon) + '" alt="" referrerpolicy="no-referrer" style="position:absolute;background:var(--surface);width:100%;height:100%;padding:11px">' : "") + '</div><span class="nm">' + esc(l.title || d) + '</span><button class="more" data-act="menu" aria-label="More">' + IC.dots + '</button></div>';
}

function dayLabel(t){ try { return new Date(t).toLocaleDateString(undefined, { day: "numeric", month: "short" }); } catch (e) { return ""; } }
function renderTrash(){
  const T = (db.trash || []).slice().sort((a, b) => b.at - a.at);
  let h = '<div class="head"><div><h1>Trash</h1><div class="sub">' + (T.length ? plural(T.length, "link") + ', the last 200 deleted links are kept' : "Nothing deleted") + '</div></div><div class="grow"></div>';
  if (T.length) h += '<button class="btn openall" data-tact="restoreAll">' + IC.refresh + 'Restore all</button><button class="btn openall danger" data-tact="emptyAll">' + IC.trash + 'Delete all</button>';
  h += '</div><div id="clipHost"></div>';
  if (!T.length) h += '<div class="empty">' + EMPTY_ART + '<h2>Trash is empty</h2><p>Links you delete wait here until you restore them or delete them for good.</p></div>';
  else h += '<div class="rows">' + T.map(x => { const l = x.l, d = domain(l.url); return '<div class="row" data-tid="' + esc(l.id) + '" style="--h:' + linkHue(l) + '"><div class="ric"><b>' + esc(letter(l)) + '</b>' + (l.icon ? '<img class="fb" decoding="sync" src="' + esc(l.icon) + '" alt="" referrerpolicy="no-referrer" style="position:absolute">' : "") + '</div><div class="rb"><div class="ttl">' + esc(l.title || d) + '</div><div class="meta"><span class="dm">' + esc(d) + '</span><span class="dot"></span><span class="dm">Deleted ' + esc(dayLabel(x.at)) + '</span></div></div><div class="rt"><button class="btn sm" data-tact="restore" data-tid="' + esc(l.id) + '">Restore</button><button class="btn sm danger" data-tact="del" data-tid="' + esc(l.id) + '">Delete</button></div></div>'; }).join("") + '</div>';
  $("content").innerHTML = h; lastPinSig = "";
  document.body.classList.remove("reordering");
}
async function trashAct(a, id){
  const T = db.trash || [];
  if (a === "restore") {
    const i = T.findIndex(x => x.l.id === id); if (i < 0) return;
    const l = T[i].l; setFolders(l, fids(l).filter(folderById));
    db.links.push(l); T.splice(i, 1); toast("Restored");
  } else if (a === "restoreAll") {
    T.forEach(x => { setFolders(x.l, fids(x.l).filter(folderById)); db.links.push(x.l); });
    toast("Restored " + plural(T.length, "link")); db.trash = [];
  } else if (a === "del") {
    if (!(await confirmBox("Delete this link for good?", "It can’t be restored after this.", "Delete", true))) return;
    db.trash = T.filter(x => x.l.id !== id);
  } else if (a === "emptyAll") {
    if (!(await confirmBox("Delete everything in the trash?", plural(T.length, "link") + " will be gone for good.", "Delete all", true))) return;
    db.trash = [];
  }
  persist(); render();
}

let lastPinSig = "";
function renderMain(){
  if (view.t === "vault") { renderVaultMain(); return; }
  if (view.t === "trash" && !query) { renderTrash(); return; }
  const list = visibleLinks();
  const total = db.links.filter(l => !isPrivLink(l)).length;
  const mode = db.settings.view;
  let h = '<div class="head"><div><h1>' + esc(viewTitle()) + '</h1><div class="sub">' + (query ? plural(list.length, "result") + ' for “' + esc(query) + '”' : plural(list.length, "link")) + '</div></div><div class="grow"></div>';
  if (query || view.t === "recent" || list.length < 2) reordering = false;
  if (list.length > 1 && !query && view.t !== "recent") h += '<button class="btn openall reorderbtn' + (reordering ? ' on' : '') + '" data-act="reorder">' + GRIP + '<span class="rlbl">' + (reordering ? 'Done' : 'Reorder') + '</span></button>';
  if (list.length) h += '<button class="btn openall" data-act="select"' + (reordering ? ' disabled' : '') + '>' + IC.select + 'Select</button>';
  if (view.t === "folder" && list.length) h += '<button class="btn openall" data-act="openAll"' + (reordering ? ' disabled' : '') + '>' + IC.tabs + 'Open all</button>';
  if (list.length > 1) { const rv = view.t === "recent", cur = rv ? (db.settings.recentSort || "recent") : db.settings.sort; h += '<select class="sortsel" id="sortSel" aria-label="Sort"' + (reordering ? ' disabled' : '') + '>' + Object.keys(SORTS).filter(k => !rv || k !== "mine").map(k => '<option value="' + k + '"' + (cur === k ? " selected" : "") + '>' + SORTS[k] + '</option>').join("") + '</select>'; }
  h += '<div class="seg" role="group" aria-label="Layout">' + [["cards", IC.cards, "Cards"], ["list", IC.list, "List"], ["grid", IC.grid, "Launcher"]].map(([k, ic, nm]) => '<button data-layout="' + k + '" class="' + (mode === k ? "on" : "") + '" aria-label="' + nm + '" title="' + nm + '">' + ic + '</button>').join("") + '</div></div>';
  h += '<div id="clipHost"></div>';
  if (!total) {
    h += '<div class="empty">' + EMPTY_ART + '<h2>Your library is empty</h2><p>Save links, sort them into folders and open them in the built-in browser or any browser on your device.</p><div class="acts"><button class="btn pri" data-act="add">' + IC.plus + 'Add a link</button><button class="btn" data-act="import">' + IC.upload + 'Import bookmarks</button></div></div>';
  } else if (!list.length) {
    h += '<div class="empty">' + EMPTY_ART + '<h2>' + (query ? "Nothing matches" : view.t === "dead" ? "No dead links" : view.t === "moved" ? "No moved links" : "Nothing here yet") + '</h2><p>' +
      (query ? "Try a different word, or search by tag, folder or domain." : view.t === "dead" ? "Run the link checker from the menu to look for links that no longer work." : view.t === "moved" ? "These are links that still work but now send you to a different address. Run the link checker to find them." : view.t === "later" ? "Add links to your reading list from the ⋯ menu on any link." : view.t === "pinned" ? "Pin a link from its ⋯ menu to keep it at the top." : "Links you add or move here will show up in this list.") + '</p></div>';
  } else {
    const canPin = !query && (view.t === "all" || view.t === "folder" || view.t === "inbox");
    const pinned = canPin ? list.filter(l => l.pin) : [];
    if (pinned.length || (reordering && canPin)) h += '<div class="sec-t">' + IC.pin + 'Pinned</div><div class="strip' + (db.settings.pinCards ? ' pcards' : '') + '" id="pinStrip">' + pinned.map(db.settings.pinCards ? cardHtml : tileHtml).join("") + '</div><div class="sec-t">' + IC.layers + (view.t === "all" ? "Everything" : "Everything else") + '</div>';
    const rest = (pinned.length || (reordering && canPin)) ? list.filter(l => !l.pin) : list;
    const part = rest.slice(0, shown);
    h += '<div id="items" class="' + (mode === "list" ? "rows" : mode === "grid" ? "grid-tiles" : "cards") + '">' + part.map(mode === "list" ? rowHtml : mode === "grid" ? tileHtml : cardHtml).join("") + '</div>';
    if (rest.length > shown) h += '<button class="btn more-btn" data-act="showMore">Show ' + Math.min(120, rest.length - shown) + ' more</button>';
  }
  const top = $("content").scrollTop;
  // the Pinned row is kept as it is when nothing in it changed, so its icons don't flash when the layout is switched
  const oldStrip = $("pinStrip"), pm = h.match(/<div class="strip[^"]*" id="pinStrip">[\s\S]*?<\/div><div class="sec-t">/);
  const pinSig = pm ? pm[0] + "|" + reordering : "";
  const keepStrip = oldStrip && pinSig && pinSig === lastPinSig ? oldStrip : null;
  $("content").innerHTML = h;
  if (keepStrip) { const ns = $("pinStrip"); if (ns) ns.replaceWith(keepStrip); }
  lastPinSig = pinSig;
  $("content").scrollTop = top;
  document.body.classList.toggle("reordering", reordering);
  if (reordering) document.querySelectorAll("#items > [data-id], #pinStrip > [data-id]").forEach(el => el.insertAdjacentHTML("afterbegin", '<span class="grip" aria-label="Drag to move">' + GRIP + '</span>'));
  renderClip();
}
function renderSel(){
  const bar = $("selbar");
  document.body.classList.toggle("selecting", selecting);
  document.querySelectorAll('[data-act="select"]').forEach(b => b.classList.toggle("on", selecting));
  if (!selecting) { bar.hidden = true; return; }
  bar.hidden = false;
  const vis = visibleLinks(), allSel = vis.length > 0 && vis.every(l => sel.has(l.id));
  const selL = db.links.filter(l => sel.has(l.id)), pinnedN = selL.filter(l => l.pin).length;
  const unpinMode = pinnedN * 2 > selL.length;   // mostly pinned: the button unpins, otherwise it pins
  const pinName = (unpinMode ? "Unpin" : "Pin") + (pinnedN > 0 && pinnedN < selL.length ? " " + (unpinMode ? pinnedN : selL.length - pinnedN) : "");
  const b = (act, ic, nm) => '<button class="icon-btn" data-sel="' + act + '" aria-label="' + nm + '" title="' + nm + '">' + ic + '<span>' + nm + '</span></button>';
  bar.innerHTML = '<button class="icon-btn" data-sel="cancel" aria-label="Cancel">' + IC.x + '</button><span class="cnt">' + sel.size + '<span class="w"> selected</span></span>' +
    b("all", IC.select, allSel ? "None" : "All") + b("open", IC.tabs, "Open") + b("move", IC.folder, "Move") + b("tag", IC.tag, "Tag") + b("pin", IC.pin, pinName) + b("del", IC.trash, "Delete");
}
function render(){
  const q = $("q"); if (q.value !== query) q.value = query;
  $("qClear").hidden = !query;
  $("q").placeholder = view.t === "vault" ? "Search passwords" : "Search links, tags and notes";
  document.body.classList.toggle("vaultview", view.t === "vault");
  renderSide(); renderMain(); renderSel();
}

// ---- selecting ----
function clearSel(){ sel.clear(); selecting = false; selManual = false; }
// Changes the marks in place so the icons are not rebuilt (rebuilding them made some flicker)
function syncSel(){
  document.querySelectorAll("#content .tile[data-id], #content .card[data-id], #content .row[data-id]").forEach(el => el.classList.toggle("sel", sel.has(el.dataset.id)));
  renderSel();
}
function startSel(id){ selecting = true; selManual = !id; if (id) sel.add(id); syncSel(); try { navigator.vibrate && navigator.vibrate(12); } catch (e) {} }
function toggleSel(id){ if (sel.has(id)) sel.delete(id); else sel.add(id); if (!sel.size && !selManual) selecting = false; syncSel(); }
function selected(){ return db.links.filter(l => sel.has(l.id)); }
async function selAction(a){
  const L = selected();
  if (a === "cancel") { clearSel(); render(); return; }
  if (a === "all") { const vis = visibleLinks(); if (vis.length && vis.every(l => sel.has(l.id))) vis.forEach(l => sel.delete(l.id)); else vis.forEach(l => sel.add(l.id)); syncSel(); return; }
  if (!L.length) return;
  if (a === "open") {
    await openMany(L);
    clearSel(); render();
  } else if (a === "move") {
    const ids = await pickFolders("Move " + plural(L.length, "link"), []);
    if (ids === undefined) return;
    withUndo("Moved " + plural(L.length, "link"), () => L.forEach(l => { setFolders(l, ids); })); clearSel(); render();
  } else if (a === "tag") {
    const t = await promptBox("Add a tag", "Tag for " + plural(L.length, "link"), "", "Add");
    if (t) { const tag = canonTag(t); L.forEach(l => { if (!hasTag(l, tag)) l.tags.push(tag); }); persist(); clearSel(); render(); toast("Tagged " + plural(L.length, "link")); }
  } else if (a === "pin") {
    const on = !(L.filter(l => l.pin).length * 2 > L.length);   // same rule as the button label
    const ch = L.filter(l => !!l.pin !== on); ch.forEach(l => { l.pin = on; }); persist(); clearSel(); render(); toast((on ? "Pinned " : "Unpinned ") + plural(ch.length, "link"));
  } else if (a === "del") {
    if (!(await confirmBox("Delete " + plural(L.length, "link") + "?", "They are removed from your library. You can undo right after.", "Delete", true))) return;
    withUndo("Deleted " + plural(L.length, "link"), () => { trashLinks(db.links.filter(l => sel.has(l.id))); db.links = db.links.filter(l => !sel.has(l.id)); }); clearSel(); render();
  }
}

// ---- opening ----
function chooseOpenHow(n){
  return new Promise(res => {
    menuSheet("Open " + plural(n, "link"), [
      { icon: IC.tabs, label: "In KlickDock, one tab each", fn: () => res("internal") },
      { icon: IC.ext, label: "In external browser", fn: () => res("external") }
    ]);
  });
}
async function openMany(L){
  if (!L.length) return;
  const m = db.settings.openMode;
  const how = m === "external" || m === "internal" ? m : await chooseOpenHow(L.length);
  if (!how) return;
  const cap = how === "external" ? 10 : 40, over = L.length > cap;
  if (how === "external" ? L.length > 3 : L.length > 12) {
    const ok = await confirmBox("Open " + (over ? "the first " + cap : "all " + L.length) + " links?", (how === "external" ? "Each one opens in your external browser." : "They open as tabs in the built-in browser.") + (over ? " The rest are left out. Open them in another go." : ""), "Open", false);
    if (!ok) return;
  }
  const part = L.slice(0, cap);
  if (NATIVE) nat(how === "external" ? "openExternalMany" : "openInternalMany", JSON.stringify(part.map(l => ({ url: l.url, title: l.title }))));
  else part.slice(0, 8).forEach(l => window.open(l.url, "_blank", "noopener"));
  part.forEach(markOpened); persist();
}
function markOpened(l){ l.opened = now(); l.n = (l.n || 0) + 1; if (l.later) l.read = true; }
function effectiveMode(l){ return l.openIn !== "default" ? l.openIn : db.settings.openMode; }
function openLink(l, how){
  how = how || effectiveMode(l);
  if (how === "ask") { openAsk(l); return; }
  markOpened(l); persist();
  if (how === "external") openExternal(l.url); else openInternal(l.url, l.title);
  setTimeout(render, 250);
}
function openAsk(l){
  menuSheet(l.title || domain(l.url), [
    { icon: IC.tabs, label: "Open in KlickDock", fn: () => openLink(l, "internal") },
    { icon: IC.ext, label: "Open in external browser", fn: () => openLink(l, "external") }
  ], l.url);
}
function linkMenu(l){
  menuSheet(l.title || domain(l.url), [
    { icon: IC.tabs, label: "Open in KlickDock", fn: () => openLink(l, "internal") },
    { icon: IC.ext, label: "Open in external browser", fn: () => openLink(l, "external") },
    "-",
    { icon: IC.edit, label: "Edit", fn: () => openEditor(l) },
    { icon: IC.pin, label: l.pin ? "Unpin" : "Pin", fn: () => { l.pin = !l.pin; persist(); render(); toast(l.pin ? "Pinned" : "Unpinned"); } },
    { icon: IC.later, label: l.later ? "Remove from reading list" : "Add to reading list", fn: () => { l.later = !l.later; if (l.later) l.read = false; persist(); render(); toast(l.later ? "Added to the reading list" : "Removed from the reading list"); } },
    l.later ? { icon: IC.check, label: l.read ? "Mark as unread" : "Mark as read", fn: () => { l.read = !l.read; persist(); render(); } } : null,
    { icon: IC.folder, label: "Folders", small: l.folder ? folderName(l.folder) + ((l.xf || []).length ? " +" + l.xf.length : "") : "", fn: async () => { const ids = await pickFolders("Folders", fids(l)); if (ids !== undefined) { setFolders(l, ids); persist(); render(); toast("Saved"); } } },
    "-",
    { icon: IC.copy, label: "Copy link", fn: () => copyText(l.url, "Link copied") },
    { icon: IC.share, label: "Share", fn: () => shareLink(l) },
    { icon: IC.refresh, label: "Check this link", fn: () => checkOne(l) },
    isMoved(l) ? { icon: IC.link, label: "Use the new address", fn: () => { l.url = l.st.to; l.st = null; persist(); render(); toast("Address updated"); } } : null,
    "-",
    { icon: IC.select, label: "Select", fn: () => startSel(l.id) },
    (!query && view.t !== "recent" && visibleLinks().length > 1) ? { icon: GRIP, label: "Reorder", fn: () => { if (!reordering) toggleReorder(); } } : null,
    { icon: IC.trash, label: "Delete", danger: true, fn: () => withUndo("Link deleted", () => { trashLinks([l]); db.links = db.links.filter(x => x.id !== l.id); }) }
  ], l.url);
}

function folderMenu(f){
  menuSheet(f.name, [
    { icon: IC.edit, label: "Rename", fn: () => folderAct(f, "ren") },
    { icon: IC.folderPlus, label: "New subfolder", fn: () => folderAct(f, "sub") },
    { icon: IC.moveto, label: "Move", fn: () => folderAct(f, "mov") },
    "-",
    { icon: IC.trash, label: "Delete", danger: true, fn: () => folderAct(f, "del") }
  ]);
}

// ---- the clipboard offer ----
let clipSeen = lsGet("kd.clipSeen", "");
function checkClipboard(){
  if (!NATIVE || !db.settings.clip || typeof Android.clipboard !== "function") return;
  let t = ""; try { t = String(Android.clipboard() || "").trim(); } catch (e) {}
  if (!/^https?:\/\/\S+$/i.test(t) || t === clipSeen) return;
  const u = cleanUrl(t); if (!u || findByUrl(u)) return;
  clipOffer = u; renderClip();
}
let clipOffer = "";
function renderClip(){
  const host = $("clipHost"); if (!host) return;
  if (!clipOffer || findByUrl(clipOffer)) { host.innerHTML = ""; return; }
  host.innerHTML = '<div class="banner">' + IC.clip + '<div class="bt"><b>' + esc(domain(clipOffer)) + '</b><span class="muted">Link on your clipboard. Save it?</span></div><button class="btn sm pri" data-act="clipSave">Save</button><button class="icon-btn" data-act="clipNo" aria-label="Dismiss" style="width:36px;height:36px">' + IC.x + '</button></div>';
}
function clipDismiss(){ clipSeen = clipOffer; lsSet("kd.clipSeen", clipSeen); clipOffer = ""; renderClip(); }

// ---- events ----
let pressT = 0, pressId = "", pressX = 0, pressY = 0, swallow = false;
function bindList(){
  const c = $("content");
  initReorder(); initFolderReorder();
  c.addEventListener("click", e => {
    if (swallow) { swallow = false; return; }
    const tb = e.target.closest("[data-tact]"); if (tb) { trashAct(tb.dataset.tact, tb.dataset.tid); return; }
    const act = e.target.closest("[data-act]");
    const item = e.target.closest("[data-id]");
    if (act && act.dataset.act !== "menu") { listAct(act.dataset.act); return; }
    const lay = e.target.closest("[data-layout]");
    if (lay) { db.settings.view = lay.dataset.layout; persist(); render(); return; }
    if (!item || reordering) return;
    if (!selecting && e.target.closest(".flags")) return;   // a tap on the badges, or the space between them, doesn't open the link
    if (item.classList.contains("tile") && e.target === item && !nearTileContent(e, item)) return;   // launcher tiles: only a little room around the icon and name counts
    const l = byId(item.dataset.id); if (!l) return;
    if (act && act.dataset.act === "menu") { linkMenu(l); return; }
    if (selecting) toggleSel(l.id); else openLink(l);
  });
  c.addEventListener("change", e => { if (e.target.id === "sortSel") { if (view.t === "recent") db.settings.recentSort = e.target.value; else db.settings.sort = e.target.value; persist(); render(); } });
  c.addEventListener("contextmenu", e => { if (reordering) { e.preventDefault(); return; } const item = e.target.closest("[data-id]"); if (item) { e.preventDefault(); if (lastPointer === "touch" || swallow) return; const l = byId(item.dataset.id); if (l) linkMenu(l); } });
  let lastPointer = "";
  c.addEventListener("pointerdown", e => {
    lastPointer = e.pointerType;
    if (reordering) return;
    const item = e.target.closest("[data-id]"); if (!item || e.target.closest("[data-act]") || e.button > 0) return;
    if (item.classList.contains("tile") && e.target === item && !nearTileContent(e, item)) return;
    pressId = item.dataset.id; pressX = e.clientX; pressY = e.clientY;
    clearTimeout(pressT);
    pressT = setTimeout(() => { if (pressId) { swallow = true; if (!selecting) startSel(pressId); else toggleSel(pressId); pressId = ""; } }, 480);
  });
  const cancel = () => { clearTimeout(pressT); pressId = ""; };
  c.addEventListener("pointermove", e => { if (pressId && (Math.abs(e.clientX - pressX) > 8 || Math.abs(e.clientY - pressY) > 8)) cancel(); });
  c.addEventListener("pointerup", () => { cancel(); setTimeout(() => { swallow = false; }, 60); });
  c.addEventListener("pointercancel", cancel);
  c.addEventListener("scroll", cancel, { passive: true });
  c.addEventListener("keydown", e => { if (e.key === "Enter" && e.target.classList.contains("tile")) { const l = byId(e.target.dataset.id); if (l) openLink(l); } });

  { let fT = 0, fId = "", fX = 0, fY = 0, fDone = false; const side = $("side");
    const fCancel = () => { clearTimeout(fT); fId = ""; };
    side.addEventListener("pointerdown", e => {
      const it = e.target.closest('[data-view="folder"]'); if (!it || e.button > 0 || folderReordering) return;
      fId = it.dataset.id; fX = e.clientX; fY = e.clientY; fDone = false; clearTimeout(fT);
      fT = setTimeout(() => { const f = folderById(fId); fId = ""; if (f) { fDone = true; folderMenu(f); } }, 480);
    });
    side.addEventListener("pointermove", e => { if (fId && (Math.abs(e.clientX - fX) > 8 || Math.abs(e.clientY - fY) > 8)) fCancel(); });
    side.addEventListener("pointerup", fCancel); side.addEventListener("pointercancel", fCancel); side.addEventListener("scroll", fCancel, { passive: true });
    side.addEventListener("contextmenu", e => { if (e.target.closest('[data-view="folder"]')) e.preventDefault(); });
    side.addEventListener("click", e => { if (fDone) { fDone = false; e.stopPropagation(); e.preventDefault(); } }, true);
  }
  $("side").addEventListener("click", e => {
    const pl = e.target.closest('[data-act="lockPrivate"]');
    if (pl) { lockPriv(); closeDrawer && closeDrawer(); return; }
    const po = e.target.closest('[data-act="openPrivate"]');
    if (po) { openPrivate(); return; }
    const v = e.target.closest("[data-view]");
    if (v && folderReordering) return;
    if (v) { query = ""; setView(v.dataset.view, v.dataset.id); return; }
    const a = e.target.closest("[data-act]"); if (a) listAct(a.dataset.act);
  });
  $("selbar").addEventListener("click", e => { const b = e.target.closest("[data-sel]"); if (b) selAction(b.dataset.sel); });
  $("q").addEventListener("input", e => { query = e.target.value; shown = 120; $("qClear").hidden = !query; renderSide(); renderMain(); });
  $("qClear").addEventListener("click", () => { query = ""; $("q").value = ""; render(); });
  $("fab").addEventListener("click", () => openEditor(null));
  $("menuBtn").addEventListener("click", openDrawer);
  $("scrim").addEventListener("click", closeDrawer);
  $("toolsBtn").addEventListener("click", toolsMenu);
}
function applyOrder(ids){
  const set = new Set(ids), slots = [], byId = new Map(db.links.map(l => [l.id, l]));
  db.links.forEach((l, i) => { if (set.has(l.id)) slots.push(i); });
  slots.forEach((slot, k) => { db.links[slot] = byId.get(ids[k]); });
}
function toggleReorder(){
  if (!reordering) {
    clearSel();
    if (db.settings.sort !== "mine") { applyOrder(visibleLinks().map(l => l.id)); db.settings.sort = "mine"; persist(); }
    reordering = true;
  } else reordering = false;
  render();
}
function toggleFolderReorder(){
  if (!folderReordering && !db.settings.folderMine) { db.folders = folderTree().map(x => x.f); db.settings.folderMine = true; persist(); }
  folderReordering = !folderReordering;
  renderSide();
}
function applyFolderOrder(parent, ids){
  const set = new Set(ids), slots = [], byId = new Map(db.folders.map(f => [f.id, f]));
  db.folders.forEach((f, i) => { if (set.has(f.id)) slots.push(i); });
  slots.forEach((slot, k) => { db.folders[slot] = byId.get(ids[k]); });
}
function initFolderReorder(){
  const side = $("side");
  side.addEventListener("pointerdown", e => {
    const grip = e.target.closest(".fgrip"); if (!grip || !folderReordering) return;
    const el = grip.parentElement, box = side; e.preventDefault();
    const depthOf = n => +n.dataset.depth, par = el.dataset.par, dep = depthOf(el);
    const items = () => [...box.querySelectorAll('[data-view="folder"]')];
    const blockEnd = n => { let last = n, k = n.nextElementSibling; while (k && k.dataset && k.dataset.view === "folder" && depthOf(k) > depthOf(n)) { last = k; k = k.nextElementSibling; } return last; };
    // the folder's own subfolders stay with it, tucked away while it is carried
    const carried = []; { let k = el.nextElementSibling; while (k && k.dataset && k.dataset.view === "folder" && depthOf(k) > dep) { carried.push(k); k = k.nextElementSibling; } }
    const carryBlock = [el, ...carried];
    const r0 = el.getBoundingClientRect(), grab = { x: e.clientX - r0.left, y: e.clientY - r0.top };
    let x = e.clientX, y = e.clientY, raf = 0, lock = 0, into = null, dwellEl = null, dwellSince = 0, denyEl = null;
    let bar = null;
    if (par && el.dataset.id !== PRIV) { bar = document.createElement("div"); bar.className = "fdrop"; bar.textContent = "Drop here for top level"; document.body.appendChild(bar); const sr = box.getBoundingClientRect(); bar.style.left = (sr.left + 8) + "px"; bar.style.width = (sr.width - 16) + "px"; }
    carried.forEach(k => { k.style.display = "none"; });
    el.classList.add("dragging"); el.style.transition = "none"; el.style.pointerEvents = "none";
    const place = () => {
      el.style.transform = "none";
      const r = el.getBoundingClientRect();
      el.style.transform = "translate(" + (x - grab.x - r.left) + "px," + (y - grab.y - r.top) + "px) scale(1.03)";
    };
    const reorder = target => {
      const kids = items().filter(k => k !== el && !carried.includes(k));
      const first = new Map(kids.map(k => [k, k.getBoundingClientRect()]));
      const before = el.compareDocumentPosition(target) & Node.DOCUMENT_POSITION_FOLLOWING;
      if (before) blockEnd(target).after(el); else target.before(el);
      kids.forEach(k => { k.style.transition = "none"; k.style.transform = "none"; });
      const last = new Map(kids.map(k => [k, k.getBoundingClientRect()]));
      kids.forEach(k => { const a = first.get(k), b = last.get(k), dy = a.top - b.top; if (Math.abs(dy) > 1) k.style.transform = "translateY(" + dy + "px)"; });
      void box.offsetWidth;
      kids.forEach(k => { if (k.style.transform !== "none") { k.style.transition = "transform .18s ease"; k.style.transform = "none"; } });
      setTimeout(() => kids.forEach(k => { k.style.transition = ""; k.style.transform = ""; }), 220);
      lock = performance.now() + 140;
    };
    let lastT = 0;
    const step = () => {
      raf = 0;
      const r = box.getBoundingClientRect(), Z = 80, edge = y < r.top + Z || y > r.bottom - Z;
      box.style.scrollBehavior = "auto";
      const nowT = performance.now(), dt = Math.min(48, nowT - (lastT || nowT - 16.7)); lastT = nowT;
      if (y < r.top + Z) box.scrollTop -= (4 + 12 * Math.min(1, (r.top + Z - y) / Z)) * dt / 16.7;
      else if (y > r.bottom - Z) box.scrollTop += (4 + 12 * Math.min(1, (y - (r.bottom - Z)) / Z)) * dt / 16.7;
      if (!edge) lastT = 0;
      place();
      if (performance.now() >= lock) {
        const under = document.elementFromPoint(x, y), t = under && under.closest('[data-view="folder"]'), hd = under && under.closest(".fdrop");
        // Holding the finger over the middle of another folder for a moment puts this one inside it. A sibling only swaps places once the finger
        // has gone past its middle, so the swap doesn't jump out from under the finger before it can be held there. A bar at the bottom of the list (shown for nested folders) makes it top level.
        let want = null, swapT = null;
        const sib = t && t !== el && !carried.includes(t) && t.dataset.par === par && depthOf(t) === dep;
        if (t && t !== el && !carried.includes(t) && t.dataset.id !== PRIV && t.dataset.id !== par && el.dataset.id !== PRIV) {
          const tr = t.getBoundingClientRect(), fr = (y - tr.top) / tr.height, mid = fr > 0.25 && fr < 0.75;
          if (!sib) want = t;
          else if (mid) {
            if (dwellEl !== t) { dwellEl = t; dwellSince = performance.now(); setTimeout(() => { if (!raf) raf = requestAnimationFrame(step); }, 300); }
            if (performance.now() - dwellSince >= 280) want = t;
          } else { dwellEl = null; const down = el.compareDocumentPosition(t) & Node.DOCUMENT_POSITION_FOLLOWING; if (down ? fr >= 0.75 : fr <= 0.25) swapT = t; }
        } else if (!t && hd && par && el.dataset.id !== PRIV) want = hd;
        else if (sib) { const tr = t.getBoundingClientRect(), fr = (y - tr.top) / tr.height, down = el.compareDocumentPosition(t) & Node.DOCUMENT_POSITION_FOLLOWING; if (down ? fr >= 0.75 : fr <= 0.25) swapT = t; }
        if (!t || !sib) dwellEl = null;
        // the Private folder can't hold folders: say so while the finger is over its middle
        let deny = null;
        const pv = under && under.closest('[data-act="openPrivate"], [data-id="' + PRIV + '"]');
        if (pv && el.dataset.id !== PRIV) { const tr = pv.getBoundingClientRect(), fr = (y - tr.top) / tr.height; if (fr > 0.25 && fr < 0.75) deny = pv; }
        if (deny !== denyEl) { if (denyEl) denyEl.classList.remove("nodrop"); denyEl = deny; if (denyEl) denyEl.classList.add("nodrop"); }
        if (want !== into) { if (into) into.classList.remove("dropin"); into = want; if (into) into.classList.add("dropin"); el.style.opacity = into ? "0.5" : ""; }
        if (!into && swapT) { reorder(swapT); place(); }
      }
      if (edge) raf = requestAnimationFrame(step);
    };
    const move = ev => { x = ev.clientX; y = ev.clientY; if (!raf) raf = requestAnimationFrame(step); };
    const done = () => {
      window.removeEventListener("pointermove", move); window.removeEventListener("pointerup", done); window.removeEventListener("pointercancel", done);
      cancelAnimationFrame(raf); box.style.scrollBehavior = "";
      el.style.transition = "transform .16s ease"; el.style.transform = "none";
      if (into) {
        const f = db.folders.find(q => q.id === el.dataset.id);
        if (f) { f.parent = into.classList.contains("fdrop") ? null : into.dataset.id; persist(); }
        into.classList.remove("dropin"); if (bar) bar.remove();
        setTimeout(() => renderSide(), 170);
        return;
      }
      const ids = items().filter(k => k.dataset.par === par && depthOf(k) === dep).map(k => k.dataset.id);
      if (bar) bar.remove();
      if (denyEl) {
        // refused: nothing changes, the folder goes back to where it was picked up
        const d = denyEl; d.classList.remove("nodrop");
        toast("Folders can\u2019t go inside the Private folder", { at: d });
        renderSide();
        return;
      }
      applyFolderOrder(par, ids.filter(i => i !== PRIV)); persist();
      setTimeout(() => renderSide(), 170);
    };
    window.addEventListener("pointermove", move); window.addEventListener("pointerup", done); window.addEventListener("pointercancel", done);
    place();
  });
}
function initReorder(){
  const c = $("content");
  c.addEventListener("pointerdown", e => {
    const grip = e.target.closest(".grip"); if (!grip || !reordering) return;
    let el = grip.parentElement, box = el.parentElement; if (!box) return;
    const l0 = byId(el.dataset.id); if (!l0) return;
    e.preventDefault();
    const strip = $("pinStrip"), items = $("items"), cross = !!(strip && items);
    const startPin = box === strip;
    // the finger is tied to the list area, because the item underneath gets swapped when it changes section
    try { c.setPointerCapture(e.pointerId); } catch (x) {}
    let x = e.clientX, y = e.clientY, raf = 0, lock = 0;
    // What follows the finger: list rows keep a small pill, icon tiles a full-size copy, cards a mini copy of the card.
    // The item itself stays in the list as an empty slot in the shape of the section it is over, so nothing has to change shape under the finger.
    const pill = el.classList.contains("row");
    const r0 = el.getBoundingClientRect(), cw = r0.width, chh = r0.height, S = el.classList.contains("tile") ? 1 : Math.min(0.62, 200 / cw);
    const chip = document.createElement("div");
    if (pill) {
      chip.className = "dragchip pill"; chip.style.setProperty("--h", linkHue(l0));
      chip.innerHTML = '<span class="dc-ic">' + esc(letter(l0)) + '</span><span class="dc-t">' + esc(l0.title || domain(l0.url)) + '</span>';
    } else {
      chip.className = "dragchip"; chip.style.width = cw + "px"; chip.style.height = chh + "px";
      const cl = el.cloneNode(true);
      cl.removeAttribute("id"); cl.classList.remove("slot", "slotin", "land", "sel");
      cl.querySelectorAll("[id]").forEach(n => n.removeAttribute("id"));
      cl.querySelectorAll(".grip").forEach(n => n.remove());
      cl.style.cssText = "margin:0;width:100%;height:100%;transform:none;transition:none;animation:none;visibility:visible;opacity:1";
      chip.appendChild(cl);
    }
    document.body.appendChild(chip);
    el.classList.add("slot");
    // Folders to drop on. With the sidebar showing (tablet, PC) its folders take the card. On a narrow screen the sidebar is tucked away, so a tray of folders slides up from the bottom.
    let dropEl = null, tray = null;
    if ($("side").getBoundingClientRect().right < 8 && db.folders.some(f => f.id !== PRIV)) {
      const cur = new Set(fids(l0)), mk = (view, id, ic, nm) => (view === "folder" ? cur.has(id) : !cur.size) ? "" : '<button class="ftray-i" data-view="' + view + '" data-id="' + esc(id) + '">' + ic + '<span class="nm">' + esc(nm) + '</span></button>';
      tray = document.createElement("div"); tray.className = "ftray";
      tray.innerHTML = '<div class="ftray-t">Drop on a folder</div><div class="ftray-s">' + mk("inbox", "", IC.inbox, "No folder") + folderTree().filter(x => x.f.id !== PRIV).map(x => mk("folder", x.f.id, IC.folder, x.f.name)).join("") + '</div>';
      document.body.appendChild(tray);
    }
    const place = () => { if (pill) { chip.style.transform = "translate(" + (x - 26) + "px," + (y - 22) + "px)"; return; } chip.style.transform = "translate(" + (x - cw * S / 2) + "px," + (y - chh * S / 2) + "px) scale(" + S + ")"; };
    // everything else slides to its new place
    const flip = (mutate) => {
      const kids = [...(strip ? strip.children : []), ...(items ? items.children : [])].filter(k => k !== el && k.dataset && k.dataset.id);
      if (!strip) kids.push(...[...box.children].filter(k => k !== el && k.dataset && k.dataset.id && !kids.includes(k)));
      const first = new Map(kids.map(k => [k, k.getBoundingClientRect()]));
      mutate();
      kids.forEach(k => { k.style.transition = "none"; k.style.transform = "none"; });
      const last = new Map(kids.map(k => [k, k.getBoundingClientRect()]));
      kids.forEach(k => {
        const a = first.get(k), b = last.get(k), dx = a.left - b.left, dy = a.top - b.top;
        if (Math.abs(dx) > 1 || Math.abs(dy) > 1) k.style.transform = "translate(" + dx + "px," + dy + "px)";
      });
      void c.offsetWidth;
      kids.forEach(k => { if (k.style.transform !== "none") { k.style.transition = "transform .24s cubic-bezier(.3,.7,.2,1)"; k.style.transform = "none"; } });
      setTimeout(() => kids.forEach(k => { k.style.transition = ""; k.style.transform = ""; }), 280);
      lock = performance.now() + 200;
    };
    const reorder = target => flip(() => {
      const all = [...box.children];
      if (all.indexOf(el) < all.indexOf(target)) target.after(el); else target.before(el);
    });
    // over the other section: the slot is replaced by one in that section's shape
    const moveTo = (cont, target) => {
      const toStrip = cont === strip, mode = db.settings.view;
      const tmp = document.createElement("div");
      tmp.innerHTML = toStrip ? (db.settings.pinCards ? cardHtml : tileHtml)(l0) : (mode === "list" ? rowHtml : mode === "grid" ? tileHtml : cardHtml)(l0);
      const ne = tmp.firstElementChild; if (!ne) return;
      ne.insertAdjacentHTML("afterbegin", '<span class="grip" aria-label="Drag to move">' + GRIP + '</span>');
      ne.classList.add("slot", "slotin");
      flip(() => {
        if (target) {
          const tr = target.getBoundingClientRect(), before = y < tr.top + tr.height * 0.35 || (y < tr.bottom - tr.height * 0.35 && x < tr.left + tr.width / 2);
          if (before) target.before(ne); else target.after(ne);
        } else cont.appendChild(ne);
        el.remove(); el = ne; box = cont;
      });
      setTimeout(() => ne.classList.remove("slotin"), 300);
    };
    let lastT = 0;
    const step = () => {
      raf = 0;
      const r = c.getBoundingClientRect(), Z = 90, overTray = tray && y > tray.getBoundingClientRect().top, edge = !overTray && (y < r.top + Z || y > r.bottom - Z);
      c.style.scrollBehavior = "auto";   // the page has smooth scrolling, which made every small step of this crawl
      // the closer the finger is to the edge, the faster the page scrolls (gentle at the edge of the zone, about the old speed at the very edge)
      const nowT = performance.now(), dt = Math.min(48, nowT - (lastT || nowT - 16.7)); lastT = nowT;
      if (y < r.top + Z) c.scrollTop -= (4 + 14 * Math.min(1, (r.top + Z - y) / Z)) * dt / 16.7;
      else if (y > r.bottom - Z) c.scrollTop += (4 + 14 * Math.min(1, (y - (r.bottom - Z)) / Z)) * dt / 16.7;
      if (!edge) lastT = 0;
      place();
      if (performance.now() >= lock) {
        chip.style.visibility = "hidden";
        const under = document.elementFromPoint(x, y);
        chip.style.visibility = "";
        const t = under && under.closest("[data-id]"), cont = cross && under && under.closest("#pinStrip, #items");
        // over a folder (sidebar or tray): the card waits to be dropped in it, and the list stays as it is
        let want = under && under.closest('#side [data-view="folder"], #side [data-view="inbox"], .ftray-i');
        if (want && (want.dataset.id === PRIV || (want.dataset.view === "folder" ? fids(l0).includes(want.dataset.id) : !l0.folder))) want = null;
        if (want !== dropEl) { if (dropEl) dropEl.classList.remove("dropin"); dropEl = want; if (dropEl) dropEl.classList.add("dropin"); chip.classList.toggle("tofolder", !!dropEl); }
        if (dropEl) {}
        else if (cont && cont !== box) moveTo(cont, t && t.parentElement === cont ? t : null);
        else if (t && t !== el && t.parentElement === box) reorder(t);
      }
      if (performance.now() < lock && !raf) raf = requestAnimationFrame(step);   // a finger held still right after a swap is looked at again once the swap has settled
      if (tray && overTray) {
        const sc = tray.querySelector(".ftray-s"), sr = sc.getBoundingClientRect();
        if (x < sr.left + 50) { sc.scrollLeft -= 9; raf = requestAnimationFrame(step); } else if (x > sr.right - 50) { sc.scrollLeft += 9; raf = requestAnimationFrame(step); }
      }
      if (edge) raf = requestAnimationFrame(step);
    };
    const move = ev => { x = ev.clientX; y = ev.clientY; if (!raf) raf = requestAnimationFrame(step); };
    const done = () => {
      window.removeEventListener("pointermove", move); window.removeEventListener("pointerup", done); window.removeEventListener("pointercancel", done);
      cancelAnimationFrame(raf); c.style.scrollBehavior = "";
      try { c.releasePointerCapture(e.pointerId); } catch (x) {}
      const idsOf = b => b ? [...b.children].filter(k => k.dataset && k.dataset.id).map(k => k.dataset.id) : [];
      // dropped on a folder: the link is only being filed, so it keeps the pin it had even if the finger crossed the other section on the way
      if (dropEl) {}
      else if (cross) {
        const nowPin = box === strip;
        l0.pin = nowPin;
        applyOrder(idsOf(strip)); applyOrder(idsOf(items));
      } else applyOrder(idsOf(box));
      persist();
      if (tray) { tray.remove(); }
      if (dropEl) {
        // dropped on a folder: the card shrinks into it and the link is filed there
        const d = dropEl, fid = d.dataset.view === "inbox" ? null : d.dataset.id, dr = d.getBoundingClientRect();
        d.classList.remove("dropin");
        chip.style.transition = "transform .2s cubic-bezier(.3,.7,.2,1), opacity .2s ease";
        chip.style.opacity = "0";
        chip.style.transform = "translate(" + (dr.left + dr.width / 2 - 20) + "px," + (dr.top + dr.height / 2 - 20) + "px) scale(.12)";
        setTimeout(() => chip.remove(), 230);
        el.classList.remove("slot");
        // a link that is in no folder yet is simply filed. One that is already in folders asks whether to move it or add the folder.
        if (!fid || !l0.folder) withUndo(fid ? "Moved to " + folderName(fid) : "Moved to No folder", () => { setFolders(l0, [fid]); });
        else dropChoice(l0, fid);
        return;
      }
      // the chip drops into the slot and the real item shows up in it
      const r = el.getBoundingClientRect();
      chip.style.transition = "transform .2s cubic-bezier(.3,.7,.2,1), opacity .2s ease";
      if (pill) chip.style.transform = "translate(" + (r.left + r.width / 2 - 70) + "px," + (r.top + r.height / 2 - 22) + "px) scale(.7)"; else chip.style.transform = "translate(" + (r.left + r.width / 2 - cw * S * 0.7 / 2) + "px," + (r.top + r.height / 2 - chh * S * 0.7 / 2) + "px) scale(" + (S * 0.7) + ")"; chip.style.opacity = "0";
      el.classList.remove("slot"); el.classList.add("land");
      setTimeout(() => chip.remove(), 230);
      setTimeout(() => { el.classList.remove("land"); if (startPin !== (box === strip)) render(); }, 480);
    };
    window.addEventListener("pointermove", move); window.addEventListener("pointerup", done); window.addEventListener("pointercancel", done);
    place();
  });
}
function listAct(a){
  if (a === "add") openEditor(null);
  else if (a === "import") importDialog();
  else if (a === "newFolder") newFolderFlow();
  else if (a === "reorder") toggleReorder();
  else if (a === "reorderFolders") toggleFolderReorder();
  else if (a === "select") { if (selecting) { clearSel(); render(); } else { startSel(""); } }
  else if (a === "openAll") { openMany(visibleLinks()); setTimeout(render, 250); }
  else if (a === "showMore") { shown += 120; renderMain(); }
  else if (a === "clipSave") quickSave(clipOffer);
  else if (a === "clipNo") clipDismiss();
}
function openDrawer(){ document.body.classList.add("drawer"); $("scrim").hidden = false; }
function closeDrawer(){ document.body.classList.remove("drawer"); $("scrim").hidden = true; }

// ---- card labels: when they do not fit beside the menu button, the last ones fold into a +N chip ----
function fitFlags(){
  document.querySelectorAll("#content .card .flags").forEach(box => {
    box.querySelectorAll(".flagx").forEach(x => x.remove());
    box.closest(".card").querySelectorAll(".flagpop").forEach(x => x.remove());
    const fl = [...box.querySelectorAll(".flag")];
    fl.forEach(f => f.classList.remove("fit-hide"));
    const card = box.closest(".card"), more = card.querySelector(".more");
    const room = card.clientWidth - box.offsetLeft - (more ? more.offsetWidth + 16 : 10);
    const width = () => fl.filter(f => !f.classList.contains("fit-hide")).reduce((s, f, i) => s + f.offsetWidth + (i ? 6 : 0), 0);
    if (fl.length < 2 || width() <= room) return;
    const chip = document.createElement("span");
    chip.className = "flag flagx"; chip.setAttribute("role", "button");
    box.appendChild(chip);
    let hid = [];
    while (fl.length - hid.length > 1) {
      const f = fl[fl.length - 1 - hid.length];
      f.classList.add("fit-hide"); hid.push(f);
      chip.textContent = "+" + hid.length;
      if (width() + 6 + chip.offsetWidth <= room) break;
    }
    chip.dataset.names = hid.reverse().map(f => (f.textContent.trim() || f.getAttribute("title") || "").replace(/^In the reading list$/, "Read")).join(", ");
  });
}
// ---- card tags: one row only, the ones that do not fit fold into a +N chip that shows them in a small popup ----
function fitTags(){
  document.querySelectorAll("#content .card .tags").forEach(box => {
    box.querySelectorAll(".tgx").forEach(x => x.remove());
    const tg = [...box.querySelectorAll(".tg")];
    tg.forEach(t => t.classList.remove("fit-hide"));
    const room = box.clientWidth;
    const width = () => tg.filter(t => !t.classList.contains("fit-hide")).reduce((n, t, i) => n + t.offsetWidth + (i ? 5 : 0), 0);
    if (tg.length < 2 || width() <= room) return;
    const chip = document.createElement("span");
    chip.className = "tg tgx"; chip.setAttribute("role", "button");
    box.appendChild(chip);
    let hid = [];
    while (tg.length - hid.length > 1) {
      const t = tg[tg.length - 1 - hid.length];
      t.classList.add("fit-hide"); hid.push(t);
      chip.textContent = "+" + hid.length;
      if (width() + 5 + chip.offsetWidth <= room) break;
    }
  });
}
// tapping the note badge shows the whole note in a small popup
let notePopCard = null;
document.addEventListener("click", e => {
  const x = e.target.closest && e.target.closest(".noteflag"), had = document.querySelector(".notepop");
  if (had) had.remove();
  const prev = notePopCard; notePopCard = null;
  if (!x) return;
  e.stopPropagation(); e.preventDefault();
  const card = x.closest(".card");
  if (!card || prev === card) return;
  const l = db.links.find(k => k.id === card.dataset.id);
  if (!l || !l.note) return;
  const pop = document.createElement("div");
  pop.className = "notepop"; pop.textContent = l.note;
  document.body.appendChild(pop);
  const r = x.getBoundingClientRect();
  let top = r.bottom + 6; if (top + pop.offsetHeight > window.innerHeight - 8) top = Math.max(8, r.top - pop.offsetHeight - 6);
  const left = Math.max(8, Math.min(r.left, window.innerWidth - pop.offsetWidth - 8));
  pop.style.top = top + "px"; pop.style.left = left + "px";
  notePopCard = card; fitObs.takeRecords();
}, true);
document.addEventListener("scroll", () => { const p = document.querySelector(".notepop"); if (p) { p.remove(); notePopCard = null; } }, true);
let tagPopCard = null;
document.addEventListener("click", e => {
  const x = e.target.closest && e.target.closest(".tgx"), had = document.querySelector(".tagpop");
  if (had) had.remove();
  const prev = tagPopCard; tagPopCard = null;
  if (!x) return;
  e.stopPropagation(); e.preventDefault();
  const box = x.parentElement, card = box.closest(".card");
  if (prev === card) return;
  const pop = document.createElement("div");
  pop.className = "tagpop";
  box.querySelectorAll(".tg.fit-hide").forEach(t => { const c = t.cloneNode(true); c.classList.remove("fit-hide"); pop.appendChild(c); });
  document.body.appendChild(pop);   // on the page itself, so the card's edge can't clip it
  const r = x.getBoundingClientRect();
  let top = r.bottom + 6; if (top + pop.offsetHeight > window.innerHeight - 8) top = Math.max(8, r.top - pop.offsetHeight - 6);
  const left = Math.max(8, Math.min(r.left, window.innerWidth - pop.offsetWidth - 8));
  pop.style.top = top + "px"; pop.style.left = left + "px";
  tagPopCard = card; fitObs.takeRecords();
}, true);
document.addEventListener("scroll", () => { const p = document.querySelector(".tagpop"); if (p) { p.remove(); tagPopCard = null; } }, true);
let fitQueued = false;
const fitObs = new MutationObserver(queueFit);
// when the header can't hold everything on one line, the sort box goes on a line of its own and the rest stays together. If the title is then squeezed, Select and Open all show as icons.
function fitHead(){
  const hd = document.querySelector("#content .head:not(.vhd)"); if (!hd) return;
  const seg = hd.querySelector(".seg"), t = hd.firstElementChild; if (!seg || !t) return;
  hd.classList.remove("two", "compact", "selabel", "rlabel", "solo", "nosort");
  if (seg.offsetTop >= t.offsetTop + t.offsetHeight) {
    hd.classList.add("two");
    // only Select besides the switch: keep it on the title line
    hd.classList.toggle("nosort", !hd.querySelector(".sortsel"));
    hd.classList.toggle("solo", !hd.querySelector(".sortsel, .reorderbtn, [data-act=openAll]"));
    // show the Select and Reorder labels when the sort box still has room beside the buttons
    const sel = hd.querySelector('[data-act="select"]'), srt = hd.querySelector(".sortsel");
    const roomy = () => !srt || (srt.offsetTop <= sel.offsetTop + 4 && srt.getBoundingClientRect().width >= 150);
    if (sel) {
      hd.classList.add("selabel");
      if (!roomy()) hd.classList.remove("selabel");
      else { hd.classList.add("rlabel"); if (!roomy()) hd.classList.remove("rlabel"); }
    }
  }
}
function queueFit(){ if (fitQueued) return; fitQueued = true; requestAnimationFrame(() => { fitQueued = false; try { fitHead(); fitFlags(); fitTags(); if (window.vFitChips) vFitChips(); } catch (e) {} fitObs.takeRecords(); }); }
fitObs.observe($("content") || document.body, { childList: true, subtree: true });
window.addEventListener("resize", queueFit);
document.addEventListener("click", e => {
  const x = e.target.closest && e.target.closest(".flagx"), had = document.querySelector(".flagpop");
  const hadCard = had && had.parentElement;
  if (had) had.remove();
  if (!x) return;
  e.stopPropagation(); e.preventDefault();
  const box = x.parentElement, card = box.closest(".card");
  if (hadCard === card) return;
  const pop = document.createElement("div");
  pop.className = "flagpop"; pop.style.left = (box.offsetLeft + x.offsetLeft) + "px"; pop.style.top = (box.offsetTop + x.offsetTop + x.offsetHeight + 3) + "px";
  box.querySelectorAll(".flag.fit-hide").forEach(f => { const c = f.cloneNode(true); c.classList.remove("fit-hide"); if (!c.textContent.trim() && c.title) c.appendChild(document.createTextNode(c.title === "In the reading list" ? "Read" : c.title === "Has a note" ? "Note" : c.title)); pop.appendChild(c); });
  card.appendChild(pop); const over = pop.offsetLeft + pop.offsetWidth - (card.clientWidth - 8); if (over > 0) pop.style.left = Math.max(8, pop.offsetLeft - over) + "px"; fitObs.takeRecords();
}, true);

// ---- a link in several folders: the +n button lists the other folders ----
document.addEventListener("click", e => {
  const had = document.querySelector(".fxpop"), x = e.target.closest && e.target.closest(".foldx");
  if (had) had.remove();
  if (!x) return;
  e.stopPropagation(); e.preventDefault();
  if (had && had.dataset.for === x.dataset.fx) return;
  const l = byId(x.dataset.fx); if (!l) return;
  const pop = document.createElement("div");
  pop.className = "fxpop"; pop.dataset.for = l.id;
  pop.innerHTML = '<div class="fxp-t">Also in</div>' + (l.xf || []).filter(folderById).map(id => '<button type="button" data-f="' + esc(id) + '">' + IC.folder + '<span class="nm">' + esc(folderPath(id)) + '</span></button>').join("");
  document.body.appendChild(pop);
  const r = x.getBoundingClientRect(), pw = pop.offsetWidth, ph = pop.offsetHeight;
  pop.style.left = Math.max(8, Math.min(innerWidth - pw - 8, r.left + r.width / 2 - pw / 2)) + "px";
  pop.style.top = (r.bottom + 6 + ph > innerHeight - 8 ? Math.max(8, r.top - ph - 6) : r.bottom + 6) + "px";
  pop.addEventListener("click", ev => { const b = ev.target.closest("button[data-f]"); if (!b) return; ev.stopPropagation(); pop.remove(); setView("folder", b.dataset.f); });
}, true);
// dropping a card on a folder while the link is already in other folders
function dropChoice(l, fid){
  const name = folderName(fid);
  modal({ title: "“" + (l.title || domain(l.url)) + "”", body: '<div class="muted">Put it in <b>' + esc(name) + '</b>.<br>Move takes it out of its other folders.<br>Add keeps it in them too.</div>',
    actions: [{ label: "Cancel" },
      { label: "Add to " + name.slice(0, 24), fn: () => { withUndo("Added to " + name, () => { setFolders(l, fids(l).concat(fid)); }); } },
      { label: "Move here", cls: "pri", fn: () => { withUndo("Moved to " + name, () => { setFolders(l, [fid]); }); } }] });
}
