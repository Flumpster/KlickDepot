"use strict";
// ---- password vault: the data, the encryption, the generator, import and export ----
// Local only. Nothing leaves the phone. Built like Bitwarden: a random vault key encrypts the items, and the master password only protects that key.
// Stored in localStorage key "kdv1" (ciphertext only). A second ciphertext copy is kept by the app outside the WebView storage.
const VKEY = "kdv1";
const VAULT = { open: false, key: null, raw: null, data: null, env: null, q: "", tab: "all", busy: Promise.resolve() };
const V_ITER = 600000;
const V_WORDS = "abandon ability able about above absent absorb abstract absurd abuse access accident account accuse achieve acid acoustic acquire across act action actor actress actual adapt add addict address adjust admit adult advance advice aerobic affair afford afraid again age agent agree ahead aim air airport aisle alarm album alcohol alert alien all alley allow almost alone alpha already also alter always amateur amazing among amount amused analyst anchor ancient anger angle angry animal ankle announce annual another answer antenna antique anxiety any apart apology appear apple approve april arch arctic area arena argue arm armed armor army around arrange arrest arrive arrow art artefact artist artwork ask aspect assault asset assist assume asthma athlete atom attack attend attitude attract auction audit august aunt author auto autumn average avocado avoid awake aware away awesome awful awkward axis baby bachelor bacon badge bag balance balcony ball bamboo banana banner bar barely bargain barrel base basic basket battle beach bean beauty because become beef before begin behave behind believe below belt bench benefit best betray better between beyond bicycle bid bike bind biology bird birth bitter black blade blame blanket blast bleak bless blind blood blossom blouse blue blur blush board boat body boil bomb bone bonus book boost border boring borrow boss bottom bounce box boy bracket brain brand brass brave bread breeze brick bridge brief bright bring brisk broccoli broken bronze broom brother brown brush bubble buddy budget buffalo build bulb bulk bullet bundle bunker burden burger burst bus business busy butter buyer buzz cabbage cabin cable cactus cage cake call calm camera camp can canal cancel candy cannon canoe canvas canyon capable capital captain car carbon card cargo carpet carry cart case cash casino castle casual cat catalog catch category cattle caught cause caution cave ceiling celery cement census century cereal certain chair chalk champion change chaos chapter charge chase chat cheap check cheese chef cherry chest chicken chief child chimney choice choose chronic chuckle chunk churn cigar cinnamon circle citizen city civil claim clap clarify claw clay clean clerk clever click client cliff climb clinic clip clock clog close cloth cloud clown club clump cluster clutch coach coast coconut code coffee coil coin collect color column combine come comfort comic common company concert conduct confirm congress connect consider control convince cook cool copper copy coral core corn correct cost cotton couch country couple course cousin cover coyote crack cradle craft cram crane crash crater crawl crazy cream credit creek crew cricket crime crisp critic crop cross crouch crowd crucial cruel cruise crumble crunch crush cry crystal cube culture cup cupboard curious current curtain curve cushion custom cute cycle dad damage damp dance danger daring dash daughter dawn day deal debate debris decade december decide decline decorate decrease deer defense define defy degree delay deliver demand demise denial dentist deny depart depend deposit depth deputy derive describe desert design desk despair destroy detail detect develop device devote diagram dial diamond diary dice diesel diet differ digital dignity dilemma dinner dinosaur direct dirt disagree discover disease dish dismiss disorder display distance divert divide divorce dizzy doctor document dog doll dolphin domain donate donkey donor door dose double dove draft dragon drama drastic draw dream dress drift drill drink drip drive drop drum dry duck dumb dune during dust dutch duty dwarf dynamic eager eagle early earn earth easily east easy echo ecology economy edge edit educate effort egg eight either elbow elder electric elegant element elephant elevator elite else embark embody embrace emerge emotion employ empower empty enable enact end endless endorse enemy energy enforce engage engine enhance enjoy enlist enough enrich enroll ensure enter entire entry envelope episode equal equip era erase erode erosion error erupt escape essay essence estate eternal ethics evidence evil evoke evolve exact example excess exchange excite exclude excuse execute exercise exhaust exhibit exile exist exit exotic expand expect expire explain expose express extend extra eye eyebrow fabric face faculty fade faint faith fall false fame family famous fan fancy fantasy farm fashion fat fatal father fatigue fault favorite feature february federal fee feed feel female fence festival fetch fever few fiber fiction field figure file film filter final find fine finger finish fire firm first fiscal fish fit fitness fix flag flame flash flat flavor flee flight flip float flock floor flower fluid flush fly foam focus fog foil fold follow food foot force forest forget fork fortune forum forward fossil foster found fox fragile frame frequent fresh friend fringe frog front frost frown frozen fruit fuel fun funny furnace fury future gadget gain galaxy gallery game gap garage garbage garden garlic garment gas gasp gate gather gauge gaze general genius genre gentle genuine gesture ghost giant gift giggle ginger giraffe girl give glad glance glare glass glide glimpse globe gloom glory glove glow glue goat goddess gold good goose gorilla gospel gossip govern gown grab grace grain grant grape grass gravity great green grid grief grit grocery group grow grunt guard guess guide guilt guitar gun gym habit hair half hammer hamster hand happy harbor hard harsh harvest hat have hawk hazard head health heart heavy hedgehog height hello helmet help hen hero hidden high hill hint hip hire history hobby hockey hold hole holiday hollow home honey hood hope horn horror horse hospital host hotel hour hover hub huge human humble humor hundred hungry hunt hurdle hurry hurt husband hybrid ice icon idea identify idle ignore ill illegal illness image imitate immense immune impact impose improve impulse inch include income increase index indicate indoor industry infant inflict inform inhale inherit initial inject injury inmate inner innocent input inquiry insane insect inside inspire install intact interest into invest invite involve iron island isolate issue item ivory jacket jaguar jar jazz jealous jeans jelly jewel job join joke journey joy judge juice jump jungle junior junk just kangaroo keen keep ketchup key kick kid kidney kind kingdom kiss kit kitchen kite kitten kiwi knee knife knock know lab label labor ladder lady lake lamp language laptop large later latin laugh laundry lava law lawn lawsuit layer lazy leader leaf learn leave lecture left leg legal legend leisure lemon lend length lens leopard lesson letter level liar liberty library license life lift light like limb limit link lion liquid list little live lizard load loan lobster local lock logic lonely long loop lottery loud lounge love loyal lucky luggage lumber lunar lunch luxury lyrics machine mad magic magnet maid mail main major make mammal man manage mandate mango mansion manual maple marble march margin marine market marriage mask mass master match material math matrix matter maximum maze meadow mean measure meat mechanic medal media melody melt member memory mention menu mercy merge merit merry mesh message metal method middle midnight milk million mimic mind minimum minor minute miracle mirror misery miss mistake mix mixed mixture mobile model modify mom moment monitor monkey monster month moon moral more morning mosquito mother motion motor mountain mouse move movie much muffin mule multiply muscle museum mushroom music must mutual myself mystery myth naive name napkin narrow nasty nation nature near neck need negative neglect neither nephew nerve nest net network neutral never news next nice night noble noise nominee noodle normal north nose notable note nothing notice novel now nuclear number nurse nut oak obey object oblige obscure observe obtain obvious occur ocean october odor off offer office often oil okay old olive olympic omit once one onion online only open opera opinion oppose option orange orbit orchard order ordinary organ orient original orphan ostrich other outdoor outer output outside oval oven over own owner oxygen oyster ozone pact paddle page pair palace palm panda panel panic panther paper parade parent park parrot party pass patch path patient patrol pattern pause pave payment peace peanut pear peasant pelican pen penalty pencil people pepper perfect permit person pet phone photo phrase physical piano picnic picture piece pig pigeon pill pilot pink pioneer pipe pistol pitch pizza place planet plastic plate play please pledge pluck plug plunge poem poet point polar pole police pond pony pool popular portion position possible post potato pottery poverty powder power practice praise predict prefer prepare present pretty prevent price pride primary print priority prison private prize problem process produce profit program project promote proof property prosper protect proud provide public pudding pull pulp pulse pumpkin punch pupil puppy purchase purity purpose purse push put puzzle pyramid quality quantum quarter question quick quit quiz quote rabbit raccoon race rack radar radio rail rain raise rally ramp ranch random range rapid rare rate rather raven raw razor ready real reason rebel rebuild recall receive recipe record recycle reduce reflect reform refuse region regret regular reject relax release relief rely remain remember remind remove render renew rent reopen repair repeat replace report require rescue resemble resist resource response result retire retreat return reunion reveal review reward rhythm rib ribbon rice rich ride ridge rifle right rigid ring riot ripple risk ritual rival river road roast robot robust rocket romance roof rookie room rose rotate rough round route royal rubber rude rug rule run runway rural sad saddle sadness safe sail salad salmon salon salt salute same sample sand satisfy satoshi sauce sausage save say scale scan scare scatter scene scheme school science scissors scorpion scout scrap screen script scrub sea search season seat second secret section security seed seek segment select sell seminar senior sense sentence series service session settle setup seven shadow shaft shallow share shed shell sheriff shield shift shine ship shiver shock shoe shoot shop short shoulder shove shrimp shrug shuffle shy sibling sick side siege sight sign silent silk silly silver similar simple since sing siren sister situate six size skate sketch ski skill skin skirt skull slab slam sleep slender slice slide slight slim slogan slot slow slush small smart smile smoke smooth snack snake snap sniff snow soap soccer social sock soda soft solar soldier solid solution solve someone song soon sorry sort soul sound soup source south space spare spatial spawn speak special speed spell spend sphere spice spider spike spin spirit split spoil sponsor spoon sport spot spray spread spring spy square squeeze squirrel stable stadium staff stage stairs stamp stand start state stay steak steel stem step stereo stick still sting stock stomach stone stool story stove strategy street strike strong struggle student stuff stumble style subject submit subway success such sudden suffer sugar suggest suit summer sun sunny sunset super supply supreme sure surface surge surprise surround survey suspect sustain swallow swamp swap swarm swear sweet swift swim swing switch sword symbol symptom syrup system table tackle tag tail talent talk tank tape target task taste tattoo taxi teach team tell ten tenant tennis tent term test text thank that theme then theory there they thing this thought three thrive throw thumb thunder ticket tide tiger tilt timber time tiny tip tired tissue title toast tobacco today toddler toe together toilet token tomato tomorrow tone tongue tonight tool tooth top topic topple torch tornado tortoise toss total tourist toward tower town toy track trade traffic tragic train transfer trap trash travel tray treat tree trend trial tribe trick trigger trim trip trophy trouble truck true truly trumpet trust truth try tube tuition tumble tuna tunnel turkey turn turtle twelve twenty twice twin twist two type typical ugly umbrella unable unaware uncle uncover under undo unfair unfold unhappy uniform unique unit universe unknown unlock until unusual unveil update upgrade uphold upon upper upset urban urge usage use used useful useless usual utility vacant vacuum vague valid valley valve van vanish vapor various vast vault vehicle velvet vendor venture venue verb verify version very vessel veteran viable vibrant vicious victory video view village vintage violin virtual virus visa visit visual vital vivid vocal voice void volcano volume vote voyage wage wagon wait walk wall walnut want warfare warm warrior wash wasp waste water wave way wealth weapon wear weasel weather web wedding weekend weird welcome west wet whale what wheat wheel when where whip whisper wide width wife wild will win window wine wing wink winner winter wire wisdom wise wish witness wolf woman wonder wood wool word work world worry worth wrap wreck wrestle wrist write wrong yard year yellow you young youth zebra zero zone zoo".split(" ");

// ---- random helpers ----
function randInt(n){
  const lim = Math.floor(4294967296 / n) * n, a = new Uint32Array(1);
  do crypto.getRandomValues(a); while (a[0] >= lim);
  return a[0] % n;
}
function shuffle(a){ for (let i = a.length - 1; i > 0; i--) { const j = randInt(i + 1); [a[i], a[j]] = [a[j], a[i]]; } return a; }

// ---- generator ----
const GEN_DEFAULT = { mode: "password", len: 18, upper: true, lower: true, digits: true, symbols: true, minDigits: 1, minSymbols: 1, ambiguous: false, words: 4, sep: "-", cap: true, num: false, utype: "plus", uemail: "", udomain: "", ucap: true, unum: true };
function genPassword(o){
  o = Object.assign({}, GEN_DEFAULT, o || {});
  const amb = /[Il1O0o]/g;
  const sets = [];
  const mk = (on, s, min) => { if (!on) return; s = o.ambiguous ? s.replace(amb, "") : s; sets.push({ s, min }); };
  mk(o.upper, "ABCDEFGHIJKLMNOPQRSTUVWXYZ", 1); mk(o.lower, "abcdefghijklmnopqrstuvwxyz", 1);
  mk(o.digits, "0123456789", Math.max(1, o.minDigits | 0)); mk(o.symbols, "!@#$%^&*()-_=+[]{};:,.?", Math.max(1, o.minSymbols | 0));
  if (!sets.length) sets.push({ s: "abcdefghijklmnopqrstuvwxyz", min: 1 });
  const len = Math.max(sets.reduce((n, x) => n + x.min, 0), Math.min(128, Math.max(4, o.len | 0)));
  const all = sets.map(x => x.s).join("");
  const out = [];
  sets.forEach(x => { for (let i = 0; i < x.min; i++) out.push(x.s[randInt(x.s.length)]); });
  while (out.length < len) out.push(all[randInt(all.length)]);
  return shuffle(out).join("");
}
function genPassphrase(o){
  o = Object.assign({}, GEN_DEFAULT, o || {});
  const n = Math.max(3, Math.min(12, o.words | 0));
  const w = [];
  for (let i = 0; i < n; i++) { let x = V_WORDS[randInt(V_WORDS.length)]; if (o.cap) x = x[0].toUpperCase() + x.slice(1); w.push(x); }
  if (o.num) { const i = randInt(n); w[i] += String(randInt(10)); }
  return w.join(o.sep == null ? "-" : o.sep);
}
function genUsername(o){
  const abc = "abcdefghijklmnopqrstuvwxyz0123456789"; let r = ""; for (let i = 0; i < 8; i++) r += abc[randInt(abc.length)];
  const em = String(o.uemail || "").trim(), at = em.lastIndexOf("@"), dom = String(o.udomain || "").trim().replace(/^@/, "");
  if (o.utype === "plus") return at > 0 && at < em.length - 1 ? em.slice(0, at) + "+" + r + em.slice(at) : "";
  if (o.utype === "catch") return dom ? r + "@" + dom : "";
  let w = V_WORDS[randInt(V_WORDS.length)]; if (o.ucap) w = w[0].toUpperCase() + w.slice(1);
  return w + (o.unum ? String(1000 + randInt(9000)) : "");
}
function generate(o){ o = Object.assign({}, GEN_DEFAULT, o || {}); return o.mode === "user" ? genUsername(o) : o.mode === "phrase" ? genPassphrase(o) : genPassword(o); }
// A rough strength guess in bits: the size of the character pool to the power of the length, or 11 bits a word for passphrases.
function entropyBits(pw, o){
  if (o && o.mode === "phrase") return Math.round(Math.max(3, o.words | 0) * Math.log2(V_WORDS.length) + (o.num ? 3.3 : 0));
  let pool = 0;
  if (/[a-z]/.test(pw)) pool += 26; if (/[A-Z]/.test(pw)) pool += 26; if (/[0-9]/.test(pw)) pool += 10; if (/[^A-Za-z0-9]/.test(pw)) pool += 24;
  if (!pool) return 0;
  let bits = pw.length * Math.log2(pool);
  if (/^(.)\1+$/.test(pw) || /^(?:password|qwerty|123456|letmein|admin)/i.test(pw)) bits = Math.min(bits, 12);
  return Math.round(bits);
}
// Four steps, filled up to the level: Weak 1, Fair 2, Good 3, Strong 4.
function meterBar(name){ const n = ["Weak", "Fair", "Good", "Strong"].indexOf(name) + 1; let h = '<i class="vm l' + n + '">'; for (let i = 1; i <= 4; i++) h += '<b' + (i <= n ? ' class="on"' : '') + '></b>'; return h + '</i>'; }
function strengthOf(bits){ return bits < 40 ? ["Weak", "bad"] : bits < 60 ? ["Fair", "warn"] : bits < 80 ? ["Good", "good"] : ["Strong", "ok"]; }

