import type { ReaderFocus, ReaderTextPage, ReaderInfo } from '@/types/documentReader'
export function readerHighlight(page: ReaderTextPage, focus: ReaderFocus | null) {
  if (focus?.location !== 'EXACT' || focus.version !== page.version || focus.start === null || focus.end === null
      || focus.end <= page.start || focus.start >= page.end) return { before: page.text, hit: '', after: '' }
  const start = Math.max(page.start, focus.start) - page.start
  const end = Math.min(page.end, focus.end) - page.start
  return { before: page.text.slice(0, start), hit: page.text.slice(start, end), after: page.text.slice(end) }
}

/** Missing catalog means an older backend; do not guess page counts from chunkCount. */
export function readerPageCursors(info: ReaderInfo | null): number[] | null {
  const cursors = info?.pageCursors
  if (!Array.isArray(cursors) || cursors.length > 10_000) return null
  const first = info?.mode === 'PARSED_TEXT' ? 0 : -1
  if (cursors.some((value, index) => !Number.isSafeInteger(value) || (index === 0 ? value !== first : value <= cursors[index - 1]!))) return null
  return cursors
}
export function readerFocusCursor(info: ReaderInfo, focus: ReaderFocus | null): number {
  if (info.mode === 'PARSED_TEXT') return focus?.cursor ?? 0
  if (!focus) return -1
  const cursors = readerPageCursors(info)
  if (cursors?.length) {
    for (let index = cursors.length - 1; index >= 0; index--) {
      if (cursors[index]! < focus.chunk.chunkIndex) return cursors[index]!
    }
  }
  return focus.chunk.chunkIndex - 1
}
