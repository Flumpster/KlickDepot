"use strict";
// ---- first-run intro: animated slides, then a short spotlight tour of the real app ----
IC.star = svg('<path d="M12 3l2.6 5.6 6 .8-4.4 4.2 1.1 6L12 16.7 6.7 19.6l1.1-6L3.4 9.4l6-.8L12 3z"/>');

const K_ANIM = '<svg viewBox="0 0 32 32" aria-hidden="true"><rect x=".5" y=".5" width="31" height="31" rx="9" fill="#fff" stroke="#dfe3ea"/><g fill="none" stroke-width="4.4" stroke-linecap="round" stroke-linejoin="round"><path class="kd d1" pathLength="1" d="M11.5 8.3v15.4" stroke="#3b6cf4"/><path class="kd d2" pathLength="1" d="M16 16.6L21.8 9" stroke="#ffb224"/><path class="kd d3" pathLength="1" d="M16 16.6l5.8 7.1" stroke="#ef5b5b"/></g></svg>';
const inChip = (l, t, c) => '<span class="in-chip" style="--c:' + c + '"><i>' + l + '</i>' + t + '</span>';

const INTRO_SLIDES = [
  { title: 'Welcome to Klick<b>Dock</b>', text: 'Save the links you care about, sort them your way and open them in the app’s own browser or any other. Everything stays on your device.',
    art: '<div class="ia a1"><i class="ring r1"></i><i class="ring r2"></i><i class="ring r3"></i><div class="lg">' + K_ANIM + '</div>' +
      '<div class="fl f1">' + inChip("W", "Wikipedia", "#a9c92a") + '</div><div class="fl f2">' + inChip("G", "GitHub", "#4fb52e") + '</div><div class="fl f3">' + inChip("M", "MDN Web Docs", "#d0328f") + '</div></div>' },
  { title: 'Save a link in a second', text: 'Tap Add link and paste an address, or share any page to KlickDock from another app. The title, picture and icon are filled in for you.',
    art: '<div class="ia a2"><div class="bar">' + IC.link + '<span class="typ"><u>developer.mozilla.org</u></span></div>' +
      '<div class="addb">' + IC.plus + '<span>Add link</span><i class="rip"></i></div>' +
      '<div class="lcard"><div class="til">M</div><div class="lt"><b>MDN Web Docs</b><small>developer.mozilla.org</small><div class="tg"><em>code</em><em>reference</em></div></div></div>' +
      '<div class="shr">' + IC.share + '<span>or share from any app</span></div></div>' },
  { title: 'Keep it organised', text: 'Put links in folders, even folders inside folders. Add tags to find things fast and pin your favourites to the top.',
    art: '<div class="ia a3"><div class="fo f1">' + IC.folder + '<span>Dev</span></div><div class="fo f2">' + IC.folder + '<span>Tools</span></div>' +
      '<div class="tags"><em>code</em><em>reference</em><em>android</em></div>' +
      '<div class="pinw"><div class="pt">G</div><div class="pn">' + IC.pin + '</div><i class="ringp"></i><small>Pinned</small></div></div>' },
  { title: 'Drag to reorder', text: 'Tap Reorder, then hold a card and drag it where you like. Drop it on the Pinned row to pin it.',
    art: '<div class="ia a6"><div class="dg"><div class="dc cA"><div class="til" style="--g:#3b6cf4,#8a4bd8">A</div><b>Arch Linux</b></div><div class="dc cB"><div class="til" style="--g:#ef5b5b,#ffb224">D</div><b>Debian</b></div><div class="dc cC"><div class="til" style="--g:#4cd6a0,#3b6cf4">R</div><b>Rust Programming</b></div></div><div class="fing"><i></i></div></div>' },
  { title: 'Nest folders by dragging', text: 'In the sidebar, drag a folder onto another to put it inside. Drag it to the bar at the bottom to bring it back out.',
    art: '<div class="ia a7"><div class="fg"><div class="fr rA">' + IC.folder + '<span>Dev</span></div><div class="fr rB">' + IC.folder + '<span>Tools</span></div><div class="fr rC">' + IC.folder + '<span>Home lab</span></div></div><div class="topbar">Drop here for top level</div><div class="fing"><i></i></div></div>' },
  { title: 'Select and act on many', text: 'Tap Select, tick as many links as you like, then move, tag, pin, open or delete them together. A long press on any link starts selecting too.',
    art: '<div class="ia a8"><div class="sc s1"><div class="sp"><i></i></div><b></b><em></em><span class="tk">' + IC.check + '</span></div><div class="sc s2"><div class="sp p2"><i></i></div><b></b><em></em><span class="tk">' + IC.check + '</span></div><div class="sc s3"><div class="sp p3"><i></i></div><b></b><em></em><span class="tk">' + IC.check + '</span></div>' +
      '<div class="sbar"><span class="cnt">2 selected</span><i>' + IC.folder + '</i><i>' + IC.tag + '</i><i class="pinb">' + IC.pin + '</i><i>' + IC.trash + '</i></div><div class="ptoast">' + IC.pin + '<span>2 links pinned</span></div><div class="fing"><i></i></div></div>' },
  { title: 'Open links your way', text: 'Open in KlickDock’s own tabbed browser or in Chrome, Firefox or any other browser. Pick a default, or choose per link. Open all opens a whole folder at once.',
    art: '<div class="ia a9"><div class="lk"><div class="til">W</div><b>Wikipedia</b></div><div class="win"><div class="tabs"><span class="tb t1"><i style="background:#a9c92a"></i>Wikipedia</span><span class="tb t2"><i style="background:#4fb52e"></i>GitHub</span><span class="tb t3"><i style="background:#d0328f"></i>MDN</span></div><div class="adr">' + IC.lock + '<u>wikipedia.org</u></div><div class="pg"><i></i><i></i><i></i></div></div>' +
      '<div class="opts"><span class="o1">' + IC.tabs + 'KlickDock browser</span><span class="o2">' + IC.ext + 'Another browser</span></div><div class="oall">' + IC.tabs + 'Open all</div><div class="fing"><i></i></div></div>' },
  { title: 'Make every card yours', text: 'Give a link its own picture or pin icon. The built-in editor moves, zooms, rotates and flips it, changes brightness, contrast and colour, and adds text.',
    art: '<div class="ia a10"><div class="ed"><div class="pic"><div class="im"><svg viewBox="0 0 160 90" preserveAspectRatio="xMidYMid slice"><defs><linearGradient id="skyg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#2d5b9a"/><stop offset=".6" stop-color="#e8a45c"/><stop offset="1" stop-color="#f6d28b"/></linearGradient></defs><rect width="160" height="90" fill="url(#skyg)"/><circle cx="108" cy="26" r="11" fill="#fff4dc"/><path d="M0 90V62l30-26 26 30 30-34 36 34 38-22v46z" fill="#1c2c40"/><path d="M0 90V74l36-18 30 20 40-22 54 24v12z" fill="#142031"/></svg></div><span class="txt">Hello!</span></div>' +
      '<div class="tbtns"><span>Left</span><span>Right</span><span>Flip</span><span>Reset</span></div>' +
      '<div class="sl s1"><small>Zoom</small><div><i></i></div></div><div class="sl s2"><small>Brightness</small><div><i></i></div></div><div class="sl s3"><small>Colour</small><div><i></i></div></div></div></div>' },
  { title: 'Private, safe and up to date', text: 'Lock links away in the Private folder with your fingerprint or PIN. Back up to a file, encrypted if you like. The app updates itself.',
    art: '<div class="ia a4"><div class="shield"><i class="ring r1"></i><i class="ring r2"></i><div class="sh">' + IC.lock + '</div></div>' +
      '<div class="rows"><div class="rw w1">' + IC.lock + '<span>Private folder</span><small>Locked</small></div>' +
      '<div class="rw w2">' + IC.upload + '<span>Encrypted backup</span><small>AES-GCM</small></div>' +
      '<div class="rw w3">' + IC.download + '<span>Updates</span><div class="pb"><i></i></div></div></div></div>' },
  { title: 'You’re all set', text: 'Want a quick look around the real app? It takes about twenty seconds.',
    art: '<div class="ia a5"><div class="burst">' + [0, 1, 2, 3, 4, 5, 6, 7, 8, 9].map(i => '<i style="--a:' + (i * 36) + 'deg;--d:' + (86 + (i % 3) * 16) + 'px;--c:' + ["#3b6cf4", "#ffb224", "#ef5b5b", "#4cd6a0"][i % 4] + '"></i>').join("") + '</div>' +
      '<div class="okc"><svg viewBox="0 0 48 48"><circle class="oc" cx="24" cy="24" r="21" pathLength="1"/><path class="ok" pathLength="1" d="M14 25l7 7 13-15"/></svg></div></div>' }
];

