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
      '<div class="pinw"><div class="pt"><div class="pp">G</div><b>GitHub</b></div><div class="pn">' + IC.pin + '</div><i class="ringp"></i><small>Pinned</small></div></div>' },
  { title: 'Drag to reorder', text: 'Tap Reorder, then hold a card and drag it where you like. Drop it on the Pinned row to pin it, or on a folder to file it.',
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
  nat("hideBrowser");   // a browser restored with its old tabs would cover the tour
  if (introM) return;
  const el = document.createElement("div");
  if (introAuto && !db.links.length) prefetchDemo();
  el.className = "intro" + (introAuto ? " now" : ""); el.id = "intro"; el.setAttribute("role", "dialog"); el.setAttribute("aria-label", "Welcome to KlickDock");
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
    db.settings.introDone = true;
    if (introAuto) { introAuto = false; addDemoLinks(); }
    persist();
    el.classList.add("out");
    const im = introM, drop = () => { const k = modals.indexOf(im); if (k >= 0) modals.splice(k, 1); };
    if (!tour) drop();   // with a tour coming, the intro keeps the box slot until the tour has it, so an update prompt can't pop up in between
    introM = null; removeEventListener("resize", fit); removeEventListener("keydown", keys, true);
    setTimeout(() => { el.remove(); if (tour) setTimeout(() => { startTour(); drop(); }, 200); }, 380);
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
    { sel: ".reorderbtn", title: "Drag to arrange", text: "Tap this, then hold a card and drag it where you like. Drop it on the Pinned row to pin it, or on a folder to file it." },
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
      const sideStep = s.sel === "#side";
      if (sideStep && innerWidth - (L + W) >= cw + 28) { cl = L + W + 16; ct = Math.max(8, Math.min(innerHeight - ch - 8, T + H / 2 - ch / 2)); }   // a tablet has room, so the card sits beside the library panel and not on it
      else if (phoneDrawer) { cl = (innerWidth - cw) / 2; ct = innerHeight - ch - 14; }   // over the bottom of the drawer, so the library list stays in view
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

// Small drawn pictures for the demo cards, so they look good even before (or without) a page's own preview picture loads.
function demoScene(kind){
  const G = (a, b) => '<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="' + a + '"/><stop offset="1" stop-color="' + b + '"/></linearGradient></defs><rect width="320" height="180" fill="url(#g)"/>';
  const stars = n => { let o = ""; for (let i = 0; i < n; i++) o += '<circle cx="' + ((i * 97 + 31) % 320) + '" cy="' + ((i * 53 + 11) % 100) + '" r="' + (0.6 + (i % 3) * 0.5) + '" fill="#fff" opacity="' + (0.4 + (i % 4) * 0.15) + '"/>'; return o; };
  const S = {
    city: G("#243b6b", "#f2a65a") + '<circle cx="230" cy="110" r="26" fill="#ffd9a0" opacity=".9"/><g fill="#141c33"><rect x="10" y="95" width="30" height="85"/><rect x="44" y="70" width="26" height="110"/><rect x="74" y="105" width="34" height="75"/><rect x="112" y="60" width="24" height="120"/><rect x="140" y="90" width="36" height="90"/><rect x="180" y="75" width="28" height="105"/><rect x="212" y="110" width="40" height="70"/><rect x="256" y="85" width="30" height="95"/><rect x="288" y="100" width="32" height="80"/></g><g fill="#ffd27a" opacity=".85"><rect x="50" y="82" width="4" height="5"/><rect x="58" y="96" width="4" height="5"/><rect x="118" y="74" width="4" height="5"/><rect x="124" y="92" width="4" height="5"/><rect x="186" y="90" width="4" height="5"/><rect x="262" y="100" width="4" height="5"/></g>',
    globe: G("#0d2538", "#17496b") + '<circle cx="160" cy="90" r="62" fill="#1f6fa8"/><g fill="none" stroke="#9fd4f5" stroke-width="1.4" opacity=".8"><ellipse cx="160" cy="90" rx="62" ry="22"/><ellipse cx="160" cy="90" rx="26" ry="62"/><ellipse cx="160" cy="90" rx="62" ry="62"/><path d="M98 90h124"/></g><path d="M126 68c12-8 24-2 30 6s-4 14-14 12-22-4-16-18zM170 96c10-4 22 4 20 14s-14 12-20 4-6-14 0-18z" fill="#4fb286"/>' + stars(28),
    bridge: G("#6aa6d8", "#fbd9a6") + '<circle cx="70" cy="70" r="22" fill="#fff3c9"/><rect y="132" width="320" height="48" fill="#2a5a85"/><path d="M0 132h320" stroke="#173a5a" stroke-width="4"/><g stroke="#173a5a" stroke-width="3" fill="none"><path d="M60 132V60M260 132V60M60 60Q160 120 260 60"/><path d="M90 132v-34M120 132v-22M150 132v-16M170 132v-16M200 132v-22M230 132v-34" stroke-width="1.6"/></g>',
    chip: G("#0f1a2e", "#1c2f55") + '<rect x="110" y="50" width="100" height="80" rx="10" fill="#223c6e" stroke="#5aa2ff" stroke-width="2"/><rect x="138" y="72" width="44" height="36" rx="4" fill="#5aa2ff" opacity=".85"/><g stroke="#5aa2ff" stroke-width="3" stroke-linecap="round"><path d="M126 50v-20M146 50v-26M166 50v-26M186 50v-20M126 130v20M146 130v26M166 130v26M186 130v20M110 70H80M110 90H70M110 110H80M210 70h30M210 90h40M210 110h30"/></g>',
    device: G("#3b2a6b", "#c25ea8") + '<rect x="122" y="22" width="76" height="136" rx="14" fill="#0e0b1c" stroke="#e8d6ff" stroke-width="2.5"/><rect x="130" y="36" width="60" height="108" rx="6" fill="#4b3a92"/><circle cx="160" cy="55" r="9" fill="#ffb224"/><rect x="138" y="74" width="44" height="6" rx="3" fill="#e8d6ff" opacity=".8"/><rect x="138" y="88" width="34" height="6" rx="3" fill="#e8d6ff" opacity=".5"/><rect x="138" y="102" width="40" height="6" rx="3" fill="#e8d6ff" opacity=".5"/>',
    net: G("#10242b", "#1d4a4a") + '<g stroke="#6ce0c0" stroke-width="1.4" opacity=".7"><path d="M60 50L140 90M60 130L140 90M60 50L140 40M60 130L140 140M140 90L230 60M140 90L230 120M140 40L230 60M140 140L230 120M230 60L280 90M230 120L280 90"/></g><g fill="#6ce0c0"><circle cx="60" cy="50" r="7"/><circle cx="60" cy="130" r="7"/><circle cx="140" cy="90" r="9"/><circle cx="140" cy="40" r="6"/><circle cx="140" cy="140" r="6"/><circle cx="230" cy="60" r="8"/><circle cx="230" cy="120" r="8"/><circle cx="280" cy="90" r="7"/></g>',
    planet: G("#05060f", "#1a1440") + stars(50) + '<circle cx="190" cy="92" r="46" fill="#d9774a"/><path d="M150 80c20 8 50 6 80-4M146 100c24 10 54 8 88-2" stroke="#f0a070" stroke-width="5" fill="none" opacity=".7"/><ellipse cx="190" cy="92" rx="82" ry="14" fill="none" stroke="#f6dcb0" stroke-width="3" opacity=".8" transform="rotate(-18 190 92)"/><circle cx="62" cy="136" r="14" fill="#7aa7e0"/>',
    rocket: G("#0c1330", "#2b4ea0") + stars(36) + '<path d="M0 160Q160 120 320 160V180H0z" fill="#0a1020"/><g transform="rotate(32 160 90)"><path d="M160 24c14 16 18 40 14 64h-28c-4-24 0-48 14-64z" fill="#f2f5fa"/><circle cx="160" cy="62" r="7" fill="#3b6cf4"/><path d="M146 88l-12 18 14-4zM174 88l12 18-14-4z" fill="#ef5b5b"/><path d="M152 92h16l-8 28z" fill="#ffb224"/></g>',
    aurora: G("#050b1c", "#0c2a3a") + stars(40) + '<path d="M0 60Q60 10 120 50T240 30T320 60V110Q260 70 200 96T80 90T0 110z" fill="#3ef0a8" opacity=".35"/><path d="M0 80Q70 40 140 70T320 50V96Q250 80 180 106T40 100T0 120z" fill="#8a6bff" opacity=".28"/><path d="M0 150L50 112L90 140L140 100L200 148L250 118L320 150V180H0z" fill="#06101a"/>',
    pad: G("#1a1240", "#5a2d82") + '<g fill="#0d0a1f" stroke="#c9b6ff" stroke-width="2.5"><path d="M92 62h136c22 0 32 16 40 46l8 30c4 14-6 24-18 18l-26-14h-144l-26 14c-12 6-22-4-18-18l8-30c8-30 18-46 40-46z"/></g><rect x="112" y="84" width="8" height="26" rx="3" fill="#c9b6ff"/><rect x="103" y="93" width="26" height="8" rx="3" fill="#c9b6ff"/><circle cx="214" cy="86" r="6" fill="#ff6b8a"/><circle cx="232" cy="100" r="6" fill="#ffd24a"/><circle cx="196" cy="100" r="6" fill="#4cd6a0"/><circle cx="214" cy="114" r="6" fill="#5aa2ff"/>',
    mountain: G("#7cc3ee", "#e8f4fb") + '<circle cx="250" cy="48" r="18" fill="#fff6cf"/><path d="M0 130L70 54L120 108L170 40L250 130z" fill="#6c86a8"/><path d="M170 40l-22 28l14-6l8 12l10-14z" fill="#fff"/><path d="M70 54l-14 18l12-4l6 8l8-10z" fill="#fff"/><rect y="124" width="320" height="56" fill="#2f7a9a"/><path d="M0 134h320M0 148h320M0 164h320" stroke="#a8dcf0" stroke-width="1" opacity=".35"/><path d="M0 124L40 112L90 124L140 108L210 124L260 110L320 124V132H0z" fill="#2b5a46"/>',
    sunset: G("#f58a5c", "#ffd98a") + '<circle cx="160" cy="112" r="34" fill="#fff1c4"/><rect y="112" width="320" height="68" fill="#2c6a8e"/><path d="M110 120h100M124 132h72M136 144h48" stroke="#fff1c4" stroke-width="3" stroke-linecap="round" opacity=".6"/><path d="M0 112Q60 96 120 112T240 108T320 112V120H0z" fill="#1d3e56"/>'
  };
  return "data:image/svg+xml;utf8," + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180" preserveAspectRatio="xMidYMid slice">' + (S[kind] || S.mountain) + '</svg>');
}
let introAuto = false;
// The example sites and their drawn stand-in pictures.
function demoGroups(){
  return [
    ["News", [
      ["https://www.bbc.com/news", "BBC News", { img: demoScene("city"),  pin: true, tags: ["demo", "news"] }],
      ["https://www.aljazeera.com/", "Al Jazeera", { img: demoScene("globe"),  tags: ["demo", "news"] }],
      ["https://www.euronews.com/", "Euronews", { img: demoScene("bridge"),  tags: ["demo", "news"] }]]],
    ["Tech", [
      ["https://techcrunch.com/", "TechCrunch", { img: demoScene("chip"),  tags: ["demo", "tech"] }],
      ["https://www.engadget.com/", "Engadget", { img: demoScene("device"),  tags: ["demo", "tech"] }],
      ["https://www.technologyreview.com/", "MIT Technology Review", { img: demoScene("net"),  later: true, tags: ["demo", "tech"] }],
      ["https://superadblocktest.com/", "Super Adblock Test", { img: demoScene("chip"),  pin: true, tags: ["demo", "tech"] }]]],
    ["Space and nature", [
      ["https://www.nasa.gov/", "NASA", { img: demoScene("planet"),  pin: true, tags: ["demo", "space"] }],
      ["https://www.esa.int/", "European Space Agency", { img: demoScene("rocket"),  later: true, tags: ["demo", "space"] }],
      ["https://en.wikipedia.org/wiki/Aurora", "Aurora", { img: demoScene("aurora"),  tags: ["demo", "nature"] }]]],
    ["Gaming", [
      ["https://www.ign.com/", "IGN", { img: demoScene("pad"),  pin: true, tags: ["demo", "gaming"] }],
      ["https://www.eurogamer.net/", "Eurogamer", { img: demoScene("sunset"),  tags: ["demo", "gaming"] }],
      ["https://www.polygon.com/", "Polygon", { img: demoScene("device"),  tags: ["demo", "gaming"] }],
      ["https://www.pcgamer.com/", "PC Gamer", { img: demoScene("chip"),  tags: ["demo", "gaming", "pc"] }],
      ["https://store.steampowered.com/", "Steam", { img: demoScene("net"),  tags: ["demo", "gaming", "pc"] }],
      ["https://www.gamespot.com/", "GameSpot", { img: demoScene("city"),  tags: ["demo", "gaming"] }],
      ["https://www.gog.com/", "GOG", { img: demoScene("mountain"),  tags: ["demo", "gaming", "pc"] }]]],
    ["Flumps Apps", [
      ["https://github.com/Flumpster/KlickDock", "KlickDock", { img: demoScene("device"),  pin: true, tags: ["demo", "apps"] }],
      ["https://github.com/Flumpster/PS5-WebUI-Finder", "PS5 Web UI Finder", { img: demoScene("net"),  tags: ["demo", "apps"] }],
      ["https://github.com/Flumpster/GitFlumped", "GitFlumped", { img: demoScene("chip"),  tags: ["demo", "apps"] }]]]
  ];
}
// While the first slides play, ask each example site for its real picture. Where one comes back it replaces the drawn one, where it doesn't the drawn one stays.
const demoImgs = {};
function prefetchDemo(){
  if (!NATIVE) return;
  demoGroups().forEach(g => g[1].forEach(d => {
    ask("fetchMeta", [d[0]], null, 30000).then(r => {
      if (!r || r.err || !r.img) return;
      demoImgs[d[0]] = String(r.img);
      const l = findByUrl(cleanUrl(d[0]));   // the links may not exist yet, they get it when they are added
      if (l && /^data:image\/svg/.test(l.img || "") && !l.pic) { l.img = demoImgs[d[0]]; persist(); render(); }
    }).catch(() => {});
  }));
}
// A few example links for a brand new library, so the tour has real cards to point at. The app fills in their pictures and titles.
function addDemoLinks(){
  if (db.links.length) return;
  const groups = demoGroups();
  groups.forEach(g => {
    const f = { id: uid(), name: g[0], parent: null }; db.folders.push(f);
    g[1].slice().reverse().forEach(d => db.links.push(newLink(d[0], Object.assign({ title: d[1], folder: f.id }, d[2], demoImgs[d[0]] ? { img: demoImgs[d[0]] } : {}))));
  });
  persist(); render();
  db.links.forEach(l => enrich(l));   // the app fills in each page's real title and icon, the drawn pictures stay
}
async function maybeIntro(){
  if (db.settings.introDone) return;
  if (db.links.length) { db.settings.introDone = true; persist(); return; }
  for (let k = 0; modals.length && k < 60; k++) await sleep(500);   // a restore offer or other box goes first
  if (modals.length || db.settings.introDone || db.links.length) return;
  introAuto = true;
  startIntro();
}
window.__intro = startIntro;
