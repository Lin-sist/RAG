import { createServer as createHttpServer } from 'node:http'
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import { createRenderer, h, nextTick, reactive, ssrContextKey } from 'vue'
import { createPinia } from 'pinia'
import { routeLocationKey } from 'vue-router'
import { fileURLToPath } from 'node:url'
globalThis.localStorage = { getItem() { return null }, setItem() {}, removeItem() {} }
globalThis.HTMLElement = class {}
globalThis.document = { activeElement: null }
globalThis.__reader = { calls: [], handle: async () => ({ data: { data: {} } }) }
const server = await createServer({ configFile: false, optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: { server: createHttpServer() } }, appType: 'custom',
  resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } }, plugins: [vue(), {
    name: 'reader-requests', enforce: 'pre', resolveId(id, importer) { if (id === './request' && importer?.replaceAll('\\', '/').includes('/src/api/')) return '\0reader-api' },
    load(id) { if (id === '\0reader-api') return `export default { get(url,config) { globalThis.__reader.calls.push({method:'GET',url,config}); return globalThis.__reader.handle(url,config) }, post(url,body,config) { globalThis.__reader.calls.push({method:'POST',url,body,config}); return globalThis.__reader.handle(url,config,body) } }` },
  }] })
const renderer = createRenderer({ createElement: type => ({ type, children: [] }), createText: text => ({ text }), createComment: text => ({ text }), setText(n,t) { n.text=t }, setElementText(n,t) { n.text=t }, insert(n,p) { n.parent=p; p.children.push(n) }, remove(n) { n.parent.children=n.parent.children.filter(x=>x!==n) }, parentNode:n=>n.parent, nextSibling:()=>null, patchProp() {} })
const flush=async()=>{for(let i=0;i<20;i++){await Promise.resolve();await nextTick()}}
const response=data=>({data:{data}})
const deferred=()=>{let resolve;const promise=new Promise(r=>resolve=r);return{resolve,promise}}
const meta=(id,mode='PARSED_TEXT')=>({documentId:id,title:`document-${id}`,fileType:'md',status:'COMPLETED',mode,version:'v1',totalChars:6,chunkCount:24})
const text=(cursor=0)=>({version:'v1',start:cursor,end:cursor+3,text:'abc',totalChars:6,nextCursor:cursor===0?3:null})
try {
  const Drawer=(await server.ssrLoadModule('/src/components/document/DocumentReaderDrawer.vue')).default
  const {useDocumentReaderStore}=await server.ssrLoadModule('/src/stores/documentReader.ts')
  const {useAuthStore}=await server.ssrLoadModule('/src/stores/auth.ts')
  const {readerHighlight}=await server.ssrLoadModule('/src/utils/documentReader.ts')
  const Sources=(await server.ssrLoadModule('/src/components/chat/AnswerSources.vue')).default
  function mount() {
    const pinia=createPinia(), store=useDocumentReaderStore(pinia),auth=useAuthStore(pinia),route=reactive({fullPath:'/chat'})
    const app=renderer.createApp({...Drawer,render:()=>h('div')});app.use(pinia);app.provide(ssrContextKey,{});app.provide(routeLocationKey,route);app.mount({children:[]})
    return {app,store,auth,route,state:app._instance.setupState}
  }
  await test('reader pages only GET content and retains exact navigation positions',async()=>{
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c)=>response(url.endsWith('/text')?text(c.params.cursor):meta(1))
    const m=mount();m.store.open({kbId:7,documentId:1});await flush();assert.equal(m.state.textPage.start,0)
    await m.state.nextPage();assert.equal(m.state.textPage.start,3);assert.deepEqual(m.state.previous,[0]);await m.state.previousPage();assert.equal(m.state.textPage.start,0)
    assert.ok(globalThis.__reader.calls.every(c=>c.url.includes('/reader')&&!c.url.includes('/ask')));m.app.unmount()
  })
  await test('late metadata or page cannot restore a closed, switched or logged-out reader',async()=>{
    const old=deferred();globalThis.__reader.handle=async(url,c)=>url.includes('/documents/1/')?old.promise:response(url.endsWith('/text')?text(c.params.cursor):meta(2))
    const m=mount();m.store.open({kbId:7,documentId:1});m.store.open({kbId:7,documentId:2});await flush();old.resolve(response(meta(1)));await flush();assert.equal(m.state.info.documentId,2)
    const page=deferred();globalThis.__reader.handle=()=>page.promise;const pending=m.state.nextPage();m.auth.sessionRevision++;page.resolve(response(text(3)));await pending;await flush();assert.equal(m.store.target,null);assert.equal(m.state.textPage,null);assert.deepEqual(m.state.previous,[]);m.app.unmount()
  })
  await test('failed focus reauthorizes the same document and opens its beginning without guessed highlights',async()=>{
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c)=>{if(url.endsWith('/focus'))throw Error('deleted source');return response(url.endsWith('/text')?text(c.params.cursor):meta(1))}
    const m=mount();m.store.open({kbId:7,documentId:1,chunkId:'gone'});await flush();assert.equal(m.state.info.documentId,1);assert.equal(m.state.focus,null);assert.equal(m.state.textPage.start,0);assert.match(m.state.focusError,/引用位置暂不可用/)
    assert.equal(globalThis.__reader.calls.filter(c=>c.url.endsWith('/reader')).length,2);m.app.unmount()
  })
  await test('focus denial or failed reauthorization still clears private content',async()=>{
    const {ApiError}=await server.ssrLoadModule('/src/api/errors.ts')
    globalThis.__reader.handle=async url=>{if(url.endsWith('/focus'))throw new ApiError('无权读取',403);return response(meta(1))}
    const denied=mount();denied.store.open({kbId:7,documentId:1,chunkId:'gone'});await flush();assert.equal(denied.state.info,null);assert.equal(denied.state.textPage,null);denied.app.unmount()
    let reads=0;globalThis.__reader.handle=async url=>{if(url.endsWith('/focus')||++reads>1)throw new ApiError('已删除',404);return response(meta(1))}
    const gone=mount();gone.store.open({kbId:7,documentId:1,chunkId:'gone'});await flush();assert.equal(gone.state.info,null);assert.equal(gone.state.textPage,null);gone.app.unmount()
  })
  await test('Markdown has a reading view, honest oversized-block source fallback and a recoverable legacy format',async()=>{
    globalThis.__reader.handle=async(url,c)=>response(url.endsWith('/text')?text(c.params.cursor):{...meta(1),textFormat:'MARKDOWN',markdownFallbackCursors:[3]})
    const m=mount();m.store.open({kbId:7,documentId:1});await flush();assert.equal(m.state.showMarkdown,true);m.state.viewMode='source';assert.equal(m.state.showMarkdown,false);m.state.viewMode='reading';await m.state.nextPage();assert.equal(m.state.markdownPageFallback,true);assert.equal(m.state.showMarkdown,false);m.app.unmount()
    globalThis.__reader.handle=async(url,c)=>response(url.endsWith('/text')?text(c.params.cursor):url.endsWith('/backfill')?{canBackfill:true,reason:'MARKDOWN_SOURCE_REQUIRED',expectedRevision:3,allowedTypes:['md'],maxFileBytes:10485760}:meta(1))
    const old=mount();old.store.open({kbId:7,documentId:1});await flush();assert.equal(old.state.needsMarkdownSource,true);assert.equal(old.state.capability.reason,'MARKDOWN_SOURCE_REQUIRED');old.app.unmount()
  })
  await test('Markdown safely renders headings, tables and code, highlights only verified blocks, and never fetches images',async()=>{
    const {renderReaderMarkdown}=await server.ssrLoadModule('/src/utils/readerMarkdown.ts')
    const body='# 标题\n\n**重点** 和 _强调_。\n\n| 模块 | 状态 |\n| --- | --- |\n| Java | 完成 |\n\n```mermaid\nflowchart TD\nA-->B\n```\n\n<script>alert(1)</script>\n![图片](https://tracker.invalid/a.png)\n[x](javascript:alert(1))\n[安全](https://example.com)'
    const page={version:'source-v1',start:0,end:body.length,text:body,totalChars:body.length,nextCursor:null}
    const focus={location:'EXACT',version:'source-v1',start:body.indexOf('Java'),end:body.indexOf('Java')+4}
    const html=renderReaderMarkdown(page,focus);assert.match(html,/<h1[^>]*>标题<\/h1>/);assert.match(html,/id="reader-heading-标题"/);assert.match(html,/<table>/);assert.match(html,/<strong>重点<\/strong>/);assert.match(html,/<tr data-reader-hit="true"/);assert.match(html,/flowchart TD/)
    assert.doesNotMatch(html,/<script|<img|href="javascript:/);assert.match(html,/&lt;script&gt;/);assert.match(html,/rel="noopener noreferrer"/)
    assert.doesNotMatch(renderReaderMarkdown(page,{...focus,version:'old'}),/data-reader-hit/)
  })
  await test('legacy focus starts at actual target block and route navigation clears private text',async()=>{
    globalThis.__reader.handle=async(url,c)=>response(url.endsWith('/focus')?{chunk:{chunkId:'hit',chunkIndex:22,content:'actual'},location:'CHUNK_ONLY',cursor:null}:url.endsWith('/chunks')?{chunks:[{chunkId:'hit',chunkIndex:22,content:'actual'}],nextAfterIndex:null}:meta(1,'INDEXED_CHUNKS'))
    const m=mount();m.store.open({kbId:7,documentId:1,chunkId:'hit'});await flush();assert.equal(m.state.position,21);assert.equal(m.state.chunkPage.chunks[0].content,'actual');m.route.fullPath='/kb';await flush();assert.equal(m.store.target,null);m.app.unmount()
  })
  await test('highlight uses only verified matching-version intersection without interpreting HTML',()=>{
    const page={version:'v1',start:10,end:16,text:'<a>😀x'}
    assert.deepEqual(readerHighlight(page,{version:'v1',location:'EXACT',start:12,end:17}),{before:'<a',hit:'>😀x',after:''})
    assert.equal(readerHighlight(page,{version:'other',location:'EXACT',start:10,end:16}).hit,'')
    assert.equal(readerHighlight(page,{version:'v1',location:'CHUNK_ONLY',start:10,end:16}).hit,'')
  })
  await test('source identity stays with its answer instead of the currently selected KB',async()=>{
    const pinia=createPinia();const app=renderer.createApp({...Sources,render:()=>h('div')},{kbId:7,resetKey:1});app.use(pinia);app.provide(ssrContextKey,{});app.mount({children:[]})
    const s=app._instance.setupState;assert.equal(s.canRead({documentId:9,chunkId:'hit'}),true);assert.equal(s.canRead({documentTitle:'guess.md'}),false)
    s.openReader({documentId:9,chunkId:'hit'});assert.deepEqual(useDocumentReaderStore(pinia).target,{kbId:7,documentId:9,chunkId:'hit'});app.unmount()
  })
  await test('citation on page three shows true total and can navigate to its real previous page',async()=>{
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c)=>response(url.endsWith('/focus')?{chunk:{chunkId:'hit',chunkIndex:46,content:'actual'},location:'CHUNK_ONLY',cursor:null}:url.endsWith('/chunks')?{chunks:[{chunkId:'hit',chunkIndex:46,content:'actual'}],nextAfterIndex:c.params.afterIndex===59?null:c.params.afterIndex+20}:{...meta(1,'INDEXED_CHUNKS'),chunkCount:79,pageCursors:[-1,19,39,59]})
    const m=mount();m.store.open({kbId:7,documentId:1,chunkId:'hit'});await flush();assert.equal(m.state.currentPage,3);assert.equal(m.state.pageCursors.length,4);assert.equal(m.state.position,39);assert.equal(m.state.canPrevious,true)
    await m.state.previousPage();assert.equal(m.state.currentPage,2);assert.equal(m.state.position,19);await m.state.jumpToFocus();assert.equal(m.state.currentPage,3);m.app.unmount()
  })
  await test('text page catalog uses stored cursor boundaries and fails closed on a changed next cursor',async()=>{
    globalThis.__reader.handle=async(url,c)=>response(url.endsWith('/text')?text(c.params.cursor):{...meta(1),pageCursors:[0,3]})
    const m=mount();m.store.open({kbId:7,documentId:1});await flush();assert.equal(m.state.currentPage,1);await m.state.nextPage();assert.equal(m.state.currentPage,2);assert.equal(m.state.canPrevious,true);m.app.unmount()
    globalThis.__reader.handle=async url=>response(url.endsWith('/text')?{...text(),nextCursor:5}:{...meta(1),pageCursors:[0,3]})
    const stale=mount();stale.store.open({kbId:7,documentId:1});await flush();assert.match(stale.state.error,/分页已变化/);assert.equal(stale.state.textPage,null);stale.app.unmount()
  })
  await test('missing and malformed catalogs never invent a total from chunkCount',async()=>{
    const {readerPageCursors,readerFocusCursor}=await server.ssrLoadModule('/src/utils/documentReader.ts')
    assert.equal(readerPageCursors(meta(1)),null);assert.equal(readerPageCursors({...meta(1),pageCursors:[0,0]}),null)
    assert.deepEqual(readerPageCursors({...meta(1,'INDEXED_CHUNKS'),pageCursors:[-1,57,117]}),[-1,57,117])
    assert.equal(readerFocusCursor({...meta(1,'INDEXED_CHUNKS'),pageCursors:[-1,57,117]},{chunk:{chunkIndex:57}}),-1)
    assert.equal(readerFocusCursor({...meta(1,'INDEXED_CHUNKS'),pageCursors:[-1,57,117]},{chunk:{chunkIndex:58}}),57)
  })
  await test('early focus release preserves the trigger until the drawer model actually closes',()=>{
    let focused=0;const trigger=new HTMLElement();trigger.isConnected=true;trigger.focus=()=>{focused++;document.activeElement=trigger};document.activeElement=trigger
    const store=useDocumentReaderStore(createPinia());store.open({kbId:7,documentId:1});store.restoreFocus();assert.equal(focused,0)
    document.activeElement=null;store.close();store.restoreFocus();assert.equal(focused,1);store.restoreFocus();assert.equal(focused,1);document.activeElement=null
  })
  const eligible={canBackfill:true,reason:'ELIGIBLE',expectedRevision:3,allowedTypes:['md'],maxFileBytes:10485760,maxTextBytes:8388608}
  const select=(m)=>m.state.chooseFile({target:{files:[new File(['synthetic body'],'original.md')],value:''}})
  await test('file selection is local and submit uses bounded multipart without auth replay, then refreshes the same citation',async()=>{
    let filled=false
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c,body)=>{
      if(body){filled=true;return response({outcome:'FILLED',documentId:1,version:'v1'})}
      return response(url.endsWith('/backfill')?eligible:url.endsWith('/focus')?{chunk:{chunkId:'hit',chunkIndex:1,content:'bc'},location:filled?'EXACT':'CHUNK_ONLY',start:4,end:6,cursor:3,version:'v1'}:url.endsWith('/text')?text(c.params.cursor):url.endsWith('/chunks')?{chunks:[{chunkId:'hit',chunkIndex:1,content:'bc'}],nextAfterIndex:null}:meta(1,filled?'PARSED_TEXT':'INDEXED_CHUNKS'))
    }
    const m=mount();m.store.open({kbId:7,documentId:1,chunkId:'hit'});await flush();select(m)
    assert.equal(globalThis.__reader.calls.filter(c=>c.method==='POST').length,0)
    await m.state.submitBackfill();assert.equal(m.state.info.mode,'PARSED_TEXT');assert.equal(m.state.position,3);assert.equal(m.state.focus.location,'EXACT')
    const post=globalThis.__reader.calls.find(c=>c.method==='POST');assert.equal(post.config.timeout,60000);assert.equal(post.config.noAuthReplay,true)
    assert.equal(post.config.headers['Content-Type'],undefined);assert.equal(post.body.get('expectedRevision'),'3');assert.equal(post.body.get('file').name,'original.md')
    assert.equal(globalThis.__reader.calls.filter(c=>c.method==='POST').length,1);assert.equal(m.state.selectedFile,null);m.app.unmount()
  })
  await test('unknown submission result reads back before permitting a manual retry and never automatically resends',async()=>{
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c,body)=>{if(body)throw Error('lost response');return response(url.endsWith('/backfill')?eligible:url.endsWith('/chunks')?{chunks:[],nextAfterIndex:null}:meta(1,'INDEXED_CHUNKS'))}
    const m=mount();m.store.open({kbId:7,documentId:1});await flush();select(m);await m.state.submitBackfill()
    assert.equal(globalThis.__reader.calls.filter(c=>c.method==='POST').length,1);assert.equal(m.state.backfillUnknown,false);assert.match(m.state.backfillMessage,/手动再试/);assert.equal(m.state.info.mode,'INDEXED_CHUNKS');m.app.unmount()
  })
  await test('uncertain write that actually saved the body is recovered by GET, without another POST',async()=>{
    let filled=false
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c,body)=>{if(body){filled=true;throw Error('lost response')};return response(url.endsWith('/backfill')?eligible:url.endsWith('/text')?text(c.params.cursor):url.endsWith('/chunks')?{chunks:[],nextAfterIndex:null}:meta(1,filled?'PARSED_TEXT':'INDEXED_CHUNKS'))}
    const m=mount();m.store.open({kbId:7,documentId:1});await flush();select(m);await m.state.submitBackfill();assert.equal(m.state.info.mode,'PARSED_TEXT');assert.equal(globalThis.__reader.calls.filter(c=>c.method==='POST').length,1);m.app.unmount()
  })
  await test('switching documents while writing discards the selected file and all late success',async()=>{
    const delayed=deferred()
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c,body)=>body?delayed.promise:response(url.endsWith('/backfill')?eligible:url.endsWith('/text')?text(c.params.cursor):url.endsWith('/chunks')?{chunks:[],nextAfterIndex:null}:meta(url.includes('/documents/2/')?2:1,'INDEXED_CHUNKS'))
    const m=mount();m.store.open({kbId:7,documentId:1});await flush();select(m);const pending=m.state.submitBackfill();m.store.open({kbId:7,documentId:2});await flush();delayed.resolve(response({outcome:'FILLED'}));await pending;await flush()
    assert.equal(m.state.info.documentId,2);assert.equal(m.state.selectedFile,null);assert.equal(m.state.backfillBusy,false);assert.equal(m.state.info.mode,'INDEXED_CHUNKS');m.app.unmount()
  })
  await test('read-only capability blocks posting and double-click during submit only sends once',async()=>{
    const pending=deferred()
    globalThis.__reader.calls=[];globalThis.__reader.handle=async(url,c,body)=>body?pending.promise:response(url.endsWith('/backfill')?{...eligible,canBackfill:false,reason:'READ_ONLY',expectedRevision:null}:url.endsWith('/chunks')?{chunks:[],nextAfterIndex:null}:meta(1,'INDEXED_CHUNKS'))
    const m=mount();m.store.open({kbId:7,documentId:1});await flush();select(m);await m.state.submitBackfill();assert.equal(globalThis.__reader.calls.filter(c=>c.method==='POST').length,0)
    m.state.capability=eligible;const first=m.state.submitBackfill();await m.state.submitBackfill();assert.equal(globalThis.__reader.calls.filter(c=>c.method==='POST').length,1);pending.resolve(response({outcome:'FILLED'}));await first;m.app.unmount()
  })
} finally {await server.close();delete globalThis.__reader}
