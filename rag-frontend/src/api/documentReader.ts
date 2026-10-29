import request from './request'
import type { ApiResponse } from '@/types/api'
import type { ReaderTarget, ReaderInfo, ReaderTextPage, ReaderChunkPage, ReaderFocus, ReaderBackfillCapability, ReaderBackfillResult } from '@/types/documentReader'
const base = (t: ReaderTarget) => `/api/knowledge-bases/${t.kbId}/documents/${t.documentId}/reader`
export const readerInfo = (t: ReaderTarget, signal: AbortSignal) => request.get<ApiResponse<ReaderInfo>>(base(t), { signal })
export const readerText = (t: ReaderTarget, version: string, cursor: number, signal: AbortSignal) => request.get<ApiResponse<ReaderTextPage>>(base(t) + '/text', { params: { version, cursor }, signal })
export const readerChunks = (t: ReaderTarget, afterIndex: number, signal: AbortSignal) => request.get<ApiResponse<ReaderChunkPage>>(base(t) + '/chunks', { params: { afterIndex, limit: 20 }, signal })
export const readerFocus = (t: ReaderTarget, signal: AbortSignal) => request.get<ApiResponse<ReaderFocus>>(base(t) + '/focus', { params: { chunkId: t.chunkId }, signal })
export const readerBackfillCapability = (t: ReaderTarget, signal: AbortSignal) => request.get<ApiResponse<ReaderBackfillCapability>>(base(t) + '/backfill', { signal })
export function readerBackfill(t: ReaderTarget, revision: number, file: File, signal: AbortSignal) {
  const form = new FormData(); form.append('file', file); form.append('expectedRevision', String(revision))
  return request.post<ApiResponse<ReaderBackfillResult>>(base(t) + '/backfill', form,
    { signal, timeout: 60_000, noAuthReplay: true, headers: { 'Content-Type': undefined } })
}
