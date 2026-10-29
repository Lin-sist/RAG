import MarkdownIt from 'markdown-it'
import type { ReaderFocus, ReaderTextPage } from '@/types/documentReader'

const md = new MarkdownIt({ html: false, linkify: false, typographer: false, breaks: false })
const validate = md.validateLink.bind(md)
md.validateLink = url => validate(url) && /^(https?:\/\/|mailto:|#)/i.test(url)
md.renderer.rules.image = (tokens, i) => `<span class="reader-image-note">[图片：${md.utils.escapeHtml(tokens[i]!.content || '未加载')}]</span>`
md.renderer.rules.table_open = (tokens, i, options, _env, self) => `<div class="reader-table" tabindex="0" role="region" aria-label="文档表格">${self.renderToken(tokens, i, options)}`
md.renderer.rules.table_close = () => '</table></div>\n'
md.renderer.rules.link_open = (tokens, i, options, _env, self) => {
  if (!tokens[i]!.attrGet('href')?.startsWith('#')) {
    tokens[i]!.attrSet('target', '_blank'); tokens[i]!.attrSet('rel', 'noopener noreferrer')
  }
  return self.renderToken(tokens, i, options)
}
md.renderer.rules.fence = (tokens, i, _options, _env, self) => {
  const token = tokens[i]!, language = md.utils.escapeHtml(token.info.trim().split(/\s+/)[0] || '代码')
  return `<figure class="reader-code"><figcaption>${language}</figcaption><pre${self.renderAttrs(token)} tabindex="0"><code>${md.utils.escapeHtml(token.content)}</code></pre></figure>\n`
}

/** Map validated source ranges to visible Markdown blocks; never inject markup into the source string. */
export function renderReaderMarkdown(page: ReaderTextPage, focus: ReaderFocus | null): string {
  const offsets = [0]
  for (let i = 0; i < page.text.length; i++) if (page.text[i] === '\n') offsets.push(i + 1)
  offsets.push(page.text.length)
  const tokens = md.parse(page.text, {})
  const headings = new Map<string, number>()
  const verified = focus?.location === 'EXACT' && focus.version === page.version && focus.start != null && focus.end != null
  for (const [index, token] of tokens.entries()) {
    if (token.type === 'heading_open') {
      const label = (tokens[index + 1]?.children ?? []).filter(t => t.type === 'text' || t.type === 'code_inline').map(t => t.content).join('')
      const slug = label.trim().toLowerCase().replace(/\s+/g, '-').replace(/[^\p{L}\p{N}_-]/gu, '') || 'section'
      const count = headings.get(slug) ?? 0; headings.set(slug, count + 1)
      token.attrSet('id', `reader-heading-${slug}${count ? '-' + count : ''}`)
      token.attrSet('tabindex', '-1')
    }
    if (!token.map || !['paragraph_open', 'heading_open', 'tr_open', 'fence', 'code_block'].includes(token.type)) continue
    const start = page.start + (offsets[token.map[0]] ?? page.text.length)
    const end = page.start + (offsets[token.map[1]] ?? page.text.length)
    if (verified && focus.start! < end && focus.end! > start) {
      token.attrSet('data-reader-hit', 'true')
      if (token.type !== 'fence') token.attrSet('tabindex', '-1')
    }
  }
  return md.renderer.render(tokens, md.options, {})
}
