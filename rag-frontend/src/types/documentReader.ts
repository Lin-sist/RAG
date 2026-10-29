export interface ReaderTarget { kbId: number; documentId: number; chunkId?: string }
export interface ReaderInfo { documentId: number; title: string; fileType: string; status: string; mode: 'PARSED_TEXT' | 'INDEXED_CHUNKS' | 'UNAVAILABLE'; version: string | null; totalChars: number | null; chunkCount: number; reason: string | null; pageCursors?: number[] | null; textFormat?: 'PLAIN_TEXT' | 'MARKDOWN'; markdownFallbackCursors?: number[] }
export interface ReaderTextPage { version: string; start: number; end: number; text: string; totalChars: number; nextCursor: number | null }
export interface ReaderChunk { chunkId: string; chunkIndex: number; content: string | null; reason: string | null }
export interface ReaderChunkPage { chunks: ReaderChunk[]; nextAfterIndex: number | null }
export interface ReaderFocus { chunk: ReaderChunk; location: 'EXACT' | 'CHUNK_ONLY'; start: number | null; end: number | null; cursor: number | null; version: string | null }
export interface ReaderBackfillCapability { canBackfill: boolean; reason: 'ELIGIBLE' | 'MARKDOWN_SOURCE_REQUIRED' | 'READ_ONLY' | 'ALREADY_PRESENT' | 'DOCUMENT_NOT_COMPLETED' | 'IDENTITY_UNAVAILABLE' | 'UNSUPPORTED_TYPE' | 'SNAPSHOT_CONFLICT'; expectedRevision: number | null; allowedTypes: string[]; maxFileBytes: number; maxTextBytes: number }
export interface ReaderBackfillResult { outcome: 'FILLED' | 'ALREADY_PRESENT'; documentId: number; version: string }
