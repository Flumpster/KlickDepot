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
  if (ex) { toast("Already in your depot"); clipOffer = ""; renderClip(); return ex; }
  const l = newLink(u, { title: title || "", folder: folder || null, later: !!later });
  db.links.unshift(l); persist();
  clipOffer = ""; if (view.t === "tag" || view.t === "folder") { /* stay where we are */ }
  render();
  toast((later ? "Added to the reading list: " : "Saved ") + domain(u), { action: "Edit", fn: () => openEditor(l) });
  enrich(l);
  return l;
}
// Called by the built-in browser's "Save to KlickDepot" button.
window.KD = {
  editLink(id){ const l = byId(id); if (l) openEditor(l); },
  unpinLink(id){ const l = byId(id); if (l) { l.pin = false; persist(); render(); } },
  deleteLink(id){ const l = byId(id); if (l) { db.links = db.links.filter(x => x.id !== id); persist(); render(); } },
  saveFromBrowser(url, title, later){
    const had = findByUrl(url);
    if (had) { if (later && !had.later) { had.later = true; had.read = false; persist(); render(); return "later"; } return "exists"; }
    const l = quickSave(url, title, null, later); return l ? (later ? "later" : "added") : "bad";
  },
  isSaved(url){ return !!findByUrl(url); },
  // A link saved from a private tab goes into the private folder, even while that folder is locked.
  savePrivate(url, title){
    const u = cleanUrl(url); if (!u) return "bad";
    const k = normKey(u);
    if (privOpen) {
      if (db.links.some(l => isPrivLink(l) && normKey(l.url) === k)) return "exists";
      const l = newLink(u, { title: title || "", folder: PRIV }); db.links.unshift(l); persist(); render(); enrich(l); return "added";
    }
    const arr = loadPriv();
    if (arr.some(l => normKey(l.url) === k)) return "exists";
    arr.unshift(newLink(u, { title: title || "", folder: PRIV }));
    lsSet(PKEY, JSON.stringify({ links: arr }));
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
  const d = link ? { ...link, tags: [...link.tags] } : { url: (pre && pre.url) || "", title: (pre && pre.title) || "", note: "", tags: [], folder: (pre && pre.folder !== undefined ? pre.folder : view.t === "folder" ? view.id : null), pin: view.t === "pinned", later: view.t === "later", openIn: "default", hue: randomHue(), pic: "" };
  const html =
    '<div class="fld"><label for="eUrl">Address</label><div class="inline"><input class="field" id="eUrl" inputmode="url" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="example.com/page" value="' + esc(d.url) + '">' + clipBtns("eUrl") + '</div><span class="err" id="eErr" hidden></span></div>' +
    '<div class="fld"><label for="eTitle">Title</label><div class="inline"><input class="field" id="eTitle" autocomplete="off" placeholder="Filled in from the page when left empty" value="' + esc(d.title) + '">' + clipBtns("eTitle") + '</div></div>' +
    '<div class="fld"><label for="eFolder">Folder</label><select class="field" id="eFolder">' + folderOptions(d.folder, true) + '<option value="__new">New folder…</option></select></div>' +
    '<div class="fld"><label for="eTag">Tags</label><div class="tagwrap"><div class="chips" id="eChips"><input id="eTag" placeholder="Add a tag" autocomplete="off" autocapitalize="off" enterkeyhint="done"></div><div class="sugs" id="eSugs" hidden></div></div></div>' +
    '<div class="fld"><label for="eNote">Note</label><div class="inline top"><textarea class="field" id="eNote" placeholder="Why you saved it, a login hint, anything">' + esc(d.note) + '</textarea>' + clipBtns("eNote") + '</div></div>' +
    '<div class="fld"><span class="lbl">Open with</span><div class="seg full" id="eOpen">' + [["default", "Default"], ["internal", "KlickDepot"], ["external", "External"], ["ask", "Ask"]].map(([k, n]) => '<button type="button" data-v="' + k + '" class="' + (d.openIn === k ? "on" : "") + '">' + n + '</button>').join("") + '</div><span class="hint" id="eOpenHint"></span></div>' +
    '<div class="fld"><span class="lbl">Card picture</span><div class="picbox" id="ePicPrev" role="button" tabindex="0"><div class="ph"><span></span></div><img class="fb" id="ePicCur" alt="" referrerpolicy="no-referrer" hidden><div class="picmsg">' + IC.plus + '<b>Choose a photo</b><span>It fills the top of the card</span></div></div><div class="picbtns"><button class="btn sm" type="button" id="ePicPick">' + IC.upload + '<span id="ePicPickT">Choose photo</span></button>' + (link && NATIVE ? '<button class="btn sm" type="button" id="ePicGet">' + IC.refresh + '<span>Page picture</span></button>' : "") + '<button class="btn sm" type="button" id="ePicDel">' + IC.trash + 'Remove</button></div><div class="muted" id="ePicHint" style="font-size:13px;margin-top:6px" hidden>Drag the picture to move it. Pinch or scroll to zoom.</div><input type="file" id="ePicIn" accept="image/*" hidden></div>' +
    '<div class="fld"><span class="lbl">Pin icon</span><div class="icorow"><div class="icobox" id="eIcoPrev" role="button" tabindex="0"><span class="ltr"></span><img id="eIcoImg" alt="" hidden></div><div class="icoside"><div class="picbtns"><button class="btn sm" type="button" id="eIcoPick">' + IC.upload + '<span id="eIcoPickT">Choose icon</span></button><button class="btn sm" type="button" id="eIcoDel">' + IC.trash + 'Remove</button></div><div class="muted" style="font-size:13px;margin-top:6px">Shown on pins</div><input type="file" id="eIcoIn" accept="image/*" hidden></div></div></div>' +
    '<div class="fld"><span class="lbl">Colour</span><div class="swatches" id="eHue">' + [null].concat(PALETTE).map(h => '<button type="button" class="swatch' + (h === null ? " auto" : "") + ((d.hue == null ? null : d.hue) === h ? " on" : "") + '" data-h="' + (h === null ? "" : h) + '" aria-label="' + (h === null ? "Automatic" : "Colour " + h) + '"' + (h === null ? "" : ' style="--h:' + h + '"') + '>' + (h === null ? "A" : "") + '</button>').join("") + '</div></div>' +
    toggleHtml("ePin", "Pin to the top", "Pinned links also appear in the quick launcher", d.pin) +
    toggleHtml("eLater", "Reading list", "Keep it to read later", d.later);
  const m = modal({ title: isNew ? "Add a link" : "Edit link", body: html, wide: false, focus: !isNew, actions: [{ label: "Cancel" }, { label: isNew ? "Save" : "Save changes", cls: "pri", fn: save }] });
  const q = s => m.body.querySelector(s);
  const urlIn = q("#eUrl"), titleIn = q("#eTitle"), chips = q("#eChips"), tagIn = q("#eTag"), err = q("#eErr"), folderSel = q("#eFolder");
  let openIn = d.openIn, fetched = "";
  const hint = () => { q("#eOpenHint").textContent = openIn === "default" ? "Uses your setting: " + ({ internal: "KlickDepot’s browser", external: "the external browser", ask: "ask each time" }[db.settings.openMode]) : ""; };
  hint();
  const picPrev = q("#ePicPrev"), picIn = q("#ePicIn");
  const paintHue = () => picPrev.style.setProperty("--h", d.hue != null ? d.hue : hue(domain(cleanUrl(urlIn.value) || d.url || "x")));
  paintHue(); urlIn.addEventListener("change", paintHue);
  // the picture can be moved and zoomed inside the card shape. The saved picture is the cropped result.
  let pgp = null, preBusy = false, fresh = false;
  let st = null;   // { im, iw, ih, k, x, y }: k, x and y are in units of the box width
  const boxSize = () => { const r = picPrev.getBoundingClientRect(); return { w: r.width || 1, h: r.height || 1, l: r.left, t: r.top }; };
  function clampSt(){
    const { w, h } = boxSize(), base = Math.max(w / st.iw, h / st.ih) / w;
    st.k = Math.min(Math.max(st.k, base), base * 8);
    st.x = Math.min(0, Math.max(st.x, 1 - st.iw * st.k));
    st.y = Math.min(0, Math.max(st.y, h / w - st.ih * st.k));
  }
  function paintSt(){
    if (!st) return;
    clampSt();
    const w = boxSize().w;
    picPrev.style.backgroundImage = 'url("' + st.im.src + '")';
    picPrev.style.backgroundSize = (st.iw * st.k * w) + "px " + (st.ih * st.k * w) + "px";
    picPrev.style.backgroundPosition = (st.x * w) + "px " + (st.y * w) + "px";
    // until it is zoomed in, a finger on the picture still scrolls the form
    picPrev.classList.toggle("zm", st.k > Math.max(w / st.iw, boxSize().h / st.ih) / w * 1.03);
  }
  function saveSt(){
    const { w, h } = boxSize(), W = 720, H = Math.max(1, Math.round(W * h / w)), c = document.createElement("canvas");
    c.width = W; c.height = H;
    const g = c.getContext("2d"); g.fillStyle = "#000"; g.fillRect(0, 0, W, H);
    g.drawImage(st.im, st.x * W, st.y * W, st.iw * st.k * W, st.ih * st.k * W);
    d.pic = c.toDataURL("image/jpeg", 0.82);
  }
  function loadSt(src, save){
    const im = new Image();
    im.onload = () => {
      const { w, h } = boxSize(), iw = im.naturalWidth || 1, ih = im.naturalHeight || 1, k = Math.max(w / iw, h / ih) / w;
      st = { im, iw, ih, k, x: (1 - iw * k) / 2, y: (h / w - ih * k) / 2 };
      paintSt(); if (save) { saveSt(); drawPic(); }
    };
    im.onerror = () => toast("That file isn’t a picture I can use");
    im.src = src;
  }
  // With no picture of your own the box shows what the card shows now: the page's picture, or the letter on the colour.
  function paintCover(){
    const cur = q("#ePicCur"), src = link && link.img ? link.img : "";
    picPrev.querySelector(".ph span").textContent = letter({ title: titleIn.value.trim(), url: cleanUrl(urlIn.value) || d.url || "" });
    if (src) { cur.hidden = false; if (cur.getAttribute("src") !== src) cur.src = src; } else { cur.hidden = true; cur.removeAttribute("src"); }
  }
  function drawPic(){
    paintCover();
    picPrev.classList.toggle("has", !!d.pic); q("#ePicDel").hidden = !d.pic; q("#ePicHint").hidden = !(d.pic || pgp);
    q("#ePicPickT").textContent = d.pic ? "Change photo" : "Choose photo";
    if (!d.pic) { st = null; picPrev.classList.remove("zm"); picPrev.style.backgroundImage = ""; picPrev.style.backgroundSize = ""; picPrev.style.backgroundPosition = ""; }
    else if (!st) loadSt(d.pic, false);
  }
  drawPic();
  // the icon pins show: a small square picture of its own
  const icoPrev = q("#eIcoPrev"), icoImg = q("#eIcoImg"), icoIn = q("#eIcoIn");
  function drawIco(){
    const src = d.ico || (link && link.icon) || "";
    icoPrev.style.setProperty("--h", d.hue != null ? d.hue : hue(domain(cleanUrl(urlIn.value) || d.url || "x")));
    icoPrev.querySelector(".ltr").textContent = letter({ title: titleIn.value.trim(), url: cleanUrl(urlIn.value) || d.url || "" });
    if (src) { icoImg.hidden = false; icoImg.src = src; } else { icoImg.hidden = true; icoImg.removeAttribute("src"); }
    icoPrev.classList.toggle("has", !!d.ico);
    q("#eIcoDel").hidden = !d.ico; q("#eIcoPickT").textContent = d.ico ? "Change icon" : "Choose icon";
  }
  drawIco();
  titleIn.addEventListener("input", drawIco);
  q("#eIcoPick").onclick = () => icoIn.click();
  icoPrev.onclick = () => icoIn.click();
  q("#eIcoDel").onclick = () => { d.ico = ""; drawIco(); };
  icoIn.onchange = () => {
    const f = icoIn.files && icoIn.files[0]; icoIn.value = ""; if (!f) return;
    const rd = new FileReader();
    rd.onload = () => {
      const im = new Image();
      im.onload = () => {
        const S = 192, c = document.createElement("canvas"); c.width = S; c.height = S;
        const g = c.getContext("2d"), k = Math.max(S / im.naturalWidth, S / im.naturalHeight), w = im.naturalWidth * k, h = im.naturalHeight * k;
        g.drawImage(im, (S - w) / 2, (S - h) / 2, w, h);
        d.ico = c.toDataURL("image/png"); drawIco();
      };
      im.onerror = () => toast("That file isn’t a picture I can use");
      im.src = rd.result;
    };
    rd.readAsDataURL(f);
  };
  titleIn.addEventListener("input", paintCover); urlIn.addEventListener("input", paintCover);
  q("#ePicPick").onclick = () => picIn.click();
  // With no picture of your own, the page picture is fetched in the background so it can be moved and zoomed straight away.
  // Nothing is saved until you actually move or zoom it.
  async function loadPre(){
    pgp = null; picPrev.classList.remove("pg"); if (!d.pic) q("#ePicHint").hidden = true;
    const src = link && link.img;
    if (d.pic || !src || !NATIVE) return;
    preBusy = true;
    const r = await ask("fetchImage", [src], null, 30000);
    preBusy = false;
    if (!r || !r.data || d.pic) return;
    const im = new Image();
    im.onload = () => { pgp = { im, iw: im.naturalWidth || 1, ih: im.naturalHeight || 1 }; if (!d.pic) { picPrev.classList.add("pg"); q("#ePicHint").hidden = false; } };
    im.src = r.data;
  }
  function activate(){
    if (d.pic) return !!st;
    if (!pgp) return false;
    const { w, h } = boxSize(), k = Math.max(w / pgp.iw, h / pgp.ih) / w;
    st = { im: pgp.im, iw: pgp.iw, ih: pgp.ih, k, x: (1 - pgp.iw * k) / 2, y: (h / w - pgp.ih * k) / 2 };
    d.pic = pgp.im.src; fresh = true; drawPic(); paintSt();
    return true;
  }
  loadPre();
  picPrev.onclick = () => { if (d.pic || pgp || preBusy) return; picIn.click(); };
  q("#ePicDel").onclick = () => { d.pic = ""; drawPic(); loadPre(); };
  // Fetches the page's own picture again (a link's picture is only read when it is first saved).
  if (q("#ePicGet")) q("#ePicGet").onclick = async () => {
    const b = q("#ePicGet"), u = cleanUrl(urlIn.value) || link.url, t = q("#ePicGet span");
    d.pic = ""; st = null; drawPic();   // any saved picture of your own goes
    b.disabled = true; t.textContent = "Looking…";
    const r = await ask("fetchMeta", [u], null, 30000);
    b.disabled = false; t.textContent = "Page picture";
    if (!r || r.err || !r.img) { toast("No picture found on that page"); return; }
    if (!byId(link.id)) return;
    link.img = String(r.img); persist(); render(); paintCover();
    await loadPre(); toast("Page picture updated. Drag or pinch it to place it");
  };
  picIn.onchange = () => {
    const f = picIn.files && picIn.files[0]; picIn.value = ""; if (!f) return;
    const fr = new FileReader();
    fr.onload = () => loadSt(String(fr.result), true);
    fr.readAsDataURL(f);
  };
  { const ptr = new Map(); let moved = false, wheelT = 0;
    const mid = () => { const a = [...ptr.values()]; return a.length > 1 ? { x: (a[0].x + a[1].x) / 2, y: (a[0].y + a[1].y) / 2, d: Math.hypot(a[0].x - a[1].x, a[0].y - a[1].y) } : { x: a[0].x, y: a[0].y, d: 0 }; };
    const zoomAt = (cx, cy, ratio) => {
      const b = boxSize(), px = (cx - b.l) / b.w, py = (cy - b.t) / b.w, ix = (px - st.x) / st.k, iy = (py - st.y) / st.k;
      st.k *= ratio; st.x = px - ix * st.k; st.y = py - iy * st.k;
    };
    picPrev.addEventListener("pointerdown", e => {
      if (!(d.pic ? st : pgp)) return;   // a tap alone changes nothing, so the picture doesn't flicker
      ptr.set(e.pointerId, { x: e.clientX, y: e.clientY }); try { picPrev.setPointerCapture(e.pointerId); } catch (x) {}
      moved = false; e.preventDefault();
    });
    picPrev.addEventListener("pointermove", e => {
      if (!ptr.has(e.pointerId)) return;
      if (!st && !activate()) return;
      const before = mid(); ptr.set(e.pointerId, { x: e.clientX, y: e.clientY }); const after = mid(), w = boxSize().w;
      if (ptr.size > 1 && before.d > 0 && after.d > 0) zoomAt(before.x, before.y, after.d / before.d);
      st.x += (after.x - before.x) / w; st.y += (after.y - before.y) / w;
      moved = true; paintSt();
    });
    const up = e => {
      if (!ptr.delete(e.pointerId)) return;
      if (ptr.size || !st) return;
      if (moved) { saveSt(); moved = false; }
      else if (fresh) { d.pic = ""; st = null; drawPic(); }   // only touched, nothing moved, so nothing is kept
      fresh = false;
    };
    picPrev.addEventListener("pointerup", up); picPrev.addEventListener("pointercancel", up);
    picPrev.addEventListener("wheel", e => {
      if (!activate()) return; fresh = false; e.preventDefault();
      zoomAt(e.clientX, e.clientY, Math.exp(-e.deltaY * 0.0015)); paintSt();
      clearTimeout(wheelT); wheelT = setTimeout(() => { if (st) saveSt(); }, 250);
    }, { passive: false });
  }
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
  folderSel.addEventListener("change", async () => {
    if (folderSel.value !== "__new") return;
    const name = await promptBox("New folder", "Folder name", "", "Create");
    if (name) { const f = { id: uid(), name: name.slice(0, 80), parent: null }; db.folders.push(f); persist(); folderSel.innerHTML = folderOptions(f.id, true) + '<option value="__new">New folder…</option>'; }
    else folderSel.value = d.folder || "";
  });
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
    if (!u) { err.textContent = "That doesn’t look like a web address."; err.hidden = false; urlIn.focus(); return false; }
    const dup = findByUrl(u);
    if (dup && (!link || dup.id !== link.id)) { err.textContent = "Already saved as “" + (dup.title || domain(dup.url)) + "”."; err.hidden = false; return false; }
    const fid = folderSel.value && folderSel.value !== "__new" ? folderSel.value : null;
    const fields = { url: u, title: titleIn.value.trim(), note: q("#eNote").value.trim(), tags: d.tags, folder: fid, pin: d.pin, later: d.later, openIn, hue: d.hue, pic: d.pic, ico: d.ico || "" };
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
    const n = db.links.filter(l => l.folder === f.id).length;
    if (!(await confirmBox("Delete “" + f.name + "”?", n ? "Its " + plural(n, "link") + " will stay in your depot, moved up one level." : "The folder is empty.", "Delete folder", true))) return;
    db.folders.forEach(x => { if (x.parent === f.id) x.parent = f.parent; });
    db.links.forEach(l => { if (l.folder === f.id) l.folder = f.parent; });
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
