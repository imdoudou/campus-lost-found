import axios from 'axios'
import { ElMessage } from 'element-plus'

/**
 * 统一的 Axios 实例：
 * 1. 自动携带 JWT 令牌；
 * 2. 拆解后端统一响应体 { code, msg, data }，业务代码直接拿到 data；
 * 3. 统一处理 401（登录失效）与 403（无权限）。
 *
 * 接口基址（部署时可配，不用改代码）：
 *   - 默认 '/api'：与后端同域部署（Nginx 反代 /api 到后端），推荐方式；
 *   - 前后端分域部署时，在构建前设置环境变量：
 *       VITE_API_BASE_URL=https://api.example.com/api
 *     详见 frontend/.env.example
 */
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')

/** 上传文件（图片）的访问前缀，与接口基址同源推导，供页面拼接图片地址使用 */
export const FILE_BASE_URL = API_BASE_URL.replace(/\/api$/, '')

const http = axios.create({
  baseURL: API_BASE_URL,
  timeout: 20000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 200) {
        return body.data
      }
      if (body.code === 401) {
        ElMessage.error(body.msg || '登录状态已失效，请重新登录')
        localStorage.removeItem('token')
        localStorage.removeItem('user')
        if (!window.location.hash.startsWith('#/login')) {
          window.location.hash = '#/login'
        }
        return Promise.reject(new Error(body.msg))
      }
      ElMessage.error(body.msg || '请求失败')
      return Promise.reject(new Error(body.msg))
    }
    return body
  },
  (error) => {
    ElMessage.error(error.message || '网络异常，请稍后重试')
    return Promise.reject(error)
  }
)

export default http

// ---------------------- 认证 ----------------------
export const authApi = {
  register: (data) => http.post('/auth/register', data),
  login: (data) => http.post('/auth/login', data),
  me: () => http.get('/auth/me'),
  logout: () => http.post('/auth/logout')
}

// ---------------------- 个人中心 ----------------------
export const userApi = {
  profile: () => http.get('/user/profile'),
  updateProfile: (data) => http.put('/user/profile', data),
  changePassword: (data) => http.put('/user/password', data)
}

// ---------------------- 分类与标签 ----------------------
export const categoryApi = {
  list: (onlyEnabled = true) => http.get('/category/list', { params: { onlyEnabled } }),
  save: (data) => http.post('/category', data),
  remove: (id) => http.delete(`/category/${id}`)
}

export const tagApi = {
  list: (params = {}) => http.get('/tag/list', { params }),
  save: (data) => http.post('/tag', data),
  remove: (id) => http.delete(`/tag/${id}`),
  /**
   * 发布信息时用户自填标签：标签库没有该名称则自动建档并启用，已存在则复用。
   * 返回 { id, name, tagGroup }
   */
  createCustom: (data) => http.post('/tag/custom', data)
}

// ---------------------- 物品信息 ----------------------
export const postApi = {
  list: (params) => http.get('/post/list', { params }),
  detail: (id) => http.get(`/post/detail/${id}`),
  create: (data) => http.post('/post', data),
  update: (data) => http.put('/post', data),
  my: (params) => http.get('/post/my', { params }),
  withdraw: (id) => http.put(`/post/${id}/withdraw`),
  remove: (id) => http.delete(`/post/${id}`),
  audit: (data) => http.put('/post/audit', data),
  candidates: (id) => http.get(`/post/candidates/${id}`),
  matchHistory: (id) => http.get(`/post/match-history/${id}`),
  clues: (id) => http.get(`/post/clues/${id}`)
}

// ---------------------- 匹配与评估 ----------------------
export const matchApi = {
  evaluate: () => http.get('/match/evaluate')
}

// ---------------------- 认领 ----------------------
export const claimApi = {
  apply: (data) => http.post('/claim', data),
  audit: (data) => http.put('/claim/audit', data),
  cancel: (id) => http.put(`/claim/${id}/cancel`),
  list: (params) => http.get('/claim/list', { params }),
  active: (postId) => http.get(`/claim/active/${postId}`)
}

// ---------------------- 线索 ----------------------
export const clueApi = {
  create: (data) => http.post('/clue', data),
  list: (postId) => http.get(`/clue/list/${postId}`),
  my: () => http.get('/clue/my'),
  remove: (id) => http.delete(`/clue/${id}`)
}

// ---------------------- 通知 ----------------------
export const notificationApi = {
  list: (params) => http.get('/notification/list', { params }),
  unreadCount: () => http.get('/notification/unread-count'),
  markRead: (id) => http.put(`/notification/${id}/read`),
  markAllRead: () => http.put('/notification/read-all'),
  remove: (id) => http.delete(`/notification/${id}`)
}

// ---------------------- 公告 ----------------------
export const announcementApi = {
  list: (limit) => http.get('/announcement/list', { params: { limit } }),
  detail: (id) => http.get(`/announcement/detail/${id}`),
  page: (params) => http.get('/announcement/page', { params }),
  save: (data) => http.post('/announcement', data),
  updateStatus: (id, status) => http.put(`/announcement/${id}/status`, null, { params: { status } }),
  remove: (id) => http.delete(`/announcement/${id}`)
}

// ---------------------- 文件上传 ----------------------
export const fileApi = {
  upload: (file) => {
    const form = new FormData()
    form.append('file', file)
    return http.post('/file/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  }
}

// ---------------------- 后台管理 ----------------------
export const adminApi = {
  users: (params) => http.get('/admin/users', { params }),
  updateUserStatus: (id, status) => http.put(`/admin/users/${id}/status`, null, { params: { status } }),
  updateUserRole: (id, role) => http.put(`/admin/users/${id}/role`, null, { params: { role } }),
  resetPassword: (id) => http.put(`/admin/users/${id}/reset-password`),
  logs: (params) => http.get('/admin/logs', { params }),
  /** 待办数量：待审核信息与待处理认领，用于后台红点提醒 */
  todoCount: () => http.get('/admin/todo-count'),
  overview: () => http.get('/admin/statistics/overview'),
  charts: () => http.get('/admin/statistics/charts')
}
