/**
 * 轻量、零依赖、防 XSS 的 Markdown 渲染工具，专为对话气泡（含流式输出与中文大模型常见格式）优化。
 *
 * 支持：标题（# ~ ####）、粗体（含中文括号/空格容错）、斜体、行内代码、代码块（含流式未闭合）、
 * 无序/有序列表、引用块、分割线、表格、安全链接。
 */

function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function renderInline(raw: string): string {
  const codeTokens: string[] = []
  // 先保护行内代码，避免内部 * / _ / [] 被误解析
  let text = escapeHtml(raw).replace(/`([^`\n]+)`/g, (_m, code: string) => {
    const idx = codeTokens.length
    codeTokens.push(`<code>${code}</code>`)
    return `\u0000CODE${idx}\u0000`
  })

  // 安全链接 [label](http(s)://...)
  text = text.replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, (_m, label: string, url: string) => {
    return `<a href="${url}" target="_blank" rel="noopener noreferrer">${label}</a>`
  })

  // 粗体：兼容中文大模型常见的 "**去程（12月31日） **" 带内部空格写法
  text = text.replace(/\*\*([^\n*](?:[^\n]*?[^\n*])?)\*\*/g, (_m, inner: string) => {
    return `<strong>${inner.trim()}</strong>`
  })

  // 删除线 ~~text~~
  text = text.replace(/~~([^\n~]+?)~~/g, '<del>$1</del>')

  // 斜体 *text*（避免误匹配乘号或列表符）
  text = text.replace(/(^|[^\w*])\*([^\n*]+?)\*(?!\*)/g, '$1<em>$2</em>')

  // 还原行内代码
  text = text.replace(/\u0000CODE(\d+)\u0000/g, (_m, idx: string) => codeTokens[Number(idx)] ?? '')
  return text
}

function isTableSeparator(line: string): boolean {
  return /^\s*\|?(\s*:?-{3,}:?\s*\|)+\s*:?-{3,}:?\s*\|?\s*$/.test(line)
}

function splitTableRow(line: string): string[] {
  const trimmed = line.trim().replace(/^\|/, '').replace(/\|$/, '')
  return trimmed.split('|').map((cell) => cell.trim())
}

export function renderMarkdown(source: string | null | undefined): string {
  if (!source) return ''
  const lines = source.replace(/\r\n/g, '\n').replace(/\r/g, '\n').split('\n')
  const html: string[] = []

  let i = 0
  while (i < lines.length) {
    const line = lines[i] ?? ''
    const trimmed = line.trim()

    // 空行
    if (!trimmed) {
      i++
      continue
    }

    // 围栏代码块 ```lang（兼容流式尚未闭合的情况）
    const fenceMatch = trimmed.match(/^```([a-zA-Z0-9_+-]*)\s*$/)
    if (fenceMatch) {
      const lang = fenceMatch[1] ? escapeHtml(fenceMatch[1]) : ''
      const codeLines: string[] = []
      i++
      while (i < lines.length && !(lines[i] ?? '').trim().startsWith('```')) {
        codeLines.push(lines[i] ?? '')
        i++
      }
      if (i < lines.length) i++ // 跳过闭合 ```
      const langLabel = lang ? `<div class="md-code-lang">${lang}</div>` : ''
      html.push(
        `<div class="md-code-block">${langLabel}<pre><code>${escapeHtml(codeLines.join('\n'))}</code></pre></div>`,
      )
      continue
    }

    // 分割线 --- / *** / ___
    if (/^(-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
      html.push('<hr />')
      i++
      continue
    }

    // 标题 # ~ ####
    const headingMatch = trimmed.match(/^(#{1,4})\s+(.+)$/)
    if (headingMatch) {
      const level = headingMatch[1]!.length
      html.push(`<h${level}>${renderInline(headingMatch[2]!)}</h${level}>`)
      i++
      continue
    }

    // 引用块 >
    if (/^>\s?/.test(trimmed)) {
      const quoteLines: string[] = []
      while (i < lines.length && /^>\s?/.test((lines[i] ?? '').trim())) {
        quoteLines.push((lines[i] ?? '').trim().replace(/^>\s?/, ''))
        i++
      }
      html.push(`<blockquote>${quoteLines.map((l) => renderInline(l)).join('<br />')}</blockquote>`)
      continue
    }

    // 表格（当前行含 | 且下一行是分隔行 | --- | --- |）
    if (line.includes('|') && i + 1 < lines.length && isTableSeparator(lines[i + 1] ?? '')) {
      const headers = splitTableRow(line)
      i += 2
      const rows: string[][] = []
      while (i < lines.length && (lines[i] ?? '').includes('|') && (lines[i] ?? '').trim()) {
        rows.push(splitTableRow(lines[i] ?? ''))
        i++
      }
      const thead = `<thead><tr>${headers.map((h) => `<th>${renderInline(h)}</th>`).join('')}</tr></thead>`
      const tbody = rows.length
        ? `<tbody>${rows
            .map(
              (r) =>
                `<tr>${headers
                  .map((_h, idx) => `<td>${renderInline(r[idx] ?? '')}</td>`)
                  .join('')}</tr>`,
            )
            .join('')}</tbody>`
        : ''
      html.push(`<div class="md-table-wrap"><table>${thead}${tbody}</table></div>`)
      continue
    }

    // 无序列表 - / * / •
    if (/^\s*[-*•]\s+/.test(line)) {
      const items: string[] = []
      while (i < lines.length && /^\s*[-*•]\s+/.test(lines[i] ?? '')) {
        items.push((lines[i] ?? '').replace(/^\s*[-*•]\s+/, ''))
        i++
      }
      html.push(`<ul>${items.map((item) => `<li>${renderInline(item)}</li>`).join('')}</ul>`)
      continue
    }

    // 有序列表 1. / 2.
    if (/^\s*\d+\.\s+/.test(line)) {
      const items: string[] = []
      while (i < lines.length && /^\s*\d+\.\s+/.test(lines[i] ?? '')) {
        items.push((lines[i] ?? '').replace(/^\s*\d+\.\s+/, ''))
        i++
      }
      html.push(`<ol>${items.map((item) => `<li>${renderInline(item)}</li>`).join('')}</ol>`)
      continue
    }

    // 普通段落（连续非特殊行合并为一个段落，段内保留换行）
    const paraLines: string[] = []
    while (i < lines.length) {
      const cur = lines[i] ?? ''
      const curTrim = cur.trim()
      if (
        !curTrim ||
        curTrim.startsWith('```') ||
        /^(-{3,}|\*{3,}|_{3,})$/.test(curTrim) ||
        /^#{1,4}\s+/.test(curTrim) ||
        /^>\s?/.test(curTrim) ||
        /^\s*[-*•]\s+/.test(cur) ||
        /^\s*\d+\.\s+/.test(cur) ||
        (cur.includes('|') && i + 1 < lines.length && isTableSeparator(lines[i + 1] ?? ''))
      ) {
        break
      }
      paraLines.push(cur)
      i++
    }
    html.push(`<p>${paraLines.map((l) => renderInline(l)).join('<br />')}</p>`)
  }

  return html.join('')
}
