import { defineStore } from 'pinia'
import { api } from '../api/client'
import type { TenantInfo, UserInfo } from '../types'

function readStored<T>(key: string): T | null {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return null
    return JSON.parse(raw) as T
  } catch {
    localStorage.removeItem(key)
    return null
  }
}

function validUser(value: unknown): value is UserInfo {
  if (!value || typeof value !== 'object') return false
  const user = value as Partial<UserInfo>
  return typeof user.id === 'number' && typeof user.username === 'string'
    && typeof user.displayName === 'string' && typeof user.role === 'string'
}

function validTenant(value: unknown): value is TenantInfo {
  if (!value || typeof value !== 'object') return false
  const tenant = value as Partial<TenantInfo>
  return typeof tenant.id === 'number' && typeof tenant.code === 'string'
    && typeof tenant.name === 'string' && typeof tenant.status === 'string'
}

interface AuthState {
  token: string
  refreshToken: string
  user: UserInfo | null
  tenant: TenantInfo | null
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    token: '',
    refreshToken: '',
    user: null,
    tenant: null
  }),
  actions: {
    hydrate() {
      this.token = localStorage.getItem('wechat_saas_token') || ''
      this.refreshToken = localStorage.getItem('wechat_saas_refresh_token') || ''
      const user = readStored<unknown>('wechat_saas_user')
      const tenant = readStored<unknown>('wechat_saas_tenant')
      if (this.token && validUser(user) && validTenant(tenant)) {
        this.user = { ...user, permissions: Array.isArray(user.permissions) ? user.permissions : [] }
        this.tenant = tenant
        return
      }
      if (this.token || user || tenant) this.clear()
    },
    async login(tenantCode: string, username: string, password: string, mfaCode = '') {
      const result = await api.login(tenantCode, username, password, mfaCode)
      this.token = result.token
      this.refreshToken = result.refreshToken
      this.user = result.user
      this.tenant = result.tenant
      localStorage.setItem('wechat_saas_token', result.token)
      localStorage.setItem('wechat_saas_refresh_token', result.refreshToken)
      localStorage.setItem('wechat_saas_user', JSON.stringify(result.user))
      localStorage.setItem('wechat_saas_tenant', JSON.stringify(result.tenant))
    },
    logout() {
      const refreshToken = this.refreshToken
      this.clear()
      if (refreshToken) void api.logout(refreshToken).catch(() => undefined)
    },
    syncTokens(tokens: { token: string; refreshToken: string }) {
      this.token = tokens.token
      this.refreshToken = tokens.refreshToken
      localStorage.setItem('wechat_saas_token', tokens.token)
      localStorage.setItem('wechat_saas_refresh_token', tokens.refreshToken)
    },
    clear() {
      this.token = ''
      this.refreshToken = ''
      this.user = null
      this.tenant = null
      localStorage.removeItem('wechat_saas_token')
      localStorage.removeItem('wechat_saas_refresh_token')
      localStorage.removeItem('wechat_saas_user')
      localStorage.removeItem('wechat_saas_tenant')
    }
  }
})

