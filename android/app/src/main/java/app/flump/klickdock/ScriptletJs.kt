package app.flump.klickdock

/** Runs uBlock Origin style scriptlets (set-constant, abort-on-property-read and so on) at the start of a page. The list of calls for the site comes from AdBlock.js through the kdab bridge. */
object ScriptletJs {
    const val JS = """(function(){
if(window.__kdsl)return;
var cfg;try{cfg=JSON.parse(window.kdab&&kdab.js?kdab.js(location.hostname):"[]")}catch(e){cfg=[]}
if(!cfg||!cfg.length)return;
try{Object.defineProperty(window,"__kdsl",{value:1})}catch(e){window.__kdsl=1}
var noop=function(){},tf=function(){return true},ff=function(){return false};
function val(s){
 switch(s){case"undefined":return undefined;case"false":case"no":return s==="no"?"no":false;case"true":return true;case"yes":return"yes";case"null":return null;
 case"noopFunc":return noop;case"trueFunc":return tf;case"falseFunc":return ff;case"throwFunc":return function(){throw 0};
 case"emptyStr":case"":return"";case"emptyArr":return[];case"emptyObj":return{};case"noopPromiseResolve":return function(){return Promise.resolve({})};}
 if(/^-?\d+(\.\d+)?$/.test(s)){var n=+s;if(Math.abs(n)<=32767)return n}
 return s;
}
function rx(p){
 if(p===undefined||p==="")return null;
 var neg=false;if(p[0]==="!"){neg=true;p=p.slice(1)}
 var m=/^\/(.+)\/([gimsu]*)$/.exec(p),r;
 try{r=m?new RegExp(m[1],m[2].replace("g","")):null}catch(e){r=null}
 return{t:function(s){s=String(s);var ok=r?r.test(s):s.indexOf(p)>=0;return neg?!ok:ok}};
}
// walks a.b.c and calls leaf(owner,prop) as soon as the owner exists (waits with a setter when a link in the chain isn't there yet)
function chain(o,parts,i,leaf){
 var p=parts[i];
 if(i===parts.length-1){leaf(o,p);return}
 var cur;try{cur=o[p]}catch(e){}
 if(cur&&(typeof cur==="object"||typeof cur==="function")){chain(cur,parts,i+1,leaf);return}
 var d=Object.getOwnPropertyDescriptor(o,p);if(d&&d.configurable===false)return;
 var held=cur;
 try{Object.defineProperty(o,p,{configurable:true,enumerable:true,get:function(){return held},set:function(v){held=v;if(v&&(typeof v==="object"||typeof v==="function"))chain(v,parts,i+1,leaf)}})}catch(e){}
}
function prop(path,leaf){try{chain(window,path.split("."),0,leaf)}catch(e){}}
var S={};
S.setconstant=function(a){
 var v=val(a[1]===undefined?"":a[1]);
 prop(a[0],function(o,p){
  var d=Object.getOwnPropertyDescriptor(o,p);if(d&&d.configurable===false)return;
  try{Object.defineProperty(o,p,{configurable:true,enumerable:true,get:function(){return v},set:function(x){}})}catch(e){}
 });
};
S.aopr=function(a){
 var id="kd"+Math.random().toString(36).slice(2);
 prop(a[0],function(o,p){
  var d=Object.getOwnPropertyDescriptor(o,p);if(d&&d.configurable===false)return;
  var held=o[p];
  try{Object.defineProperty(o,p,{configurable:true,enumerable:true,get:function(){throw new ReferenceError(id)},set:function(v){held=v}})}catch(e){}
 });
 var oe=window.onerror;window.onerror=function(m){if(typeof m==="string"&&m.indexOf(id)>=0)return true;if(typeof oe==="function")return oe.apply(this,arguments)};
};
S.aopw=function(a){
 var id="kd"+Math.random().toString(36).slice(2);
 prop(a[0],function(o,p){
  var d=Object.getOwnPropertyDescriptor(o,p);if(d&&d.configurable===false)return;
  var held=o[p];
  try{Object.defineProperty(o,p,{configurable:true,enumerable:true,get:function(){return held},set:function(v){throw new ReferenceError(id)}})}catch(e){}
 });
 var oe=window.onerror;window.onerror=function(m){if(typeof m==="string"&&m.indexOf(id)>=0)return true;if(typeof oe==="function")return oe.apply(this,arguments)};
};
S.acs=function(a){
 var needle=rx(a[1]),ctx=rx(a[2]),id="kd"+Math.random().toString(36).slice(2);
 prop(a[0],function(o,p){
  var d=Object.getOwnPropertyDescriptor(o,p);if(d&&d.configurable===false)return;
  var held=o[p];
  function chk(){
   var s=document.currentScript;if(!s)return;
   var txt=s.textContent||"";if(s.src&&!txt)txt="";
   if(needle&&!needle.t(txt+" "+(s.src||"")))return;
   if(ctx&&!ctx.t(s.src||txt))return;
   throw new ReferenceError(id);
  }
  try{Object.defineProperty(o,p,{configurable:true,enumerable:true,get:function(){chk();return held},set:function(v){chk();held=v}})}catch(e){}
 });
 var oe=window.onerror;window.onerror=function(m){if(typeof m==="string"&&m.indexOf(id)>=0)return true;if(typeof oe==="function")return oe.apply(this,arguments)};
};
function timer(name){return function(a){
 var needle=rx(a[0]),dl=a[1]===undefined||a[1]===""?null:+a[1],orig=window[name];
 window[name]=function(fn,d){
  try{var s=typeof fn==="function"?Function.prototype.toString.call(fn):String(fn);
   if((!needle||needle.t(s))&&(dl===null||isNaN(dl)||+d===dl))return 0}catch(e){}
  return orig.apply(this,arguments);
 };
}}
S.nostif=timer("setTimeout");S.nosiif=timer("setInterval");
S.aeld=function(a){
 var type=rx(a[0]),needle=rx(a[1]),orig=EventTarget.prototype.addEventListener;
 EventTarget.prototype.addEventListener=function(t,h){
  try{var s=typeof h==="function"?Function.prototype.toString.call(h):(h&&h.handleEvent?Function.prototype.toString.call(h.handleEvent):"");
   if((!type||type.t(t))&&(!needle||needle.t(s)))return}catch(e){}
  return orig.apply(this,arguments);
 };
};
S.nowoif=function(a){
 var needle=rx(a[0]),orig=window.open;
 window.open=function(u){if(!needle||needle.t(u))return null;return orig.apply(this,arguments)};
};
function onDom(f){if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",f,{once:true});else f()}
function watch(f){onDom(function(){f();try{new MutationObserver(f).observe(document.documentElement,{childList:true,subtree:true,attributes:true})}catch(e){}})}
S.rc=function(a){var cls=(a[0]||"").split("|"),sel=a[1]||"."+cls[0];watch(function(){try{document.querySelectorAll(sel).forEach(function(e){cls.forEach(function(c){e.classList.remove(c)})})}catch(e){}})};
S.ra=function(a){var at=(a[0]||"").split("|"),sel=a[1]||"["+at[0]+"]";watch(function(){try{document.querySelectorAll(sel).forEach(function(e){at.forEach(function(c){e.removeAttribute(c)})})}catch(e){}})};
var ALIAS={"set-constant":"setconstant","set":"setconstant","abort-on-property-read":"aopr","aopr":"aopr","abort-on-property-write":"aopw","aopw":"aopw",
"abort-current-script":"acs","acs":"acs","abort-current-inline-script":"acs","acis":"acs","no-setTimeout-if":"nostif","nostif":"nostif","setTimeout-defuser":"nostif","prevent-setTimeout":"nostif",
"no-setInterval-if":"nosiif","nosiif":"nosiif","setInterval-defuser":"nosiif","prevent-setInterval":"nosiif","addEventListener-defuser":"aeld","aeld":"aeld","prevent-addEventListener":"aeld",
"no-window-open-if":"nowoif","nowoif":"nowoif","window.open-defuser":"nowoif","remove-class":"rc","rc":"rc","remove-attr":"ra","ra":"ra"};
for(var i=0;i<cfg.length;i++){
 try{var c=cfg[i],n=String(c[0]).replace(/\.js$/,""),f=S[ALIAS[n]];if(f)f(c.slice(1))}catch(e){}
}
})();
"""
}

