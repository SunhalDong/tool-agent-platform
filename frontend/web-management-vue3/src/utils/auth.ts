export interface AuthUser {
  id: number
  username: string
  nickname?: string | null
  avatar?: string | null
}

const TOKEN_KEY = 'authToken'
const USER_KEY = 'authUser'

/**
 * 使用 sessionStorage 按浏览器标签页隔离登录态：
 * - 当前标签页刷新不会丢失登录态；
 * - 同一浏览器打开多个标签页登录不同账号时互不覆盖、不串号。
 */
export function getToken(): string {
  return window.sessionStorage.getItem(TOKEN_KEY) || ''
}

export function getStoredUser(): AuthUser | null {
  const raw = window.sessionStorage.getItem(USER_KEY)
  if (!raw) return null
  try {
    const parsed = JSON.parse(raw) as AuthUser
    return typeof parsed?.id === 'number' ? parsed : null
  } catch {
    return null
  }
}

export function setAuthSession(token: string, user: AuthUser) {
  window.sessionStorage.setItem(TOKEN_KEY, token)
  window.sessionStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function clearAuthSession() {
  window.sessionStorage.removeItem(TOKEN_KEY)
  window.sessionStorage.removeItem(USER_KEY)
}

/** 登录失效时跳转登录页，并带回当前地址便于登录后返回 */
export function redirectToLoginIfNeeded() {
  if (window.location.pathname === '/login') return
  const redirect = encodeURIComponent(window.location.pathname + window.location.search)
  window.location.href = `/login?redirect=${redirect}`
}