// ---- encryption (PBKDF2 then AES-GCM, done by the browser's own crypto) ----
async function vMaster(pw, salt, iter){ return passKey(pw, salt, iter); }
async function vEnc(key, text){
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, typeof text === "string" ? new TextEncoder().encode(text) : text));
  return { iv: b64(iv), data: b64(ct) };
}
async function vDec(key, o, raw){
  const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv: unb64(o.iv) }, key, unb64(o.data));
  return raw ? new Uint8Array(pt) : new TextDecoder().decode(pt);
}
const vImport = raw => crypto.subtle.importKey("raw", raw, "AES-GCM", false, ["encrypt", "decrypt"]);

function vaultEnvRead(){
  let t = lsGet(VKEY, "");
  if (!t) { const m = nat("vaultLoad"); if (typeof m === "string" && m) { t = m; lsSet(VKEY, t); } }
  try { const e = t && JSON.parse(t); return e && e.v === 1 && e.wrap && e.data ? e : null; } catch (e) { return null; }
}
const vaultExists = () => !!vaultEnvRead();
function vaultWrite(env){
  VAULT.env = env;
  const t = JSON.stringify(env);
  lsSet(VKEY, t); nat("vaultMirror", t);
}
// Saves the items. Writes are queued so two quick edits can't cross.
function vaultSave(){
  VAULT.busy = VAULT.busy.then(async () => {
    if (!VAULT.open) return;
    const env = Object.assign({}, VAULT.env, { data: await vEnc(VAULT.key, JSON.stringify(VAULT.data)) });
    vaultWrite(env);
    vaultPush();
  }).catch(() => toast("Couldn’t save the vault"));
  return VAULT.busy;
}
async function vaultCreate(pw){
  const salt = crypto.getRandomValues(new Uint8Array(16)), raw = crypto.getRandomValues(new Uint8Array(32));
  const mk = await vMaster(pw, salt, V_ITER);
  VAULT.raw = raw; VAULT.key = await vImport(raw);
  VAULT.data = { folders: [], items: [] };
  const env = { v: 1, kdf: "PBKDF2-SHA256", iter: V_ITER, salt: b64(salt), wrap: await vEnc(mk, raw), quick: null, data: await vEnc(VAULT.key, JSON.stringify(VAULT.data)) };
  VAULT.open = true; vaultWrite(env); vaultPush();
}
async function vaultOpenWith(raw, env){
  const key = await vImport(raw);
  const data = JSON.parse(await vDec(key, env.data));
  if (!data || !Array.isArray(data.items)) throw new Error("bad");
  data.folders = data.folders || [];
  VAULT.raw = raw; VAULT.key = key; VAULT.data = data; VAULT.env = env; VAULT.open = true;
  vaultPush(); vaultTouch();
}
async function vaultUnlockPw(pw){
  const env = vaultEnvRead(); if (!env) return false;
  try {
    const mk = await vMaster(pw, unb64(env.salt), env.iter || V_ITER);
    const raw = await vDec(mk, env.wrap, true);
    await vaultOpenWith(raw, env);
    return true;
  } catch (e) { return false; }
}
async function vaultUnlockQuick(){
  const env = vaultEnvRead(); if (!env || !env.quick) return false;
  const r = await ask("vaultQuickGet", [env.quick], null, 120000);
  if (!r || !r.raw) return false;
  try { await vaultOpenWith(unb64(r.raw), env); return true; } catch (e) { return false; }
}
async function vaultCheckPw(pw){
  try { const mk = await vMaster(pw, unb64(VAULT.env.salt), VAULT.env.iter || V_ITER); await vDec(mk, VAULT.env.wrap, true); return true; } catch (e) { return false; }
}
async function vaultChangePw(pw){
  const salt = crypto.getRandomValues(new Uint8Array(16)), mk = await vMaster(pw, salt, V_ITER);
  vaultWrite(Object.assign({}, VAULT.env, { iter: V_ITER, salt: b64(salt), wrap: await vEnc(mk, VAULT.raw) }));
}
async function vaultQuickOn(){
  const r = await ask("vaultQuickSet", [b64(VAULT.raw)], null, 120000);
  if (!r || !r.blob) return r && r.err ? r.err : "cancelled";
  vaultWrite(Object.assign({}, VAULT.env, { quick: r.blob }));
  return "ok";
}
function vaultQuickOff(){ nat("vaultQuickClear"); vaultWrite(Object.assign({}, VAULT.env, { quick: null })); }
function vaultLock(){ VAULT.page = "home"; VAULT.sub = "";
  if (!VAULT.open) return;
  document.querySelectorAll(".vedit").forEach(x => x.remove());
  VAULT.open = false; VAULT.key = null; VAULT.raw = null; VAULT.data = null; VAULT.q = "";
  nat("vaultClear");
  if (window.vaultDraw) vaultDraw();
}
// ---- vault in backups: only the locked vault goes in, still behind its own master password ----
async function vaultBackupEnv(){
  try { await VAULT.busy; } catch (e) {}
  const e = vaultEnvRead(); if (!e) return null;
  const c = Object.assign({}, e); delete c.quick;   // the quick-unlock key belongs to this phone only
  return c;
}
async function vaultRestore(env){
  if (!env || env.v !== 1 || !env.wrap || !env.data) return "bad";
  if (vaultExists()) {
    const r = await new Promise(res => modal({ title: "Passwords in this backup", body: '<p class="muted" style="margin:6px 0">This backup has a password vault and you already have one on this phone. Replace yours with the one in the backup, or keep yours?</p>',
      actions: [{ label: "Keep mine", value: "keep" }, { label: "Replace mine", value: "replace", cls: "danger" }], cancelValue: "keep", onClose: res }));
    if (r !== "replace") return "kept";
  }
  try { await VAULT.busy; } catch (e) {}
  VAULT.open = false; VAULT.key = null; VAULT.raw = null; VAULT.data = null;
  nat("vaultQuickClear"); nat("vaultClear");
  vaultWrite(env);
  render();
  return "restored";
}
// ---- filter chips: one row only, the ones that don't fit fold into a +N chip that opens a small list ----
function vFitChips(){
  const box = document.querySelector("#content .vchips"); if (!box) return;
  box.querySelectorAll(".vtx").forEach(x => x.remove());
  const ch = [...box.querySelectorAll(".tagpill")];
  ch.forEach(c => c.classList.remove("fit-hide"));
  const cs = getComputedStyle(box), room = box.clientWidth - parseFloat(cs.paddingLeft) - parseFloat(cs.paddingRight), gap = parseFloat(cs.columnGap) || 6;
  const width = () => ch.filter(c => !c.classList.contains("fit-hide")).reduce((n, c, i) => n + c.offsetWidth + (i ? gap : 0), 0);
  if (ch.length < 2 || width() <= room) return;
  const chip = document.createElement("button");
  chip.type = "button"; chip.className = "tagpill vtx"; box.appendChild(chip);
  let n = 0;
  for (let k = ch.length - 1; k >= 1; k--) {
    if (ch[k].classList.contains("on")) continue;
    ch[k].classList.add("fit-hide"); n++; chip.textContent = "+" + n;
    if (width() + gap + chip.offsetWidth <= room) break;
  }
}
let vChipPop = false;
document.addEventListener("click", e => {
  const was = vChipPop; vChipPop = false;
  const x = e.target.closest && e.target.closest(".vtx"); if (!x || was) return;
  e.stopPropagation(); e.preventDefault();
  const pop = document.createElement("div"); pop.className = "tagpop";
  x.parentElement.querySelectorAll(".tagpill.fit-hide").forEach(t => { const c = t.cloneNode(true); c.classList.remove("fit-hide"); pop.appendChild(c); });
  document.body.appendChild(pop);
  const r = x.getBoundingClientRect();
  let top = r.bottom + 6; if (top + pop.offsetHeight > window.innerHeight - 8) top = Math.max(8, r.top - pop.offsetHeight - 6);
  pop.style.top = top + "px"; pop.style.left = Math.max(8, Math.min(r.left, window.innerWidth - pop.offsetWidth - 8)) + "px";
  vChipPop = true;
}, true);

function vaultDelete(){
  VAULT.open = false; VAULT.key = null; VAULT.raw = null; VAULT.data = null; VAULT.env = null;
  nat("vaultQuickClear"); nat("vaultClear"); nat("vaultMirror", "");
  try { localStorage.removeItem(VKEY); } catch (e) {}
}

// ---- items (Bitwarden types: 1 login, 2 secure note, 3 card, 4 identity) ----
const V_TYPES = { 1: "Login", 2: "Secure note", 3: "Card", 4: "Identity" };
function vItem(type){
  const t = now();
  const it = { id: uid() + uid(), type, name: "", notes: "", fav: false, folder: "", created: t, updated: t };
  if (type === 1) it.login = { username: "", password: "", totp: "", uris: [] };
  if (type === 3) it.card = { holder: "", brand: "", number: "", month: "", year: "", code: "" };
  if (type === 4) it.identity = {};
  return it;
}
function vHost(u){
  try { u = String(u || "").trim(); if (!u) return ""; if (!/^[a-z][a-z0-9+.-]*:/i.test(u)) u = "https://" + u; return new URL(u).hostname.replace(/^www\./, "").toLowerCase(); } catch (e) { return ""; }
}
function vHostMatch(page, item){
  const p = vHost(page); if (!p) return false;
  return ((item.login && item.login.uris) || []).some(u => { const h = vHost(u); return h && (p === h || p.endsWith("." + h)); });
}
function vLogins(){ return VAULT.data ? VAULT.data.items.filter(i => i.type === 1) : []; }
// The list the browser gets for autofill: only while the vault is open, only in memory.
function vaultPush(){
  if (!VAULT.open || !VAULT.data) return;
  const list = vLogins().filter(i => i.login && i.login.password && i.login.uris.length).map(i => ({ id: i.id, n: i.name, u: i.login.username, p: i.login.password, h: i.login.uris.map(vHost).filter(Boolean), t: i.login.totp || "" }));
  nat("vaultPush", JSON.stringify(list)); vaultOpts();
}
// The autofill and screen capture choices the app side needs (no passwords in here).
function vaultOpts(){ const s = db.settings; nat("vaultOpts", JSON.stringify({ totp: s.vaultTotp !== false, ask: s.vaultAsk !== false, match: s.vaultMatch || "base", block: s.vaultBlock || [], cap: s.vaultCap !== false })); }
// "Sync" has no server here. It writes the safety copy again (still locked) and notes the time.
function vaultSync(){
  if (!VAULT.env) return;
  vaultWrite(VAULT.env); db.settings.vaultSynced = now(); persist();
  const t = document.querySelector("#vsSyncT"); if (t) t.textContent = "Last sync: " + new Date(db.settings.vaultSynced).toLocaleString([], { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });
  toast("Backup copy saved");
}
// Pull down at the top of the vault pages to sync.
(function(){ let y0 = null, x0 = 0; const box = () => document.querySelector("#content .vmain") || document.querySelector("#content");
  document.addEventListener("touchstart", e => { const c = box(); y0 = (view.t === "vault" && VAULT.open && db.settings.vaultSyncR === true && c && c.scrollTop <= 0 && !e.target.closest(".modal, .vnav, textarea, select, input")) ? e.touches[0].clientY : null; x0 = e.touches[0].clientX; }, { passive: true });
  document.addEventListener("touchend", e => { const c = box(); if (y0 != null && c && c.scrollTop <= 0 && e.changedTouches[0].clientY - y0 > 170 && Math.abs(e.changedTouches[0].clientX - x0) < 60) vaultSync(); y0 = null; }, { passive: true });
})();
function vaultTouch(){ VAULT.openedAt = now(); }

// ---- TOTP (the 6 digit codes) ----
function b32dec(s){
  const A = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"; s = s.replace(/[\s=-]/g, "").toUpperCase();
  let bits = "", out = [];
  for (const c of s) { const v = A.indexOf(c); if (v < 0) return null; bits += v.toString(2).padStart(5, "0"); }
  for (let i = 0; i + 8 <= bits.length; i += 8) out.push(parseInt(bits.slice(i, i + 8), 2));
  return new Uint8Array(out);
}
function totpParse(s){
  s = String(s || "").trim(); if (!s) return null;
  let secret = s, digits = 6, period = 30, algo = "SHA-1";
  if (/^otpauth:/i.test(s)) {
    try {
      const u = new URL(s), q = u.searchParams;
      secret = q.get("secret") || ""; digits = parseInt(q.get("digits") || "6", 10) || 6; period = parseInt(q.get("period") || "30", 10) || 30;
      const a = (q.get("algorithm") || "SHA1").toUpperCase(); algo = a === "SHA256" ? "SHA-256" : a === "SHA512" ? "SHA-512" : "SHA-1";
    } catch (e) { return null; }
  } else if (/^steam:/i.test(s)) return null;
  const key = b32dec(secret); if (!key || !key.length) return null;
  return { key, digits, period, algo };
}
async function totpCode(cfg, at){
  const step = Math.floor((at || now()) / 1000 / cfg.period), msg = new Uint8Array(8);
  let c = step; for (let i = 7; i >= 0; i--) { msg[i] = c & 255; c = Math.floor(c / 256); }
  const k = await crypto.subtle.importKey("raw", cfg.key, { name: "HMAC", hash: cfg.algo }, false, ["sign"]);
  const h = new Uint8Array(await crypto.subtle.sign("HMAC", k, msg));
  const o = h[h.length - 1] & 15;
  const bin = ((h[o] & 127) << 24) | (h[o + 1] << 16) | (h[o + 2] << 8) | h[o + 3];
  return String(bin % Math.pow(10, cfg.digits)).padStart(cfg.digits, "0");
}

