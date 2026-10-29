<template>
  <el-drawer :model-value="!!store.target" class="document-reader" size="min(1100px, 100vw)" title="文档阅读" append-to-body destroy-on-close @update:model-value="!$event && store.close()" @close-auto-focus="restoreReaderFocus" @closed="restoreReaderFocus">
    <div class="reader-layout">
      <header v-if="info" class="reader-heading"><div><p class="reader-eyebrow">{{ modeLabel }} · {{ info.fileType }}</p><h2>{{ info.title || '未命名文档' }}</h2></div><button v-if="focus" type="button" :disabled="loading" @click="jumpToFocus">定位引用</button></header>
      <div v-if="info?.textFormat === 'MARKDOWN'" class="reader-view-switch" role="group" aria-label="文档显示方式"><button type="button" :aria-pressed="viewMode === 'reading'" @click="viewMode = 'reading'">阅读</button><button type="button" :aria-pressed="viewMode === 'source'" @click="viewMode = 'source'">源码</button></div>
      <p class="reader-status" role="status" aria-live="polite">{{ loading ? '正在读取文档…' : pageDescription }}</p>
      <div v-if="error" class="reader-error" role="alert"><p>{{ error }}</p><button type="button" @click="reload">重新读取文档</button></div>
      <template v-else-if="info">
        <p v-if="info.mode === 'INDEXED_CHUNKS'" class="reader-note">此文档未保存完整解析正文。以下为已索引分块，可能含重叠或缺失内容。</p>
        <p v-else-if="info.textFormat === 'MARKDOWN'" class="reader-note">{{ markdownPageFallback ? '此页包含跨页的超长 Markdown 块，暂按源码显示，内容未截断。' : 'Markdown 阅读 · 支持表格与代码，图片仅显示说明。' }}</p>
        <p v-else-if="info.mode === 'PARSED_TEXT'" class="reader-note">{{ needsMarkdownSource ? '这份文档只保存了去除格式的解析文本。提供原 Markdown 文件可恢复标题、列表和表格。' : '这是系统解析出的文本，图片和原始分页版式不在此视图中。' }}</p>
        <p v-else class="reader-note">{{ info.reason === 'DOCUMENT_NOT_READY' ? '文档尚未完成索引，暂不能阅读。' : '此文档没有可读取的正文或分块。' }}</p>
        <section v-if="(info.mode !== 'PARSED_TEXT' || needsMarkdownSource) && info.status === 'COMPLETED'" class="reader-backfill" aria-label="补齐文档正文" :aria-busy="backfillBusy">
          <h3>{{ needsMarkdownSource ? '恢复 Markdown 排版' : '恢复完整文本阅读' }}</h3>
          <p class="reader-note">{{ backfillDescription }}</p>
          <template v-if="capability?.canBackfill">
            <label class="reader-file-label">选择对应文件<input ref="fileInput" type="file" :accept="capability.allowedTypes.map(t => '.' + t).join(',')" :disabled="backfillBusy || loading || backfillUnknown" @change="chooseFile" /></label>
            <p v-if="selectedFile" class="reader-file-name">已选择：{{ selectedFile.name }}</p>
            <button type="button" :disabled="!selectedFile || backfillBusy || loading || backfillUnknown" @click="submitBackfill">{{ backfillBusy ? '正在保存…' : needsMarkdownSource ? '恢复排版' : '补齐正文' }}</button>
          </template>
          <p v-if="backfillMessage" role="status" aria-live="polite" class="reader-note">{{ backfillMessage }}</p>
          <button v-if="backfillUnknown || capabilityError || capability?.reason === 'ALREADY_PRESENT'" type="button" :disabled="backfillBusy || loading" @click="checkBackfill">检查正文状态</button>
        </section>
        <p v-if="focusError" class="reader-note" role="alert">{{ focusError }}</p>
        <p v-if="anchorNotice" class="reader-note" role="status">{{ anchorNotice }}</p>
        <section v-if="info.mode === 'PARSED_TEXT' && focus && focus.location !== 'EXACT'" ref="hitBlock" class="reader-hit" tabindex="-1" aria-label="实际命中分块"><h3>命中分块 {{ focus.chunk.chunkIndex + 1 }}</h3><p v-if="info.mode === 'PARSED_TEXT'">无法在全文中唯一定位，以下保留实际检索到的分块。</p><pre><mark>{{ focus.chunk.content ?? '片段超过读取上限，无法展示。' }}</mark></pre></section>
        <div ref="viewport" class="reader-content" :aria-busy="loading" tabindex="0" aria-label="文档内容">
          <article v-if="textPage && showMarkdown" class="reader-markdown" @click="followDocumentAnchor" v-html="renderReaderMarkdown(textPage, focus)"></article>
          <pre v-else-if="textPage" :class="['reader-text', { 'reader-source': info.textFormat === 'MARKDOWN' }]">{{ highlight.before }}<mark v-if="highlight.hit" ref="textMark" tabindex="-1">{{ highlight.hit }}</mark>{{ highlight.after }}</pre>
          <section v-for="chunk in chunkPage?.chunks ?? []" :key="chunk.chunkId" :class="['reader-chunk', { 'is-hit': chunk.chunkId === focus?.chunk.chunkId }]" tabindex="-1">
            <h3>分块 {{ chunk.chunkIndex + 1 }}<span v-if="chunk.chunkId === focus?.chunk.chunkId"> · 引用命中</span></h3><pre><mark v-if="chunk.chunkId === focus?.chunk.chunkId">{{ chunk.content ?? '片段超过读取上限，无法展示。' }}</mark><template v-else>{{ chunk.content ?? '片段超过读取上限，无法展示。' }}</template></pre>
          </section>
        </div>
        <nav v-if="info.mode !== 'UNAVAILABLE'" class="reader-paging" aria-label="文档分页"><button type="button" :disabled="loading || !canPrevious" @click="previousPage">上一页</button><span class="reader-page-number">{{ currentPage && pageCursors?.length ? `第 ${currentPage} 页 / 共 ${pageCursors.length} 页` : '页码信息暂不可用' }}</span><button type="button" :disabled="loading || nextCursor === null" @click="nextPage">下一页</button><button v-if="position !== initialPosition" type="button" :disabled="loading" @click="readAt(initialPosition, true)">回到开头</button></nav>
      </template>
    </div>
  </el-drawer>
