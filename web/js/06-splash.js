"use strict";
// ---- launch animation: the logo draws itself in, then the library fades up ----
const SPLASH_MS = 5600;
function splashWanted(){
  const s = db.settings;
  if (s.splash === "off") return false;
  return !(s.splashUntil && Date.now() < s.splashUntil);
}
// what the Settings choice shows right now
function splashChoice(){
  const s = db.settings;
  if (s.splash === "off") return "off";
  const left = (s.splashUntil || 0) - Date.now();
  return left > 2 * 864e5 ? "week" : left > 0 ? "day" : "on";
}
function setSplashChoice(v){
  const s = db.settings;
  s.splash = v === "off" ? "off" : "on";
  s.splashUntil = v === "day" ? Date.now() + 864e5 : v === "week" ? Date.now() + 7 * 864e5 : 0;
  persist();
}

// The launch sound is a real recording (launch.mp3 next to index.html): a slow build, one big hit as the name lands, then a warm tail.
// It is decoded first so the picture and the sound start together.
let splashCtx = null, splashSrc = null, splashGain = null;
function splashLoadSound(){
  return new Promise(res => {
    try {
      if (window.__SPLASH_SOUND) { res(window.__SPLASH_SOUND()); return; }
      const AC = window.AudioContext || window.webkitAudioContext; if (!AC) { res(null); return; }
      let ctx; try { ctx = new AC({ latencyHint: "playback" }); } catch (e) { ctx = new AC(); }   // a bigger audio buffer, so a busy page can't make it crackle
      fetch("launch.mp3").then(r => r.arrayBuffer()).then(b => new Promise((ok, no) => ctx.decodeAudioData(b, ok, no)))
        .then(buf => res({ ctx, buf })).catch(() => res(null));
    } catch (e) { res(null); }
  });
}
function splashPlay(s){
  try {
    const { ctx, buf } = s; if (ctx.resume) ctx.resume();
    const src = ctx.createBufferSource(), g = ctx.createGain(); src.buffer = buf;
    const t0 = ctx.currentTime + 0.2;   // start a little ahead so the first audio buffers are ready
    g.gain.setValueAtTime(0, t0); g.gain.linearRampToValueAtTime(0.6, t0 + 0.12);
    src.connect(g); g.connect(ctx.destination); src.start(t0); splashCtx = ctx; splashSrc = src; splashGain = g;
    src.onended = () => { try { ctx.close(); } catch (e) {} if (splashCtx === ctx) { splashCtx = null; splashSrc = null; splashGain = null; } };
  } catch (e) {}
}
function splashStopSound(){
  const c = splashCtx, g = splashGain, s = splashSrc; splashCtx = splashSrc = splashGain = null; if (!c) return;
  try { g.gain.setTargetAtTime(0.0001, c.currentTime, 0.08); setTimeout(() => { try { s.stop(); c.close(); } catch (e) {} }, 400); } catch (e) { try { c.close(); } catch (e2) {} }
}

let splashEl = null;
function showSplash(){
  if (splashEl) return;
  const el = splashEl = document.createElement("div");
  el.className = "splash"; el.setAttribute("aria-hidden", "true");
  const word = "KlickDock".split("").map((c, i) => '<i style="--i:' + i + '" class="' + (i >= 5 ? "ac" : "") + '">' + c + '</i>').join("");
  el.innerHTML = '<div class="sp-glow"></div><div class="sp-glow g2"></div>' +
    '<div class="sp-mid"><div class="sp-tile"><span class="sp-ring"></span><span class="sp-ring r2"></span>' + K_ANIM.replace("<svg ", '<svg class="sp-k" ') + '</div>' +
    '<div class="sp-word">' + word + '</div><div class="sp-line"></div></div><div class="sp-skip">Tap to skip</div>';
  el.classList.add("wait");
  document.body.appendChild(el);
  const box = { close: () => leave(true) };
  modals.push(box);
  let gone = false, t1 = 0;
  function leave(fast){
    if (gone) return; gone = true; clearTimeout(t1);
    el.classList.add(fast ? "fast" : "out");
    if (fast) splashStopSound();
    const k = modals.indexOf(box); if (k >= 0) modals.splice(k, 1);
    setTimeout(() => { el.remove(); splashEl = null; }, fast ? 260 : 420);
  }
  el.addEventListener("pointerdown", () => leave(true));
  const go = s => {
    if (gone) return;
    el.classList.remove("wait");
    if (s) splashPlay(s);
    t1 = setTimeout(() => leave(false), SPLASH_MS);
  };
  if (db.settings.splashSound === false) go(null);
  else { const to = setTimeout(() => go(null), 900); splashLoadSound().then(s => { clearTimeout(to); go(s); }); }
}
window.__splash = () => { if (splashEl) return; showSplash(); };