// ---- Bitwarden files: JSON in and out, CSV in ----
function vaultToBw(){
  const D = VAULT.data;
  return { encrypted: false, folders: D.folders.map(f => ({ id: f.id, name: f.name })), items: D.items.map(i => {
    const o = { id: i.id, organizationId: null, folderId: i.folder || null, type: i.type, reprompt: i.reprompt ? 1 : 0, name: i.name, notes: i.notes || null, favorite: !!i.fav, collectionIds: null, revisionDate: new Date(i.updated).toISOString(), creationDate: new Date(i.created).toISOString(), deletedDate: null };
    if (i.fields) o.fields = i.fields;
    if (i.type === 1) o.login = { uris: i.login.uris.map(u => ({ match: null, uri: u })), username: i.login.username || null, password: i.login.password || null, totp: i.login.totp || null };
    if (i.type === 2) o.secureNote = { type: 0 };
    if (i.type === 3) o.card = { cardholderName: i.card.holder || null, brand: i.card.brand || null, number: i.card.number || null, expMonth: i.card.month || null, expYear: i.card.year || null, code: i.card.code || null };
    if (i.type === 4) o.identity = i.identity || {};
    return o;
  }) };
}
function vaultFromBw(j){
  const out = { folders: [], items: [] };
  const fmap = {};
  (j.folders || []).forEach(f => { const id = uid(); fmap[f.id] = id; out.folders.push({ id, name: String(f.name || "Folder") }); });
  (j.items || []).forEach(b => {
    if (!b || b.deletedDate) return;
    const type = [1, 2, 3, 4].includes(b.type) ? b.type : 2;
    const it = vItem(type);
    it.name = String(b.name || ""); it.notes = String(b.notes || ""); it.fav = !!b.favorite; it.folder = fmap[b.folderId] || "";
    const t1 = Date.parse(b.creationDate), t2 = Date.parse(b.revisionDate);
    if (t1) it.created = t1; if (t2) it.updated = t2;
    if (Array.isArray(b.fields) && b.fields.length) it.fields = b.fields.map(f => ({ name: String(f.name || ""), value: String(f.value == null ? "" : f.value), type: f.type | 0 }));
    if (type === 1 && b.login) it.login = { username: String(b.login.username || ""), password: String(b.login.password || ""), totp: String(b.login.totp || ""), uris: (b.login.uris || []).map(u => String(u && u.uri || "")).filter(Boolean) };
    if (type === 3 && b.card) it.card = { holder: String(b.card.cardholderName || ""), brand: String(b.card.brand || ""), number: String(b.card.number || ""), month: String(b.card.expMonth || ""), year: String(b.card.expYear || ""), code: String(b.card.code || "") };
    if (type === 4) it.identity = b.identity || {};
    if (b.reprompt) it.reprompt = 1;
    out.items.push(it);
  });
  return out;
}
function csvParse(t){
  const rows = []; let row = [], f = "", q = false;
  t = t.replace(/^\uFEFF/, "");
  for (let i = 0; i < t.length; i++) {
    const c = t[i];
    if (q) { if (c === '"') { if (t[i + 1] === '"') { f += '"'; i++; } else q = false; } else f += c; }
    else if (c === '"') q = true;
    else if (c === ",") { row.push(f); f = ""; }
    else if (c === "\n" || c === "\r") { if (c === "\r" && t[i + 1] === "\n") i++; row.push(f); f = ""; if (row.length > 1 || row[0] !== "") rows.push(row); row = []; }
    else f += c;
  }
  if (f !== "" || row.length) { row.push(f); rows.push(row); }
  return rows;
}
// Bitwarden CSV, and the CSV that Chrome, Edge, Firefox and most other managers export (name, url, username, password).
function vaultFromCsv(text){
  const rows = csvParse(text); if (rows.length < 2) return null;
  const head = rows[0].map(h => h.trim().toLowerCase());
  const col = (...n) => { for (const x of n) { const i = head.indexOf(x); if (i >= 0) return i; } return -1; };
  const cName = col("name", "title"), cUrl = col("login_uri", "url", "website", "web site", "login url"), cUser = col("login_username", "username", "login", "user name", "login name"), cPass = col("login_password", "password"), cNote = col("notes", "note", "extra", "comments"), cTotp = col("login_totp", "totp", "otpauth"), cFolder = col("folder", "grouping"), cFav = col("favorite"), cType = col("type");
  if (cPass < 0 && cName < 0) return null;
  const out = { folders: [], items: [] }, fm = {};
  rows.slice(1).forEach(r => {
    const g = i => i >= 0 && r[i] != null ? r[i].trim() : "";
    const type = g(cType).toLowerCase() === "note" || g(cType).toLowerCase() === "securenote" ? 2 : 1;
    const it = vItem(type);
    const url = g(cUrl);
    it.name = g(cName) || vHost(url) || "(no name)"; it.notes = cNote >= 0 && r[cNote] ? r[cNote] : ""; it.fav = g(cFav) === "1" || g(cFav).toLowerCase() === "true";
    if (type === 1) it.login = { username: g(cUser), password: cPass >= 0 && r[cPass] != null ? r[cPass] : "", totp: g(cTotp), uris: url ? url.split(/[\s]+/).filter(Boolean) : [] };
    const fn = g(cFolder);
    if (fn) { if (!fm[fn]) { fm[fn] = uid(); out.folders.push({ id: fm[fn], name: fn }); } it.folder = fm[fn]; }
    if (type === 2 || it.name || (it.login && (it.login.username || it.login.password))) out.items.push(it);
  });
  return out;
}
// Bitwarden's own "password protected" export: EncString type 2 (AES-256-CBC with an HMAC), key from PBKDF2 stretched with HKDF.
async function bwKeys(pw, saltStr, iter){
  const km = await crypto.subtle.importKey("raw", new TextEncoder().encode(pw), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", salt: new TextEncoder().encode(saltStr), iterations: iter, hash: "SHA-256" }, km, 256);
  const hk = await crypto.subtle.importKey("raw", bits, "HKDF", false, ["deriveBits"]);
  const part = async info => crypto.subtle.deriveBits({ name: "HKDF", hash: "SHA-256", salt: new Uint8Array(0), info: new TextEncoder().encode(info) }, hk, 256);
  const encRaw = await part("enc"), macRaw = await part("mac");
  return { enc: await crypto.subtle.importKey("raw", encRaw, "AES-CBC", false, ["encrypt", "decrypt"]), mac: await crypto.subtle.importKey("raw", macRaw, { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]) };
}
const catU8 = (a, b) => { const o = new Uint8Array(a.length + b.length); o.set(a); o.set(b, a.length); return o; };
async function bwDecrypt(keys, s){
  const m = /^2\.([^|]+)\|([^|]+)\|([^|]+)$/.exec(String(s || "")); if (!m) throw new Error("fmt");
  const iv = unb64(m[1]), ct = unb64(m[2]), mac = unb64(m[3]);
  if (!(await crypto.subtle.verify("HMAC", keys.mac, mac, catU8(iv, ct)))) throw new Error("mac");
  return new TextDecoder().decode(await crypto.subtle.decrypt({ name: "AES-CBC", iv }, keys.enc, ct));
}
async function bwEncrypt(keys, text){
  const iv = crypto.getRandomValues(new Uint8Array(16));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-CBC", iv }, keys.enc, new TextEncoder().encode(text)));
  const mac = new Uint8Array(await crypto.subtle.sign("HMAC", keys.mac, catU8(iv, ct)));
  return "2." + b64(iv) + "|" + b64(ct) + "|" + b64(mac);
}
async function bwExportEncrypted(pw){
  const salt = b64(crypto.getRandomValues(new Uint8Array(16))), iter = 600000, keys = await bwKeys(pw, salt, iter);
  return JSON.stringify({ encrypted: true, passwordProtected: true, salt, kdfType: 0, kdfIterations: iter, kdfMemory: null, kdfParallelism: null, encKeyValidation_DO_NOT_EDIT: await bwEncrypt(keys, uid() + uid()), data: await bwEncrypt(keys, JSON.stringify(vaultToBw())) }, null, 2);
}
// Reads a file's text into the vault. Returns { added, skipped } or throws an Error with a plain message.
async function vaultImportText(text, askPw){
  text = String(text || "");
  let parsed = null;
  const t = text.trim();
  if (t[0] === "{") {
    let j; try { j = JSON.parse(t); } catch (e) { throw new Error("That file isn’t valid JSON."); }
    if (j.encrypted && j.passwordProtected) {
      if ((j.kdfType | 0) !== 0) throw new Error("This export uses Argon2, which isn’t supported here. Export it again with the PBKDF2 setting, or as an unencrypted file.");
      const pw = await askPw(); if (pw == null) return null;
      let inner;
      try { const keys = await bwKeys(pw, j.salt, j.kdfIterations || 600000); inner = JSON.parse(await bwDecrypt(keys, j.data)); }
      catch (e) { throw new Error("Wrong password, or this file can’t be read."); }
      parsed = vaultFromBw(inner);
    } else if (j.encrypted) throw new Error("This is an account-encrypted export. Export it again as a password protected or unencrypted .json file.");
    else if (Array.isArray(j.items)) parsed = vaultFromBw(j);
    else throw new Error("That doesn’t look like a Bitwarden export.");
  } else parsed = vaultFromCsv(text);
  if (!parsed) throw new Error("I couldn’t find any logins in that file.");
  const D = VAULT.data, fid = {};
  D.folders.forEach(f => { fid[f.name.toLowerCase()] = f.id; });
  const remap = {};
  parsed.folders.forEach(f => { const k = f.name.toLowerCase(); if (fid[k]) remap[f.id] = fid[k]; else { D.folders.push(f); fid[k] = f.id; } });
  const same = new Set(D.items.filter(i => i.type === 1).map(i => vHost((i.login.uris[0] || "")) + "|" + i.login.username + "|" + i.login.password));
  let added = 0, skipped = 0;
  parsed.items.forEach(i => {
    if (remap[i.folder]) i.folder = remap[i.folder];
    if (i.type === 1) { const k = vHost(i.login.uris[0] || "") + "|" + i.login.username + "|" + i.login.password; if (same.has(k)) { skipped++; return; } same.add(k); }
    D.items.push(i); added++;
  });
  await vaultSave();
  return { added, skipped };
}

// ---- saving a login the browser saw ----
function vaultSaveLogin(url, user, pass){
  if (!VAULT.open) return "locked";
  const host = vHost(url); if (!host || !pass) return "bad";
  const D = VAULT.data;
  const have = vLogins().find(i => vHostMatch(url, i) && (i.login.username || "").toLowerCase() === String(user || "").toLowerCase());
  if (have) {
    if (have.login.password === pass) return "same";
    have.history = (have.history || []).concat([{ p: have.login.password, t: now() }]).slice(-5);
    have.login.password = pass; have.updated = now(); vaultSave(); return "updated";
  }
  const it = vItem(1); it.name = host; it.login.username = user || ""; it.login.password = pass;
  try { it.login.uris = [new URL(url).origin + "/"]; } catch (e) { it.login.uris = ["https://" + host + "/"]; }
  D.items.push(it); vaultSave(); return "added";
}
// What the browser may ask, in one place.
window.KD = window.KD || {};
window.KD.vaultState = () => VAULT.open ? "open" : (vaultExists() ? "locked" : "none");
window.KD.vaultUnlockPw = (pw, id) => { vaultUnlockPw(String(pw)).then(ok => nat("vaultResult", String(id), !!ok)); return "pending"; };
window.KD.vaultUnlockQuick = id => { vaultUnlockQuick().then(ok => nat("vaultResult", String(id), !!ok)); return "pending"; };
window.KD.vaultSaveLogin = (u, n, p) => vaultSaveLogin(String(u), String(n), String(p));

// ---- password vault: the screens ----
const VIC = {
  back: svg('<path d="M15 5l-7 7 7 7"/>'),
  chev: svg('<path d="M9 5l7 7-7 7"/>'),
  person: svg('<rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="11" r="2"/><path d="M6 16c.6-1.6 2-2.4 3-2.4s2.4.8 3 2.4M14 10h4M14 13h3"/>'),
  key: svg('<circle cx="8" cy="15" r="4"/><path d="M11 12l9-9M16 7l3 3M14 9l2 2"/>'),
  eye: svg('<path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>'),
  eyeoff: svg('<path d="M3 3l18 18M10.6 5.1A9.6 9.6 0 0112 5c6.4 0 10 7 10 7a17 17 0 01-3.2 4M6.2 6.3A17 17 0 002 12s3.6 7 10 7a9.5 9.5 0 004-.9M9.9 9.9a3 3 0 004.2 4.2"/>'),
  star: svg('<path d="M12 3l2.7 5.6 6.1.8-4.5 4.2 1.1 6.1L12 16.9 6.6 19.7l1.1-6.1L3.2 9.4l6.1-.8z"/>'),
  card: svg('<rect x="3" y="5" width="18" height="14" rx="3"/><path d="M3 10h18M7 15h4"/>'),
  noteIc: svg('<path d="M6 3h9l4 4v14H6z"/><path d="M15 3v4h4M9 12h6M9 16h6"/>'),
  finger: svg('<path d="M12 11v4a6 6 0 01-1 3M8 14c0-2.2 1.8-4 4-4s4 1.8 4 4c0 2-.4 3.8-1.2 5M5 12a7 7 0 0114 0c0 1.5-.1 3-.5 4.4M9 20c.8-1.2 1.2-2.6 1.2-4.2"/>'),
  wand: svg('<path d="M4 20L16 8M14 4l1 2 2 1-2 1-1 2-1-2-2-1 2-1zM19 12l.7 1.3L21 14l-1.3.7L19 16l-.7-1.3L17 14l1.3-.7z"/>')
};
const V_HUES = [24, 200, 330, 150, 270, 45, 180, 10, 300, 90, 215, 350];
const vHue = s => { let h = 0; for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0; return V_HUES[h % V_HUES.length]; };
const vTile = n => '<span class="vtile" style="--h:' + vHue(n || "?") + '">' + esc((n || "?").trim().charAt(0).toUpperCase() || "?") + '</span>';
// ---- card brands: worked out from the number (or the brand picked), drawn as a small logo tile ----
const V_BRANDS = { visa: "Visa", mastercard: "Mastercard", amex: "American Express", discover: "Discover", diners: "Diners Club", jcb: "JCB", unionpay: "UnionPay", maestro: "Maestro" };
function vBrandFromNumber(n){
  n = String(n || "").replace(/\D/g, "");
  if (n.length < 1) return "";
  if (/^(5018|5020|5038|5893|6304|6759|676[1-3])/.test(n)) return "maestro";
  if (/^4/.test(n)) return "visa";
  if (/^(5[1-5]|222[1-9]|22[3-9]|2[3-6]|27[01]|2720)/.test(n)) return "mastercard";
  if (/^3[47]/.test(n)) return "amex";
  if (/^(6011|65|64[4-9])/.test(n)) return "discover";
  if (/^62/.test(n)) return "unionpay";
  if (/^(30[0-5]|3095|36|38|39)/.test(n)) return "diners";
  if (/^35(2[89]|[3-8])/.test(n)) return "jcb";
  return "";
}
function vBrandKey(c){
  const b = String((c && c.brand) || "").toLowerCase();
  if (b) { for (const k in V_BRANDS) if (b.indexOf(k) >= 0 || b.indexOf(V_BRANDS[k].toLowerCase()) >= 0) return k; if (/american|amex/.test(b)) return "amex"; if (/diner/.test(b)) return "diners"; if (/master/.test(b)) return "mastercard"; }
  return vBrandFromNumber(c && c.number);
}
const V_BRAND_SVG = {
  visa: '<svg viewBox="0 0 48 30"><text x="24" y="21" text-anchor="middle" font-family="Arial,Helvetica,sans-serif" font-size="17" font-weight="900" font-style="italic" fill="#1a1f71">VISA</text></svg>',
  mastercard: '<svg viewBox="0 0 48 30"><circle cx="18" cy="15" r="9.5" fill="#eb001b"/><circle cx="30" cy="15" r="9.5" fill="#f79e1b"/><path d="M24 7.3a9.5 9.5 0 0 1 0 15.4a9.5 9.5 0 0 1 0-15.4z" fill="#ff5f00"/></svg>',
  maestro: '<svg viewBox="0 0 48 30"><circle cx="18" cy="15" r="9.5" fill="#eb001b"/><circle cx="30" cy="15" r="9.5" fill="#0099df"/><path d="M24 7.3a9.5 9.5 0 0 1 0 15.4a9.5 9.5 0 0 1 0-15.4z" fill="#6c6bbd"/></svg>',
  amex: '<svg viewBox="0 0 48 30"><rect x="3" y="4" width="42" height="22" rx="3" fill="#2e77bc"/><text x="24" y="19.5" text-anchor="middle" font-family="Arial,Helvetica,sans-serif" font-size="10.5" font-weight="900" fill="#fff">AMEX</text></svg>',
  discover: '<svg viewBox="0 0 48 30"><text x="24" y="14" text-anchor="middle" font-family="Arial,Helvetica,sans-serif" font-size="8.2" font-weight="900" fill="#231f20">DISCOVER</text><circle cx="24" cy="22" r="4.2" fill="#f58220"/></svg>',
  diners: '<svg viewBox="0 0 48 30"><circle cx="19" cy="15" r="9" fill="none" stroke="#0079be" stroke-width="2.6"/><circle cx="29" cy="15" r="9" fill="none" stroke="#0079be" stroke-width="2.6"/></svg>',
  jcb: '<svg viewBox="0 0 48 30"><rect x="6" y="4" width="11" height="22" rx="3" fill="#0e4c96"/><rect x="18.5" y="4" width="11" height="22" rx="3" fill="#e1262c"/><rect x="31" y="4" width="11" height="22" rx="3" fill="#2ba14a"/><text x="11.5" y="19" text-anchor="middle" font-family="Arial,sans-serif" font-size="8" font-weight="900" fill="#fff">J</text><text x="24" y="19" text-anchor="middle" font-family="Arial,sans-serif" font-size="8" font-weight="900" fill="#fff">C</text><text x="36.5" y="19" text-anchor="middle" font-family="Arial,sans-serif" font-size="8" font-weight="900" fill="#fff">B</text></svg>',
  unionpay: '<svg viewBox="0 0 48 30"><path d="M10 4h10l-4 22H6z" fill="#e21836"/><path d="M19 4h10l-4 22H15z" fill="#00447c"/><path d="M28 4h10l-4 22H24z" fill="#007b84"/></svg>'
};
const vBrandMark = k => k && V_BRAND_SVG[k] ? '<span class="vbrand" aria-hidden="true">' + V_BRAND_SVG[k] + '</span>' : "";
const vTileFor = it => { const m = it.type === 3 ? vBrandMark(vBrandKey(it.card)) : ""; return m ? '<span class="vtile vtb">' + m + '</span>' : vTile(it.name); };
let vClipTimer = 0;
function vCopy(text, what){
  copyText(text, what + " copied");
  clearTimeout(vClipTimer);
  const s = db.settings.vaultClip == null ? 30 : db.settings.vaultClip;
  if (s > 0) vClipTimer = setTimeout(() => { if (NATIVE) nat("copyText", " "); else try { navigator.clipboard.writeText(" "); } catch (e) {} }, s * 1000);
}

// ---- the page (a view of the library, like All links) ----
function openVault(){ setView("vault"); }
function vaultDraw(){ if (view.t === "vault") renderMain(); renderSide(); }
function pwMeter(inp, out, o){
  const f = () => { const v = inp.value; if (!v) { out.innerHTML = ""; return; } const b = entropyBits(v, o), s = strengthOf(b); out.innerHTML = '' + meterBar(s[0]) + '<span class="' + s[1] + '">' + s[0] + '</span>'; };
  inp.addEventListener("input", f); f();
}
const vBig = ic => ic.replace("<svg", '<svg class="big"');
// room under the last row for the round "+" button, only when the page really scrolls
function vPad(){ const vm = document.querySelector("#content .vmain"); if (!vm) return; vm.classList.remove("vpad"); if (vm.parentElement.querySelector(".vfab") && vm.scrollHeight > vm.clientHeight + 1) vm.classList.add("vpad"); }
window.addEventListener("resize", () => { if (view.t === "vault") vPad(); });
function renderVaultMain(){
  const c = $("content"), vm0 = c.querySelector(".vmain"), top = vm0 ? vm0.scrollTop : c.scrollTop, st = VAULT.open ? "open" : vaultExists() ? "locked" : "none", pk = st + VAULT.page + VAULT.sub + VAULT.tab;
  if (st === "none") { c.innerHTML = setupHtml(); bindSetup(c); }
  else if (st === "locked") { c.innerHTML = lockedHtml(); bindLocked(c); }
  else { c.innerHTML = listHtml(); vBindPage(c); }
  vPad();
  const same = VAULT.shownKey === pk; c.scrollTop = 0; const vm1 = c.querySelector(".vmain"); if (vm1) vm1.scrollTop = same ? top : 0; else if (VAULT.shownState === st) c.scrollTop = top;
  VAULT.shownState = st; VAULT.shownKey = pk;
}
function vShield(kind){
  const inner = kind === "key" ? '<circle cx="10.6" cy="11.4" r="2.1"/><path d="M12.2 12.9l3.6 3.6M14.4 15.1l1.4-1.4M15.8 16.5l1.2-1.2"/>' : '<rect x="8.6" y="10.6" width="6.8" height="5.4" rx="1.3"/><path d="M9.9 10.6V9.4a2.1 2.1 0 014.2 0v1.2"/>';
  return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path class="fillp" d="M12 2.4l7.8 2.9v6.2c0 4.9-3.3 8.4-7.8 10-4.5-1.6-7.8-5.1-7.8-10V5.3z"/>' + inner + '</svg>';
}
function setupHtml(){
  return '<div class="empty vform"><div class="vushield">' + vShield("key") + '</div><h2>Create your vault</h2><p>Your passwords are encrypted on this device with a master password. Nothing is sent anywhere and there is no account.</p><div class="vucard">' +
    '<div class="vuf"><label for="vmA">Master password</label><input class="vuin" id="vmA" type="password" autocomplete="off" autocapitalize="off" spellcheck="false"><button type="button" class="vueye" aria-label="Show password">' + VIC.eye + '</button></div><div class="vmeter" id="vmM"></div>' +
    '<div class="vuf"><label for="vmB">Type it again</label><input class="vuin" id="vmB" type="password" autocomplete="off" autocapitalize="off" spellcheck="false"><button type="button" class="vueye" aria-label="Show password">' + VIC.eye + '</button></div>' +
    '<span class="err" id="vmE" hidden></span><div class="acts"><button class="btn pri" id="vmGo">Create vault</button></div></div>' +
    '<div class="vnote">If you forget this password nobody can recover your passwords, not even me. Keep an encrypted export somewhere safe.</div></div>';
}
function vEyes(c){ c.querySelectorAll(".vueye").forEach(b => b.onclick = () => { const i = b.parentNode.querySelector("input"), on = i.type === "password"; i.type = on ? "text" : "password"; b.innerHTML = on ? VIC.eyeoff : VIC.eye; b.setAttribute("aria-label", on ? "Hide password" : "Show password"); }); }
function bindSetup(c){
  vEyes(c);
  pwMeter(c.querySelector("#vmA"), c.querySelector("#vmM"));
  c.querySelector("#vmGo").onclick = async () => {
    const a = c.querySelector("#vmA").value, b = c.querySelector("#vmB").value, er = c.querySelector("#vmE");
    const bad = a.length < 10 ? "Use at least 10 characters." : a !== b ? "The two don’t match." : entropyBits(a) < 40 ? "That one is easy to guess. Make it longer or add a few words." : "";
    if (bad) { er.textContent = bad; er.hidden = false; return; }
    const btn = c.querySelector("#vmGo"); btn.disabled = true; btn.textContent = "Creating…";
    await vaultCreate(a); render(); toast("Vault created");
  };
}
function lockedHtml(){
  const env = vaultEnvRead();
  return '<div class="empty vform"><div class="vushield">' + vShield("lock") + '</div><h2>Welcome back</h2><p>Your vault is locked. Type your master password to open it.</p><div class="vucard">' +
    '<div class="vuf"><label for="vuPw">Master password</label><input class="vuin" id="vuPw" type="password" autocomplete="off" data-lpignore="true" data-1p-ignore="true" autocapitalize="off" spellcheck="false"><button type="button" class="vueye" aria-label="Show password">' + VIC.eye + '</button></div><span class="err" id="vuE" hidden></span>' +
    '<div class="acts"><button class="btn pri" id="vuGo">Unlock</button>' + (env && env.quick && NATIVE ? '<button class="btn" id="vuQ">' + VIC.finger + '<span>Fingerprint, face or PIN</span></button>' : "") + '</div></div><p class="vufoot">' + IC.lock + 'Stored only on this device</p></div>';
}
function bindLocked(c){
  vEyes(c);
  const pw = c.querySelector("#vuPw"), er = c.querySelector("#vuE"), go = c.querySelector("#vuGo");
  let wait = 0;
  const fail = m => { er.textContent = m; er.hidden = false; go.disabled = false; go.textContent = "Unlock"; };
  const unlock = async () => {
    if (!pw.value) return;
    if (wait > now()) return fail("Wait a moment and try again.");
    go.disabled = true; go.textContent = "Unlocking…"; er.hidden = true;
    if (await vaultUnlockPw(pw.value)) { render(); return; }
    wait = now() + 1500; fail("That isn’t the master password."); pw.select();
  };
  go.onclick = unlock;
  pw.addEventListener("keydown", e => { if (e.key === "Enter") unlock(); });
  const q = c.querySelector("#vuQ");
  if (q) q.onclick = async () => { if (await vaultUnlockQuick()) render(); else fail("Couldn’t unlock that way. Type your master password."); };
}
function vfilter(tab){
  const D = VAULT.data, q = (typeof query === "string" ? query : "").trim().toLowerCase();
  tab = tab || VAULT.tab;
  return D.items.filter(i => {
    if (tab === "fav" && !i.fav) return false;
    if (/^t[1-4]$/.test(tab) && i.type !== +tab.slice(1)) return false;
    if (tab === "nf" && i.folder) return false;
    if (tab.startsWith("f:") && i.folder !== tab.slice(2)) return false;
    if (!q) return true;
    return [i.name, i.login && i.login.username, i.login && i.login.uris.join(" "), i.notes].join(" ").toLowerCase().includes(q);
  }).sort((a, b) => (b.fav - a.fav) || a.name.localeCompare(b.name, undefined, { sensitivity: "base" }));
}
const vSub = i => i.type === 1 ? i.login.username : i.type === 3 ? (i.card.brand || "Card") + (i.card.number ? " •••• " + i.card.number.slice(-4) : "") : V_TYPES[i.type];
const vTypeIc = t => t === 1 ? VIC.key : t === 3 ? VIC.card : VIC.noteIc;
function vFolderName(i){ const f = VAULT.data.folders.find(x => x.id === i.folder); return f ? f.name : ""; }
function vCardHtml(i){
  const fold = vFolderName(i);
  return '<article class="card" data-v="open" data-vid="' + i.id + '"><div class="prev" style="--h:' + vHue(i.name) + '"><div class="ph">' + (i.type === 3 && vBrandKey(i.card) ? vBrandMark(vBrandKey(i.card)).replace('class="vbrand"', 'class="vbrand big"') : '<span>' + esc((i.name || "?").trim().charAt(0).toUpperCase() || "?") + '</span>') + '</div>' +
    '<div class="flags"><span class="flag">' + vTypeIc(i.type) + V_TYPES[i.type] + '</span>' + (i.fav ? '<span class="flag pin">' + VIC.star + '</span>' : "") + (i.login && i.login.totp ? '<span class="flag">' + IC.clock + '</span>' : "") + '</div>' +
    '<button class="more" data-v="menu" data-vid="' + i.id + '" aria-label="More">' + IC.dots + '</button></div>' +
    '<div class="cbody"><div class="ttl">' + esc(i.name || "(no name)") + '</div><div class="meta"><span class="dm">' + esc(vSub(i) || "") + '</span>' + (fold ? '<span class="dot"></span><span class="fold">' + IC.folder + esc(fold) + '</span>' : "") + '</div></div></article>';
}
function vRowHtml(i){
  const fold = vFolderName(i);
  return '<div class="row" data-v="open" data-vid="' + i.id + '" style="--h:' + vHue(i.name) + '"><div class="ric' + (i.type === 3 && vBrandKey(i.card) ? " vbr" : "") + '">' + (i.type === 3 && vBrandKey(i.card) ? vBrandMark(vBrandKey(i.card)) : '<b>' + esc((i.name || "?").trim().charAt(0).toUpperCase() || "?") + '</b>') + '</div><div class="rb"><div class="ttl">' + esc(i.name || "(no name)") + '</div><div class="meta"><span class="dm">' + esc(vSub(i) || "") + '</span>' + (fold ? '<span class="dot"></span><span class="fold">' + IC.folder + esc(fold) + '</span>' : "") + '</div></div>' +
    '<div class="rt">' + (i.fav ? '<span style="color:var(--accent)">' + VIC.star.replace("<svg", '<svg width="17" height="17"') + '</span>' : "") + '</div><button class="more" data-v="menu" data-vid="' + i.id + '" aria-label="More">' + IC.dots + '</button></div>';
}
// ---- the pages of the vault: My vault (types and folders), a list, Generator and Settings, with a bar along the bottom ----
const vNav = pg => '<nav class="vnav" aria-label="Passwords">' + [["home", VIC.key, "My vault"], ["gen", VIC.wand, "Generator"], ["set", IC.gear, "Settings"]].map(([k, ic, nm]) => '<button data-v="nav" data-p="' + k + '" class="' + (pg === k ? "on" : "") + '">' + ic + '<span>' + nm + '</span></button>').join("") + '</nav>';
const vBack = '<button class="btn openall vcog" data-v="back" aria-label="Back" title="Back">' + VIC.back + '</button>';
const vSecH = t => '<div class="vsech">' + t + '</div>';
const vCatName = (t, D) => t === "fav" ? "Favourites" : t === "t1" ? "Logins" : t === "t2" ? "Secure notes" : t === "t3" ? "Cards" : t === "t4" ? "Identities" : t === "nf" ? "No folder" : t.startsWith("f:") ? ((D.folders.find(f => "f:" + f.id === t) || {}).name || "Folder") : "All items";
function homeHtml(){
  const D = VAULT.data, it = D.items, n = f => it.filter(f).length;
  const row = (ic, lb, c, t) => '<button class="vrow" data-v="cat" data-t="' + esc(t) + '">' + ic + '<span class="lb">' + esc(lb) + '</span><span class="ct">' + c + '</span></button>';
  let h = '<div class="head vhd"><div><h1>My vault</h1><div class="sub">' + plural(it.length, "item") + '</div></div><span class="vgrow"></span><button class="btn openall vcog" data-v="lock" aria-label="Lock the vault" title="Lock">' + IC.lock + '</button></div>';
  if (!it.length) return h + '<div class="empty">' + vBig(VIC.key) + '<h2>No passwords yet</h2><p>Add one, import a file from Bitwarden, Chrome or another manager, or save a login when you sign in to a site in the browser.</p><div class="acts"><button class="btn pri" data-v="add">' + IC.plus + 'New item</button><button class="btn" data-v="imp">' + IC.upload + 'Import a file</button></div></div>';
  const fav = n(i => i.fav);
  h += vSecH("Types") + '<div class="vgrp">' + (fav ? row(VIC.star, "Favourites", fav, "fav") : "") + row(IC.globe, "Login", n(i => i.type === 1), "t1") + row(VIC.card, "Card", n(i => i.type === 3), "t3") + row(VIC.person, "Identity", n(i => i.type === 4), "t4") + row(VIC.noteIc, "Secure note", n(i => i.type === 2), "t2") + '</div>';
  h += vSecH("My folders") + '<div class="vgrp">' + D.folders.map(f => row(IC.folder, f.name, n(i => i.folder === f.id), "f:" + f.id)).join("") + row(IC.folder, "No folder", n(i => !i.folder), "nf") + '</div>';
  return h;
}
function catHtml(){
  const D = VAULT.data, q = (typeof query === "string" ? query : "").trim(), tab = q ? "all" : VAULT.tab, rows = vfilter(tab), mode = db.settings.view === "list" ? "list" : "cards";
  let h = '<div class="head vhd">' + (q ? "" : vBack) + '<div><h1>' + (q ? "Search" : esc(vCatName(tab, D))) + '</h1><div class="sub">' + (q ? plural(rows.length, "result") + ' for “' + esc(q) + '”' : plural(rows.length, "item")) + '</div></div><span class="vgrow"></span>' +
    '<div class="seg" role="group" aria-label="Layout">' + [["cards", IC.cards, "Cards"], ["list", IC.list, "List"]].map(([k, ic, nm]) => '<button data-layout="' + k + '" class="' + (mode === k ? "on" : "") + '" aria-label="' + nm + '" title="' + nm + '">' + ic + '</button>').join("") + '</div></div>';
  if (!rows.length) h += '<div class="empty">' + vBig(VIC.key) + '<h2>' + (q ? "Nothing matches" : "Nothing here yet") + '</h2><p>' + (q ? "Try a different word." : "Tap the plus button to add one.") + '</p></div>';
  else h += vSecH("Items (" + rows.length + ")") + '<div class="' + (mode === "list" ? "rows" : "cards") + '" id="vItems">' + rows.map(mode === "list" ? vRowHtml : vCardHtml).join("") + '</div>';
  return h;
}
function genPageHtml(){
  const o = Object.assign({}, GEN_DEFAULT, db.settings.gen || {});
  return '<div class="head vhd vghd"><div><h1>Generator</h1><div class="sub">Passwords, passphrases and usernames</div></div></div><div class="vgrp vgen">' + genBodyHtml(o, true) + '<button class="btn pri vgcreate" id="gCreate">' + IC.plus + 'Create login</button></div>';
}
const VS_PAGES = [["sec", IC.lock, "Account security"], ["auto", IC.check, "Autofill"], ["vault", VIC.key, "Vault"], ["other", IC.layers, "Other"], ["about", IC.info, "About"]];
function setHtml(){
  const sub = VAULT.sub;
  if (!sub) return '<div class="head vhd"><div><h1>Settings</h1><div class="sub">Security, autofill and more</div></div></div><div class="vgrp">' + VS_PAGES.map(([k, ic, nm]) => '<button class="vrow" data-v="sub" data-s="' + k + '">' + ic + '<span class="lb">' + nm + '</span>' + VIC.chev.replace("<svg", '<svg class="chev"') + '</button>').join("") + '</div>';
  const pg = VS_PAGES.find(x => x[0] === sub);
  return '<div class="head vhd">' + vBack + '<div><h1>' + (pg ? pg[2] : "Settings") + '</h1></div></div>' + vsHtml(sub);
}
function vPageHtml(){
  const q = (typeof query === "string" ? query : "").trim();
  let pg = VAULT.page || "home";
  if (q && (pg === "home" || pg === "cat")) pg = "cat";
  const body = pg === "gen" ? genPageHtml() : pg === "set" ? setHtml() : pg === "cat" ? catHtml() : homeHtml();
  const fab = (pg === "home" && VAULT.data.items.length) || pg === "cat" ? '<button class="vfab" data-v="add" aria-label="New item" title="New item">' + IC.plus + '</button>' : "";
  return '<div class="vpage"><div class="vmain">' + body + '</div>' + fab + vNav(pg === "cat" ? "home" : pg) + '</div>';
}
function vBindPage(c){
  const pg = VAULT.page || "home";
  if (pg === "gen") {
    const o = Object.assign({}, GEN_DEFAULT, db.settings.gen || {});
    let cur = "";
    genBind(c, o, v => { cur = v; });
    const cr = c.querySelector("#gCreate"); if (cr) cr.onclick = () => { const it = vItem(1); if (o.mode === "user") it.login.username = cur; else it.login.password = cur; itemEdit(it, true); };
    const cp = c.querySelector("#gCopy"); if (cp) cp.onclick = () => vCopy(cur, o.mode === "user" ? "Username" : "Password");
  } else if (pg === "set" && VAULT.sub) vsBind(c);
}
function listHtml(){ return vPageHtml(); }
function vItemMenu(it){
  const L = it.login;
  menuSheet(it.name || "Item", [
    it.type === 1 && L.username ? { icon: IC.copy, label: "Copy username", fn: () => vCopy(L.username, "Username") } : null,
    it.type === 1 && L.password ? { icon: VIC.key, label: "Copy password", fn: () => vCopy(L.password, "Password") } : null,
    it.type === 1 && L.uris[0] ? { icon: IC.ext, label: "Open website", fn: () => openInternal(/^https?:/i.test(L.uris[0]) ? L.uris[0] : "https://" + L.uris[0].replace(/^\/+/, ""), it.name) } : null,
    "-",
    { icon: IC.edit, label: "Edit", fn: () => itemEdit(it, false) },
    { icon: VIC.star, label: it.fav ? "Remove from favourites" : "Add to favourites", fn: () => { it.fav = !it.fav; vaultSave(); vaultDraw(); } },
    { icon: IC.trash, label: "Delete", danger: true, fn: async () => { if (!(await confirmBox("Delete this item?", "“" + (it.name || "This item") + "” will be removed from the vault.", "Delete", true))) return; VAULT.data.items = VAULT.data.items.filter(x => x !== it); await vaultSave(); vaultDraw(); toast("Deleted"); } }
  ]);
}
function vNewItem(t){ const i = vItem(t); if (VAULT.page === "cat" && VAULT.tab.startsWith("f:")) i.folder = VAULT.tab.slice(2); return i; }
async function vaultClick(e){
  if (view.t !== "vault") return;
  const b = e.target.closest("[data-v]"); if (!b || b.closest("#layer")) return;
  e.stopPropagation();
  const act = b.dataset.v, id = b.dataset.vid, it = id && VAULT.data && VAULT.data.items.find(x => x.id === id);
  if (act === "lock") { vaultLock(); toast("Vault locked"); return; }
  if (act === "nav") { VAULT.page = b.dataset.p; VAULT.sub = ""; return vaultDraw(); }
  if (act === "cat") { VAULT.page = "cat"; VAULT.tab = b.dataset.t; return vaultDraw(); }
  if (act === "back") { if (VAULT.page === "set" && VAULT.sub) VAULT.sub = ""; else VAULT.page = "home"; return vaultDraw(); }
  if (act === "sub") { VAULT.sub = b.dataset.s; return vaultDraw(); }
  if (act === "imp") { VAULT.page = "set"; VAULT.sub = "vault"; return vaultDraw(); }
  if (act === "add") return menuSheet("New item", [{ icon: VIC.key, label: "Login", fn: () => itemEdit(vNewItem(1), true) }, { icon: VIC.card, label: "Card", fn: () => itemEdit(vNewItem(3), true) }, { icon: VIC.person, label: "Identity", fn: () => itemEdit(vNewItem(4), true) }, { icon: VIC.noteIc, label: "Secure note", fn: () => itemEdit(vNewItem(2), true) }]);
  if (act === "menu" && it) { if (it.reprompt && !(await vReprompt())) return; return vItemMenu(it); }
  if (act === "open" && it) { if (it.reprompt && !(await vReprompt())) return; return itemView(it); }
}
document.addEventListener("click", vaultClick, true);

// ---- one item ----
function vfield(label, value, o){
  o = o || {};
  const id = "vf" + uid();
  return '<div class="vf" data-secret="' + (o.secret ? 1 : 0) + '"><span class="lbl">' + esc(label) + '</span><div class="vfrow"><span class="vval' + (o.mono ? " mono" : "") + '" id="' + id + '" data-raw="' + esc(value) + '">' + (o.secret ? "••••••••••" : esc(value)) + '</span>' +
    (o.secret ? '<button class="icon-btn" data-do="eye" aria-label="Show">' + VIC.eye + '</button>' : "") + '<button class="icon-btn" data-do="copy" data-what="' + esc(label) + '" aria-label="Copy ' + esc(label) + '">' + IC.copy + '</button>' + (o.link ? '<button class="icon-btn" data-do="go" data-u="' + esc(o.link) + '" aria-label="Open">' + IC.ext + '</button>' : "") + '</div></div>';
}
// The View page, laid out like Bitwarden's: header with the item menu, a name card, grouped fields with eye and copy icons, and a round Edit button.
function itemView(it){
  let timer = 0;
  const L = it.login, C = it.card, I = it.identity || {}, T = it.type, D = VAULT.data;
  const folder = (D.folders.find(f => f.id === it.folder) || {}).name || "No folder";
  const row = (label, value, o) => {
    o = o || {}; if (value == null || value === "") return "";
    return '<div class="vvr" data-secret="' + (o.secret ? 1 : 0) + '"><div class="vvt"><span class="vvl">' + esc(label) + '</span><span class="vvv' + (o.mono ? " mono" : "") + '" data-raw="' + esc(value) + '">' + (o.secret ? "••••••••" : esc(value)) + '</span>' + (o.extra || "") + '</div><div class="vvb">' +
      (o.secret ? '<button type="button" class="vefb" data-do="eye" aria-label="Show">' + VIC.eye + '</button>' : "") + (o.go ? '<button type="button" class="vefb" data-do="go" data-u="' + esc(o.go) + '" aria-label="Open">' + IC.ext + '</button>' : "") + '<button type="button" class="vefb" data-do="copy" data-what="' + esc(label) + '" aria-label="Copy ' + esc(label) + '">' + IC.copy + '</button></div></div>';
  };
  const grp = (rows, title) => { const r = rows.filter(Boolean).join(""); return r ? (title ? '<div class="vsech">' + title + '</div>' : "") + '<div class="vgrp">' + r + '</div>' : ""; };
  let h = '<div class="vgrp vvhead"><div class="vvn">' + vTileFor(it) + '<b>' + esc(it.name || "(no name)") + '</b><button type="button" class="vefb vstar' + (it.fav ? " on" : "") + '" data-do="fav" aria-label="Favourite">' + VIC.star + '</button></div><div class="vvf">' + IC.folder + '<span>' + esc(folder) + '</span></div></div>';
  const body = [];
  if (T === 1) {
    const b = L.password ? entropyBits(L.password) : 0, st = L.password ? strengthOf(b) : null;
    body.push(grp([row("Username", L.username), row("Password", L.password, { secret: true, mono: true, extra: st ? '<span class="vvs ' + st[1] + '">' + st[0] + '</span>' : "" })], "Login credentials"));
    if (L.totp) body.push('<div class="vgrp"><div class="vvr"><div class="vvt"><span class="vvl">Verification code (TOTP)</span><span class="vvv mono" id="vTotp">······</span></div><div class="vvb"><span class="vsec" id="vTotpS"></span><button type="button" class="vefb" data-do="copyTotp" aria-label="Copy code">' + IC.copy + '</button></div></div></div>');
    if (L.password) body.push('<div class="vgrp"><button type="button" class="vrow vplain" data-do="pwned"><span class="lb" id="vPwnedT">Check if this password is exposed</span></button></div>');
    if (L.uris.length) body.push(grp(L.uris.map(u => row("Website", u, { go: /^https?:/i.test(u) ? u : "https://" + u.replace(/^\/+/, "") })), "Autofill options"));
  }
  if (T === 3) body.push(grp([row("Cardholder name", C.holder), row("Number", C.number, { secret: true, mono: true }), row("Brand", C.brand || V_BRANDS[vBrandKey(C)] || ""), row("Expiration", (C.month ? (+C.month < 10 ? "0" : "") + (+C.month || C.month) : "") + (C.month && C.year ? "/" : "") + (C.year || "")), row("Security code", C.code, { secret: true, mono: true })], "Card details"));
  if (T === 4) {
    const nm = [I.title, I.firstName, I.middleName, I.lastName].filter(Boolean).join(" ");
    body.push(grp([row("Name", nm), row("Username", I.username), row("Company", I.company)], "Personal details"));
    body.push(grp([row("National Insurance number", I.ssn, { secret: true }), row("Passport number", I.passportNumber, { secret: true }), row("Licence number", I.licenseNumber)], "Identification"));
    body.push(grp([row("Email", I.email), row("Phone", I.phone)], "Contact info"));
    body.push(grp(["address1", "address2", "address3", "city", "state", "postalCode", "country"].map(k => row(V_IDENT.find(x => x[0] === k)[1], I[k])), "Address"));
  }
  if (it.notes) body.push(grp([row("Notes", it.notes)], T === 2 ? "Item details" : "Additional options"));
  const fl = (it.fields || []).filter(f => f.name || f.value);
  if (fl.length) body.push('<div class="vsech">Custom fields</div>' + fl.map(f => '<div class="vgrp">' + row(f.name || "Field", f.type === 2 ? (f.value === "true" ? "Yes" : "No") : f.value, { secret: f.type === 1 }) + '</div>').join(""));
  h += body.join("");
  h += '<div class="vvfoot">Last edited: ' + new Date(it.updated).toLocaleString([], { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" }) + (it.created ? '<br>Created: ' + new Date(it.created).toLocaleString([], { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" }) : "") + '</div>';
  const wrap = document.createElement("div");
  wrap.className = "vedit"; wrap.setAttribute("role", "dialog"); wrap.setAttribute("aria-modal", "true");
  wrap.innerHTML = '<div class="vedh"><button type="button" class="icon-btn" id="edX" aria-label="Close">' + IC.x + '</button><h2>View ' + V_TYPES[T].toLowerCase() + '</h2><button type="button" class="icon-btn" id="vvMenu" aria-label="More">' + IC.dots + '</button></div><div class="vedb"><div class="vedin">' + h + '</div></div><button type="button" class="vfab vvedit" id="vvEdit" aria-label="Edit">' + IC.edit + '</button>';
  $("layer").appendChild(wrap);
  const close = () => { clearInterval(timer); wrap.remove(); };
  wrap.querySelector("#edX").onclick = close;
  wrap.querySelector("#vvMenu").onclick = () => vItemMenu(it);
  wrap.querySelector("#vvEdit").onclick = () => { close(); itemEdit(it, false); };
  wrap.addEventListener("click", e => {
    const b = e.target.closest("[data-do]"); if (!b) return;
    const r = b.closest(".vvr"), val = r && r.querySelector(".vvv");
    if (b.dataset.do === "fav") { it.fav = !it.fav; b.classList.toggle("on", it.fav); vaultSave(); vaultDraw(); return; }
    if (b.dataset.do === "eye") { const on = b.dataset.on !== "1"; b.dataset.on = on ? "1" : ""; val.textContent = on ? val.dataset.raw : "••••••••"; b.innerHTML = on ? VIC.eyeoff : VIC.eye; }
    if (b.dataset.do === "copy") vCopy(val.dataset.raw, b.dataset.what);
    if (b.dataset.do === "go") { close(); openInternal(b.dataset.u, it.name); }
    if (b.dataset.do === "pwned") { const t = wrap.querySelector("#vPwnedT"); if (t.dataset.busy) return; t.dataset.busy = "1"; t.textContent = "Checking…"; vPwned(L.password).then(n => { t.dataset.busy = ""; t.textContent = n < 0 ? "Couldn’t check. Are you online?" : n === 0 ? "Not found in known leaks" : "Exposed: seen " + vTimes(n) + " in leaks. Change it."; t.style.color = n > 0 ? "var(--danger, #d24b3a)" : ""; }); }
    if (b.dataset.do === "copyTotp") { const t = wrap.querySelector("#vTotp").textContent.replace(/\s/g, ""); if (/^\d+$/.test(t)) vCopy(t, "Code"); }
  });
  if (T === 1 && L.totp) {
    const cfg = totpParse(L.totp), out = wrap.querySelector("#vTotp"), sec = wrap.querySelector("#vTotpS");
    if (!cfg) out.textContent = "Not a valid secret";
    else {
      const tick = async () => { if (!wrap.isConnected) { clearInterval(timer); return; } const left = cfg.period - (Math.floor(now() / 1000) % cfg.period); const c = await totpCode(cfg); out.textContent = c.length > 6 ? c : c.slice(0, 3) + " " + c.slice(3); sec.textContent = left + "s"; sec.classList.toggle("low", left <= 5); };
      tick(); timer = setInterval(tick, 1000);
    }
  }
}
const V_IDENT = [["title", "Title"], ["firstName", "First name"], ["middleName", "Middle name"], ["lastName", "Last name"], ["username", "Username"], ["company", "Company"], ["ssn", "National Insurance number"], ["passportNumber", "Passport number"], ["licenseNumber", "Licence number"], ["email", "Email"], ["phone", "Phone"], ["address1", "Address 1"], ["address2", "Address 2"], ["address3", "Address 3"], ["city", "City / town"], ["state", "County"], ["postalCode", "Postcode"], ["country", "Country"]];
const V_MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];
async function vReprompt(){
  const v = await vPwDialog("Master password re-prompt", "Type your master password to open this item.", ["Master password"], "Continue", async v => (await vaultCheckPw(v[0])) ? "" : "That isn’t the master password.");
  return !!v;
}
function itemEdit(it, isNew){
  const D = VAULT.data, L = it.login, C = it.card, T = it.type, I = it.identity = it.identity || {};
  const btn = (id, ic, label) => '<button type="button" class="vefb" id="' + id + '" aria-label="' + label + '">' + ic + '</button>';
  const f = (id, label, val, o) => { o = o || {}; return '<div class="vef"><input class="vefin ' + (o.cls || "") + '" id="' + id + '" placeholder=" " value="' + esc(val || "") + '"' + (o.secret ? ' type="password"' : "") + ' autocomplete="off" autocapitalize="' + (o.cap || "off") + '" spellcheck="false"' + (o.attrs ? " " + o.attrs : "") + '><label for="' + id + '">' + label + '</label><span class="vefbs">' + (o.btns || "") + '</span></div>'; };
  const sl = (id, label, val, opts) => '<div class="vef"><select class="vefin" id="' + id + '">' + opts.map(o => '<option value="' + esc(o[0]) + '"' + (String(val || "") === String(o[0]) ? " selected" : "") + '>' + esc(o[1]) + '</option>').join("") + '</select><label class="on" for="' + id + '">' + label + '</label><span class="vefc">' + VIC.chev + '</span></div>';
  const eyeB = id => btn(id, VIC.eye, "Show");
  const head = t => '<div class="vsech">' + t + '</div>';
  const scanIc = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 8V6a2 2 0 0 1 2-2h2M16 4h2a2 2 0 0 1 2 2v2M20 16v2a2 2 0 0 1-2 2h-2M8 20H6a2 2 0 0 1-2-2v-2"/><path d="M8 12h8"/></svg>';
  const canScan = NATIVE || window.__DEMO;
  const secret = (id, label, val, extra) => f(id, label, val, { secret: true, btns: eyeB(id + "E") + (extra || "") });
  let h = head("Item details") + '<div class="vgrp">' + f("ieName", "Item name (required)", it.name, { cap: "sentences", btns: btn("ieFav", VIC.star, "Favourite") }) + '</div>' +
    '<div class="vgrp">' + sl("ieFolder", "My folder", it.folder, [["", "No folder"]].concat(D.folders.map(x => [x.id, x.name])).concat([["__new", "New folder…"]])) + '</div>';
  if (T === 1) {
    h += head("Login credentials") + '<div class="vgrp">' + f("ieUser", "Username", L.username, { attrs: 'inputmode="email"', btns: btn("ieUGen", VIC.wand, "Generate a username") }) + f("iePw", "Password", L.password, { secret: true, cls: "mono", btns: eyeB("ieEye") + btn("ieGen", VIC.wand, "Generate a password") }) + '<div class="vmeter vefm" id="ieM"></div></div>' +
      '<div class="vgrp">' + secret("ieTotp", "Authenticator key (TOTP)", L.totp, canScan ? btn("ieScanQr", scanIc, "Scan QR code") : "") + '</div>' +
      head("Autofill options") + '<div class="vgrp" id="edUris">' + (L.uris.length ? L.uris : [""]).map(u => f("", "Website (URI)", u, { cls: "edUri", attrs: 'inputmode="url"' })).join("") + '<button type="button" class="vedlink" id="edAddUri">' + IC.plus + 'Add website</button></div>';
  }
  if (T === 3) {
    h += head("Card details") + '<div class="vgrp">' + f("ieHold", "Cardholder name", C.holder, { cap: "words" }) + secret("ieNum", "Number", C.number, canScan ? btn("ieScanCard", scanIc, "Scan card") : "") +
      sl("ieBrand", "Brand", C.brand, [["", "Select"], ["Visa", "Visa"], ["Mastercard", "Mastercard"], ["American Express", "American Express"], ["Discover", "Discover"], ["Diners Club", "Diners Club"], ["JCB", "JCB"], ["Maestro", "Maestro"], ["UnionPay", "UnionPay"], ["Other", "Other"]].concat(C.brand && !["Visa", "Mastercard", "American Express", "Discover", "Diners Club", "JCB", "Maestro", "UnionPay", "Other"].includes(C.brand) ? [[C.brand, C.brand]] : [])) +
      sl("ieMon", "Expiration month", C.month, [["", "Select"]].concat(V_MONTHS.map((m, k) => [String(k + 1), (k + 1 < 10 ? "0" : "") + (k + 1) + " - " + m]))) +
      f("ieYr", "Expiration year", C.year, { attrs: 'inputmode="numeric"' }) + secret("ieCode", "Security code", C.code) + '</div>';
  }
  if (T === 4) {
    const g = k => I[k] || "", row = ([k, l]) => k === "title" ? sl("id_title", l, g(k), [["", "Select"], ["Mr", "Mr"], ["Mrs", "Mrs"], ["Ms", "Ms"], ["Mx", "Mx"], ["Dr", "Dr"]]) : ["ssn", "passportNumber"].includes(k) ? secret("id_" + k, l, g(k)) : f("id_" + k, l, g(k), { cap: ["firstName", "middleName", "lastName", "company", "address1", "address2", "address3", "city", "state", "country"].includes(k) ? "words" : "off" });
    const grp = (t, a, b) => head(t) + '<div class="vgrp">' + V_IDENT.slice(a, b).map(row).join("") + '</div>';
    h += grp("Personal details", 0, 6) + grp("Identification", 6, 9) + grp("Contact info", 9, 11) + grp("Address", 11, 18);
  }
  if (T === 2) h += head("Item details") + '<div class="vgrp"><div class="vef"><textarea class="vefin vefta" id="ieNotes" placeholder=" " rows="7" autocapitalize="sentences">' + esc(it.notes) + '</textarea><label for="ieNotes">Notes</label></div></div>';
  const fields = it.fields || [];
  const extraOpen = T !== 2 && (it.notes || it.reprompt);
  if (T !== 2) h += '<button type="button" class="vedmore" id="edMore">Additional options<span class="vedch' + (extraOpen ? " up" : "") + '">' + VIC.chev + '</span></button><div id="edExtra"' + (extraOpen ? "" : " hidden") + '><div class="vgrp"><div class="vef"><textarea class="vefin vefta" id="ieNotes" placeholder=" " rows="3" autocapitalize="sentences">' + esc(it.notes) + '</textarea><label for="ieNotes">Notes</label></div></div><div class="vgrp"><div class="vsr">' + toggleHtml("ieRe", "Master password re-prompt", "Asks for your master password before this item is opened.", !!it.reprompt) + '</div></div></div>';
  h += head("Custom fields") + '<div id="edFields"></div><div class="vedrow"><button type="button" class="vedadd" id="edAddF">Add field</button>' + (isNew ? "" : '<button type="button" class="vedadd vdanger" id="edDel">' + IC.trash + 'Delete item</button>') + '</div>';
  const wrap = document.createElement("div");
  wrap.className = "vedit"; wrap.setAttribute("role", "dialog"); wrap.setAttribute("aria-modal", "true");
  wrap.innerHTML = '<div class="vedh"><button type="button" class="icon-btn" id="edX" aria-label="Close">' + IC.x + '</button><h2>' + (isNew ? "Add " : "Edit ") + V_TYPES[T].toLowerCase() + '</h2><button type="button" class="vedsave" id="edSave">Save</button></div><div class="vedb"><div class="vedin">' + h + '</div></div>';
  $("layer").appendChild(wrap);
  const q = x => wrap.querySelector(x), val = x => (q("#" + x) || {}).value || "";
  const close = () => wrap.remove();
  q("#edX").onclick = close;
  // favourite star
  let fav = !!it.fav; const star = q("#ieFav"); const paintStar = () => { star.classList.toggle("on", fav); }; paintStar(); star.onclick = () => { fav = !fav; paintStar(); };
  // folder
  const sel = q("#ieFolder");
  sel.addEventListener("change", async () => {
    if (sel.value !== "__new") return;
    const n = await promptBox("New folder", "Name", "", "Create");
    if (!n) { sel.value = it.folder || ""; return; }
    const fo = { id: uid(), name: n }; D.folders.push(fo);
    const o = document.createElement("option"); o.value = fo.id; o.textContent = fo.name; sel.insertBefore(o, sel.lastElementChild); sel.value = fo.id;
  });
  // camera scans: an authenticator QR code, or a card's number and expiry date
  { const sq = q("#ieScanQr"), sc = q("#ieScanCard");
    if (sq) sq.onclick = async () => {
      const r = await ask("scan", ["qr"], null, 300000);
      if (!r || !r.text) { if (r && r.err && r.err !== "timeout") toast("Couldn’t scan"); return; }
      const t = String(r.text).trim();
      if (/^otpauth-migration:/i.test(t)) { toast("That QR code holds several accounts. Scan one account’s own code."); return; }
      if (/^otpauth:\/\/hotp/i.test(t)) { toast("Counter based codes aren’t supported"); return; }
      if (!totpParse(t)) { toast("That isn’t an authenticator QR code"); return; }
      const i = q("#ieTotp"); i.value = t; i.dispatchEvent(new Event("input")); toast("Authenticator key added");
    };
    if (sc) sc.onclick = async () => {
      const r = await ask("scan", ["card"], null, 300000);
      if (!r || !r.number) { if (r && r.err && r.err !== "timeout") toast("Couldn’t scan"); return; }
      const n = q("#ieNum"); n.value = r.number; n.dispatchEvent(new Event("input"));
      if (n.type === "password" && q("#ieNumE")) q("#ieNumE").click();
      if (r.month) q("#ieMon").value = String(r.month);
      if (r.year) q("#ieYr").value = String(r.year);
      toast(r.month ? "Card number and expiry added" : "Card number added. Check the expiry date.");
    }; }
  // card brand follows the number until a brand is picked by hand
  { const nEl = q("#ieNum"), bEl = q("#ieBrand");
    if (nEl && bEl) {
      bEl.dataset.auto = bEl.value ? "0" : "1";
      bEl.addEventListener("change", () => { bEl.dataset.auto = "0"; });
      nEl.addEventListener("input", () => { const k = vBrandFromNumber(nEl.value); if (k && bEl.dataset.auto === "1") { const nm = V_BRANDS[k]; if (![...bEl.options].some(o => o.value === nm)) { const o = document.createElement("option"); o.value = nm; o.textContent = nm; bEl.appendChild(o); } bEl.value = nm; } });
    } }
  // eyes
  wrap.querySelectorAll(".vefb[id$=E], #ieEye").forEach(b => { const inp = b.closest(".vef").querySelector("input"); b.onclick = () => { const on = inp.type === "password"; inp.type = on ? "text" : "password"; b.innerHTML = on ? VIC.eyeoff : VIC.eye; }; });
  if (T === 1) {
    const pw = q("#iePw"); pwMeter(pw, q("#ieM"));
    q("#ieGen").onclick = () => genDialog(v => { pw.value = v; pw.dispatchEvent(new Event("input")); });
    q("#ieUGen").onclick = () => { const o = Object.assign({}, GEN_DEFAULT, db.settings.gen || {}); if (o.utype === "plus" && !o.uemail || o.utype === "catch" && !o.udomain) o.utype = "word"; const u = genUsername(o); q("#ieUser").value = u; };
    q("#edAddUri").onclick = () => { const d = document.createElement("div"); d.innerHTML = f("", "Website (URI)", "", { cls: "edUri", attrs: 'inputmode="url"' }); q("#edUris").insertBefore(d.firstChild, q("#edAddUri")); q("#edUris").lastElementChild.previousElementSibling.querySelector("input").focus(); };
  }
  // additional options
  if (q("#edMore")) { q("#edMore").onclick = () => { const x = q("#edExtra"); x.hidden = !x.hidden; q(".vedch").classList.toggle("up", !x.hidden); }; bindToggle(wrap, "ieRe", () => {}); }
  // custom fields
  const fl = q("#edFields");
  const addField = (name, value, type) => {
    const d = document.createElement("div"); d.className = "vgrp edf"; d.dataset.t = type;
    const valHtml = type === 2 ? '<div class="vsr">' + toggleHtml("", "Value", "", value === "true") + '</div>' : f("", "Value", value, { cls: "edfv", secret: type === 1, btns: type === 1 ? btn("", VIC.eye, "Show") : "" });
    d.innerHTML = f("", "Name", name, { cls: "edfn" }) + valHtml + '<button type="button" class="vedlink vdanger edfx">' + IC.trash + 'Remove field</button>';
    fl.appendChild(d);
    d.querySelector(".edfx").onclick = () => d.remove();
    const t = d.querySelector(".toggle"); if (t) { t.onclick = () => { const on = !t.classList.contains("on"); t.classList.toggle("on", on); t.setAttribute("aria-checked", on ? "true" : "false"); }; }
    const eb = d.querySelector(".vefb"); if (eb) eb.onclick = () => { const inp = d.querySelector(".edfv"); const on = inp.type === "password"; inp.type = on ? "text" : "password"; eb.innerHTML = on ? VIC.eyeoff : VIC.eye; };
  };
  fields.forEach(x => addField(x.name, x.value, x.type | 0));
  q("#edAddF").onclick = () => menuSheet("Field type", [{ icon: IC.edit, label: "Text", fn: () => addField("", "", 0) }, { icon: VIC.eye, label: "Hidden", fn: () => addField("", "", 1) }, { icon: IC.check, label: "Boolean", fn: () => addField("", "false", 2) }]);
  if (!isNew) q("#edDel").onclick = async () => { if (!(await confirmBox("Delete this item?", "“" + (it.name || "This item") + "” will be removed from the vault.", "Delete", true))) return; D.items = D.items.filter(x => x !== it); await vaultSave(); close(); vaultDraw(); toast("Deleted"); };
  // save
  q("#edSave").onclick = async () => {
    const name = val("ieName").trim();
    if (!name) { toast("Give it a name"); return; }
    it.name = name; it.fav = fav; it.notes = val("ieNotes"); it.folder = val("ieFolder") === "__new" ? "" : val("ieFolder"); it.updated = now();
    if (T !== 2) it.reprompt = q("#ieRe") && q("#ieRe").classList.contains("on") ? 1 : 0;
    if (T === 1) {
      const pw = val("iePw");
      if (!isNew && pw !== L.password && L.password) it.history = (it.history || []).concat([{ p: L.password, t: now() }]).slice(-5);
      it.login = { username: val("ieUser").trim(), password: pw, totp: val("ieTotp").trim(), uris: [...wrap.querySelectorAll(".edUri")].map(x => x.value.trim()).filter(Boolean) };
    }
    if (T === 3) it.card = { holder: val("ieHold").trim(), brand: val("ieBrand"), number: val("ieNum").replace(/\s+/g, ""), month: val("ieMon"), year: val("ieYr").trim(), code: val("ieCode").trim() };
    if (T === 4) { const o = {}; V_IDENT.forEach(([k]) => { const x = val("id_" + k).trim(); if (x) o[k] = x; }); it.identity = o; }
    const fs = [...wrap.querySelectorAll(".edf")].map(d => { const t = +d.dataset.t, n = d.querySelector(".edfn").value.trim(); return { name: n, value: t === 2 ? (d.querySelector(".toggle").classList.contains("on") ? "true" : "false") : d.querySelector(".edfv").value, type: t }; }).filter(x => x.name || x.value);
    if (fs.length) it.fields = fs; else delete it.fields;
    if (isNew) D.items.push(it);
    await vaultSave(); close(); vaultDraw(); toast("Saved");
  };
}