</template>
<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useDocumentReaderStore } from '@/stores/documentReader'
import { readerInfo, readerText, readerChunks, readerFocus, readerBackfillCapability, readerBackfill } from '@/api/documentReader'
import { ApiError, normalizeError } from '@/api/errors'
import { readerHighlight, readerPageCursors, readerFocusCursor } from '@/utils/documentReader'
import { renderReaderMarkdown } from '@/utils/readerMarkdown'
import type { ReaderInfo, ReaderTextPage, ReaderChunkPage, ReaderFocus, ReaderBackfillCapability } from '@/types/documentReader'
const store = useDocumentReaderStore(), auth = useAuthStore(), route = useRoute()
async function restoreReaderFocus() {
  await nextTick()
  // The parent inert attribute is patched after the drawer emits its closing events.
  requestAnimationFrame(() => store.restoreFocus())
}
const info = ref<ReaderInfo | null>(null), textPage = ref<ReaderTextPage | null>(null), chunkPage = ref<ReaderChunkPage | null>(null), focus = ref<ReaderFocus | null>(null)
const loading = ref(false), error = ref(''), focusError = ref(''), previous = ref<number[]>([]), position = ref(0)
const viewport = ref<HTMLElement>(), hitBlock = ref<HTMLElement>(), textMark = ref<HTMLElement>()
const viewMode = ref<'reading' | 'source'>('reading')
const anchorNotice = ref('')
function followDocumentAnchor(event: MouseEvent) {
  const link = event.target instanceof Element ? event.target.closest<HTMLAnchorElement>('a[href^="#"]') : null
  if (!link) return
  event.preventDefault(); anchorNotice.value = ''
  let id = ''
  try { id = 'reader-heading-' + decodeURIComponent(link.getAttribute('href')!.slice(1)) } catch { /* Invalid fragment stays local. */ }
  const heading = id ? document.getElementById(id) : null
  if (heading && viewport.value?.contains(heading)) { heading.scrollIntoView({ block: 'start' }); heading.focus({ preventScroll: true }) }
  else anchorNotice.value = '本页未找到这个标题，目标可能位于其他阅读页。'
}
const needsMarkdownSource = computed(() => !!info.value && /^(md|markdown)$/i.test(info.value.fileType) && info.value.mode === 'PARSED_TEXT' && info.value.textFormat !== 'MARKDOWN')
const markdownPageFallback = computed(() => info.value?.markdownFallbackCursors?.includes(position.value) ?? false)
const showMarkdown = computed(() => info.value?.textFormat === 'MARKDOWN' && viewMode.value === 'reading' && !markdownPageFallback.value)
const capability = ref<ReaderBackfillCapability | null>(null), selectedFile = ref<File | null>(null), fileInput = ref<HTMLInputElement>()
const backfillBusy = ref(false), backfillUnknown = ref(false), backfillMessage = ref(''), capabilityError = ref(false)
let backfillGeneration = 0, capabilityGeneration = 0, backfillAbort: AbortController | undefined
const backfillDescription = computed(() => {
  if (capabilityError.value) return '暂时无法检查补齐权限，可以继续阅读已有内容。'
  if (!capability.value) return '正在检查是否可以补齐正文…'
  const reasons: Record<string, string> = {
    ELIGIBLE: '选择当时使用的对应文件，点击“补齐正文”后才会上传到当前 RAG 后端。系统只在本地解析并保存完整文本，不重新建索引。文件最多 10 MiB，解析正文最多 8 MiB。',
    MARKDOWN_SOURCE_REQUIRED: '选择当时的 Markdown 文件，核对内容一致后恢复阅读排版。只更新阅读内容，不重新建立索引。文件最多 10 MiB，阅读正文最多 8 MiB。',
    READ_ONLY: '你可以阅读此文档。补齐正文需要知识库写入权限，请联系知识库维护者。',
    ALREADY_PRESENT: '正文已保存，请检查正文状态以重新加载。',
    DOCUMENT_NOT_COMPLETED: '文档尚未完成索引，暂不能补齐。',
    IDENTITY_UNAVAILABLE: '此文档没有可靠的正文指纹，无法安全补齐。',
    UNSUPPORTED_TYPE: '此文档类型暂不支持补齐正文。',
    SNAPSHOT_CONFLICT: '现有正文数据需要维护者核对，暂不能直接补齐或覆盖。',
  }
  return reasons[capability.value.reason] ?? '此文档暂不能补齐正文。'
})
function clearBackfill() {
  backfillGeneration++; capabilityGeneration++; backfillAbort?.abort(); capability.value = null; selectedFile.value = null
  if (fileInput.value) fileInput.value.value = ''
  backfillBusy.value = false; backfillUnknown.value = false; backfillMessage.value = ''; capabilityError.value = false
}
function chooseFile(event: Event) {
  const input = event.target as HTMLInputElement
  selectedFile.value = input.files?.[0] ?? null; backfillMessage.value = ''
  if (selectedFile.value && capability.value && (selectedFile.value.size === 0 || selectedFile.value.size > capability.value.maxFileBytes)) {
    selectedFile.value = null; input.value = ''; backfillMessage.value = '请选择非空且不超过 10 MiB 的文件。'
  }
}
async function loadCapability() {
  const target = store.target, seq = backfillGeneration, readSeq = ++capabilityGeneration
  if (!target || (info.value?.mode === 'PARSED_TEXT' && !needsMarkdownSource.value) || info.value?.status !== 'COMPLETED') return
  backfillAbort?.abort(); backfillAbort = new AbortController()
  try {
    const data = (await readerBackfillCapability(target, backfillAbort.signal)).data.data
    if (seq === backfillGeneration && readSeq === capabilityGeneration && store.target === target) { capability.value = data; capabilityError.value = false }
  } catch (e) {
    if (seq !== backfillGeneration || readSeq !== capabilityGeneration || store.target !== target) return
    capabilityError.value = true
    const status = normalizeError(e).status
    if (status === 401 || status === 403 || status === 404) { clearContent(); error.value = normalizeError(e).message }
  }
}
async function checkBackfill() {
  if (backfillBusy.value) return
  const target = store.target
  await reload()
  if (store.target !== target) return
  backfillUnknown.value = !!error.value || capabilityError.value
  backfillMessage.value = info.value?.mode === 'PARSED_TEXT' ? '' : backfillUnknown.value
    ? '结果仍待确认，请稍后检查正文状态。文件不会自动重传。' : '当前仍没有完整正文，你可以核对文件后手动再试。'
}
async function submitBackfill() {
  const target = store.target, file = selectedFile.value, revision = capability.value?.expectedRevision
  if (!target || !file || !capability.value?.canBackfill || revision == null || backfillBusy.value || backfillUnknown.value || loading.value) return
  const seq = ++backfillGeneration; backfillAbort?.abort(); backfillAbort = new AbortController(); backfillBusy.value = true; backfillMessage.value = ''
  const current = () => seq === backfillGeneration && store.target === target
  try {
    await readerBackfill(target, revision, file, backfillAbort.signal)
    if (!current()) return
    selectedFile.value = null; if (fileInput.value) fileInput.value.value = ''
    backfillBusy.value = false
    await reload()
  } catch (e) {
    if (!current()) return
    const failure = normalizeError(e)
    backfillBusy.value = false
    if (failure.status === 401 || failure.status === 403 || failure.status === 404) {
      clearContent(); error.value = failure.message; clearBackfill(); return
    }
    if (failure.status == null || failure.status >= 500) {
      backfillUnknown.value = true; backfillMessage.value = '请求结果待确认，正在检查正文状态。文件不会自动重传。'
      await checkBackfill()
    } else {
      backfillMessage.value = failure.message
      await loadCapability()
    }
  } finally { if (current()) backfillBusy.value = false }
}
let generation = 0, abort: AbortController | undefined
const initialPosition = computed(() => info.value?.mode === 'PARSED_TEXT' ? 0 : -1)
const nextCursor = computed(() => textPage.value?.nextCursor ?? chunkPage.value?.nextAfterIndex ?? null)
const pageCursors = computed(() => readerPageCursors(info.value))
const currentPage = computed(() => { const index = pageCursors.value?.indexOf(position.value) ?? -1; return index < 0 ? null : index + 1 })
const canPrevious = computed(() => currentPage.value !== null ? currentPage.value > 1 : previous.value.length > 0)
const highlight = computed(() => textPage.value ? readerHighlight(textPage.value, focus.value) : { before: '', hit: '', after: '' })
const modeLabel = computed(() => info.value?.textFormat === 'MARKDOWN' ? 'Markdown 文档' : info.value?.mode === 'PARSED_TEXT' ? '完整解析文本' : info.value?.mode === 'INDEXED_CHUNKS' ? '已索引分块' : '内容不可用')
const pageDescription = computed(() => textPage.value ? `正文 ${textPage.value.start + 1}–${textPage.value.end} / ${textPage.value.totalChars} 字符` : chunkPage.value?.chunks.length ? `分块 ${chunkPage.value.chunks[0]!.chunkIndex + 1}–${chunkPage.value.chunks[chunkPage.value.chunks.length - 1]!.chunkIndex + 1} / ${info.value?.chunkCount ?? 0}` : '')
function clearContent() { info.value = null; textPage.value = null; chunkPage.value = null; focus.value = null; previous.value = []; error.value = ''; focusError.value = ''; anchorNotice.value = '' }
async function readAt(cursor: number, reset = false) {
  const target = store.target, data = info.value
  if (!target || !data || data.mode === 'UNAVAILABLE') return false
  const seq = ++generation; abort?.abort(); abort = new AbortController(); const signal = abort.signal
  loading.value = true; error.value = ''
  const current = () => seq === generation && store.target === target
  try {
    const catalog = readerPageCursors(data)
    const pageIndex = catalog?.indexOf(cursor) ?? -1
    if (catalog && pageIndex < 0) throw new ApiError('文档分页已变化，请重新读取文档', 409)
    const expectedNext = catalog ? catalog[pageIndex + 1] ?? null : undefined
    if (data.mode === 'PARSED_TEXT' && data.version) {
      const page = (await readerText(target, data.version, cursor, signal)).data.data
      if (!current()) return false
      if (page.start !== cursor || page.version !== data.version || (expectedNext !== undefined && page.nextCursor !== expectedNext)) throw new ApiError('文档分页已变化，请重新读取文档', 409)
      textPage.value = page; chunkPage.value = null
    } else {
      const page = (await readerChunks(target, cursor, signal)).data.data
      if (!current()) return false
      if (expectedNext !== undefined && page.nextAfterIndex !== expectedNext) throw new ApiError('文档分页已变化，请重新读取文档', 409)
      chunkPage.value = page; textPage.value = null
    }
    if (reset) previous.value = []
    position.value = cursor
    await nextTick()
    if (!current()) return false
    viewport.value?.closest('.el-drawer__body')?.scrollTo({ top: 0 })
    if (showMarkdown.value && focus.value?.location === 'EXACT') {
      const block = viewport.value?.querySelector<HTMLElement>('[data-reader-hit]')
      block?.scrollIntoView({ block: 'center' }); block?.focus({ preventScroll: true })
    }
    else if (highlight.value.hit) { textMark.value?.scrollIntoView({ block: 'center' }); textMark.value?.focus({ preventScroll: true }) }
    else viewport.value?.focus({ preventScroll: true })
    return true
  } catch (e) { if (current()) { error.value = normalizeError(e).message; textPage.value = null; chunkPage.value = null; focus.value = null } }
  finally { if (current()) loading.value = false }
  return false
}
async function reload() {
  const target = store.target, seq = ++generation
  abort?.abort(); abort = new AbortController(); const signal = abort.signal
  clearContent(); if (!target) { loading.value = false; return }
  loading.value = true
  const current = () => seq === generation && store.target === target
  try {
    let data = (await readerInfo(target, signal)).data.data
    if (!current()) return
    info.value = data
    if (target.chunkId && data.mode !== 'UNAVAILABLE') {
      try {
        const located = (await readerFocus(target, signal)).data.data
        if (!current()) return
        focus.value = located
      } catch (e) {
        if (!current()) return
        const failure = normalizeError(e)
        if (failure.status === 401 || failure.status === 403) throw e
        // A stale chunk is not proof that its document is gone: reauthorize the same document before fallback.
        data = (await readerInfo(target, signal)).data.data
        if (!current()) return
        info.value = data; focus.value = null
        focusError.value = data.mode === 'UNAVAILABLE' ? '此引用位置暂不可用，文档当前没有可读取的内容。' : '此引用位置暂不可用，已从文档开头打开。你仍可继续阅读全文。'
      }
    }
    if (!current()) return
    loading.value = false
    if (data.mode !== 'UNAVAILABLE') await jumpToFocus()
    if (current() || store.target === target) await loadCapability()
  } catch (e) { if (current()) { clearContent(); error.value = normalizeError(e).message; loading.value = false } }
}
async function jumpToFocus() {
  if (!info.value) return
  const cursor = readerFocusCursor(info.value, focus.value)
  const target = store.target
  const succeeded = await readAt(cursor, true)
  if (succeeded && store.target === target && focus.value?.location === 'CHUNK_ONLY') {
    const hit = info.value?.mode === 'INDEXED_CHUNKS' ? viewport.value?.querySelector<HTMLElement>('.reader-chunk.is-hit') : hitBlock.value
    hit?.scrollIntoView({ block: 'start' }); hit?.focus({ preventScroll: true })
  }
}
async function nextPage() {
  if (nextCursor.value === null) return
  const old = position.value; const succeeded = await readAt(nextCursor.value)
  if (succeeded) previous.value.push(old)
}
async function previousPage() {
  const cursor = currentPage.value !== null && pageCursors.value
    ? pageCursors.value[currentPage.value - 2] : previous.value[previous.value.length - 1]
  if (cursor === undefined) return
  const succeeded = await readAt(cursor)
  if (succeeded) previous.value.pop()
}
watch(() => store.target, () => { clearBackfill(); viewMode.value = 'reading'; void reload() }, { flush: 'sync' })
watch(() => [auth.sessionRevision, route.fullPath], () => store.close(), { flush: 'sync' })
onUnmounted(() => { generation++; abort?.abort(); clearBackfill(); store.close() })
</script>
<style>
.document-reader { background: var(--rag-bg-page); color: var(--rag-text-primary); max-width: 100vw; }
.document-reader .el-drawer__header { margin-bottom: 0; padding: 20px 24px; color: var(--rag-text-secondary); border-bottom: 1px solid var(--rag-border); }
.document-reader .el-drawer__body { padding: 24px; min-width: 0; overflow: auto; overscroll-behavior: contain; }
.document-reader .el-drawer__close-btn { min-width: 40px; min-height: 40px; color: var(--rag-text-primary); }
.document-reader .reader-layout { min-width: 0; }
.document-reader .reader-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; flex-wrap: wrap; }
.document-reader h2 { font-size: 24px; margin: 8px 0 16px; overflow-wrap: anywhere; }
.document-reader .reader-eyebrow, .document-reader .reader-status { color: var(--rag-text-secondary); font-size: 12px; }
.document-reader button:not(.el-drawer__close-btn) { min-height: 40px; padding: 8px 14px; border: 1px solid var(--rag-border); border-radius: 8px; background: var(--rag-bg-surface); color: var(--rag-text-primary); cursor: pointer; }
.document-reader button:disabled { opacity: .45; cursor: default; }
.document-reader :focus-visible { outline: 2px solid var(--rag-primary); outline-offset: 3px; }
.document-reader .reader-note { font-size: 13px; line-height: 1.7; padding: 12px 16px; background: var(--rag-bg-hover); border-radius: 8px; color: var(--rag-text-secondary); }
.document-reader .reader-content { min-width: 0; }
.document-reader pre { font: inherit; font-size: 14px; line-height: 1.9; white-space: pre-wrap; overflow-wrap: anywhere; margin: 0; }
.document-reader .reader-text { padding: 24px 0; }
.document-reader mark { background: #fff0a6; color: #302500; padding-block: 2px; box-decoration-break: clone; }
.document-reader .reader-hit, .document-reader .reader-chunk { padding: 16px; border: 1px solid var(--rag-border); border-radius: 8px; margin: 16px 0; }
.document-reader .reader-hit, .document-reader .is-hit { border-left: 4px solid var(--rag-primary); }
.document-reader h3 { font-size: 13px; margin: 0 0 12px; color: var(--rag-text-secondary); }
.document-reader .reader-hit p { font-size: 13px; line-height: 1.7; }
.document-reader .reader-error { color: var(--rag-danger); }
.document-reader .reader-backfill { padding: 16px; margin-block: 16px; border: 1px solid var(--rag-border); border-radius: 8px; }
.document-reader .reader-file-label { display: flex; flex-direction: column; gap: 8px; margin-block: 12px; font-size: 14px; }
.document-reader .reader-file-label input { max-width: 100%; min-width: 0; min-height: 40px; font: inherit; }
.document-reader .reader-file-name { overflow-wrap: anywhere; font-size: 13px; }
.document-reader .reader-page-number { font-size: 13px; color: var(--rag-text-secondary); white-space: nowrap; }
.document-reader .reader-paging { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; padding-block: 24px; border-top: 1px solid var(--rag-border); }
.document-reader .reader-layout { max-width: 56rem; margin-inline: auto; }
.document-reader .reader-heading h2 { font-size: 1.5rem; line-height: 1.35; margin: .5rem 0 1rem; }
.document-reader .reader-content { max-width: 52rem; margin-inline: auto; }
.document-reader .reader-text { font-size: 1rem; line-height: 1.85; }
.document-reader .reader-source { font-family: Consolas, 'SF Mono', monospace; font-size: .875rem; }
.document-reader .reader-view-switch { display: inline-flex; gap: 4px; padding: 3px; margin: 0 0 16px; border: 1px solid var(--rag-border); border-radius: 10px; }
.document-reader .reader-view-switch button { border: 0; padding: 6px 16px; font: inherit; }
.document-reader .reader-view-switch button[aria-pressed='true'] { background: var(--rag-bg-hover); color: var(--rag-text-primary); font-weight: 600; }
.document-reader .reader-markdown { font-size: 1rem; line-height: 1.85; padding-block: 1.5rem; overflow-wrap: anywhere; }
.document-reader .reader-markdown > :first-child { margin-top: 0; }
.document-reader .reader-markdown h1, .document-reader .reader-markdown h2, .document-reader .reader-markdown h3,
.document-reader .reader-markdown h4, .document-reader .reader-markdown h5, .document-reader .reader-markdown h6 { margin: 2rem 0 .875rem; font-weight: 650; line-height: 1.4; color: var(--rag-text-primary); }
.document-reader .reader-markdown h1 { font-size: 1.875rem; }
.document-reader .reader-markdown h2 { font-size: 1.5rem; padding-bottom: .5rem; border-bottom: 1px solid var(--rag-border); }
.document-reader .reader-markdown h3 { font-size: 1.25rem; }
.document-reader .reader-markdown h4 { font-size: 1.125rem; }
.document-reader .reader-markdown h5, .document-reader .reader-markdown h6 { font-size: 1rem; }
.document-reader .reader-markdown p { margin: 0 0 1rem; text-wrap: pretty; }
.document-reader .reader-markdown ul, .document-reader .reader-markdown ol { margin: .75rem 0 1.25rem; padding-inline-start: 1.75rem; }
.document-reader .reader-markdown li { margin-block: .35rem; }
.document-reader .reader-markdown li p { margin-bottom: .5rem; }
.document-reader .reader-markdown blockquote { margin: 1.25rem 0; padding: .5rem 1.25rem; border-inline-start: 3px solid var(--rag-primary); background: var(--rag-bg-hover); color: var(--rag-text-secondary); }
.document-reader .reader-markdown blockquote p:last-child { margin-bottom: 0; }
.document-reader .reader-markdown a { color: var(--rag-primary); text-decoration: underline; text-underline-offset: 3px; }
.document-reader .reader-markdown hr { margin-block: 2rem; border: 0; border-top: 1px solid var(--rag-border); }
.document-reader .reader-markdown code { font-family: Consolas, 'SF Mono', monospace; font-size: .875em; padding: .15em .35em; border-radius: 4px; background: var(--rag-bg-hover); }
.document-reader .reader-code { margin: 1.25rem 0; border: 1px solid var(--rag-border); border-radius: 10px; overflow: hidden; }
.document-reader .reader-code figcaption { padding: .5rem 1rem; border-bottom: 1px solid var(--rag-border); background: var(--rag-bg-hover); font-size: .8125rem; color: var(--rag-text-secondary); }
.document-reader .reader-markdown pre { overflow-x: auto; padding: 1rem; font: .875rem/1.7 Consolas, 'SF Mono', monospace; white-space: pre; overflow-wrap: normal; background: var(--rag-bg-surface); }
.document-reader .reader-markdown pre code { padding: 0; background: transparent; font: inherit; }
.document-reader .reader-table { max-width: 100%; overflow-x: auto; margin-block: 1.25rem; border: 1px solid var(--rag-border); border-radius: 8px; }
.document-reader .reader-markdown table { border-collapse: collapse; min-width: 100%; font-size: .9375rem; line-height: 1.7; }
.document-reader .reader-markdown th, .document-reader .reader-markdown td { border-bottom: 1px solid var(--rag-border); padding: .75rem 1rem; text-align: start; min-width: 7rem; vertical-align: top; }
.document-reader .reader-markdown th { font-weight: 600; background: var(--rag-bg-hover); }
.document-reader .reader-markdown tr:last-child td { border-bottom: 0; }
.document-reader .reader-markdown [data-reader-hit] { background: #fff0a6; color: #302500; outline: 2px solid #d1ab28; outline-offset: 3px; border-radius: 3px; }
.document-reader .reader-markdown [data-reader-hit] a { color: #654600; }
.document-reader .reader-image-note { color: var(--rag-text-secondary); font-size: .875rem; }
.document-reader .reader-paging { font-variant-numeric: tabular-nums; }
@media (max-width: 720px) { .document-reader .el-drawer__body { padding: 16px; } .document-reader h2 { font-size: 20px; } .document-reader button:not(.el-drawer__close-btn) { min-height: 44px; } }
@media (prefers-reduced-motion: reduce) { .document-reader, .el-drawer-fade-enter-active, .el-drawer-fade-leave-active { transition: none !important; } }
</style>