let introM = null;

function startIntro(){
  if (introM) return;
  const el = document.createElement("div");
  el.className = "intro"; el.id = "intro"; el.setAttribute("role", "dialog"); el.setAttribute("aria-label", "Welcome to KlickDock");
  const N = INTRO_SLIDES.length; let idx = 0, drag = null;
  el.innerHTML = '<div class="in-bg"><i class="orb o1"></i><i class="orb o2"></i><i class="orb o3"></i></div>' +
    '<button class="in-skip" type="button">Skip</button>' +
    '<div class="in-view"><div class="in-track">' + INTRO_SLIDES.map(s => '<section class="in-slide"><div class="in-art">' + s.art + '</div><h2>' + s.title + '</h2><p>' + esc(s.text) + '</p></section>').join("") + '</div></div>' +
    '<div class="in-foot"><div class="in-dots">' + INTRO_SLIDES.map(() => '<s></s>').join("") + '</div>' +
    '<div class="in-btns"><button class="in-back" type="button">Back</button><button class="in-next" type="button">Next</button></div></div>';
  document.body.appendChild(el);
  const track = el.querySelector(".in-track"), slides = [...el.querySelectorAll(".in-slide")], dots = [...el.querySelectorAll(".in-dots s")];
  const back = el.querySelector(".in-back"), next = el.querySelector(".in-next"), skip = el.querySelector(".in-skip");
  function fit(){
    const w = innerWidth, h = innerHeight, k = Math.max(.55, Math.min(1, (w - 28) / 300, (h - 330) / 250));
    el.style.setProperty("--k", k);
  }
  function show(i, instant){
    idx = Math.max(0, Math.min(N - 1, i));
    if (instant) track.style.transition = "none";
    track.style.transform = "translateX(" + (-idx * 100) + "%)";
    if (instant) { track.offsetWidth; track.style.transition = ""; }
    slides.forEach((s, n) => s.classList.toggle("on", n === idx));
    dots.forEach((d, n) => d.classList.toggle("on", n === idx));
    back.style.display = idx ? "" : "none";
    next.textContent = idx === N - 1 ? "Show me around" : "Next";
    skip.textContent = idx === N - 1 ? "Not now" : "Skip";
  }
  function done(tour){
    if (el.dataset.gone) return; el.dataset.gone = "1";
    db.settings.introDone = true; persist();
    el.classList.add("out");
    const k = modals.indexOf(introM); if (k >= 0) modals.splice(k, 1);
    introM = null; removeEventListener("resize", fit); removeEventListener("keydown", keys, true);
    setTimeout(() => { el.remove(); if (tour) setTimeout(startTour, 200); }, 380);
  }
  function keys(e){
    if (e.key === "ArrowRight") { e.preventDefault(); e.stopPropagation(); idx < N - 1 ? show(idx + 1) : done(true); }
    else if (e.key === "ArrowLeft") { e.preventDefault(); e.stopPropagation(); show(idx - 1); }
    else if (e.key === "Enter" && document.activeElement && !/BUTTON/.test(document.activeElement.tagName)) { e.preventDefault(); e.stopPropagation(); idx < N - 1 ? show(idx + 1) : done(true); }
  }
  next.onclick = () => { idx < N - 1 ? show(idx + 1) : done(true); };
  back.onclick = () => show(idx - 1);
  skip.onclick = () => done(false);
  dots.forEach((d, n) => d.onclick = () => show(n));
  // swipe: the track follows the finger, then settles on the nearest slide
  const view = el.querySelector(".in-view");
  view.addEventListener("pointerdown", e => { if (e.pointerType === "mouse" && e.button) return; drag = { x: e.clientX, y: e.clientY, dx: 0, lock: false, id: e.pointerId }; });
  view.addEventListener("pointermove", e => {
    if (!drag || e.pointerId !== drag.id) return;
    const dx = e.clientX - drag.x, dy = e.clientY - drag.y;
    if (!drag.lock) { if (Math.abs(dx) > 8 && Math.abs(dx) > Math.abs(dy)) { drag.lock = true; try { view.setPointerCapture(e.pointerId); } catch (x) {} track.style.transition = "none"; } else if (Math.abs(dy) > 12) { drag = null; return; } else return; }
    drag.dx = dx;
    const edge = (idx === 0 && dx > 0) || (idx === N - 1 && dx < 0) ? .35 : 1;
    track.style.transform = "translateX(calc(" + (-idx * 100) + "% + " + (dx * edge) + "px))";
  });
  const release = e => {
    if (!drag || e.pointerId !== drag.id) return;
    const dx = drag.dx, lock = drag.lock; drag = null;
    if (!lock) return;
    track.style.transition = "";
    const th = Math.min(90, innerWidth * .18);
    if (dx < -th) { idx < N - 1 ? show(idx + 1) : show(idx); } else if (dx > th) show(idx - 1); else show(idx);
  };
  view.addEventListener("pointerup", release); view.addEventListener("pointercancel", release);
  addEventListener("resize", fit); addEventListener("keydown", keys, true);
  // Android's back button steps back a slide, and leaves from the first one. Standing in the box list also keeps the update prompt waiting.
  introM = { close: () => { if (idx > 0) show(idx - 1); else done(false); } };
  modals.push(introM);
  fit(); show(0, true);
  requestAnimationFrame(() => el.classList.add("in"));
}

