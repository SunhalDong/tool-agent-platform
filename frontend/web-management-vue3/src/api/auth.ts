import { get, post } from './http'
import type { AuthUser } from '@/utils/auth'

export interface LoginPayload {
  username: string
  password: string
}

export interface RegisterPayload {
  username: string
  password: string
  nickname?: string
}

export interface LoginResult extends AuthUser {
  token: string
}

/** 用户注册：POST /api/v1/user/register */
export function register(payload: RegisterPayload) {
  return post<LoginResult>('/v1/user/register', payload)
}

/** 用户登录：POST /api/v1/user/login */
export function login(payload: LoginPayload) {
  return post<LoginResult>('/v1/user/login', payload)
}

/** 获取当前用户信息：GET /api/v1/user/me */
export function fetchCurrentUser() {
  return get<AuthUser>('/v1/user/me')
}

/** 用户退出：POST /api/v1/user/logout */
export function logout() {
  return post<void>('/v1/user/logout')
}
