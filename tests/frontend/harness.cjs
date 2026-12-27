'use strict';
const {JSDOM, VirtualConsole}=require('jsdom');
const fs=require('node:fs');
const path=require('node:path');
const assert=require('node:assert/strict');
const root=path.resolve(__dirname,'../../src/main/resources/static');
const settle=async (turns=8)=>{for(let i=0;i<turns;i++) await new Promise(r=>setTimeout(r,2));};
async function waitFor(fn,label='condition',timeout=2500){
 const until=Date.now()+timeout;
 while(Date.now()<until){ if(fn())return; await settle(1); }
 throw new Error('Timed out waiting for '+label);
}
function deferred(){ let resolve,reject; const promise=new Promise((a,b)=>{resolve=a;reject=b;});return {promise,resolve,reject}; }
function createApp(options={}){
 const errors=[]; const requests=[];const downloads=[];const blobs=new Map();const media=new Map();let width=options.width||1400;let blobId=0;
 const virtualConsole=new VirtualConsole();
 virtualConsole.on('jsdomError',e=>errors.push(String(e)));
 const dom=new JSDOM(fs.readFileSync(path.join(root,'index.html'),'utf8'),{url:'http://localhost:8080',pretendToBeVisual:true,runScripts:'outside-only',virtualConsole});
 const w=dom.window;
 for(const [key,value] of Object.entries(options.storage||{}))w.localStorage.setItem(key,String(value));
 Object.defineProperty(w,'innerWidth',{get:()=>width,configurable:true});
 w.matchMedia=query=>{
  if(media.has(query))return media.get(query);
  const listeners=new Set();
  const m={media:query,onchange:null,addEventListener:(type,fn)=>listeners.add(fn),removeEventListener:(type,fn)=>listeners.delete(fn),addListener:fn=>listeners.add(fn),removeListener:fn=>listeners.delete(fn),dispatchEvent:e=>{for(const fn of listeners)fn(e);},_listeners:listeners};
  Object.defineProperty(m,'matches',{get:()=>{
   const max=/max-width\s*:\s*([\d.]+)px/.exec(query);const min=/min-width\s*:\s*([\d.]+)px/.exec(query);
   if(max)return width<=Number(max[1]);if(min)return width>=Number(min[1]);return false;
  }});media.set(query,m);return m;
 };
 const resize=next=>{width=next;for(const m of media.values())for(const fn of m._listeners)fn({matches:m.matches,media:m.media});w.dispatchEvent(new w.Event('resize'));};
 w.Headers=global.Headers;w.Request=global.Request;w.Response=global.Response;w.Blob=global.Blob;
 w.URL.createObjectURL=blob=>{const url='blob:test-'+(++blobId);blobs.set(url,blob);return url;};
 w.URL.revokeObjectURL=()=>{};
 w.HTMLAnchorElement.prototype.click=function(){downloads.push({filename:this.download,href:this.href,blob:blobs.get(this.href)});};
 w.HTMLDialogElement.prototype.showModal=function(){this.setAttribute('open','');};
 w.HTMLDialogElement.prototype.close=function(){this.removeAttribute('open');this.dispatchEvent(new w.Event('close'));};
 w.HTMLElement.prototype.scrollTo=function(){};
 w.HTMLElement.prototype.scrollIntoView=function(){};
 w.scrollTo=()=>{};w.confirm=()=>true;w.alert=message=>errors.push('Unexpected alert: '+message);
 w.setInterval=()=>1;w.clearInterval=()=>{};
 w.console.warn=()=>{};w.console.error=(...args)=>errors.push(args.map(String).join(' '));
 w.addEventListener('error',e=>errors.push(e.error?.stack||e.message));
 const sessions=options.sessions||[];
 const histories=options.histories||{};
 const exports=options.exports||histories;
 const result=(data,code=0,message='ok',status=200)=>({ok:status>=200&&status<300,status,statusText:status===200?'OK':'Error',headers:new Headers({'content-type':'application/json'}),json:async()=>({code,data,message})});
 const defaultRoute=async(url,config)=>{
  if(url.pathname==='/api/chat/sessions')return result(sessions);
  if(url.pathname==='/api/chat/history')return result(histories[url.searchParams.get('sessionId')]||[]);
  if(url.pathname==='/api/chat/export')return result(exports[url.searchParams.get('sessionId')]||[]);
  if(url.pathname==='/api/chat'&&config.method==='POST')return result({reply:'已收到。',toolTrace:[]});
  if(url.pathname==='/api/todos')return result(options.todos||[]);
  if(url.pathname==='/api/courses')return result(options.courses||[]);
  return result(null);
 };
 w.fetch=async(input,config={})=>{
  const url=new URL(input,'http://localhost:8080');requests.push({url,config});
  if(options.route){const custom=await options.route(url,config,result);if(custom!==undefined)return custom;}
  return defaultRoute(url,config);
 };
 for(const script of w.document.querySelectorAll('script:not([src])'))w.eval(script.textContent);
 w.eval(fs.readFileSync(path.join(root,'reply-renderer.js'),'utf8') + '\nwindow.renderRichReply = renderRichReply;');
 w.eval(fs.readFileSync(path.join(root,'app.js'),'utf8'));
 const $=id=>w.document.getElementById(id);
 const click=id=>$(id).click();
 const input=value=>{$('input').value=value;$('input').dispatchEvent(new w.Event('input',{bubbles:true}));};
 const submit=()=>{$('composer-form').dispatchEvent(new w.Event('submit',{bubbles:true,cancelable:true}));};
 return {dom,w,$,click,input,submit,resize,requests,downloads,errors,sessions,histories,exports,result,close:()=>w.close()};
}
module.exports={createApp,settle,waitFor,deferred,assert};
