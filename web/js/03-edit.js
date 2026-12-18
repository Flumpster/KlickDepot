"use strict";
// ---- adding and editing links, folders ----
function newLink(url, extra){
  return fixLink(Object.assign({ id: uid(), url, added: now(), hue: randomHue() }, extra || {}));
}
// Fills in the title, description, preview picture and icon from the page itself (the app does this, the page can't).
async function enrich(l, force){
  if (!NATIVE) return;
  if (!force && l.title && l.icon && l.img) return;
  const r = await ask("fetchMeta", [l.url], null, 30000);
  if (!r || r.err || !byId(l.id)) return;
  if (r.title && (force || !l.title)) l.title = String(r.title).slice(0, 300);
  if (r.desc && (force || !l.desc)) l.desc = String(r.desc).slice(0, 600);
  if (r.img && (force || !l.img)) l.img = String(r.img);
  if (r.icon && (force || !l.icon)) l.icon = String(r.icon);
  persist(); render();
}
function quickSave(url, title, folder, later){
  const u = cleanUrl(url); if (!u) { toast("That isn’t a web address"); return null; }
  const ex = findByUrl(u);
  if (ex) { toast("Already in your library"); clipOffer = ""; renderClip(); return ex; }
  const l = newLink(u, { title: title || "", folder: folder || null, later: !!later });
  db.links.unshift(l); persist();
  clipOffer = ""; if (view.t === "tag" || view.t === "folder") { /* stay where we are */ }
  render();
  toast((later ? "Added to the reading list: " : "Saved ") + domain(u), { action: "Edit", fn: () => openEditor(l) });
  enrich(l);
  return l;
}
// Called by the built-in browser's "Save to KlickDock" button.
window.KD = {
  editLink(id){ const l = byId(id); if (l) openEditor(l); },
  unpinLink(id){ const l = byId(id); if (l) { l.pin = false; persist(); render(); } },
  deleteLink(id){ const l = byId(id); if (l) { trashLinks([l]); db.links = db.links.filter(x => x.id !== id); persist(); render(); } },
  saveFromBrowser(url, title, later){
    const had = findByUrl(url);
    if (had) { if (later && !had.later) { had.later = true; had.read = false; persist(); render(); return "later:" + had.id; } return "exists:" + had.id; }
    const l = quickSave(url, title, null, later); return l ? (later ? "later:" : "added:") + l.id : "bad";
  },
  isSaved(url){ return !!findByUrl(url); },
  saveInfo(url){ const l = findByUrl(url); return !l ? "none:" : (l.later ? "later:" : "saved:") + l.id; },
  saveState(url){ const l = findByUrl(url); return !l ? "none" : l.later ? "later" : "saved"; },
  removeLater(url){ const l = findByUrl(url); if (!l) return "bad"; l.later = false; persist(); render(); return "ok"; },
  // A link saved from a private tab goes into the private folder, even while that folder is locked.
  savePrivate(url, title){
    const u = cleanUrl(url); if (!u) return "bad";
    const k = normKey(u);
    if (privOpen) {
      if (db.links.some(l => isPrivLink(l) && normKey(l.url) === k)) return "exists";
      const l = newLink(u, { title: title || "", folder: PRIV }); db.links.unshift(l); persist(); render(); enrich(l); return "added";
    }
    const arr = loadPriv();
    if (privBad) return "bad";
    if (arr.some(l => normKey(l.url) === k)) return "exists";
    arr.unshift(newLink(u, { title: title || "", folder: PRIV }));
    if (!privWrite(arr)) return "bad";
    return "added";
  }
};

