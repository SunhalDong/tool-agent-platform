export interface AuthUser {
  id: number
  username: string
  nickname?: string | null
  avatar?: string | null
}

const TOKEN_KEY = 'authToken'
const USER_KEY = 'authUser'

export function getToken(): string {
  return window.localStorage.getItem(TOKEN_KEY) || ''
}

export function getStoredUser(): AuthUser | null {
  const raw = window.localStorage.getItem(USER_KEY)
  if (!raw) return null
  try {
    const parsed = JSON.parse(raw) as AuthUser
    return typeof parsed?.id === 'number' ? parsed : null
  } catch {
    return null
  }
}

export function setAuthSession(token: string, user: AuthUser) {
  window.localStorage.setItem(TOKEN_KEY, token)
  window.localStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function clearAuthSession() {
  window.localStorage.removeItem(TOKEN_KEY)
  window.localStorage.removeItem(USER_KEY)
}

/** 登录失效时跳转登录页，并带回当前地址便于登录后返回 */
export function redirectToLoginIfNeeded() {
  if (window.location.pathname === '/login') return
  const redirect = encodeURIComponent(window.location.pathname + window.location.search)
  window.location.href = `/login?redirect=${redirect}`
}
