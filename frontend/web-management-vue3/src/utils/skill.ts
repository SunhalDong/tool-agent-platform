/**
 * 校验 Skill 的 metadata（JSON 文本）：
 *   - 空串合法；
 *   - 非空时必须是 JSON 对象；
 *   - 若包含 tags，必须是字符串数组（与卡片标签展示、标签筛选保持一致）。
 * @returns 校验失败返回提示文案，合法返回 null
 */
export function validateSkillMetadata(value: string): string | null {
  const text = (value ?? '').trim()
  if (!text) return null
  let parsed: unknown
  try {
    parsed = JSON.parse(text)
  } catch {
    return '自定义元数据需为合法 JSON'
  }
  if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
    return '自定义元数据需为 JSON 对象'
  }
  const tags = (parsed as Record<string, unknown>).tags
  if (tags !== undefined) {
    if (!Array.isArray(tags) || tags.some((t) => typeof t !== 'string')) {
      return 'metadata 中的 tags 需为字符串数组'
    }
  }
  return null
}