// ---- the generator ----
function genBodyHtml(o, page){
  return '<div class="genout"><span id="gOut" class="mono"></span><button class="icon-btn" id="gNew" type="button" aria-label="Make another">' + IC.refresh + '</button>' + (page ? '<button class="icon-btn" id="gCopy" type="button" aria-label="Copy">' + IC.copy + '</button>' : "") + '</div><div class="vmeter" id="gM"></div>' +
    '<div class="vtabs g"><button class="vtab" data-m="password">Password</button><button class="vtab" data-m="phrase">Passphrase</button>' + (page ? '<button class="vtab" data-m="user">Username</button>' : "") + '</div>' +
    '<div id="gPass"><div class="fld"><label for="gLen">Length: <b id="gLenV"></b></label><input type="range" id="gLen" min="8" max="64"></div>' +
    toggleHtml("gUp", "Capital letters", "", o.upper) + toggleHtml("gLo", "Small letters", "", o.lower) + toggleHtml("gDi", "Numbers", "", o.digits) + toggleHtml("gSy", "Symbols", "", o.symbols) + toggleHtml("gAm", "Avoid look-alikes", "Leaves out I, l, 1, O and 0", o.ambiguous) + '</div>' +
    '<div id="gPhr"><div class="fld"><label for="gWd">Words: <b id="gWdV"></b></label><input type="range" id="gWd" min="3" max="10"></div><div class="fld"><label for="gSep">Separator</label><input class="field" id="gSep" maxlength="2" autocomplete="off"></div>' + toggleHtml("gCap", "Capitalise words", "", o.cap) + toggleHtml("gNum", "Add a number", "", o.num) + '</div>' +
    (page ? '<div id="gUser"><div class="fld"><label for="gUType">Username type</label><select class="field" id="gUType"><option value="plus">Plus addressed email</option><option value="catch">Catch-all email</option><option value="word">Random word</option></select></div>' +
      '<div class="fld" id="gUEm"><label for="gUEmail">Email (required)</label><input class="field" id="gUEmail" type="email" autocomplete="off" placeholder="you@mail.com"><span class="hint">Uses your email provider’s subaddress, like you+abc@mail.com</span></div>' +
      '<div class="fld" id="gUDm"><label for="gUDomain">Domain name (required)</label><input class="field" id="gUDomain" autocomplete="off" placeholder="mydomain.com"><span class="hint">Mail sent to anything@your domain reaches you</span></div>' +
      '<div id="gUWd">' + toggleHtml("gUCap", "Capitalise", "", o.ucap) + toggleHtml("gUNum", "Include number", "", o.unum) + '</div></div>' : "");
}
function genBind(root, o, setCur){
  const q = s => root.querySelector(s);
  const run = () => { const cur = generate(o); setCur(cur); q("#gOut").textContent = cur || (o.mode === "user" ? (o.utype === "catch" ? "Type your domain below" : "Type your email below") : ""); if (o.mode === "user") { q("#gM").innerHTML = ""; db.settings.gen = Object.assign({}, o); persist(); return; } const b = entropyBits(cur, o), s = strengthOf(b); q("#gM").innerHTML = '' + meterBar(s[0]) + '<span class="' + s[1] + '">' + s[0] + " · about " + b + " bits</span>"; db.settings.gen = Object.assign({}, o); persist(); };
  const show = () => { q("#gPass").hidden = o.mode !== "password"; q("#gPhr").hidden = o.mode !== "phrase"; const gu = q("#gUser"); if (gu) { gu.hidden = o.mode !== "user"; q("#gUEm").hidden = o.utype !== "plus"; q("#gUDm").hidden = o.utype !== "catch"; q("#gUWd").hidden = o.utype !== "word"; } root.querySelectorAll(".vtab[data-m]").forEach(b => b.classList.toggle("on", b.dataset.m === o.mode)); };
  root.querySelectorAll(".vtab[data-m]").forEach(b => b.onclick = () => { o.mode = b.dataset.m; show(); run(); });
  const len = q("#gLen"), wd = q("#gWd"), sep = q("#gSep");
  len.value = o.len; q("#gLenV").textContent = o.len; wd.value = o.words; q("#gWdV").textContent = o.words; sep.value = o.sep;
  len.oninput = () => { o.len = +len.value; q("#gLenV").textContent = o.len; run(); };
  wd.oninput = () => { o.words = +wd.value; q("#gWdV").textContent = o.words; run(); };
  sep.oninput = () => { o.sep = sep.value; run(); };
  [["gUp", "upper"], ["gLo", "lower"], ["gDi", "digits"], ["gSy", "symbols"], ["gAm", "ambiguous"], ["gCap", "cap"], ["gNum", "num"]].forEach(([id, k]) => bindToggle(root, id, on => { o[k] = on; run(); }));
  if (q("#gUser")) {
    q("#gUType").value = o.utype; q("#gUEmail").value = o.uemail; q("#gUDomain").value = o.udomain;
    q("#gUType").onchange = e => { o.utype = e.target.value; show(); run(); };
    q("#gUEmail").oninput = e => { o.uemail = e.target.value; run(); };
    q("#gUDomain").oninput = e => { o.udomain = e.target.value; run(); };
    [["gUCap", "ucap"], ["gUNum", "unum"]].forEach(([id, k]) => bindToggle(root, id, on => { o[k] = on; run(); }));
  }
  q("#gNew").onclick = run;
  show(); run();
}
function genDialog(onUse){
  const o = Object.assign({}, GEN_DEFAULT, db.settings.gen || {}); if (o.mode === "user") o.mode = "password";
  let cur = "";
  const m = modal({ title: "Password generator", body: genBodyHtml(o, false), actions: [{ label: "Close" }, { label: onUse ? "Use this" : "Copy", cls: "pri", fn: () => { if (onUse) onUse(cur); else vCopy(cur, "Password"); } }] });
  genBind(m.body, o, v => { cur = v; });
}

