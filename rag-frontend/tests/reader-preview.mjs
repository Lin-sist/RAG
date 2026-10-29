// Closed local synthetic preview: no proxy, unknown business endpoints fail closed.
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'node:url'
const root=fileURLToPath(new URL('../',import.meta.url))
const kb={id:901,name:'阅读器合成验收',description:'本地合成内容，不连接实际后端或模型',isPublic:true,documentCount:5,vectorCount:24,queryCount:0,createdAt:'2026-10-28T10:00:00',updatedAt:'2026-10-28T10:00:00'}
const titles=['解析正文与引用定位.md','历史分块文档.docx','无正文的旧记录.pdf','重复段落定位.md','较长标题用于窄屏换行与完整阅读的合成说明文档.md']
const docs=titles.map((title,i)=>({id:i+1,kbId:901,title,fileType:['md','docx','pdf','md','md'][i],status:'COMPLETED',chunkCount:i===2?12:i===1?79:24,createdAt:kb.createdAt}))
const hit='实际命中的内容：先核对来源，再判断回答。😀'
const markdown='# 文档阅读指南\n\n让阅读回到文章本身。标题、段落、列表和表格保留原来的结构，引用会带你找到相关内容。\n\n## 从上传到重新阅读\n\n1. **上传一次**，系统保存阅读正文。\n2. 在知识库从头阅读，在回答引用中定位相关段落。\n3. 保留已有检索和向量，不因恢复排版重新索引。\n\n> 阅读格式与检索内容分别保存，让文章可读，也让引用仍然可靠。\n\n## 能力对照\n\n| 阅读能力 | 用户看到什么 | 验证方式 |\n| --- | --- | --- |\n| 标题与段落 | 清楚的层级和适当间距 | 打开文档从头阅读 |\n| 表格 | 表头、行列和独立滚动 | 窄屏横向浏览 |\n| 引用定位 | 相关段落高亮，可读前后文 | 点击回答来源 |\n\n## 核对引用\n\n'+hit+'\n\n相关内容始终留在完整文章中，读者可以向前核对上下文，也可以继续往后读。\n\n## 代码与普通文本\n\n```java\npublic String readDocument(long documentId) {\n    return reader.read(documentId);\n}\n```\n\n- 支持 `行内代码`、**加粗**、_强调_ 和 [安全链接](https://example.com)。\n- 图片只显示说明，不自动加载远程资源。\n\n![示意图](https://example.invalid/never-load.png)\n\n<script>window.readerInjected=true</script>\n\n---\n\n全文末尾：你可以继续阅读，而不局限于引用片段。'
const body='文档阅读器 · 本地合成验收\n\n这份正文仅用于验证阅读器，不代表真实业务效果。\n\n'+hit+'\n\n<script>window.readerInjected=true</script>\n\n'+Array.from({length:600},(_,i)=>`第 ${i+1} 段：知识库文件和问答来源使用相同的阅读器。长文逐页加载，关闭后保留聊天草稿与阅读位置。`).join('\n\n')
const citation={source:'synthetic',documentId:1,chunkId:'chunk-1',documentTitle:titles[0],snippet:hit,score:.9,startIndex:-1,endIndex:-1}
const calls=[]
const restored=new Set()
const restoredBody='完整正文 · 本地合成补齐验收\n\n'+'引用之前的内容仍可阅读。\n'.repeat(1600)+hit+'\n\n<script>window.readerInjected=true</script>\n\n'+'引用之后的内容也可继续阅读。\n'.repeat(700)+'全文末尾。'
function reply(res,status,data,message='合成读取失败') {res.statusCode=status;res.setHeader('Content-Type','application/json; charset=utf-8');res.setHeader('Cache-Control','no-store');res.end(JSON.stringify(status<400?{code:status,data}:{errorCode:'FIXTURE_ONLY',message}))}
const server=await createServer({root,configFile:false,define:{__RAG_FRONTEND_VERSION__:JSON.stringify('1.0.0')},resolve:{alias:{'@':root+'src'}},plugins:[vue(),{name:'reader-fixtures',configureServer(vite){vite.middlewares.use((req,res,next)=>{
 const url=new URL(req.url,'http://127.0.0.1'),p=url.pathname
 if(!p.startsWith('/api/')&&!p.startsWith('/auth/')&&!p.startsWith('/__reader'))return next()
 calls.push({method:req.method,path:p})
 if(p==='/__reader/calls')return reply(res,200,calls)
 if(p==='/__reader/reset'&&req.method==='POST'){restored.clear();calls.length=0;return reply(res,200,{reset:true})}
 if(p==='/api/session/context')return reply(res,200,{userInfo:{id:901,username:'合成验收',email:null,displayName:'合成验收',hasAvatar:false},workspace:{id:'901',displayName:'本地合成工作空间'}})
 if(p==='/api/account/profile')return reply(res,200,{id:901,username:'合成验收',displayName:'合成验收',email:null,hasAvatar:false,revision:0})
 if(p==='/api/knowledge-bases')return reply(res,200,[kb])
 if(p==='/api/knowledge-bases/901')return reply(res,200,kb)
 if(p==='/api/knowledge-bases/901/statistics')return reply(res,200,{kbId:901,documentCount:5,vectorCount:24,queryCount:0})
 if(p==='/api/knowledge-bases/901/documents')return req.method==='GET'?reply(res,200,docs):reply(res,405,null)
 if(p==='/api/history')return reply(res,200,{records:[{id:901,kbId:901,userId:901,question:'如何核对来源？',answer:'请点击来源查看具体文本。',citations:[citation],createdAt:kb.createdAt}],total:1,totalPages:1,page:1,size:20})
 if(p==='/api/history/902')return reply(res,200,{id:902,kbId:901,userId:901,question:'核对旧文档第47块',answer:'这是旧分块来源的合成历史回答。',citations:[{...citation,documentId:2,chunkId:'legacy-46',documentTitle:titles[1],snippet:'历史分块 47：这是已索引的文本，可能有重叠。'}],createdAt:kb.createdAt})
 if(p==='/api/history/902/feedback')return reply(res,200,[])
 if(p==='/api/history/903')return reply(res,200,{id:903,kbId:901,userId:901,question:'引用位置失效时仍然阅读全文',answer:'此合成引用位置已失效，但原文档仍可读取。',citations:[{...citation,chunkId:'stale-chunk'}],createdAt:kb.createdAt})
 if(p==='/api/history/903/feedback')return reply(res,200,[])
 if(p==='/api/history/901')return reply(res,200,{id:901,kbId:901,userId:901,question:'如何核对来源？',answer:'请点击来源查看具体文本。',citations:[citation],createdAt:kb.createdAt})
 if(p==='/api/history/901/feedback')return reply(res,200,[])
 if(p==='/api/qa/ask'&&req.method==='POST')return reply(res,200,{question:'合成问题',answer:'这是本地合成回答。点击来源打开阅读器，核对命中内容。',citations:[citation,{source:'old',snippet:'无定位字段的历史片段'}],contexts:[],metadata:{status:'ANSWER'}})
 const m=p.match(/^\/api\/knowledge-bases\/901\/documents\/(\d+)\/reader(?:\/(text|chunks|focus|backfill))?$/)
 if(!m)return reply(res,404,null)
 const id=Number(m[1]),doc=docs.find(d=>d.id===id);if(!doc)return reply(res,404,null)
 if(m[2]==='backfill'){
   if(req.method==='GET')return reply(res,200,{canBackfill:[2,5].includes(id)&&!restored.has(id),reason:restored.has(id)?'ALREADY_PRESENT':id===5?'MARKDOWN_SOURCE_REQUIRED':id===2?'ELIGIBLE':'READ_ONLY',expectedRevision:[2,5].includes(id)?3:null,allowedTypes:[doc.fileType],maxFileBytes:10485760,maxTextBytes:8388608})
   if(req.method!=='POST'||![2,5].includes(id))return reply(res,403,null,'此合成文档只读')
   let payload='';req.setEncoding('latin1');req.on('data',chunk=>payload+=chunk);req.on('end',()=>{
     if(!payload.includes('name="expectedRevision"')||!payload.includes('name="file"'))return reply(res,400,null,'缺少文件或版本')
     if(payload.includes('wrong.docx'))return reply(res,409,null,'文件正文与原索引不一致，请选择当时使用的文件')
     restored.add(id);return reply(res,200,{outcome:'FILLED',documentId:id,version:'fixture-v1'})
   });return
 }
 if(req.method!=='GET')return reply(res,405,null)
 const mode=id===2&&!restored.has(id)?'INDEXED_CHUNKS':id===3?'UNAVAILABLE':'PARSED_TEXT'
 const isMarkdown=id===1||(id===5&&restored.has(id))
 const documentBody=isMarkdown?markdown:id===2&&restored.has(id)?restoredBody:body
 if(!m[2])return reply(res,200,{documentId:id,title:doc.title,fileType:doc.fileType,status:doc.status,mode,textFormat:isMarkdown?'MARKDOWN':'PLAIN_TEXT',markdownFallbackCursors:[],version:mode==='PARSED_TEXT'?'fixture-v1':null,totalChars:mode==='PARSED_TEXT'?documentBody.length:null,chunkCount:id===3?0:doc.chunkCount,reason:id===3?'CONTENT_UNAVAILABLE':null,pageCursors:mode==='UNAVAILABLE'?[]:mode==='INDEXED_CHUNKS'?[-1,19,39,59]:Array.from({length:Math.ceil(documentBody.length/16384)},(_,i)=>i*16384)})
 if(m[2]==='text'){const start=Number(url.searchParams.get('cursor')||0),end=Math.min(start+16384,documentBody.length);return reply(res,200,{version:'fixture-v1',start,end,text:documentBody.slice(start,end),totalChars:documentBody.length,nextCursor:end<documentBody.length?end:null})}
 if(m[2]==='focus'){if(id===2&&url.searchParams.get('chunkId')==='legacy-46'){const start=documentBody.indexOf(hit);return reply(res,200,{chunk:{chunkId:'legacy-46',chunkIndex:46,content:hit},location:restored.has(id)?'EXACT':'CHUNK_ONLY',start:restored.has(id)?start:null,end:restored.has(id)?start+hit.length:null,cursor:restored.has(id)?Math.floor(start/16384)*16384:null,version:restored.has(id)?'fixture-v1':null})};if(url.searchParams.get('chunkId')!=='chunk-1')return reply(res,404,null,'此来源已经删除');const start=documentBody.indexOf(hit);return reply(res,200,{chunk:{chunkId:'chunk-1',chunkIndex:0,content:hit},location:id===4||id===2?'CHUNK_ONLY':'EXACT',start,end:start+hit.length,cursor:0,version:'fixture-v1'})}
 const after=Number(url.searchParams.get('afterIndex')??-1),rows=Array.from({length:id===2?79:24},(_,i)=>({chunkId:i===0?'chunk-1':`legacy-${i}`,chunkIndex:i,content:i===0?hit:`历史分块 ${i+1}：这是已索引的文本，可能有重叠。`})).filter(x=>x.chunkIndex>after).slice(0,20)
 return reply(res,200,{chunks:rows,nextAfterIndex:rows.length&&rows.at(-1).chunkIndex<(id===2?78:23)?rows.at(-1).chunkIndex:null})
})}}],server:{host:'127.0.0.1',port:5191,strictPort:true}})
await server.listen();console.log('Closed synthetic reader preview: http://127.0.0.1:5191')
