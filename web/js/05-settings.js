"use strict";
// ---- settings ----
const ENGINES = {
  ddg: ["DuckDuckGo", "https://duckduckgo.com/?q=%s"],
  brave: ["Brave Search", "https://search.brave.com/search?q=%s"],
  google: ["Google", "https://www.google.com/search?q=%s"],
  bing: ["Bing", "https://www.bing.com/search?q=%s"],
  startpage: ["Startpage", "https://www.startpage.com/do/search?q=%s"]
};
window.KD = window.KD || {};
KD.setEngine = k => { if (ENGINES[k]) { db.settings.engine = k; persist(); } };
function pushEngine(){ const e = ENGINES[db.settings.engine] || ENGINES.ddg; nat("setEngine", e[1]); nat("setDesktop", !!db.settings.desktop); nat("setChooser", !!db.settings.chooser); nat("setLibFull", !!db.settings.fullscreen); }
function segHtml(id, opts, cur){
  return '<div class="seg full" id="' + id + '">' + opts.map(([k, n]) => '<button type="button" data-v="' + k + '" class="' + (cur === k ? "on" : "") + '">' + n + '</button>').join("") + '</div>';
}
function bindSeg(root, id, fn){
  const el = root.querySelector("#" + id);
  el.onclick = e => { const b = e.target.closest("button"); if (!b) return; el.querySelectorAll("button").forEach(x => x.classList.toggle("on", x === b)); fn(b.dataset.v); };
}
// the preview (no app behind it) shows the app-only options too, so they can be seen
const SHOW_NAT = NATIVE || !!window.__DEMO;
function settingsDialog(){
  const s = db.settings;
  const html =
    '<div class="sect">Appearance</div><div class="fld"><span class="lbl">Theme</span>' + segHtml("sTheme", [["system", "Device"], ["dark", "Dark"], ["light", "Light"]], s.theme) + '</div>' +
    toggleHtml("sPinIcons", "Show pinned links as icons", "Off shows the Pinned row as cards. On shows small icon tiles.", !s.pinCards) +
    '<div class="fld"><span class="lbl">Launch animation</span>' + segHtml("sSplash", [["on", "On"], ["day", "Off for a day"], ["week", "Off for a week"], ["off", "Off"]], splashChoice()) + '<span class="hint">A short logo animation when KlickDock opens. Tap it to skip.</span></div>' +
    toggleHtml("sSplashSound", "Launch sound", "A short jingle with the launch animation", s.splashSound !== false) +
    '<div class="sect">Opening links</div><div class="fld"><span class="lbl">Tap a link to open it in</span>' + segHtml("sOpen", [["internal", "KlickDock"], ["external", "External browser"], ["ask", "Ask"]], s.openMode) + '<span class="hint">A link can have its own choice, set when you edit it.</span></div>' +
    (SHOW_NAT ? toggleHtml("sChooser", "Pick the external browser each time", "Shows Android’s list of browsers instead of using your default", s.chooser) : "") +
    (SHOW_NAT ? '<div class="sect">Browser</div>' + toggleHtml("sAdblock", "Shield", "Blocks ads and trackers in the built-in browser. Lists and rules are in Shield, from a tab’s menu.", (typeof nat("adblockOn") === "boolean" ? nat("adblockOn") : s.adblock !== false)) + toggleHtml("sDesktop", "Desktop sites by default", "The built-in browser asks every new tab for the desktop version of a site. A tab’s menu can still switch it back.", s.desktop) : "") +
    (SHOW_NAT ? '<div class="sect">Saving links</div>' + toggleHtml("sClip", "Offer to save copied links", "Shows a suggestion when you copy a web address and open KlickDock", s.clip) : "") +
    (SHOW_NAT ? '<div class="sect">Private</div>' + toggleHtml("sPriv", "Show the private folder", "Shows a locked Private folder at the bottom of Folders. Hiding it locks it first.", s.showPriv !== false) + toggleHtml("sPrivPins", "Private folder pins", "Shows the private folder’s pinned links on the new tab page in private mode. Off by default.", !!s.privPins) + '<div class="fld"><label for="sLock">Ask for your fingerprint or PIN</label><select class="field" id="sLock"><option value="always"' + (s.lockWhen === "always" ? " selected" : "") + '>Every time</option><option value="away"' + (s.lockWhen === "away" ? " selected" : "") + '>After a few minutes away</option><option value="restart"' + (s.lockWhen === "restart" ? " selected" : "") + '>Only when the app restarts</option></select><div class="hint muted" style="font-size:12.5px;margin-top:6px">Applies to private browsing and the private folder. Private tabs are closed and cleared when the lock comes due.</div></div>' : "") +
    '<div class="sect">Your data</div><div class="menu-list"><button class="mi" data-s="backup">' + IC.download + '<span>Backup and restore</span></button><button class="mi danger" data-s="wipe">' + IC.trash + '<span>Reset everything</span></button></div>';
  const m = modal({ title: "Settings", body: html, wide: true, actions: [{ label: "Done", cls: "pri" }] });
  bindSeg(m.body, "sTheme", v => { s.theme = v; persist(); applyTheme(); });
  bindSeg(m.body, "sOpen", v => { s.openMode = v; persist(); });
  bindSeg(m.body, "sSplash", v => setSplashChoice(v));
  bindToggle(m.body, "sSplashSound", on => { s.splashSound = on; persist(); });
  bindToggle(m.body, "sPinIcons", on => { s.pinCards = !on; persist(); render(); });
  if (SHOW_NAT) {
    bindToggle(m.body, "sChooser", on => { s.chooser = on; persist(); nat("setChooser", on); });
    bindToggle(m.body, "sDesktop", on => { s.desktop = on; persist(); pushEngine(); });
    bindToggle(m.body, "sAdblock", on => { s.adblock = on; persist(); nat("setAdblock", on); });
    bindToggle(m.body, "sClip", on => { s.clip = on; persist(); });
    bindToggle(m.body, "sPrivPins", on => { s.privPins = on; persist(); if (!on) nat("setStartPriv", ""); });
    bindToggle(m.body, "sPriv", on => { s.showPriv = on; if (!on) lockPriv(); persist(); render(); });
    m.body.querySelector("#sLock").onchange = e => { s.lockWhen = e.target.value; persist(); nat("setLock", s.lockWhen); };
  }
  m.body.addEventListener("click", async e => {
    const b = e.target.closest("[data-s]"); if (!b) return;
    else if (b.dataset.s === "backup") backupDialog();
    else if (b.dataset.s === "wipe") {
      const pn = KD.privateCount();
      if (!(await confirmBox("Reset KlickDock?", "This puts the app back to how it was when you installed it: all " + plural(db.links.filter(l => !isPrivLink(l)).length, "link") + " and " + plural(db.folders.filter(f => f.id !== PRIV).length, "folder") + (pn ? ", the " + plural(pn, "private link") : "") + (vaultExists() ? ", the password vault" : "") + ", the browser tabs, Shield rules and every setting. The app will close. Make a backup first if you might want anything back.", "Reset everything", true))) return;
      if (NATIVE && nat("factoryReset") === true) return;   // Android wipes all the app's data and closes it
      // no app around (a web page), so reset what the page holds
      if (pn) { lockPriv(); lsSet(PKEY, ""); }
      vaultDelete();
      allowEmpty = true;
      withUndo("Everything deleted", () => { db.links = []; db.folders = []; db.trash = []; db.settings = { ...DEFAULTS, introDone: false }; view = { t: "all", id: "" }; query = ""; });
      m.close();
      setTimeout(() => { try { maybeIntro(); } catch (e) {} }, 600);
    }
  });
}
function aboutDialog(){
  const m = modal({ title: "About", body: '<div id="aboutBox"></div>', actions: [{ label: "Done", cls: "pri" }] });
  aboutSection(m.body.querySelector("#aboutBox"));
}