// ---- vault settings: pages of the Settings tab ----
function vaultSettings(){ VAULT.page = "set"; VAULT.sub = ""; vaultDraw(); }
function vsHtml(sub){
  const s = db.settings, env = VAULT.env || {};
  const sel = (id, label, cur, opts, hint) => '<div class="vsr"><label for="' + id + '">' + label + '</label><select class="field" id="' + id + '">' + opts.map(o => '<option value="' + o[0] + '"' + (String(cur) === String(o[0]) ? " selected" : "") + '>' + o[1] + '</option>').join("") + '</select>' + (hint ? '<div class="hint muted">' + hint + '</div>' : "") + '</div>';
  const btn = (id, ic, t, cls) => '<button class="vrow vplain' + (cls ? " " + cls : "") + '" id="' + id + '">' + ic + '<span class="lb">' + t + '</span></button>';
  const note = t => '<p class="vnote2">' + t + '</p>';
  if (sub === "sec") { const cur = s.vaultLock || "same"; return ((NATIVE || window.__DEMO) ? vSecH("Unlock options") + '<div class="vgrp"><div class="vsr">' + toggleHtml("vsQ", "Unlock with fingerprint, face or PIN", "Opens the vault with your phone’s lock. The master password still works.", !!env.quick) + '</div></div>' : "") + vSecH("Session timeout") + '<div class="vgrp">' +
    sel("vsLock", "Session timeout", cur, [["same", "Same as the private folder"], ["leave", "Immediately"], ["1", "1 minute"], ["5", "5 minutes"], ["15", "15 minutes"], ["30", "30 minutes"], ["60", "1 hour"], ["240", "4 hours"], ["restart", "On app restart"], ["custom", "Custom"]]) +
    (cur === "custom" ? sel("vsCust", "Custom timeout", s.vaultCustom || 600, [[2, "2 minutes"], [10, "10 minutes"], [45, "45 minutes"], [120, "2 hours"], [360, "6 hours"], [480, "8 hours"], [600, "10 hours"], [720, "12 hours"], [1440, "24 hours"]]) : "") +
    sel("vsAct", "Session timeout action", s.vaultAct || "lock", [["lock", "Lock"], ["close", "Lock and turn off quick unlock"]]) + '</div>' +
    vSecH("Other") + '<div class="vgrp">' + btn("vsPw", IC.edit, "Change master password") + btn("vsLockNow", IC.lock, "Lock now") + btn("vsOut", IC.x, "Log out") + btn("vsDel", IC.trash, "Delete vault", "danger") + '</div>'; }
  if (false) return '<div class="vgrp">' + (NATIVE ? '<div class="vsr">' + toggleHtml("vsQ", "Unlock with fingerprint, face or PIN", "Opens the vault with your phone’s lock instead of typing the master password. The master password still works.", !!env.quick) + '</div>' : "") +
    sel("vsLock", "Lock the vault", s.vaultLock || "same", [["same", "Same as the private folder"], ["leave", "As soon as I leave the app"], ["5", "After 5 minutes away"], ["restart", "Only when the app restarts"]], "Follows the “Ask for your fingerprint or PIN” setting when it is the same as the private folder.") + '</div>' +
    '<div class="vgrp">' + btn("vsPw", IC.edit, "Change master password") + btn("vsLockNow", IC.lock, "Lock now") + '</div>';
  if (sub === "auto") return (NATIVE || window.__DEMO) ? vSecH("Autofill") + '<div class="vgrp"><div class="vsr">' + toggleHtml("vsAf", "Fill logins in the browser", "Works in KlickDock’s own browser on secure (https) pages. Never in private tabs.", nat("autofillOn") !== false) + '</div></div>' +
    vSecH("Additional options") + '<div class="vgrp"><div class="vsr">' + toggleHtml("vsTotp", "Copy TOTP automatically", "Copies the one-time code when you fill a login that has one.", s.vaultTotp !== false) + '</div><div class="vsr">' + toggleHtml("vsAsk", "Ask to add item", "Offers to save a login that isn’t in your vault.", s.vaultAsk !== false) + '</div>' +
    sel("vsMatch", "Default URI match detection", s.vaultMatch || "base", [["base", "Base domain"], ["host", "Host"], ["never", "Never"]]) + '</div>' +
    vSecH("Block auto-fill") + '<div class="vgrp"><div class="vsr"><textarea class="field" id="vsBlock" rows="4" placeholder="One site per line, like mybank.com">' + esc((s.vaultBlock || []).join("\n")) + '</textarea><div class="hint muted">Auto-fill will not be offered for these sites.</div></div></div>' : note("Autofill works in the KlickDock app’s own browser. Open the app on your phone to turn it on.");
  if (sub === "vault") return vSecH("Folders") + '<div class="vgrp">' + btn("vsFold", IC.folder, "Manage folders") + '</div>' + vSecH("Import") + '<div class="vgrp">' + btn("vsImp", IC.upload, "Import a file") + '</div>' + vSecH("Export") + '<div class="vgrp">' + btn("vsExE", IC.download, "Export (password protected)") + '</div>' +
    vSecH("Security check") + '<div class="vgrp">' + btn("vsBreach", IC.shield || IC.lock, "Check for exposed passwords") + '</div>' + note("Compares your saved passwords with known data leaks. Only the first 5 characters of a scrambled copy of each password are sent, so the passwords themselves never leave this device.") +
    note("Import takes Bitwarden .json (plain or password protected) and .csv files, and the .csv that Chrome, Edge, Firefox and most other managers export. The export is a Bitwarden password protected file, so it stays locked until you give its password.") +
    '<input type="file" id="vsFile" accept=".json,.csv,.txt,application/json,text/csv,text/plain" hidden>';
  if (sub === "other") return '<div class="vgrp"><div class="vsr">' + toggleHtml("vsSyncR", "Allow sync on refresh", "Pull the list down to save the backup copy.", s.vaultSyncR === true) + '</div><div class="vsyncrow"><p class="vnote2" id="vsSyncT">' + (s.vaultSynced ? "Last sync: " + new Date(s.vaultSynced).toLocaleString([], { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" }) : "Last sync: never") + '</p><button class="vsyncb" id="vsSync">Sync now</button></div></div>' +
    '<div class="vgrp">' + sel("vsClip", "Clear clipboard", s.vaultClip == null ? 30 : s.vaultClip, [[10, "10 seconds"], [20, "20 seconds"], [30, "30 seconds"], [60, "1 minute"], [120, "2 minutes"], [300, "5 minutes"], [0, "Never"]], "Automatically clear copied values from your clipboard.") + '</div>' +
    ((NATIVE || window.__DEMO) ? '<div class="vgrp"><div class="vsr">' + toggleHtml("vsCap", "Allow screen capture", "", s.vaultCap !== false) + '</div></div>' : "");
  return note("KlickDock keeps your passwords in a Bitwarden-style vault that lives only on this device. Nothing is sent anywhere and there is no account.") + '<div class="vgrp"><div class="vsr"><b>' + plural(VAULT.data.items.length, "item") + '</b><span class="muted"> and ' + plural(VAULT.data.folders.length, "folder") + '</span></div></div>';
}
function vsBind(c){
  const s = db.settings, q = x => c.querySelector(x), on = (x, fn) => { const el = q(x); if (el) el.onclick = fn; };
  if (q("#vsAf")) bindToggle(c, "vsAf", v => nat("setAutofill", v));
  if (q("#vsQ")) bindToggle(c, "vsQ", async v => {
    const t = q("#vsQ");
    if (v && !NATIVE) { t.classList.remove("on"); t.setAttribute("aria-checked", "false"); toast("Works in the app only"); return; }
    if (v) {
      const r = await vaultQuickOn();
      if (r !== "ok") { t.classList.remove("on"); t.setAttribute("aria-checked", "false"); toast(r === "cancelled" ? "Not turned on" : "Couldn’t turn it on. Does your phone have a screen lock?"); } else toast("Quick unlock is on");
    } else { vaultQuickOff(); toast("Quick unlock is off"); }
  });
  if (q("#vsLock")) q("#vsLock").onchange = e => { s.vaultLock = e.target.value; persist(); vaultDraw(); };
  if (q("#vsCust")) q("#vsCust").onchange = e => { s.vaultCustom = +e.target.value; persist(); };
  if (q("#vsAct")) q("#vsAct").onchange = e => { s.vaultAct = e.target.value; persist(); };
  if (q("#vsTotp")) bindToggle(c, "vsTotp", v => { s.vaultTotp = v; persist(); vaultOpts(); });
  if (q("#vsAsk")) bindToggle(c, "vsAsk", v => { s.vaultAsk = v; persist(); vaultOpts(); });
  if (q("#vsSyncR")) bindToggle(c, "vsSyncR", v => { s.vaultSyncR = v; persist(); });
  on("#vsSync", () => { vaultSync(); });
  if (q("#vsCap")) bindToggle(c, "vsCap", v => { s.vaultCap = v; persist(); vaultOpts(); });
  if (q("#vsMatch")) q("#vsMatch").onchange = e => { s.vaultMatch = e.target.value; persist(); vaultOpts(); };
  if (q("#vsBlock")) q("#vsBlock").onchange = e => { s.vaultBlock = [...new Set(e.target.value.split(/[\s,]+/).map(vHost).filter(Boolean))]; persist(); e.target.value = s.vaultBlock.join("\n"); vaultOpts(); };
  if (q("#vsClip")) q("#vsClip").onchange = e => { s.vaultClip = +e.target.value; persist(); };
  on("#vsLockNow", () => { vaultLock(); toast("Vault locked"); });
  on("#vsOut", () => { const q = VAULT.env && VAULT.env.quick; vaultLock(); if (q) vaultQuickOff(); toast("Logged out. Only your master password opens it now."); });
  on("#vsPw", async () => {
    const v = await vPwDialog("Change master password", "You will use the new one from now on.", ["Current password", "New password", "New password again"], "Change", async v => !(await vaultCheckPw(v[0])) ? "The current password is wrong." : v[1].length < 10 ? "Use at least 10 characters." : v[1] !== v[2] ? "The new ones don’t match." : "");
    if (v) { await vaultChangePw(v[1]); toast("Master password changed"); }
  });
  on("#vsFold", foldersDialog);
  on("#vsBreach", () => { vBreachReport(); });
  const file = q("#vsFile");
  on("#vsImp", () => file.click());
  if (file) file.onchange = async () => {
    const f = file.files && file.files[0]; file.value = ""; if (!f) return;
    try {
      const text = await f.text();
      const r = await vaultImportText(text, async () => { const v = await vPwDialog("Password protected file", "Type the password you set when you exported it.", ["File password"], "Open", async v => v[0] ? "" : "Type the password."); return v ? v[0] : null; });
      if (!r) return;
      vaultDraw();
      toast("Imported " + r.added + (r.skipped ? ", skipped " + r.skipped + " duplicates" : ""));
    } catch (e) { alertBox("Couldn’t import", e.message || "That file couldn’t be read."); }
  };
  on("#vsExE", async () => {
    const v = await vPwDialog("Encrypted export", "Choose a password for the file. You need it to open the export again.", ["File password", "Type it again"], "Export", async v => v[0].length < 10 ? "Use at least 10 characters." : v[0] !== v[1] ? "The two don’t match." : "");
    if (!v) return;
    const n = await saveTextFile("KlickDock-passwords-encrypted-" + stamp() + ".json", "application/json", await bwExportEncrypted(v[0])); if (n) toast("Saved " + n);
  });
  on("#vsDel", async () => {
    if (!(await confirmBox("Delete the vault?", "Every password in it is erased from this device and can’t be brought back unless you have an export.", "Delete everything", true))) return;
    const v = await vPwDialog("Type your master password", "To be sure it’s you.", ["Master password"], "Delete", async v => (await vaultCheckPw(v[0])) ? "" : "That isn’t the master password.");
    if (!v) return;
    vaultDelete(); VAULT.page = "home"; VAULT.sub = ""; vaultDraw(); toast("Vault deleted");
  });
}
function alertBox(title, text){ return new Promise(res => modal({ title, body: '<p class="muted" style="margin:6px 0 8px">' + esc(text) + '</p>', onClose: res, actions: [{ label: "OK", cls: "pri" }] })); }
function foldersDialog(){
  const D = VAULT.data;
  const draw = () => {
    m.body.innerHTML = D.folders.length ? '<div class="menu-list">' + D.folders.map(f => '<div class="vfold"><span>' + esc(f.name) + '</span><button class="icon-btn" data-ren="' + f.id + '" aria-label="Rename">' + IC.edit + '</button><button class="icon-btn" data-del="' + f.id + '" aria-label="Delete">' + IC.trash + '</button></div>').join("") + '</div>' : '<p class="muted">No folders yet. Make one from an item’s Folder box.</p>';
  };
  const m = modal({ title: "Folders", body: "", actions: [{ label: "Done", cls: "pri" }] });
  draw();
  m.body.addEventListener("click", async e => {
    const r = e.target.closest("[data-ren]"), d = e.target.closest("[data-del]");
    if (r) { const f = D.folders.find(x => x.id === r.dataset.ren); const n = await promptBox("Rename folder", "Name", f.name, "Rename"); if (n) { f.name = n; await vaultSave(); draw(); vaultDraw(); } }
    if (d) { const f = D.folders.find(x => x.id === d.dataset.del); if (await confirmBox("Delete “" + f.name + "”?", "The items in it are kept and move out of the folder.", "Delete", true)) { D.items.forEach(i => { if (i.folder === f.id) i.folder = ""; }); D.folders = D.folders.filter(x => x !== f); if (VAULT.tab === "f:" + f.id) VAULT.tab = "all"; await vaultSave(); draw(); vaultDraw(); } }
  });
}

// ---- exposed password check (the Have I Been Pwned range service) ----
// Only the first 5 characters of the password's SHA-1 go out. The rest is compared here, so the password itself never leaves the device.
async function vSha1(s){ const h = new Uint8Array(await crypto.subtle.digest("SHA-1", new TextEncoder().encode(s))); return [...h].map(b => b.toString(16).padStart(2, "0")).join("").toUpperCase(); }
const vRangeCache = new Map();
async function vRange(prefix){
  if (vRangeCache.has(prefix)) return vRangeCache.get(prefix);
  let txt = null;
  if (NATIVE && typeof Android.pwnedRange === "function") { const r = await ask("pwnedRange", [prefix], null, 20000); if (r && typeof r.t === "string") txt = r.t; }
  else { try { const r = await fetch("https://api.pwnedpasswords.com/range/" + prefix, { headers: { "Add-Padding": "true" } }); if (r.ok) txt = await r.text(); } catch (e) {} }
  if (txt != null) vRangeCache.set(prefix, txt);
  return txt;
}
// How many times this password shows up in known leaks. 0 means never, -1 means the check couldn't run.
async function vPwned(pw){
  if (!pw || !(window.crypto && crypto.subtle)) return -1;
  const h = await vSha1(pw), t = await vRange(h.slice(0, 5));
  if (t == null) return -1;
  const suf = h.slice(5);
  for (const line of t.split(/\r?\n/)) { const p = line.split(":"); if (p[0] === suf) return parseInt(p[1], 10) || 0; }
  return 0;
}
const vTimes = n => n >= 1e6 ? (Math.round(n / 1e5) / 10) + " million times" : n.toLocaleString("en-GB") + (n === 1 ? " time" : " times");
async function vBreachReport(){
  const items = vLogins().filter(i => i.login && i.login.password);
  if (!items.length) { toast("No saved passwords to check"); return; }
  const m = modal({ title: "Exposed passwords", body: '<p class="muted" id="vbMsg" style="margin:6px 0 8px"></p><div id="vbList"></div>', actions: [{ label: "Close", cls: "pri" }] });
  const msg = m.body.querySelector("#vbMsg"), list = m.body.querySelector("#vbList");
  const found = [], total = items.length; let done = 0, failed = 0, idx = 0;
  const upd = () => { msg.textContent = done < total ? "Checking " + done + " of " + total + "…" : failed === total ? "Couldn’t reach the check. Are you online?" : found.length ? plural(found.length, "login") + (found.length === 1 ? " uses" : " use") + " a password that has been in a data leak. Change " + (found.length === 1 ? "it." : "them.") + (failed ? " " + plural(failed, "login") + " couldn’t be checked." : "") : "None of your passwords were found in known leaks." + (failed ? " " + plural(failed, "login") + " couldn’t be checked." : ""); };
  upd();
  const worker = async () => { while (idx < total && !m.closed) { const i = items[idx++], n = await vPwned(i.login.password); done++; if (n < 0) failed++; else if (n > 0) { found.push({ i, n }); list.insertAdjacentHTML("beforeend", '<div class="vgrp" style="margin-top:8px"><div class="vsr"><b>' + esc(i.name || "(no name)") + '</b><div class="muted">' + esc(i.login.username || "") + '</div><div class="muted">Seen ' + vTimes(n) + ' in leaks</div></div></div>'); } upd(); } };
  await Promise.all([worker(), worker(), worker()]);
}

// ---- when it locks ----
// "Same as the private folder" follows the app's own lock (it calls __lock when the time is up). The others are watched here.
const vPrevLock = window.__lock;
function vTimeoutLock(){ vaultLock(); if ((db.settings.vaultAct || "lock") === "close" && VAULT.env && VAULT.env.quick) vaultQuickOff(); }
function vTimeoutMin(){ const p = db.settings.vaultLock || "same"; return /^\d+$/.test(p) ? +p : p === "custom" ? (db.settings.vaultCustom || 600) : null; }
window.__lock = () => { if (vPrevLock) vPrevLock(); if ((db.settings.vaultLock || "same") === "same") vTimeoutLock(); };
document.addEventListener("visibilitychange", () => {
  if (document.hidden) { VAULT.hiddenAt = now(); if (VAULT.open) { const p = db.settings.vaultLock || "same"; if (p === "leave" || (p === "same" && db.settings.lockWhen === "always")) vTimeoutLock(); } }
  else if (VAULT.open && VAULT.hiddenAt) { const m = vTimeoutMin(); if (m != null && now() - VAULT.hiddenAt > m * 60000) vTimeoutLock(); }
});
// The browser asks for these.
window.KD.vaultOpenScreen = () => { openVault(); };
window.KD.vaultBlockAdd = h => { const s = db.settings; h = vHost(h); if (!h) return; s.vaultBlock = [...new Set([...(s.vaultBlock || []), h])]; persist(); vaultOpts(); };
window.KD.vaultTotp = async id => { try { const it = VAULT.data && VAULT.data.items.find(i => i.id === id); if (!it || !it.login || !it.login.totp) return; const c = await totpCode(totpParse(it.login.totp)); vCopy(c, "Code"); } catch (e) {} };
try { vaultOpts(); } catch (e) {}
