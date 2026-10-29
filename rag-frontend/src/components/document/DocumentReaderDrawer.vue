<template>
  <el-drawer :model-value="!!store.target" class="document-reader" size="min(1100px, 100vw)" title="文档阅读" append-to-body destroy-on-close @update:model-value="!$event && store.close()" @close-auto-focus="restoreReaderFocus" @closed="restoreReaderFocus">
    <div class="reader-layout">
      <header v-if="info" class="reader-heading"><div><p class="reader-eyebrow">{{ modeLabel }} · {{ info.fileType }}</p><h2>{{ info.title || '未命名文档' }}</h2></div><button v-if="focus" type="button" :disabled="loading" @click="jumpToFocus">定位引用</button></header>
      <p class="reader-status" role="status" aria-live="polite">{{ loading ? '正在读取文档…' : pageDescription }}</p>
      <div v-if="error" class="reader-error" role="alert"><p>{{ error }}</p><button type="button" @click="reload">重新读取文档</button></div>
      <template v-else-if="info">
        <p v-if="info.mode === 'INDEXED_CHUNKS'" class="reader-note">此文档未保存完整解析正文。以下为已索引分块，可能含重叠或缺失内容。</p>
        <p v-else-if="info.mode === 'PARSED_TEXT'" class="reader-note">这是系统解析出的文本，图片和原始分页版式不在此视图中。</p>
        <p v-else class="reader-note">{{ info.reason === 'DOCUMENT_NOT_READY' ? '文档尚未完成索引，暂不能阅读。' : '此文档没有可读取的正文或分块。' }}</p>
        <section v-if="info.mode !== 'PARSED_TEXT' && info.status === 'COMPLETED'" class="reader-backfill" aria-label="补齐文档正文" :aria-busy="backfillBusy">
          <h3>恢复完整文本阅读</h3>
          <p class="reader-note">{{ backfillDescription }}</p>
          <template v-if="capability?.canBackfill">
            <label class="reader-file-label">选择对应文件<input ref="fileInput" type="file" :accept="capability.allowedTypes.map(t => '.' + t).join(',')" :disabled="backfillBusy || loading || backfillUnknown" @change="chooseFile" /></label>
            <p v-if="selectedFile" class="reader-file-name">已选择：{{ selectedFile.name }}</p>
            <button type="button" :disabled="!selectedFile || backfillBusy || loading || backfillUnknown" @click="submitBackfill">{{ backfillBusy ? '正在补齐正文…' : '补齐正文' }}</button>
          </template>
          <p v-if="backfillMessage" role="status" aria-live="polite" class="reader-note">{{ backfillMessage }}</p>
          <button v-if="backfillUnknown || capabilityError || capability?.reason === 'ALREADY_PRESENT'" type="button" :disabled="backfillBusy || loading" @click="checkBackfill">检查正文状态</button>
        </section>
        <p v-if="focusError" class="reader-note" role="alert">{{ focusError }}</p>
        <section v-if="info.mode === 'PARSED_TEXT' && focus && focus.location !== 'EXACT'" ref="hitBlock" class="reader-hit" tabindex="-1" aria-label="实际命中分块"><h3>命中分块 {{ focus.chunk.chunkIndex + 1 }}</h3><p v-if="info.mode === 'PARSED_TEXT'">无法在全文中唯一定位，以下保留实际检索到的分块。</p><pre><mark>{{ focus.chunk.content ?? '片段超过读取上限，无法展示。' }}</mark></pre></section>
        <div ref="viewport" class="reader-content" :aria-busy="loading" tabindex="0" aria-label="文档内容">
          <pre v-if="textPage" class="reader-text">{{ highlight.before }}<mark v-if="highlight.hit" ref="textMark" tabindex="-1">{{ highlight.hit }}</mark>{{ highlight.after }}</pre>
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
const capability = ref<ReaderBackfillCapability | null>(null), selectedFile = ref<File | null>(null), fileInput = ref<HTMLInputElement>()
const backfillBusy = ref(false), backfillUnknown = ref(false), backfillMessage = ref(''), capabilityError = ref(false)
let backfillGeneration = 0, capabilityGeneration = 0, backfillAbort: AbortController | undefined
const backfillDescription = computed(() => {
  if (capabilityError.value) return '暂时无法检查补齐权限，可以继续阅读已有内容。'
  if (!capability.value) return '正在检查是否可以补齐正文…'
  const reasons: Record<string, string> = {
    ELIGIBLE: '选择当时使用的对应文件，点击“补齐正文”后才会上传到当前 RAG 后端。系统只在本地解析并保存完整文本，不重新建索引。文件最多 10 MiB，解析正文最多 8 MiB。',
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
  if (!target || info.value?.mode === 'PARSED_TEXT' || info.value?.status !== 'COMPLETED') return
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
const modeLabel = computed(() => info.value?.mode === 'PARSED_TEXT' ? '完整解析文本' : info.value?.mode === 'INDEXED_CHUNKS' ? '已索引分块' : '内容不可用')
const pageDescription = computed(() => textPage.value ? `正文 ${textPage.value.start + 1}–${textPage.value.end} / ${textPage.value.totalChars} 字符` : chunkPage.value?.chunks.length ? `分块 ${chunkPage.value.chunks[0]!.chunkIndex + 1}–${chunkPage.value.chunks[chunkPage.value.chunks.length - 1]!.chunkIndex + 1} / ${info.value?.chunkCount ?? 0}` : '')
function clearContent() { info.value = null; textPage.value = null; chunkPage.value = null; focus.value = null; previous.value = []; error.value = ''; focusError.value = '' }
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
    if (highlight.value.hit) { textMark.value?.scrollIntoView({ block: 'center' }); textMark.value?.focus({ preventScroll: true }) }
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
    const data = (await readerInfo(target, signal)).data.data
    if (!current()) return
    info.value = data
    if (target.chunkId && data.mode !== 'UNAVAILABLE') {
      try {
        const located = (await readerFocus(target, signal)).data.data
        if (!current()) return
        focus.value = located
      } catch (e) {
        if (!current()) return
        // Fail closed: an authorization or deletion failure must not leave old content displayed.
        throw e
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
watch(() => store.target, () => { clearBackfill(); void reload() }, { flush: 'sync' })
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
@media (max-width: 720px) { .document-reader .el-drawer__body { padding: 16px; } .document-reader h2 { font-size: 20px; } .document-reader button:not(.el-drawer__close-btn) { min-height: 44px; } }
@media (prefers-reduced-motion: reduce) { .document-reader, .el-drawer-fade-enter-active, .el-drawer-fade-leave-active { transition: none !important; } }
</style>
