// ---- picture editor: move, zoom, rotate, flip, colour and text on a picture ----
function loadImg(src){
  return new Promise((ok, no) => { const im = new Image(); im.onload = () => ok(im); im.onerror = no; im.src = src; });
}
// o: { src, ratio (width / height), outW, mime, title }. Resolves with a data URL, or null when cancelled.
function openImageEditor(o){
  return new Promise(async res => {
    let im;
    try { im = await loadImg(o.src); } catch (e) { toast("That picture can’t be opened"); res(null); return; }
    const W0 = 360, H0 = Math.round(W0 / o.ratio), PW = 720, PH = Math.round(PW / o.ratio);
    const S = { rot: 0, flip: false, zoom: 1, ox: 0, oy: 0, bri: 100, con: 100, sat: 100, texts: [], sel: -1 };
    const COLS = ["#ffffff", "#000000", "#ffb224", "#ff5a5f", "#4cc9f0", "#7bd88f"];
    const html =
      '<div class="ied"><canvas id="iedC" style="--ar:' + (PW / PH) + '" width="' + PW + '" height="' + PH + '"></canvas>' +
      '<div class="ied-row"><button class="btn sm" type="button" data-i="rl">↺ Left</button><button class="btn sm" type="button" data-i="rr">↻ Right</button><button class="btn sm" type="button" data-i="fl">⇋ Flip</button><button class="btn sm" type="button" data-i="rs">Reset</button></div>' +
      '<label class="ied-sl"><span>Zoom</span><input type="range" id="iedZ" min="100" max="600" value="100"></label>' +
      '<label class="ied-sl"><span>Brightness</span><input type="range" id="iedB" min="40" max="180" value="100"></label>' +
      '<label class="ied-sl"><span>Contrast</span><input type="range" id="iedK" min="40" max="180" value="100"></label>' +
      '<label class="ied-sl"><span>Colour</span><input type="range" id="iedS" min="0" max="200" value="100"></label>' +
      '<div class="ied-row"><button class="btn sm" type="button" data-i="addt">+ Add text</button></div>' +
      '<div class="ied-text" id="iedT" hidden><input class="field" id="iedTx" autocomplete="off" placeholder="Your text">' +
      '<label class="ied-sl"><span>Size</span><input type="range" id="iedTs" min="8" max="' + Math.round(H0 * 0.7) + '" value="40"></label>' +
      '<div class="ied-cols" id="iedCols">' + COLS.map(c => '<button type="button" class="ied-c" data-c="' + c + '" style="background:' + c + '" aria-label="Text colour ' + c + '"></button>').join("") + '</div>' +
      '<div class="ied-row"><button class="btn sm" type="button" data-i="tb">Bold</button><button class="btn sm" type="button" data-i="to">Outline</button><button class="btn sm" type="button" data-i="td">Delete text</button></div></div>' +
      '<div class="muted" style="font-size:13px">Drag the picture to move it. Pinch or use Zoom to resize. Drag text to place it.</div></div>';
    let out = null;
    const m = modal({ title: o.title || "Edit picture", body: html, sticky: true, onClose: v => res(v ? out : null),
      actions: [{ label: "Cancel", value: false }, { label: "Done", cls: "pri", value: true, fn: () => { out = render(); } }] });
    const q = s => m.body.querySelector(s), cv = q("#iedC"), g = cv.getContext("2d");
    const dims = () => S.rot % 2 ? [im.naturalHeight, im.naturalWidth] : [im.naturalWidth, im.naturalHeight];
    const kk = () => { const [w, h] = dims(); return Math.max(W0 / w, H0 / h) * S.zoom; };
    function clamp(){
      const [w, h] = dims(), k = kk();
      const mx = Math.max(0, (w * k - W0) / 2), my = Math.max(0, (h * k - H0) / 2);
      S.ox = Math.min(mx, Math.max(-mx, S.ox)); S.oy = Math.min(my, Math.max(-my, S.oy));
    }
    function fontOf(t){ return (t.b ? "800 " : "500 ") + t.size + "px system-ui, sans-serif"; }
    function paint(ctx, scale, guides){
      clamp();
      ctx.save(); ctx.setTransform(scale, 0, 0, scale, 0, 0);
      ctx.fillStyle = "#000"; ctx.fillRect(0, 0, W0, H0);
      ctx.save();
      try { ctx.filter = "brightness(" + S.bri + "%) contrast(" + S.con + "%) saturate(" + S.sat + "%)"; } catch (e) {}
      ctx.translate(W0 / 2 + S.ox, H0 / 2 + S.oy); ctx.rotate(S.rot * Math.PI / 2); if (S.flip) ctx.scale(-1, 1);
      const k = kk(); ctx.scale(k, k);
      ctx.drawImage(im, -im.naturalWidth / 2, -im.naturalHeight / 2);
      ctx.restore();
      ctx.textAlign = "center"; ctx.textBaseline = "middle"; ctx.lineJoin = "round";
      S.texts.forEach((t, i) => {
        ctx.font = fontOf(t);
        if (t.o) { ctx.lineWidth = Math.max(2, t.size / 6); ctx.strokeStyle = t.c === "#000000" ? "#fff" : "#000"; ctx.strokeText(t.s, t.x * W0, t.y * H0); }
        ctx.fillStyle = t.c; ctx.fillText(t.s, t.x * W0, t.y * H0);
        if (guides && i === S.sel) { const w = ctx.measureText(t.s).width + 8, h = t.size * 1.25; ctx.setLineDash([5, 4]); ctx.lineWidth = 1.5; ctx.strokeStyle = "#ffb224"; ctx.strokeRect(t.x * W0 - w / 2, t.y * H0 - h / 2, w, h); ctx.setLineDash([]); }
      });
      ctx.restore();
    }
    const draw = () => paint(g, PW / W0, true);
    function render(){
      const W = o.outW, H = Math.round(W / o.ratio), c = document.createElement("canvas"); c.width = W; c.height = H;
      paint(c.getContext("2d"), W / W0, false);
      return c.toDataURL(o.mime || "image/jpeg", 0.85);
    }
    function syncText(){
      const t = S.texts[S.sel], box = q("#iedT");
      box.hidden = !t; if (!t) return;
      if (document.activeElement !== q("#iedTx")) q("#iedTx").value = t.s;
      q("#iedTs").value = t.size;
      q("#iedCols").querySelectorAll("button").forEach(b => b.classList.toggle("on", b.dataset.c === t.c));
      q('[data-i="tb"]').classList.toggle("on", !!t.b); q('[data-i="to"]').classList.toggle("on", !!t.o);
    }
    const syncSl = () => { q("#iedZ").value = Math.round(S.zoom * 100); q("#iedB").value = S.bri; q("#iedK").value = S.con; q("#iedS").value = S.sat; };
    q("#iedZ").oninput = e => { S.zoom = e.target.value / 100; draw(); };
    q("#iedB").oninput = e => { S.bri = +e.target.value; draw(); };
    q("#iedK").oninput = e => { S.con = +e.target.value; draw(); };
    q("#iedS").oninput = e => { S.sat = +e.target.value; draw(); };
    q("#iedTx").oninput = e => { const t = S.texts[S.sel]; if (t) { t.s = e.target.value || " "; draw(); } };
    q("#iedTs").oninput = e => { const t = S.texts[S.sel]; if (t) { t.size = +e.target.value; draw(); } };
    q("#iedCols").onclick = e => { const b = e.target.closest("button"), t = S.texts[S.sel]; if (!b || !t) return; t.c = b.dataset.c; syncText(); draw(); };
    m.body.addEventListener("click", e => {
      const b = e.target.closest("[data-i]"); if (!b) return;
      const a = b.dataset.i, t = S.texts[S.sel];
      if (a === "rl") S.rot = (S.rot + 3) % 4;
      else if (a === "rr") S.rot = (S.rot + 1) % 4;
      else if (a === "fl") S.flip = !S.flip;
      else if (a === "rs") { Object.assign(S, { rot: 0, flip: false, zoom: 1, ox: 0, oy: 0, bri: 100, con: 100, sat: 100 }); syncSl(); }
      else if (a === "addt") { S.texts.push({ s: "Text", x: 0.5, y: 0.5, size: Math.round(H0 * 0.22), c: "#ffffff", b: true, o: true }); S.sel = S.texts.length - 1; syncText(); const tx = q("#iedTx"); tx.value = "Text"; setTimeout(() => { tx.focus(); tx.select(); }, 30); }
      else if (a === "tb" && t) t.b = !t.b;
      else if (a === "to" && t) t.o = !t.o;
      else if (a === "td" && t) { S.texts.splice(S.sel, 1); S.sel = -1; }
      syncText(); draw();
    });
    // moving the picture or a text, pinching to zoom
    const ptr = new Map(); let drag = null;
    const pos = e => { const r = cv.getBoundingClientRect(); return { x: (e.clientX - r.left) / r.width * W0, y: (e.clientY - r.top) / r.height * H0 }; };
    function hitText(p){
      for (let i = S.texts.length - 1; i >= 0; i--) {
        const t = S.texts[i]; g.font = fontOf(t);
        const w = g.measureText(t.s).width + 16, h = t.size * 1.3;
        if (Math.abs(p.x - t.x * W0) <= w / 2 && Math.abs(p.y - t.y * H0) <= h / 2) return i;
      }
      return -1;
    }
    cv.addEventListener("pointerdown", e => {
      e.preventDefault(); try { cv.setPointerCapture(e.pointerId); } catch (x) {}
      const p = pos(e); ptr.set(e.pointerId, p);
      if (ptr.size === 1) {
        const i = hitText(p);
        if (i >= 0) { S.sel = i; drag = { type: "t" }; } else { if (S.sel >= 0) { S.sel = -1; } drag = { type: "i" }; }
        syncText(); draw();
      } else drag = { type: "z", d: Math.hypot(...(() => { const a = [...ptr.values()]; return [a[0].x - a[1].x, a[0].y - a[1].y]; })()) };
    });
    cv.addEventListener("pointermove", e => {
      if (!ptr.has(e.pointerId)) return;
      const p = pos(e), old = ptr.get(e.pointerId); ptr.set(e.pointerId, p);
      if (ptr.size > 1 && drag && drag.type === "z") {
        const a = [...ptr.values()], d = Math.hypot(a[0].x - a[1].x, a[0].y - a[1].y);
        if (drag.d > 0) S.zoom = Math.min(6, Math.max(1, S.zoom * d / drag.d));
        drag.d = d; syncSl(); draw(); return;
      }
      if (!drag) return;
      if (drag.type === "t") { const t = S.texts[S.sel]; if (t) { t.x = Math.min(1, Math.max(0, t.x + (p.x - old.x) / W0)); t.y = Math.min(1, Math.max(0, t.y + (p.y - old.y) / H0)); } }
      else if (drag.type === "i") { S.ox += p.x - old.x; S.oy += p.y - old.y; }
      draw();
    });
    const up = e => { ptr.delete(e.pointerId); if (!ptr.size) drag = null; else if (ptr.size === 1) drag = { type: "i" }; };
    cv.addEventListener("pointerup", up); cv.addEventListener("pointercancel", up);
    cv.addEventListener("wheel", e => { e.preventDefault(); S.zoom = Math.min(6, Math.max(1, S.zoom * Math.exp(-e.deltaY * 0.0015))); syncSl(); draw(); }, { passive: false });
    draw();
  });
}