/** Removes "ads blocker detected, please disable it" walls by what they say and how they cover the page (their class names are random, so rules can't find them). Only runs where the ad blocker is on for the site. */
object WallJs {
    const val JS = """(function(){
if(window.__kdwall)return;
try{if(!(window.kdab&&kdab.wall&&kdab.wall(location.hostname)))return}catch(e){return}
window.__kdwall=1;
var A=/\bad[s]?[\s-]*block(?:er|ers|ing)?\b|\bblock(?:ing)?\s+(?:the\s+)?ads?\b/i,B=/disabl|turn(?:ing)?\s+off|white[\s-]?list|allow|pause|deactivat|support us/i;
var found=false;
function cs(e){try{return getComputedStyle(e)}catch(x){return null}}
function scan(root){
 if(!root||!document.body)return;
 var w=document.createTreeWalker(root,NodeFilter.SHOW_TEXT,null),n,hits=[];
 while((n=w.nextNode())){var t=n.nodeValue;if(t.length>3&&t.length<400&&A.test(t))hits.push(n)}
 hits.forEach(function(n){
  var el=n.parentElement,best=null;
  for(var i=0;el&&el!==document.body&&el!==document.documentElement&&i<14;i++,el=el.parentElement){
   if((el.textContent||"").length>1500)break;
   var s=cs(el);if(!s)break;
   if(s.position==="fixed"||s.position==="absolute"||s.position==="sticky")best=el;
  }
  if(best&&B.test(best.textContent||"")){best.remove();found=true}
 });
}
function clean(){
 if(!found||!document.body)return;
 var vw=innerWidth,vh=innerHeight,list=document.body.children;
 for(var i=list.length-1;i>=0;i--){
  var e=list[i],s=cs(e);if(!s||s.position!=="fixed")continue;
  var tx=(e.textContent||"").trim(),r=e.getBoundingClientRect();
  if((!tx&&r.width>=vw*0.9&&r.height>=vh*0.9)||(tx.length<80&&/^powered\s+by/i.test(tx)))e.remove();
 }
 if(!document.getElementById("kd-wall")){
  var st=document.createElement("style");st.id="kd-wall";
  st.textContent="html,body{overflow:auto!important;filter:none!important}";
  document.documentElement.appendChild(st);
 }
}
function pass(){scan(document.body);clean()}
// first seconds of a page: look at new and changed elements the moment they appear, before the browser paints them, so the wall never flashes
function quick(el){
 if(!el||el.nodeType!==1||!document.body)return;
 var t=el.textContent;if(!t||t.length<20||t.length>1500||!A.test(t))return;
 scan(el);clean();
}
try{
 var fo=new MutationObserver(function(ms){
  for(var i=0;i<ms.length;i++){
   var m=ms[i];
   if(m.type==="attributes")quick(m.target);
   else for(var j=0;j<m.addedNodes.length;j++)quick(m.addedNodes[j]);
  }
 });
 fo.observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:["style","class","hidden"]});
 setTimeout(function(){fo.disconnect()},20000);
}catch(e){}
var ticks=0,iv=setInterval(function(){pass();if(++ticks>80)clearInterval(iv)},500);
function arm(){
 if(!document.body){setTimeout(arm,100);return}
 pass();
 var tm=0;
 new MutationObserver(function(){if(tm)return;tm=setTimeout(function(){tm=0;pass()},300)}).observe(document.body,{childList:true});
}
arm();
})();
"""
}
