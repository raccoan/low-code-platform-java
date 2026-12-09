// 【新增】每行“文字|值”；跳过空行/重复值，单段文字可同时作为值。
export function parseRadioOptions(text: string): { label: string; value: string }[] {
  const seen = new Set<string>()
  return text.split(/\r?\n/).flatMap(line => {
    const parts = line.split('|')
    const label = (parts[0] || '').trim()
    const value = (parts.length > 1 ? parts.slice(1).join('|') : label).trim()
    if (!label || !value || seen.has(value)) return []
    seen.add(value)
    return [{ label, value }]
  })
}