// ---- the editor ----
function folderOptions(selected, withNone, noneLabel){
  let h = withNone ? '<option value="">' + esc(noneLabel || "No folder") + '</option>' : "";
  folderTree().forEach(({ f, depth }) => { h += '<option value="' + esc(f.id) + '"' + (f.id === selected ? " selected" : "") + '>' + "  ".repeat(depth) + esc(f.name) + '</option>'; });
  return h;
}
// copy and paste icons at the end of a row in the edit box
function clipBtns(id){
  return '<span class="cpb"><button class="icon-btn" type="button" data-cp="copy" data-for="' + id + '" aria-label="Copy">' + IC.copy + '</button><button class="icon-btn" type="button" data-cp="paste" data-for="' + id + '" aria-label="Paste">' + IC.clip + '</button></span>';
}
async function readClip(){
  let t = "";
  try { if (NATIVE && typeof Android.clipboard === "function") t = String(Android.clipboard() || ""); else if (navigator.clipboard && navigator.clipboard.readText) t = await navigator.clipboard.readText(); } catch (e) {}
  return t;
}
function openEditor(link, pre){
  const isNew = !link;
  const d = link ? { ...link, tags: [...link.tags], xf: [...(link.xf || [])] } : { url: (pre && pre.url) || "", title: (pre && pre.title) || "", note: "", tags: [], folder: (pre && pre.folder !== undefined ? pre.folder : view.t === "folder" ? view.id : null), xf: [], pin: view.t === "pinned", later: view.t === "later", openIn: "default", hue: randomHue(), pic: "" };
  const html =
    '<div class="fld"><label for="eUrl">Address</label><div class="inline"><input class="field" id="eUrl" inputmode="url" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="example.com/page" value="' + esc(d.url) + '">' + clipBtns("eUrl") + '</div><span class="err" id="eErr" hidden></span></div>' +
    '<div class="fld"><label for="eTitle">Title</label><div class="inline"><input class="field" id="eTitle" autocomplete="off" placeholder="Filled in from the page when left empty" value="' + esc(d.title) + '">' + clipBtns("eTitle") + '</div></div>' +
    '<div class="fld"><span class="lbl">Folders</span><div id="eFolders"></div></div>' +
    '<div class="fld"><label for="eTag">Tags</label><div class="tagwrap"><div class="chips" id="eChips"><input id="eTag" placeholder="Add a tag" autocomplete="off" autocapitalize="off" enterkeyhint="done"></div><div class="sugs" id="eSugs" hidden></div></div></div>' +
    '<div class="fld"><label for="eNote">Note</label><div class="inline top"><textarea class="field" id="eNote" placeholder="Why you saved it, a login hint, anything">' + esc(d.note) + '</textarea>' + clipBtns("eNote") + '</div></div>' +
    '<div class="fld"><span class="lbl">Open with</span><div class="seg full" id="eOpen">' + [["default", "Default"], ["internal", "KlickDock"], ["external", "External"], ["ask", "Ask"]].map(([k, n]) => '<button type="button" data-v="' + k + '" class="' + (d.openIn === k ? "on" : "") + '">' + n + '</button>').join("") + '</div><span class="hint" id="eOpenHint"></span></div>' +
    '<div class="fld"><span class="lbl">Card picture</span><div class="picrow"><div class="picbox" id="ePicPrev" role="button" tabindex="0"><div class="ph"><span></span></div><img class="fb" id="ePicCur" alt="" referrerpolicy="no-referrer" hidden></div><div class="picbtns v"><button class="btn sm" type="button" id="ePicPick">' + IC.upload + '<span id="ePicPickT">Choose photo</span></button>' + (link && NATIVE ? '<button class="btn sm" type="button" id="ePicGet">' + IC.refresh + '<span>Page picture</span></button>' : "") + '<button class="btn sm" type="button" id="ePicEdit">' + IC.edit + '<span>Edit</span></button><button class="btn sm" type="button" id="ePicDel">' + IC.trash + '<span>Remove</span></button></div></div><input type="file" id="ePicIn" accept="image/*" hidden></div>' +
    '<div class="fld"><span class="lbl">Pin icon</span><div class="picrow"><div class="icobox" id="eIcoPrev" role="button" tabindex="0"><span class="ltr"></span><img id="eIcoImg" alt="" hidden></div><div class="picbtns v"><button class="btn sm" type="button" id="eIcoPick">' + IC.upload + '<span id="eIcoPickT">Choose icon</span></button><button class="btn sm" type="button" id="eIcoEdit">' + IC.edit + '<span>Edit</span></button><button class="btn sm" type="button" id="eIcoDel">' + IC.trash + '<span>Remove</span></button></div></div><div class="muted" style="font-size:13px;margin-top:6px">Shown on pins</div><input type="file" id="eIcoIn" accept="image/*" hidden></div>' +
    '<div class="fld"><span class="lbl">Colour</span><div class="swatches" id="eHue">' + [null].concat(PALETTE).map(h => '<button type="button" class="swatch' + (h === null ? " auto" : "") + ((d.hue == null ? null : d.hue) === h ? " on" : "") + '" data-h="' + (h === null ? "" : h) + '" aria-label="' + (h === null ? "Automatic" : "Colour " + h) + '"' + (h === null ? "" : ' style="--h:' + h + '"') + '>' + (h === null ? "A" : "") + '</button>').join("") + '</div></div>' +
    toggleHtml("ePin", "Pin to the top", "Pinned links also appear in the quick launcher", d.pin) +
    toggleHtml("eLater", "Reading list", "Keep it to read later", d.later);
  const m = modal({ title: isNew ? "Add a link" : "Edit link", body: html, wide: false, focus: !isNew, actions: [{ label: "Cancel" }, { label: isNew ? "Save" : "Save changes", cls: "pri", fn: save }] });
  const q = s => m.body.querySelector(s);
  const urlIn = q("#eUrl"), titleIn = q("#eTitle"), chips = q("#eChips"), tagIn = q("#eTag"), err = q("#eErr");
  let openIn = d.openIn, fetched = "";
  const hint = () => { q("#eOpenHint").textContent = openIn === "default" ? "Uses your setting: " + ({ internal: "KlickDock’s browser", external: "the external browser", ask: "ask each time" }[db.settings.openMode]) : ""; };
  hint();
  const picPrev = q("#ePicPrev"), picIn = q("#ePicIn");
  const paintHue = () => picPrev.style.setProperty("--h", d.hue != null ? d.hue : hue(domain(cleanUrl(urlIn.value) || d.url || "x")));
  paintHue(); urlIn.addEventListener("change", paintHue);
  let pgSrc = "";   // the page's own picture as a data URL, once it has been fetched
  // a picture from a file is cut to the shape it will be shown in, centred. The Edit button moves, zooms and changes it.
  function cutTo(im, W, H, mime, qual){
    const c = document.createElement("canvas"); c.width = W; c.height = H;
    const g = c.getContext("2d"), k = Math.max(W / im.naturalWidth, H / im.naturalHeight), w = im.naturalWidth * k, h = im.naturalHeight * k;
    g.fillStyle = "#000"; g.fillRect(0, 0, W, H); g.drawImage(im, (W - w) / 2, (H - h) / 2, w, h);
    return c.toDataURL(mime, qual);
  }
  async function readPic(file){
    const src = await new Promise((ok, no) => { const fr = new FileReader(); fr.onload = () => ok(String(fr.result)); fr.onerror = no; fr.readAsDataURL(file); });
    return loadImg(src);
  }
  // With no picture of your own the box shows what the card shows now: the page's picture, or the letter on the colour.
  function paintCover(){
    const cur = q("#ePicCur"), src = link && link.img ? link.img : "";
    picPrev.querySelector(".ph span").textContent = letter({ title: titleIn.value.trim(), url: cleanUrl(urlIn.value) || d.url || "" });
    if (src) { cur.hidden = false; if (cur.getAttribute("src") !== src) cur.src = src; } else { cur.hidden = true; cur.removeAttribute("src"); }
  }
  function drawPic(){
    paintCover();
    picPrev.classList.toggle("has", !!d.pic);
    picPrev.style.backgroundImage = d.pic ? 'url("' + d.pic + '")' : "";
    q("#ePicDel").hidden = !d.pic;
    q("#ePicEdit").hidden = !(d.pic || pgSrc);
    q("#ePicPickT").textContent = d.pic ? "Change photo" : "Choose photo";
  }
  drawPic();
  async function editPic(){
    const src = d.pic || pgSrc; if (!src) { toast("Choose a photo first"); return; }
    const r = await openImageEditor({ src, ratio: 16 / 9, outW: 720, mime: "image/jpeg", title: "Edit card picture" });
    if (r) { d.pic = r; drawPic(); }
  }
  // the icon pins show: a small square picture of its own
  const icoPrev = q("#eIcoPrev"), icoImg = q("#eIcoImg"), icoIn = q("#eIcoIn");
  function drawIco(){
    const src = d.ico || (link && link.icon) || "";
    icoPrev.style.setProperty("--h", d.hue != null ? d.hue : hue(domain(cleanUrl(urlIn.value) || d.url || "x")));
    icoPrev.querySelector(".ltr").textContent = letter({ title: titleIn.value.trim(), url: cleanUrl(urlIn.value) || d.url || "" });
    if (src) { icoImg.hidden = false; icoImg.src = src; } else { icoImg.hidden = true; icoImg.removeAttribute("src"); }
    icoPrev.classList.toggle("has", !!d.ico);
    q("#eIcoDel").hidden = !d.ico; q("#eIcoEdit").hidden = !d.ico; q("#eIcoPickT").textContent = d.ico ? "Change icon" : "Choose icon";
  }
  drawIco();
  titleIn.addEventListener("input", drawIco);
  q("#eIcoPick").onclick = () => icoIn.click();
  icoPrev.onclick = () => { if (d.ico) editIco(); else icoIn.click(); };
  q("#eIcoDel").onclick = () => { d.ico = ""; drawIco(); };
  async function editIco(){
    if (!d.ico) return;
    const r = await openImageEditor({ src: d.ico, ratio: 1, outW: 192, mime: "image/png", title: "Edit pin icon" });
    if (r) { d.ico = r; drawIco(); }
  }
  q("#eIcoEdit").onclick = editIco;
  icoIn.onchange = async () => {
    const f = icoIn.files && icoIn.files[0]; icoIn.value = ""; if (!f) return;
    try { const im = await readPic(f); d.ico = cutTo(im, 192, 192, "image/png"); drawIco(); } catch (e) { toast("That file isn’t a picture I can use"); }
  };
  titleIn.addEventListener("input", paintCover); urlIn.addEventListener("input", paintCover);
  q("#ePicPick").onclick = () => picIn.click();
  q("#ePicEdit").onclick = editPic;
  // With no picture of your own, the page picture is fetched in the background so Edit can work on it straight away.
  async function loadPre(){
    pgSrc = ""; drawPic();
    const src = link && link.img;
    if (d.pic || !src || !NATIVE) return;
    const r = await ask("fetchImage", [src], null, 30000);
    if (!r || !r.data || d.pic) return;
    pgSrc = String(r.data); drawPic();
  }
  loadPre();
  picPrev.onclick = () => { if (d.pic || pgSrc) editPic(); else picIn.click(); };
  q("#ePicDel").onclick = () => { d.pic = ""; drawPic(); loadPre(); };
  // Fetches the page's own picture again (a link's picture is only read when it is first saved).
  if (q("#ePicGet")) q("#ePicGet").onclick = async () => {
    const b = q("#ePicGet"), u = cleanUrl(urlIn.value) || link.url, t = q("#ePicGet span");
    d.pic = ""; drawPic();   // any saved picture of your own goes
    b.disabled = true; t.textContent = "Looking…";
    const r = await ask("fetchMeta", [u], null, 30000);
    b.disabled = false; t.textContent = "Page picture";
    if (!r || r.err || !r.img) { toast("No picture found on that page"); return; }
    if (!byId(link.id)) return;
    link.img = String(r.img); persist(); render(); paintCover();
    await loadPre(); toast("Page picture updated. Tap Edit to adjust it");
  };
  picIn.onchange = async () => {
    const f = picIn.files && picIn.files[0]; picIn.value = ""; if (!f) return;
    try { const im = await readPic(f); d.pic = cutTo(im, 720, 405, "image/jpeg", 0.85); drawPic(); } catch (e) { toast("That file isn’t a picture I can use"); }
  };
  q("#eHue").onclick = e => { const b = e.target.closest("button"); if (!b) return; d.hue = b.dataset.h === "" ? null : +b.dataset.h; paintHue(); drawIco(); q("#eHue").querySelectorAll("button").forEach(x => x.classList.toggle("on", x === b)); };
  q("#eOpen").onclick = e => { const b = e.target.closest("button"); if (!b) return; openIn = b.dataset.v; q("#eOpen").querySelectorAll("button").forEach(x => x.classList.toggle("on", x === b)); hint(); };
  function drawChips(){
    chips.querySelectorAll(".chip").forEach(c => c.remove());
    d.tags.forEach((t, i) => { const c = document.createElement("span"); c.className = "chip"; c.innerHTML = esc(t) + '<button type="button" aria-label="Remove ' + esc(t) + '">' + IC.x + '</button>'; c.querySelector("button").onclick = () => { d.tags.splice(i, 1); drawChips(); }; chips.insertBefore(c, tagIn); });
  }
  function takeTags(){
    tagIn.value.split(/[,\n]/).map(s => s.trim()).filter(Boolean).forEach(t => { const tag = canonTag(t); if (!d.tags.some(x => x.toLowerCase() === tag.toLowerCase())) d.tags.push(tag); });
    tagIn.value = ""; drawChips(); showSugs();
  }
  drawChips();
  tagIn.addEventListener("keydown", e => { if (e.key === "Enter" || e.key === ",") { e.preventDefault(); takeTags(); } else if (e.key === "Backspace" && !tagIn.value && d.tags.length) { d.tags.pop(); drawChips(); } });
  // the app's own suggestion list, since the stock one can't be themed
  const sugs = q("#eSugs");
  function showSugs(){
    const typed = tagIn.value.trim().toLowerCase().replace(/^#/, "");
    const have = new Set(d.tags.map(t => t.toLowerCase()));
    const list = allTags().filter(t => !have.has(t.name.toLowerCase()) && (!typed || t.name.toLowerCase().includes(typed))).slice(0, 8);
    if (!list.length || document.activeElement !== tagIn) { sugs.hidden = true; return; }
    sugs.innerHTML = list.map(t => '<button type="button" class="sug" data-t="' + esc(t.name) + '"><span>' + esc(t.name) + '</span><i>' + t.n + '</i></button>').join("");
    sugs.hidden = false;
  }
  sugs.addEventListener("pointerdown", e => e.preventDefault());   // keeps the typing box focused so nothing is added half-typed
  sugs.addEventListener("click", e => { const b = e.target.closest(".sug"); if (!b) return; tagIn.value = b.dataset.t; takeTags(); tagIn.focus(); showSugs(); });
  tagIn.addEventListener("input", showSugs);
  tagIn.addEventListener("focus", showSugs);
  tagIn.addEventListener("blur", () => { sugs.hidden = true; });
  tagIn.addEventListener("change", takeTags);
  tagIn.addEventListener("blur", takeTags);
  const fsel = new Set(fids(d)); bindFSummary(q("#eFolders"), fsel);
  bindToggle(m.body, "ePin", on => { d.pin = on; });
  bindToggle(m.body, "eLater", on => { d.later = on; });
  m.body.addEventListener("click", async e => {
    const b = e.target.closest("[data-cp]"); if (!b) return;
    const el = q("#" + b.dataset.for); if (!el) return;
    if (b.dataset.cp === "copy") { if (el.value.trim()) copyText(el.value, "Copied"); else toast("Nothing to copy"); return; }
    const t = await readClip();
    if (!t) { toast("The clipboard is empty"); return; }
    if (el.id === "eNote") { const a = el.selectionStart == null ? el.value.length : el.selectionStart, z = el.selectionEnd == null ? a : el.selectionEnd; el.value = el.value.slice(0, a) + t + el.value.slice(z); el.selectionStart = el.selectionEnd = a + t.length; }
    else el.value = t.trim().replace(/\s+/g, el.id === "eUrl" ? "" : " ");
    el.dispatchEvent(new Event("input")); el.dispatchEvent(new Event("change"));
  });
  // when the address is filled in, fetch a title for it
  urlIn.addEventListener("change", async () => {
    const u = cleanUrl(urlIn.value); err.hidden = true;
    if (!u || u === fetched || titleIn.value.trim() || !NATIVE) return;
    fetched = u; titleIn.placeholder = "Fetching the title…";
    const r = await ask("fetchMeta", [u], null, 15000);
    titleIn.placeholder = "Filled in from the page when left empty";
    if (r && r.title && !titleIn.value.trim() && m && !m.closed) titleIn.value = String(r.title).slice(0, 300);
  });
  function save(){
    takeTags();
    const u = cleanUrl(urlIn.value);
    if (!u) { err.textContent = "That doesn’t look like a web address."; err.hidden = false; return false; }
    const dup = findByUrl(u);
    if (dup && (!link || dup.id !== link.id)) { err.textContent = "Already saved as “" + (dup.title || domain(dup.url)) + "”."; err.hidden = false; return false; }
    const fl = [...fsel], fid = fl[0] || null;
    const fields = { url: u, title: titleIn.value.trim(), note: q("#eNote").value.trim(), tags: d.tags, folder: fid, xf: fl.slice(1), pin: d.pin, later: d.later, openIn, hue: d.hue, pic: d.pic, ico: d.ico || "" };
    if (link) {
      const urlChanged = normKey(link.url) !== normKey(u), wasLater = link.later;
      Object.assign(link, fields);
      if (fields.later && !wasLater) link.read = false;
      if (urlChanged) { link.st = null; link.img = ""; link.icon = ""; link.desc = ""; }
      persist(); render(); toast("Saved");
      if (urlChanged || !link.title) enrich(link);
    } else {
      const l = newLink(u, fields);
      db.settings.lastFolder = fid;
      db.links.unshift(l); persist(); render(); toast("Link added");
      enrich(l);
    }
  }
  return m;
}

// ---- folder helpers ----
// Resolves to a folder id, null for "no folder", or undefined when cancelled.
// A list of folders with tick boxes. A link can be in several at once. The Private folder (when it is open) can't be mixed with the others.
function fchecksHtml(sel){
  return '<div class="fchecks">' + folderTree().map(({ f, depth }) => '<button type="button" class="fck' + (sel.has(f.id) ? " on" : "") + '" data-f="' + esc(f.id) + '" role="checkbox" aria-checked="' + sel.has(f.id) + '" style="padding-left:' + (10 + depth * 18) + 'px"><i>' + IC.check + '</i>' + (f.id === PRIV ? IC.lock : IC.folder) + '<span class="nm">' + esc(f.id === PRIV ? "Private folder" : f.name) + '</span></button>').join("") +
    '<button type="button" class="fck new" data-new="1"><i>+</i><span class="nm">New folder…</span></button></div>' +
    '<div class="hint">' + (sel.size ? "In " + plural(sel.size, "folder") + ". The first one ticked is its main folder." : "Nothing ticked means no folder.") + '</div>';
}
function bindFChecks(root, sel){
  const draw = () => { root.innerHTML = fchecksHtml(sel); };
  draw();
  root.addEventListener("click", async e => {
    const b = e.target.closest(".fck"); if (!b) return;
    if (b.dataset.new) {
      const name = await promptBox("New folder", "Folder name", "", "Create");
      if (name) { const f = { id: uid(), name: name.slice(0, 80), parent: null }; db.folders.push(f); persist(); sel.delete(PRIV); sel.add(f.id); draw(); }
      return;
    }
    const id = b.dataset.f;
    if (sel.has(id)) sel.delete(id);
    else { if (id === PRIV) sel.clear(); else sel.delete(PRIV); sel.add(id); }
    draw();
  });
}
// The edit window only shows the folders a link is in, with a button for the full list, so it stays short however many folders there are
function bindFSummary(root, sel){
  const draw = () => {
    const ch = [...sel].map(id => { const f = id === PRIV ? { name: "Private folder" } : db.folders.find(x => x.id === id); return f ? '<span class="fchip">' + (id === PRIV ? IC.lock : IC.folder) + esc(f.name) + '</span>' : ""; }).join("");
    root.innerHTML = '<div class="fsum">' + (ch || '<span class="muted">No folder</span>') + '<button type="button" class="fchoose">' + (sel.size ? "Change…" : "Choose folders…") + '</button></div>';
  };
  draw();
  root.addEventListener("click", async e => {
    if (!e.target.closest(".fchoose")) return;
    const out = await pickFolders("Folders", [...sel]);
    if (out) { sel.clear(); out.forEach(x => sel.add(x)); draw(); }
  });
}
function pickFolders(title, current){
  return new Promise(res => {
    const sel = new Set(current || []); let out;
    const m = modal({ title, body: '<div id="pfChecks"></div>', onClose: () => res(out),
      actions: [{ label: "Cancel" }, { label: "Save", cls: "pri", fn: () => { out = [...sel]; } }] });
    bindFChecks(m.body.querySelector("#pfChecks"), sel);
  });
}
function pickFolder(title, current){
  return new Promise(res => {
    let out;
    const m = modal({ title, body: '<div class="fld"><label for="pfSel">Folder</label><select class="field" id="pfSel">' + folderOptions(current, true) + '<option value="__new">New folder…</option></select></div>', onClose: () => res(out), cancelValue: undefined,
      actions: [{ label: "Cancel" }, { label: "Move here", cls: "pri", fn: async mm => {
        const v = mm.body.querySelector("#pfSel").value;
        if (v === "__new") {
          const name = await promptBox("New folder", "Folder name", "", "Create");
          if (!name) return false;
          const f = { id: uid(), name: name.slice(0, 80), parent: null }; db.folders.push(f); persist(); out = f.id; mm.close(); return false;
        }
        out = v || null;
      } }] });
  });
}
async function newFolderFlow(parentId){
  const name = await promptBox(parentId ? "New subfolder" : "New folder", "Folder name", "", "Create");
  if (!name) return null;
  const f = { id: uid(), name: name.slice(0, 80), parent: parentId || null };
  db.folders.push(f); persist(); render();
  return f;
}
async function folderAct(f, what){
  if (f.id === PRIV) { toast("The private folder can’t be changed"); return; }
  if (what === "sub") { await newFolderFlow(f.id); }
  else if (what === "mov") {
    const bad = folderIds(f.id);
    const opts = '<option value="">Top level</option>' + folderTree().filter(x => !bad.has(x.f.id)).map(({ f: g, depth }) => '<option value="' + esc(g.id) + '"' + (g.id === f.parent ? " selected" : "") + '>' + "  ".repeat(depth) + esc(g.name) + '</option>').join("");
    const to = await new Promise(res => modal({ title: "Move “" + f.name + "”", body: '<div class="fld"><label for="mfSel">Put it inside</label><select class="field" id="mfSel">' + opts + '</select></div>', onClose: () => res(undefined), actions: [{ label: "Cancel" }, { label: "Move", cls: "pri", fn: mm => { res(mm.body.querySelector("#mfSel").value || null); } }] }));
    if (to !== undefined && to !== (f.parent || null)) { f.parent = to; persist(); render(); }
  }
  else if (what === "ren") { const n = await promptBox("Rename folder", "Folder name", f.name, "Save"); if (n) { f.name = n.slice(0, 80); persist(); render(); } }
  else if (what === "del") {
    const n = db.links.filter(l => fids(l).includes(f.id)).length;
    if (!(await confirmBox("Delete “" + f.name + "”?", n ? "Its " + plural(n, "link") + " will stay in your library, moved up one level." : "The folder is empty.", "Delete folder", true))) return;
    db.folders.forEach(x => { if (x.parent === f.id) x.parent = f.parent; });
    db.links.forEach(l => { if (fids(l).includes(f.id)) setFolders(l, fids(l).map(i => i === f.id ? f.parent : i)); });
    db.folders = db.folders.filter(x => x.id !== f.id);
    if (view.t === "folder" && view.id === f.id) view = { t: "all", id: "" };
    persist(); render();
  }
}
function foldersDialog(){
  const m = modal({ title: "Folders", body: '<div class="ftree" id="ft"></div>', actions: [{ label: "New folder", cls: "pri", icon: IC.folderPlus, keep: true, fn: async () => { await newFolderFlow(null); draw(); } }, { label: "Done" }] });
  function draw(){
    const ft = m.body.querySelector("#ft"), tree = folderTree();
    if (!tree.length) { ft.innerHTML = '<p class="muted">No folders yet. Folders can sit inside other folders.</p>'; return; }
    ft.innerHTML = tree.map(({ f, depth }) => '<div class="fr" style="padding-left:' + depth * 18 + 'px" data-f="' + f.id + '"><span style="color:var(--accent)">' + IC.folder + '</span><span class="nm">' + esc(f.name) + '</span><span class="muted" style="font-size:13px">' + db.links.filter(l => l.folder === f.id).length + '</span><button class="icon-btn" data-do="sub" aria-label="New subfolder">' + IC.folderPlus + '</button><button class="icon-btn" data-do="mov" aria-label="Move">' + IC.moveto + '</button><button class="icon-btn" data-do="ren" aria-label="Rename">' + IC.edit + '</button><button class="icon-btn" data-do="del" aria-label="Delete">' + IC.trash + '</button></div>').join("");
  }
  draw();
  m.body.addEventListener("click", async e => {
    const b = e.target.closest("[data-do]"); if (!b) return;
    const f = folderById(b.closest("[data-f]").dataset.f); if (!f) return;
    await folderAct(f, b.dataset.do);
    draw();
  });
}

// ---- private folder: unlock and lock ----
async function openPrivate(){
  const r = await ask("unlock", [], () => ({ ok: true }), 300000);
  if (!r || !r.ok) return;
  unlockPriv();
  setView("folder", PRIV);
}
function unlockPriv(){
  if (!privOpen) {
    privOpen = true;
    if (!folderById(PRIV)) db.folders.push({ id: PRIV, name: "Private", parent: null });
    const have = new Set(db.links.map(l => l.id));
    loadPriv().forEach(l => { if (!have.has(l.id)) db.links.push(l); });
    if (privBad) setTimeout(() => modal({ title: "Private folder can’t be opened here", body: '<p class="muted" style="margin:6px 0 8px">The private links were locked by another phone’s key, or before KlickDock was reinstalled, so this phone can’t read them. Nothing has been changed, and nothing you add here is saved yet. Restore an encrypted backup from Backup and restore to bring them back, or start a new empty private folder.</p>', actions: [{ label: "Start new", fn: () => { privBad = false; lsSet(PKEY, ""); toast("New private folder started"); } }, { label: "OK", cls: "pri" }] }), 300);
    db.links.filter(l => isPrivLink(l) && (!l.title || !l.icon)).slice(0, 30).forEach(l => enrich(l));
  }
  render();
}
function lockPriv(){
  if (!privOpen) return;
  flush();
  db.links = db.links.filter(l => !isPrivLink(l));
  db.folders = db.folders.filter(f => f.id !== PRIV);
  privOpen = false;
  if (view.t === "folder" && view.id === PRIV) view = { t: "all", id: "" };
  clearSel && clearSel();
  query = "";
  render();
}
window.__lock = () => { lockPriv(); };
window.KD.privateCount = () => (privOpen ? db.links.filter(isPrivLink) : loadPriv()).length;
