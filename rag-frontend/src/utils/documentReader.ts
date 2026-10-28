import type { ReaderFocus, ReaderTextPage } from '@/types/documentReader'
export function readerHighlight(page: ReaderTextPage, focus: ReaderFocus | null) {
  if (focus?.location !== 'EXACT' || focus.version !== page.version || focus.start === null || focus.end === null
      || focus.end <= page.start || focus.start >= page.end) return { before: page.text, hit: '', after: '' }
  const start = Math.max(page.start, focus.start) - page.start
  const end = Math.min(page.end, focus.end) - page.start
  return { before: page.text.slice(0, start), hit: page.text.slice(start, end), after: page.text.slice(end) }
}
