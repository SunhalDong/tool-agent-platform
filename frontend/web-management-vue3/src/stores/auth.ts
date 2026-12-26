import { defineStore } from 'pinia'
import {
  login as loginApi,
  logout as logoutApi,
  register as registerApi,
  type LoginResult,
} from '@/api/auth'
import {
  clearAuthSession,
  getStoredUser,
  getToken,
  setAuthSession,
  type AuthUser,
} from '@/utils/auth'

function toAuthUser(result: LoginResult): AuthUser {
  return {
    id: result.id,
    username: result.username,
    nickname: result.nickname,
    avatar: result.avatar,
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: getToken(),
    user: getStoredUser() as AuthUser | null,
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token && state.user),
    displayName: (state) => state.user?.nickname || state.user?.username || '未登录',
    avatarText: (state) => (state.user?.nickname || state.user?.username || '用').slice(0, 1),
  },
  actions: {
    applyLoginResult(result: LoginResult) {
      const user = toAuthUser(result)
      this.token = result.token
      this.user = user
      setAuthSession(result.token, user)
    },
    async login(form: { username: string; password: string }) {
      const result = await loginApi(form)
      this.applyLoginResult(result)
    },
    async register(form: { username: string; password: string; nickname?: string }) {
      const result = await registerApi(form)
      this.applyLoginResult(result)
    },
    async logout() {
      try {
        if (this.token) await logoutApi()
      } catch {
        // 网络异常或 token 已失效时仍清理本地登录态
      } finally {
        this.token = ''
        this.user = null
        clearAuthSession()
      }
    },
  },
})