// ---- spotlight tour ----
let tourOn = false;
function startTour(){
  if (tourOn) return;
  const wide = innerWidth >= 900;
  const all = [
    { sel: "#fab", title: "Add a link", text: "Tap here to save a link. You can also share a page to KlickDock from any app, or copy a link and a small bar will offer to save it." },
    { sel: "#q", title: "Search", text: "Find anything by title, address, tag or note. Results appear as you type." },
    ...(wide ? [{ sel: "#side", title: "Your library", text: "Folders, Pinned, Reading list, Dead links and Trash live here. Make folders and drag them into each other." }] : [
      { sel: "#menuBtn", title: "Your library", text: "Tap this button to open your library. Press Next and we will tap it for you." },
      { sel: "#side", title: "Your library", text: "Folders, Pinned, Reading list, Dead links and Trash live here. You can drag folders into each other." }]),
    { sel: ".seg", title: "Change the layout", text: "Switch between cards, a compact list and a launcher grid. KlickDock remembers your choice." },
    { sel: '[data-act="select"]', title: "Select links", text: "Tap here, tick several links, then move, tag, pin, open or delete them together." },
    { sel: ".reorderbtn", title: "Drag to arrange", text: "Tap this, then hold a card and drag it where you like. Drop it on the Pinned row to pin it." },
    { sel: "#toolsBtn", title: "The menu", text: "Check for dead links, find duplicates, back up and open Settings. You can replay this tour from here at any time." }
  ];
  const usable = () => all.filter(s => { const t = document.querySelector(s.sel); if (!t) return false; const r = t.getBoundingClientRect(); return r.width > 4 && r.height > 4; });
  let steps = usable(); if (!steps.length) return;
  tourOn = true;
  const el = document.createElement("div");
  el.className = "tour"; el.innerHTML = '<div class="t-hole"><i></i></div><div class="t-card" role="dialog" aria-live="polite"></div>';
  document.body.appendChild(el);
  const hole = el.querySelector(".t-hole"), card = el.querySelector(".t-card");
  let i = 0, tm = null;
  const tourM = { close: () => end() };
  modals.push(tourM);
  function place(first){
    const s = steps[i], t = document.querySelector(s.sel);
    if (!t) { end(); return; }
    const phoneDrawer = !wide && s.sel === "#side";   // on a phone the library is a drawer, so the tour opens it
    if (phoneDrawer) openDrawer(); else if (document.body.classList.contains("drawer")) closeDrawer();
    clearTimeout(tm);
    card.classList.remove("show");
    tm = setTimeout(() => {
      const t2 = document.querySelector(s.sel); if (!t2) { end(); return; }
      const r = t2.getBoundingClientRect(), pad = phoneDrawer ? 0 : 6;
      const L = Math.max(4, r.left - pad), T = Math.max(4, r.top - pad), W = Math.min(innerWidth - 8, r.width + pad * 2), H = Math.min(innerHeight - 8, r.height + pad * 2);
      const rad = s.sel === "#fab" || s.sel === "#q" ? 999 : phoneDrawer ? 0 : 16;
      hole.style.cssText = "left:" + L + "px;top:" + T + "px;width:" + W + "px;height:" + H + "px;border-radius:" + rad + "px";
      const last = i === steps.length - 1;
      card.innerHTML = '<div class="t-n">' + (i + 1) + ' of ' + steps.length + '</div><h3>' + esc(s.title) + '</h3><p>' + esc(s.text) + '</p>' +
        '<div class="t-dots">' + steps.map((x, n) => '<s class="' + (n === i ? "on" : "") + '"></s>').join("") + '</div>' +
        '<div class="t-btns"><button class="t-skip" type="button">' + (last ? "" : "Skip tour") + '</button><button class="t-next" type="button">' + (last ? "Done" : "Next") + '</button></div>';
      const cw = Math.min(320, innerWidth - 24); card.style.width = cw + "px";
      const ch = card.offsetHeight, below = T + H + 14 + ch <= innerHeight - 8;
      let cl = Math.min(Math.max(12, L + W / 2 - cw / 2), innerWidth - cw - 12);
      let ct = below ? T + H + 14 : Math.max(8, T - ch - 14);
      if (!below && T - ch - 14 < 8) ct = Math.max(8, Math.min(innerHeight - ch - 8, T + H / 2 - ch / 2));
      if (phoneDrawer) { cl = (innerWidth - cw) / 2; ct = innerHeight - ch - 14; }   // over the bottom of the drawer, so the library list stays in view
      card.style.left = cl + "px"; card.style.top = ct + "px";
      card.classList.toggle("up", !below);
      card.classList.add("show");
      card.querySelector(".t-next").onclick = () => { if (last) end(); else { i++; place(); } };
      const sk = card.querySelector(".t-skip"); if (sk) sk.onclick = end;
    }, phoneDrawer ? 420 : first ? 60 : 230);
  }
  function end(){
    if (!tourOn) return; tourOn = false; clearTimeout(tm);
    if (document.body.classList.contains("drawer")) closeDrawer();
    const k = modals.indexOf(tourM); if (k >= 0) modals.splice(k, 1);
    removeEventListener("resize", onr); removeEventListener("keydown", keys, true);
    el.classList.add("out"); setTimeout(() => el.remove(), 300);
  }
  const onr = () => { steps = usable(); if (i >= steps.length) i = steps.length - 1; if (!steps.length) end(); else place(true); };
  const keys = e => {
    if (e.key === "ArrowRight" || e.key === "Enter") { e.preventDefault(); e.stopPropagation(); const n = card.querySelector(".t-next"); n && n.click(); }
    else if (e.key === "ArrowLeft" && i > 0) { e.preventDefault(); e.stopPropagation(); i--; place(); }
  };
  addEventListener("resize", onr); addEventListener("keydown", keys, true);
  place(true);
}

// shown once to someone who opens the app with an empty library. People who already have links never see it unasked.
async function maybeIntro(){
  if (db.settings.introDone) return;
  if (db.links.length) { db.settings.introDone = true; persist(); return; }
  for (let k = 0; modals.length && k < 60; k++) await sleep(500);   // a restore offer or other box goes first
  if (modals.length || db.settings.introDone || db.links.length) return;
  startIntro();
}
window.__intro = startIntro;
