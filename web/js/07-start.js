"use strict";
// ---- start-up ----
function seedDemo(){
  const f = (name, parent) => ({ id: uid(), name, parent: parent || null });
  const dev = f("Dev"), read = f("Reading"), home = f("Home lab"), tools = f("Tools", dev.id);
  const t = Date.now(), day = 864e5;
  const L = (url, title, o) => Object.assign({ id: uid(), url, title, added: t - (o.age || 1) * day, tags: [], desc: "" }, o);
  db.folders = [dev, read, home, tools];
  db.links = [
    L("https://github.com/", "GitHub", { folder: dev.id, tags: ["code"], pin: true, age: 40, n: 31, opened: t - 2 * 36e5 }),
    L("https://developer.mozilla.org/", "MDN Web Docs", { folder: dev.id, tags: ["code", "reference"], pin: true, age: 38, n: 17, opened: t - day }),
    L("https://f-droid.org/", "F-Droid, free and open source Android apps", { folder: tools.id, tags: ["android", "apps"], pin: true, age: 30, n: 8 }),
    L("https://www.wikipedia.org/", "Wikipedia", { folder: read.id, tags: ["reference"], pin: true, age: 28, n: 12, opened: t - 3 * day }),
    L("https://news.ycombinator.com/", "Hacker News", { folder: read.id, tags: ["news"], age: 20, n: 44, opened: t - 4 * 36e5 }),
    L("https://developer.android.com/", "Android Developers", { folder: dev.id, tags: ["android", "code"], age: 18, later: true, note: "Look at the WebView docs before the next release.", st: { ok: true, c: 200, t: t - day, to: "", e: "" } }),
    L("https://www.openstreetmap.org/", "OpenStreetMap", { folder: read.id, tags: ["maps"], age: 15, st: { ok: true, c: 200, t: t - day, to: "https://www.openstreetmap.org/#map=6/54.0/-2.0", e: "" } }),
    L("http://192.168.0.1:8080/", "Router admin", { folder: home.id, tags: ["network"], age: 12, openIn: "external", note: "Admin login is on the back of the router." }),
    L("https://www.debian.org/", "Debian, the universal operating system", { folder: tools.id, tags: ["linux"], age: 9, later: true, read: true }),
    L("https://old-blog.example.net/post/12", "A tutorial that has vanished", { tags: ["tutorial"], age: 6, st: { ok: false, c: 404, t: t - 3600e3, to: "", e: "Answered 404" } }),
    L("https://archlinux.org/", "Arch Linux", { folder: tools.id, tags: ["linux"], age: 4, later: true }),
    L("https://www.rust-lang.org/", "Rust Programming Language", { folder: dev.id, tags: ["code"], age: 2, later: true }),
    L("https://caniuse.com/", "Can I use", { folder: dev.id, tags: ["web", "reference"], age: 1 })
  ];
  db.links = db.links.map(fixLink);
}
function onBack(){
  if (modals.length) { closeTopModal(); return true; }
  const ved = document.querySelector(".vedit"); if (ved) { ved.querySelector("#edX").click(); return true; }
  const vb = view.t === "vault" && document.querySelector("#content [data-v=back]"); if (vb) { vb.click(); return true; }
  if (document.body.classList.contains("drawer")) { closeDrawer(); return true; }
  if (selecting) { clearSel(); render(); return true; }
  if (query) { query = ""; render(); return true; }
  if (view.t !== "all") { setView("all"); return true; }
  return false;
}
window.__onBack = onBack;
let tabsN = 0;
window.__tabs = n => {
  tabsN = n;
  const b = $("tabsBtn"), t = n > 99 ? "99+" : n;
  b.hidden = !SHOW_NAT; b.innerHTML = IC.tabs + '<span>' + t + '</span>';
};
window.__resumed = () => { setTimeout(checkClipboard, 250); };
window.__shared = () => {
  let s = null;
  try { if (NATIVE && typeof Android.pendingShare === "function") s = JSON.parse(String(Android.pendingShare() || "null")); } catch (e) {}
  if (!s || !s.url) return;
  const u = cleanUrl(s.url); if (!u) { toast("That isn’t a web address"); return; }
  const ex = findByUrl(u);
  if (ex) { toast("Already in your library"); openEditor(ex); return; }
  const lf = db.settings.lastFolder && folderById(db.settings.lastFolder) ? db.settings.lastFolder : null;
  openEditor(null, { url: u, title: s.title || "", folder: lf });
};
// KlickDock's own browser tells the page when a link was opened from the library, so it can count it.
window.addEventListener("keydown", e => {
  if (e.key === "Escape") { if (!onBack()) $("q").blur(); }
  else if (e.key === "/" && !/INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName) && !modals.length) { e.preventDefault(); $("q").focus(); }
});

function boot(){
  loadDb();
  lockPrivStore();
  if (window.__DEMO && !db.links.length) seedDemo();
  $("brand").innerHTML = LOGO + '<span>Klick<b>Dock</b></span>';
  $("menuBtn").innerHTML = IC.menu;
  $("searchIc").innerHTML = IC.search;
  $("qClear").innerHTML = IC.x;
  $("toolsBtn").innerHTML = IC.dots;
  $("tabsBtn").onclick = () => nat("showBrowser");
  window.__tabs(tabsN);
  $("fab").innerHTML = IC.plus + '<span>Add link</span>';
  applyTheme(); pushEngine(); pushHues(); nat("setLock", db.settings.lockWhen || "away");
  bindList();
  checkSafety();
  if (!window.__DEMO) { if ((db.settings.introDone || db.links.length) && splashWanted()) showSplash(); maybeIntro(); }
  document.documentElement.classList.remove("pre");   // a first run goes straight to the welcome slides, with no flash of the empty library
  render();
  getAppVersion().then(v => { appVersion = v; setTimeout(atStart, 1000); });
  setTimeout(() => { window.__shared(); checkClipboard(); }, 400);
  nat("pageReady");
}
boot();
