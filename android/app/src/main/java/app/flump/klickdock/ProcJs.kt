package app.flump.klickdock

/** Runs the uBlock Origin style hiding rules that need more than CSS: :has-text, :upward and :remove. */
object ProcJs {
    val JS = """(function(){try{
if(!window.kdab||!kdab.proc)return;
var h=location.hostname;if(!h)return;
var list;try{list=JSON.parse(kdab.proc(h))}catch(e){return}
if(!list||!list.length)return;
var OPS=[':has-text(',':upward(',':remove('];
function parse(s){
 var idx=-1;
 for(var i=0;i<OPS.length;i++){var k=s.indexOf(OPS[i]);if(k>=0&&(idx<0||k<idx))idx=k}
 if(idx<0)return null;
 var base=s.slice(0,idx)||'*';var ops=[];var rest=s.slice(idx);
 while(rest){
  var op=null;
  for(var j=0;j<OPS.length;j++){if(rest.indexOf(OPS[j])===0){op=OPS[j];break}}
  if(!op)return null;
  var depth=1,p=op.length;
  while(p<rest.length&&depth>0){var c=rest.charAt(p);if(c==='\\'){p+=2;continue}if(c==='(')depth++;else if(c===')')depth--;p++}
  if(depth)return null;
  ops.push([op.slice(1,op.length-1),rest.slice(op.length,p-1)]);
  rest=rest.slice(p);
 }
 return {base:base,ops:ops};
}
function matcher(a){
 var m=/^\/(.*)\/([a-z]*)$/.exec(a);
 if(m){var re;try{re=new RegExp(m[1],m[2])}catch(e){return function(){return false}}return function(t){return re.test(t)}}
 return function(t){return t.indexOf(a)>=0};
}
var rules=[];
for(var i=0;i<list.length;i++){var r=parse(list[i]);if(r)rules.push(r)}
if(!rules.length)return;
function run(r){
 var els;
 try{els=Array.prototype.slice.call(document.querySelectorAll(r.base))}catch(e){return}
 var rm=false;
 for(var i=0;i<r.ops.length&&els.length;i++){
  var name=r.ops[i][0],arg=r.ops[i][1];
  if(name==='has-text'){var mt=matcher(arg);els=els.filter(function(e){var t=e.textContent||'';return t.length<20000&&mt(t)})}
  else if(name==='upward'){
   var n=parseInt(arg,10);var num=String(n)===arg;
   els=els.map(function(e){
    if(num){var x=e;var k=n;while(k-->0&&x)x=x.parentElement;return x}
    try{return e.parentElement&&e.parentElement.closest(arg)}catch(z){return null}
   }).filter(Boolean);
  }
  else if(name==='remove'){rm=true}
 }
 for(var q=0;q<els.length;q++){
  var e=els[q];
  if(e===document.body||e===document.documentElement)continue;
  if(rm){try{e.remove()}catch(z){}}
  else if(e.style&&e.style.display!=='none'){e.style.setProperty('display','none','important')}
 }
}
var tm=0,runs=0;
function all(){tm=0;runs++;for(var i=0;i<rules.length;i++)run(rules[i])}
function later(){if(tm||runs>400)return;tm=setTimeout(all,350)}
function start(){
 all();
 try{new MutationObserver(later).observe(document.documentElement,{childList:true,subtree:true})}catch(e){}
}
if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',start);else start();
}catch(e){}})();""".trimIndent()
}
