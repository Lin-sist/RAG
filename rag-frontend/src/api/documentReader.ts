import request from './request'
import type { ApiResponse } from '@/types/api'
import type { ReaderTarget, ReaderInfo, ReaderTextPage, ReaderChunkPage, ReaderFocus } from '@/types/documentReader'
const base = (t: ReaderTarget) => `/api/knowledge-bases/${t.kbId}/documents/${t.documentId}/reader`
export const readerInfo = (t: ReaderTarget, signal: AbortSignal) => request.get<ApiResponse<ReaderInfo>>(base(t), { signal })
export const readerText = (t: ReaderTarget, version: string, cursor: number, signal: AbortSignal) => request.get<ApiResponse<ReaderTextPage>>(base(t) + '/text', { params: { version, cursor }, signal })
export const readerChunks = (t: ReaderTarget, afterIndex: number, signal: AbortSignal) => request.get<ApiResponse<ReaderChunkPage>>(base(t) + '/chunks', { params: { afterIndex, limit: 20 }, signal })
export const readerFocus = (t: ReaderTarget, signal: AbortSignal) => request.get<ApiResponse<ReaderFocus>>(base(t) + '/focus', { params: { chunkId: t.chunkId }, signal })
