import { FILE_BASE_URL } from '@/api'

/**
 * 把后端返回的图片相对路径解析成浏览器可直接访问的地址。
 *
 * 后端保存图片时返回的是相对路径（如 `/uploads/2026/10/abc.jpg`），
 * 同域部署（Nginx 反代 /uploads）时直接用没问题；
 * 但前后端**分域部署**时（前端 https://www.x.com、后端 https://api.x.com），
 * 相对路径会指向前端域名而 404，因此统一经过这个函数处理。
 *
 * 规则：
 *   - 已经是完整地址（http/https）、本地预览地址（blob:/data:）→ 原样返回；
 *   - 以 `/` 开头的相对路径 → 拼上接口所在域（FILE_BASE_URL）；
 *   - 其它 → 原样返回。
 */
export function resolveFileUrl(path) {
  if (!path || typeof path !== 'string') return ''
  if (/^(https?:|blob:|data:)/i.test(path)) return path
  if (path.startsWith('/')) return FILE_BASE_URL + path
  return path
}

/** 批量解析（用于图片列表） */
export function resolveFileUrls(list) {
  return Array.isArray(list) ? list.map(resolveFileUrl) : []
}
