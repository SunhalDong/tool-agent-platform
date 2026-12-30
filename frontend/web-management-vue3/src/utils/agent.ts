import { getStoredUser } from './auth'

/** 当前登录用户 ID（由登录态提供；未登录时返回 null，交给路由守卫处理） */
export function getCurrentUserId(): number | null {
  return getStoredUser()?.id ?? null
}

export function formatAgentDate(value?: string | null) {
  if (!value) return '-'
  return value.replace('T', ' ').slice(0, 19)
}

export function trimToNull(value: string | null | undefined) {
  const trimmed = (value ?? '').trim()
  return trimmed ? trimmed : null
}
