import { defineStore } from 'pinia'
import { authApi, notificationApi } from '@/api'

/**
 * 登录用户状态：令牌与用户信息持久化在 localStorage
 */
export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    user: JSON.parse(localStorage.getItem('user') || 'null'),
    unreadCount: 0
  }),
  getters: {
    isLogin: (state) => !!state.token,
    isAdmin: (state) => state.user?.role === 'ADMIN',
    displayName: (state) => state.user?.realName || state.user?.username || ''
  },
  actions: {
    async login(form) {
      const data = await authApi.login(form)
      this.token = data.token
      this.user = data.user
      localStorage.setItem('token', data.token)
      localStorage.setItem('user', JSON.stringify(data.user))
      await this.refreshUnread()
      return data
    },
    async loadProfile() {
      const user = await authApi.me()
      this.user = user
      localStorage.setItem('user', JSON.stringify(user))
      return user
    },
    async refreshUnread() {
      if (!this.token) {
        this.unreadCount = 0
        return
      }
      try {
        this.unreadCount = await notificationApi.unreadCount()
      } catch (e) {
        this.unreadCount = 0
      }
    },
    clear() {
      this.token = ''
      this.user = null
      this.unreadCount = 0
      localStorage.removeItem('token')
      localStorage.removeItem('user')
    }
  }
})
