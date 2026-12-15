"use strict";
// ---- settings ----
const ENGINES = {
  ddg: ["DuckDuckGo", "https://duckduckgo.com/?q=%s"],
  brave: ["Brave Search", "https://search.brave.com/search?q=%s"],
  google: ["Google", "https://www.google.com/search?q=%s"],
  bing: ["Bing", "https://www.bing.com/search?q=%s"],
  startpage: ["Startpage", "https://www.startpage.com/do/search?q=%s"]
};
function pushEngine(){ const e = ENGINES[db.settings.engine] || ENGINES.ddg; nat("setEngine", e[1]); nat("setDesktop", !!db.settings.desktop); }
function segHtml(id, opts, cur){
  return '<div class="seg full" id="' + id + '">' + opts.map(([k, n]) => '<button type="button" data-v="' + k + '" class="' + (cur === k ? "on" : "") + '">' + n + '</button>').join("") + '</div>';
}
function bindSeg(root, id, fn){
  const el = root.querySelector("#" + id);
  el.onclick = e => { const b = e.target.closest("button"); if (!b) return; el.querySelectorAll("button").forEach(x => x.classList.toggle("on", x === b)); fn(b.dataset.v); };
}
function settingsDialog(){
  const s = db.settings;
  const html =
    '<div class="sect">Appearance</div><div class="fld"><span class="lbl">Theme</span>' + segHtml("sTheme", [["system", "Device"], ["dark", "Dark"], ["light", "Light"]], s.theme) + '</div>' +
    '<div class="fld"><span class="lbl">Layout</span>' + segHtml("sView", [["cards", "Cards"], ["list", "List"], ["grid", "Launcher"]], s.view) + '</div>' +
    '<div class="sect">Opening links</div><div class="fld"><span class="lbl">Tap a link to open it in</span>' + segHtml("sOpen", [["internal", "KlickDepot"], ["external", "Other browser"], ["ask", "Ask"]], s.openMode) + '<span class="hint">A link can have its own choice, set when you edit it.</span></div>' +
    (NATIVE ? toggleHtml("sChooser", "Pick the other browser each time", "Shows Android’s list of browsers instead of using your default", s.chooser) : "") +
    (NATIVE ? '<div class="fld"><label for="sEngine">Search engine for the address bar</label><select class="field" id="sEngine">' + Object.keys(ENGINES).map(k => '<option value="' + k + '"' + (s.engine === k ? " selected" : "") + '>' + ENGINES[k][0] + '</option>').join("") + '</select></div>' : "") +
    (NATIVE ? toggleHtml("sDesktop", "Desktop sites by default", "The built-in browser asks every new tab for the desktop version of a site. A tab’s menu can still switch it back.", s.desktop) : "") +
    (NATIVE ? toggleHtml("sClip", "Offer to save copied links", "Shows a suggestion when you copy a web address and open KlickDepot", s.clip) : "") +
    '<div class="sect">Your data</div><div class="menu-list"><button class="mi" data-s="backup">' + IC.download + '<span>Backup and restore</span></button><button class="mi danger" data-s="wipe">' + IC.trash + '<span>Delete everything</span></button></div>' +
    '<div class="sect">About</div><div id="aboutBox"></div>';
  const m = modal({ title: "Settings", body: html, wide: true, actions: [{ label: "Done", cls: "pri" }] });
  bindSeg(m.body, "sTheme", v => { s.theme = v; persist(); applyTheme(); });
  bindSeg(m.body, "sView", v => { s.view = v; persist(); render(); });
  bindSeg(m.body, "sOpen", v => { s.openMode = v; persist(); });
  if (NATIVE) {
    bindToggle(m.body, "sChooser", on => { s.chooser = on; persist(); });
    bindToggle(m.body, "sDesktop", on => { s.desktop = on; persist(); pushEngine(); });
    bindToggle(m.body, "sClip", on => { s.clip = on; persist(); });
    m.body.querySelector("#sEngine").onchange = e => { s.engine = e.target.value; persist(); pushEngine(); };
  }
  m.body.addEventListener("click", async e => {
    const b = e.target.closest("[data-s]"); if (!b) return;
    if (b.dataset.s === "backup") { m.close(); backupDialog(); }
    else if (b.dataset.s === "wipe") {
      if (!(await confirmBox("Delete everything?", "All " + plural(db.links.length, "link") + " and " + plural(db.folders.length, "folder") + " are removed. Make a backup first if you might want them back.", "Delete everything", true))) return;
      withUndo("Everything deleted", () => { db.links = []; db.folders = []; view = { t: "all", id: "" }; query = ""; });
      m.close();
    }
  });
  aboutSection(m.body.querySelector("#aboutBox"));
}
