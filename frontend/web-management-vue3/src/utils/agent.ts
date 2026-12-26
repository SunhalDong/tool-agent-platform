export function getCurrentUserId() {
  return Number(window.localStorage.getItem('devUserId') || '1')
}

export function formatAgentDate(value?: string | null) {
  if (!value) return '-'
  return value.replace('T', ' ').slice(0, 19)
}

export function trimToNull(value: string | null | undefined) {
  const trimmed = (value ?? '').trim()
  return trimmed ? trimmed : null
}
