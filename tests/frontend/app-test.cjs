'use strict';
const {createApp,settle,waitFor,deferred,assert}=require('./harness.cjs');
const fs=require('node:fs');
const reports=[];
const now='2026-12-10T08:00:00';
function summary(id,title=id,count=2){return {sessionId:id,title,messageCount:count,updatedAt:now};}
function msg(role,content,id){return {id,sessionId:'fixture',role,content,createdAt:now};}
function clickSession(a,id){const b=a.w.document.querySelector(`button[data-session-id="${id}"]`);assert.ok(b,'session exists: '+id);b.click();}
function noErrors(a){assert.deepEqual(a.errors,[]);}
async function test(name,fn){try{await fn();reports.push({name,result:'PASS'});console.log('PASS '+name);}catch(e){reports.push({name,result:'FAIL',error:e.stack});console.error('FAIL '+name+'\n'+e.stack);}}
(async()=>{
 await test('empty state -> send -> persistent session -> new chat -> restore -> refresh',async()=>{
  const sessions=[];const histories={};let id;
  const a=createApp({sessions,histories,route:async(url,opts,result)=>{
   if(url.pathname==='/api/chat'&&opts.method==='POST'){
    const payload=JSON.parse(opts.body);id=payload.sessionId;
    histories[id]=[msg('user',payload.message,1),msg('assistant','今天 08:30 有数据库课程。',2)];
    sessions.push(summary(id,payload.message));
    return result({reply:histories[id][1].content});
   }
  }});
  try{
   await settle();assert.equal(a.$('empty-state').hidden,false);assert.equal(a.$('send').disabled,true);assert.equal(a.$('export-open').disabled,true);
   a.input('今天有什么课？');assert.equal(a.$('send').disabled,false);a.submit();
   await waitFor(()=>a.$('messages').querySelectorAll('.message-row').length===2&&!a.$('messages').querySelector('.pending'),'send saved and rendered');
   await settle();assert.match(a.$('messages').textContent,/数据库课程/);assert.equal(a.w.localStorage.getItem('ai-date-session-id'),id);
   assert.equal(a.$('export-open').disabled,false);assert.equal(a.$('input').value,'');
   a.click('new-chat');assert.notEqual(a.w.localStorage.getItem('ai-date-session-id'),id);assert.equal(a.$('messages').children.length,0);assert.equal(a.$('empty-state').hidden,false);
   clickSession(a,id);await settle();assert.match(a.$('messages').textContent,/数据库课程/);noErrors(a);
   const b=createApp({sessions,histories,storage:{'ai-date-session-id':id}});try{await settle();assert.match(b.$('messages').textContent,/数据库课程/);noErrors(b);}finally{b.close();}
  }finally{a.close();}
 });
 await test('pending answer is isolated when switching conversations',async()=>{
  const pending=deferred();const histories={A:[msg('user','A 的旧问题',1),msg('assistant','A 的旧回答',2)],B:[msg('user','B 的问题',3),msg('assistant','B 的回答',4)]};
  const sessions=[summary('A'),summary('B')];
  const a=createApp({sessions,histories,storage:{'ai-date-session-id':'A'},route:async(url,opts,result)=>{
   if(url.pathname==='/api/chat'&&opts.method==='POST'){const payload=JSON.parse(opts.body);assert.equal(payload.sessionId,'A');await pending.promise;histories.A.push(msg('user',payload.message,5),msg('assistant','仅属于 A 的新回答',6));return result({reply:'仅属于 A 的新回答'});}
  }});
  try{
   await settle();a.input('A 的新问题');a.submit();await settle();assert.ok(a.$('messages').querySelector('.pending'));
   clickSession(a,'B');await settle();assert.match(a.$('messages').textContent,/B 的回答/);assert.doesNotMatch(a.$('messages').textContent,/A 的新问题/);
   pending.resolve();await settle(20);assert.match(a.$('messages').textContent,/B 的回答/);assert.doesNotMatch(a.$('messages').textContent,/仅属于 A/);assert.equal(a.$('conversation-title').textContent,'B');
   clickSession(a,'A');await settle();assert.match(a.$('messages').textContent,/仅属于 A 的新回答/);assert.equal(a.$('messages').querySelectorAll('.message-row').length,4);noErrors(a);
  }finally{a.close();}
 });
 await test('background send failure restores the original session draft',async()=>{
  const pending=deferred();const histories={A:[msg('user','A old',1)],B:[msg('assistant','B current',2)]};
  const a=createApp({sessions:[summary('A'),summary('B')],histories,storage:{'ai-date-session-id':'A'},route:async(url,opts,result)=>{if(url.pathname==='/api/chat'&&opts.method==='POST'){await pending.promise;return result(null,500,'网络失败',500);}}});
  try{await settle();a.input('需要保留的 A 草稿');a.submit();await settle();clickSession(a,'B');await settle();pending.resolve();await settle(15);assert.match(a.$('messages').textContent,/B current/);assert.equal(a.w.sessionStorage.getItem('ai-date-draft-A'),'需要保留的 A 草稿');clickSession(a,'A');await settle();assert.equal(a.$('input').value,'需要保留的 A 草稿');noErrors(a);}finally{a.close();}
 });
 await test('out-of-order history responses cannot overwrite selected session',async()=>{
  const slowA=deferred();const histories={A:[msg('assistant','迟到的 A',1)],B:[msg('assistant','当前 B',2)],C:[]};
  const a=createApp({sessions:[summary('A'),summary('B'),summary('C')],histories,storage:{'ai-date-session-id':'C'},route:async(url,opts,result)=>{
   if(url.pathname==='/api/chat/history'&&url.searchParams.get('sessionId')==='A'){await slowA.promise;return result(histories.A);}
  }});
  try{await settle();clickSession(a,'A');clickSession(a,'B');await settle();assert.match(a.$('messages').textContent,/当前 B/);slowA.resolve();await settle(15);assert.match(a.$('messages').textContent,/当前 B/);assert.doesNotMatch(a.$('messages').textContent,/迟到的 A/);assert.equal(a.$('conversation-title').textContent,'B');noErrors(a);}finally{a.close();}
 });
 await test('TXT/Markdown export requests full history >200, retains source and excludes tools',async()=>{
  const full=Array.from({length:250},(_,i)=>msg(i%2?'assistant':'user','MSG'+String(i).padStart(3,'0'),i+1));
  full[0].content+='\n```java\nSystem.out.println("hello");\n```\n\\(\\frac{1}{2}\\)';
  full.splice(20,0,msg('tool','DO_NOT_EXPORT_INTERNAL_TOOL',1000));
  const a=createApp({sessions:[summary('A','<bad>:name/with?chars',250)],histories:{A:full.slice(-200)},exports:{A:full},storage:{'ai-date-session-id':'A'}});
  try{
   await settle();assert.equal(a.$('messages').querySelectorAll('.message-row').length,200);assert.equal(a.$('history-notice').hidden,false);
   a.click('export-open');assert.equal(a.$('export-dialog').open,true);a.w.document.querySelector('[data-export="md"]').click();await waitFor(()=>a.downloads.length===1,'Markdown download');
   let text=await a.downloads[0].blob.text();assert.match(text,/MSG000/);assert.match(text,/MSG249/);assert.match(text,/```java/);assert.ok(text.includes('\\(\\frac{1}{2}\\)'));assert.doesNotMatch(text,/DO_NOT_EXPORT/);assert.match(text,/## 智能管家/);assert.match(a.downloads[0].filename,/\.md$/);assert.doesNotMatch(a.downloads[0].filename,/[\\/:*?"<>|]/);assert.equal(a.$('export-dialog').open,false);
   a.click('export-open');a.w.document.querySelector('[data-export="txt"]').click();await waitFor(()=>a.downloads.length===2,'TXT download');text=await a.downloads[1].blob.text();assert.match(text,/MSG000/);assert.match(text,/MSG249/);assert.match(text,/【智能管家】/);assert.doesNotMatch(text,/DO_NOT_EXPORT/);assert.match(a.downloads[1].filename,/\.txt$/);
   assert.equal(a.requests.filter(x=>x.url.pathname==='/api/chat/export').length,2);noErrors(a);
  }finally{a.close();}
 });
 await test('empty export reports error and creates no misleading download',async()=>{
  const a=createApp({sessions:[summary('A')],histories:{A:[msg('user','old',1)]},exports:{A:[]},storage:{'ai-date-session-id':'A'}});
  try{await settle();a.click('export-open');a.w.document.querySelector('[data-export="txt"]').click();await settle();assert.equal(a.downloads.length,0);assert.match(a.$('export-status').textContent,/没有已保存/);assert.equal(a.w.document.querySelector('[data-export="txt"]').disabled,false);noErrors(a);}finally{a.close();}
 });
 await test('theme and collapsed panels persist across reload; cross-tab theme event applies',async()=>{
  const a=createApp({storage:{'ai-date-theme':'dark'}});
  try{
   await settle();assert.equal(a.w.document.documentElement.dataset.theme,'dark');a.click('theme-toggle');assert.equal(a.w.document.documentElement.dataset.theme,'light');assert.equal(a.w.localStorage.getItem('ai-date-theme'),'light');assert.equal(a.w.document.querySelector('[data-theme-choice="light"]').getAttribute('aria-pressed'),'true');
   a.click('sidebar-toggle');a.click('rail-toggle');a.click('workbench-toggle');await settle();
   const storage=Object.fromEntries(Array.from({length:a.w.localStorage.length},(_,i)=>{const k=a.w.localStorage.key(i);return[k,a.w.localStorage.getItem(k)];}));
   const b=createApp({storage});try{await settle();assert.equal(b.w.document.documentElement.dataset.theme,'light');assert.equal(b.$('app-shell').classList.contains('sidebar-collapsed'),true);assert.equal(b.$('utility-rail').classList.contains('rail-collapsed'),true);assert.equal(b.$('planner').hidden,false);b.w.dispatchEvent(new b.w.StorageEvent('storage',{key:'ai-date-theme',newValue:'dark'}));assert.equal(b.w.document.documentElement.dataset.theme,'dark');noErrors(b);}finally{b.close();}
   noErrors(a);
  }finally{a.close();}
 });
 await test('mobile history/planner drawers update inert, scrim and aria state',async()=>{
  const a=createApp({width:390,storage:{'ai-date-planner-open':'1'}});
  try{
   await settle();assert.equal(a.$('planner').hidden,true);assert.equal(a.$('history-sidebar').inert,true);assert.equal(a.$('drawer-scrim').hidden,true);
   a.click('mobile-menu');assert.equal(a.$('app-shell').classList.contains('history-open'),true);assert.equal(a.$('history-sidebar').inert,false);assert.equal(a.$('workspace').inert,true);assert.equal(a.$('mobile-menu').getAttribute('aria-expanded'),'true');assert.equal(a.$('drawer-scrim').hidden,false);
   a.w.document.querySelector('[data-open-tab="todo"]').click();await settle();assert.equal(a.$('app-shell').classList.contains('history-open'),false);assert.equal(a.$('planner').hidden,false);assert.equal(a.$('history-sidebar').inert,true);assert.equal(a.$('workspace').inert,true);
   a.w.document.dispatchEvent(new a.w.KeyboardEvent('keydown',{key:'Escape',bubbles:true}));assert.equal(a.$('planner').hidden,true);assert.equal(a.$('workspace').inert,false);assert.equal(a.$('drawer-scrim').hidden,true);
   a.click('mobile-menu');a.click('drawer-scrim');assert.equal(a.$('app-shell').classList.contains('history-open'),false);a.resize(1400);assert.equal(a.$('history-sidebar').inert,false);noErrors(a);
  }finally{a.close();}
 });
 await test('untrusted history, title, todo, course and AI HTML cannot create executable DOM',async()=>{
  const payload='<img src=x onerror="window.hacked=true"><script>window.hacked=true</script>';
  const a=createApp({sessions:[summary('A',payload)],histories:{A:[msg('user',payload,1),msg('assistant','**'+payload+'**\n```html\n'+payload+'\n```',2)]},todos:[{id:1,title:payload,content:payload,tags:payload,status:0,priority:2}],courses:[{id:1,courseName:payload,teacher:payload,location:payload,dayOfWeek:3,startTime:'08:00',endTime:'09:00'}],storage:{'ai-date-session-id':'A'}});
  try{await settle();assert.equal(a.$('messages').querySelectorAll('script,img').length,0);assert.equal(a.$('conversation-list').querySelectorAll('script,img').length,0);assert.ok(a.$('messages').textContent.includes(payload));a.click('workbench-toggle');await settle();assert.equal(a.$('list').querySelectorAll('script,img').length,0);a.click('tab-course');await settle();assert.equal(a.$('list').querySelectorAll('script,img').length,0);assert.equal(a.w.hacked,undefined);noErrors(a);}finally{a.close();}
 });
 await test('IME Enter and Shift+Enter do not submit; ordinary Enter submits once',async()=>{
  const a=createApp();
  try{await settle();a.input('中文输入');a.$('input').dispatchEvent(new a.w.KeyboardEvent('keydown',{key:'Enter',isComposing:true,bubbles:true,cancelable:true}));a.$('input').dispatchEvent(new a.w.KeyboardEvent('keydown',{key:'Enter',keyCode:229,bubbles:true,cancelable:true}));a.$('input').dispatchEvent(new a.w.KeyboardEvent('keydown',{key:'Enter',shiftKey:true,bubbles:true,cancelable:true}));await settle();assert.equal(a.requests.filter(x=>x.url.pathname==='/api/chat').length,0);a.$('input').dispatchEvent(new a.w.KeyboardEvent('keydown',{key:'Enter',bubbles:true,cancelable:true}));await settle();assert.equal(a.requests.filter(x=>x.url.pathname==='/api/chat').length,1);noErrors(a);}finally{a.close();}
 });
 await test('history failure prevents sending, retry recovers; auth errors are understandable',async()=>{
  let fail=true;const a=createApp({route:async(url,opts,result)=>{if(url.pathname==='/api/chat/history'&&fail)return result(null,401,'unauthorized',401);}});
  try{await settle();assert.equal(a.$('chat-error').hidden,false);assert.match(a.$('chat-error-text').textContent,/访问密钥/);a.input('test');assert.equal(a.$('send').disabled,true);a.submit();assert.equal(a.requests.filter(x=>x.url.pathname==='/api/chat').length,0);fail=false;a.click('history-retry');await settle();assert.equal(a.$('chat-error').hidden,true);assert.equal(a.$('send').disabled,false);noErrors(a);}finally{a.close();}
 });
 await test('completion uses only the selected session and Tab does not send', async()=>{
  const a=createApp({sessions:[summary('a'),summary('b')], histories:{a:[msg('user','查一下实验课',1)]}});
  try {
   await settle(); clickSession(a,'a'); await settle(); a.input('查一下');
   a.$('input').dispatchEvent(new a.w.KeyboardEvent('keydown',{key:'Tab',cancelable:true}));
   assert.equal(a.$('input').value,'查一下实验课');
   clickSession(a,'b'); await settle(); a.input('查一下');
   assert.equal(a.$('completion').hidden,true);
   assert.ok(!a.requests.some(r=>r.config.method==='POST')); noErrors(a);
  } finally {a.close();}
 });
 await test('UTF-8 file is scoped to one draft and sent as text',async()=>{
  const a=createApp({sessions:[summary('a'),summary('b')]});
  try {
   await settle(); clickSession(a,'a'); await settle();
   a.w.TextDecoder=TextDecoder;
   const file=new a.w.File(['下午复习'], 'notes.md');
   Object.defineProperty(a.$('file'),'files',{value:[file]});
   await a.$('file').onchange({target:a.$('file')});
   assert.equal(a.$('attachment').hidden,false);
   clickSession(a,'b'); await settle(); assert.equal(a.$('attachment').hidden,true);
   clickSession(a,'a'); await settle(); a.submit(); await settle();
   const body=JSON.parse(a.requests.find(r=>r.config.method==='POST').config.body);
   assert.equal(body.sessionId,'a'); assert.match(body.message,/下午复习/); noErrors(a);
  } finally {a.close();}
 });
 await test('cancel keeps session, confirm deletes only selected session',async()=>{
  const a=createApp({sessions:[summary('a')]});
  try {
   await settle(); clickSession(a,'a'); await settle();
   const remove=()=>a.w.document.querySelector('.remove-chat').click();
   a.w.confirm=()=>false; remove(); assert.ok(!a.requests.some(r=>r.config.method==='DELETE'));
   a.w.confirm=()=>true; remove(); await settle();
   assert.equal(a.requests.find(r=>r.config.method==='DELETE').url.searchParams.get('sessionId'),'a');
   assert.notEqual(a.w.localStorage.getItem('ai-date-session-id'),'a'); noErrors(a);
  } finally {a.close();}
 });
 await test('failed document restores question and attachment without a phantom sent row',async()=>{
  const a=createApp({route:async(url,opts,result)=>{if(url.pathname==='/api/chat')return result(null,500,'offline',500);}});
  try {
   await settle(); a.w.TextDecoder=TextDecoder;
   Object.defineProperty(a.$('file'),'files',{value:[new a.w.File(['notes'], 'a.txt')]});
   await a.$('file').onchange({target:a.$('file')});
   a.input('总结一下'); a.submit(); await settle();
   assert.equal(a.$('input').value,'总结一下');
   assert.equal(a.$('attachment').hidden,false);
   assert.equal(a.$('messages').querySelectorAll('.user').length,0);
   assert.equal(a.$('export-open').disabled,true); noErrors(a);
  } finally {a.close();}
 });
 await test('switching back during generation keeps the outgoing message',async()=>{
  const gate=deferred();
  const a=createApp({sessions:[summary('A'),summary('B')],storage:{'ai-date-session-id':'A'},
   route:async(url,opts,result)=>{if(url.pathname==='/api/chat'){await gate.promise;return result({reply:'ok'});}}});
  try {
   await settle(); a.input('待回复'); a.submit(); clickSession(a,'B'); await settle(); clickSession(a,'A'); await settle();
   assert.match(a.$('messages').textContent,/待回复/); assert.equal(a.$('send').disabled,true);
   gate.resolve(); await settle(); noErrors(a);
  } finally {gate.resolve();a.close();}
 });
 await test('PDF parsing blocks premature sends and includes extracted text',async()=>{
  const gate=deferred();
  const a=createApp({route:async(url,opts,result)=>{
   if(url.pathname==='/api/chat/document'){
    assert.equal(opts.body.get('file').name,'plan.pdf');
    await gate.promise;
    return result({text:'PDF 课程',truncated:false});
   }
  }});
  try {
   await settle(); a.input('总结一下');
   Object.defineProperty(a.$('file'),'files',{value:[new a.w.File(['sample'], 'plan.pdf')]});
   const read=a.$('file').onchange({target:a.$('file')});
   a.submit(); assert.equal(a.$('send').disabled,true);
   assert.ok(!a.requests.some(r=>r.url.pathname==='/api/chat'));
   gate.resolve(); await read; a.submit(); await settle();
   assert.match(a.requests.find(r=>r.url.pathname==='/api/chat').config.body,/PDF 课程/);
   noErrors(a);
  } finally {gate.resolve();a.close();}
 });
 await test('zip files never reach the document service',async()=>{
  const a=createApp();
  try{
   await settle();
   Object.defineProperty(a.$('file'),'files',{value:[new a.w.File(['sample'], 'plan.zip')]});
   await a.$('file').onchange({target:a.$('file')});
   assert.ok(!a.requests.some(r=>r.url.pathname==='/api/chat/document'));
   assert.equal(a.$('attachment').hidden,true); noErrors(a);
  }finally{a.close();}
 });
 await test('file card downloads one reply with token and the picker preserves drafts',async()=>{
  const row={...msg('assistant','# 复习计划',77),toolName:'file:docx'};
  const a=createApp({storage:{'ai-date-session-id':'A'},histories:{A:[row]},route:async(url,opts)=>{
   if(url.pathname==='/api/chat/download')return new Response('data',{headers:{'content-disposition':'attachment; filename=reply.docx'}});
  }});
  try{
   await settle();
   a.w.sessionStorage.setItem('ai-date-api-token','sample');
   const link=a.w.document.querySelector('.file-link');
   assert.ok(link.href.includes('messageId=77'));
   link.dispatchEvent(new a.w.MouseEvent('click',{bubbles:true,cancelable:true}));
   await waitFor(()=>a.downloads.length===1);
   assert.match(a.downloads[0].filename,/复习计划.docx$/);
   const req=a.requests.find(r=>r.url.pathname==='/api/chat/download');
   assert.equal(req.config.headers['X-API-Token'],'sample');
   assert.ok(!req.url.href.includes('sample'));
   a.input('学习安排'); a.click('generate');
   a.w.document.querySelector('[data-export="pptx"]').click();
   assert.equal(a.$('input').value,'请生成 PPT 文件：学习安排');
   noErrors(a);
  }finally{a.close();}
 });
 await test('exam templates limit formats and keep existing prompt',async()=>{
  const a=createApp();
  try {
   await settle();a.input('线性代数');a.click('generate');
   const type=a.$('study-type');type.value='参考答案与评分细则';type.onchange();
   assert.ok(a.w.document.querySelector('[data-export="xlsx"]').hidden);
   a.w.document.querySelector('[data-export="pdf"]').click();
   assert.equal(a.$('input').value,'请生成 PDF 文件：【参考答案与评分细则】线性代数');
   a.click('generate');assert.equal(type.value,'');
   assert.equal(a.w.document.querySelector('[data-export="xlsx"]').hidden,false);
   noErrors(a);
  } finally {a.close();}
 });
 fs.writeFileSync(__dirname + '/results.json',JSON.stringify({environment:'jsdom 31.0.1; DOM and mocked API behavior, not real browser layout',reports},null,2));
 const failed=reports.filter(x=>x.result==='FAIL');console.log(`\n${reports.length-failed.length}/${reports.length} scenarios passed`);if(failed.length)process.exitCode=1;
})();
