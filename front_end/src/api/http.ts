import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { signRequest, decodePayload } from './sign'

/**
 * HTTP 客户端封装
 *
 * - baseURL 取自 VITE_API_BASE（默认 /api，由 Vite 代理或 Nginx 反向代理转发到后端）
 * - 管理后台接口（/api/admin/**）自动携带 Authorization: Bearer <token>
 *   token 为后端签发的无状态令牌，登录后缓存于 localStorage，后端每次请求都会重新核验
 * - 统一解包 { code, data, message }；业务失败与网络异常统一提示
 * - 反爬：请求自动带签名头（X-Timestamp/X-Nonce/X-Sign，见 api/sign.ts）；
 *   敏感响应经 XOR+Base64 编码传输时自动解码（decodePayload）
 */

const ADMIN_TOKEN_KEY = 'coc_admin_token'
const DEV_TOKEN_KEY = 'coc_dev_token'
const ADMIN_ROUTE_PREFIX = '/admin'
const DEV_ROUTE_PREFIX = '/developer'

export function getAdminToken(): string | null {
  return localStorage.getItem(ADMIN_TOKEN_KEY)
}

export function setAdminToken(token: string | null) {
  if (token) {
    localStorage.setItem(ADMIN_TOKEN_KEY, token)
  } else {
    localStorage.removeItem(ADMIN_TOKEN_KEY)
  }
}

export function getDevToken(): string | null {
  return localStorage.getItem(DEV_TOKEN_KEY)
}

export function setDevToken(token: string | null) {
  if (token) {
    localStorage.setItem(DEV_TOKEN_KEY, token)
  } else {
    localStorage.removeItem(DEV_TOKEN_KEY)
  }
}

const http: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
})

// 请求拦截：管理后台接口统一携带管理员令牌；开发者中心接口携带开发者令牌
// （两套令牌相互隔离，后端按路径分别验签核验）
http.interceptors.request.use((config) => {
  if (config.url?.startsWith(ADMIN_ROUTE_PREFIX)) {
    const token = getAdminToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
  } else if (config.url?.startsWith(DEV_ROUTE_PREFIX)) {
    const token = getDevToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
  }
  return config
})

// 请求拦截器（反爬）：每个请求附带时间戳 + 随机数 + 签名，裸爬虫直接调接口会被后端拒绝
http.interceptors.request.use((config) => {
  const signed = signRequest(config.method ?? 'get', config.url ?? '')
  Object.assign(config.headers, signed)
  return config
})

/** 是否是管理后台页面（用于 401 时判断要不要跳登录） */
function isAdminPage(): boolean {
  return window.location.pathname.startsWith('/admin')
}

/** 是否是开发者中心页面 */
function isDeveloperPage(): boolean {
  return window.location.pathname.startsWith('/developer')
}

http.interceptors.response.use(
  (response) => {
    // 反爬：敏感响应经 XOR+Base64 编码传输时，先解码还原
    let res = response.data
    if (res && typeof res === 'object' && typeof res.payload === 'string') {
      res = decodePayload(res.payload)
    }
    // 约定统一响应 { code, data, message }
    if (res && typeof res === 'object' && 'code' in res) {
      if (res.code === 0 || res.code === 200) {
        return res.data
      }
      ElMessage.error(res.message || '请求失败')
      return Promise.reject(new Error(res.message || '请求失败'))
    }
    return res
  },
  (error) => {
    const status = error.response?.status
    const message = error.response?.data?.message

    // 401：令牌失效/被禁用 → 清除缓存并按页面归属回登录入口
    if (status === 401) {
      if (isDeveloperPage()) {
        setDevToken(null)
        if (window.location.pathname !== '/developer') {
          ElMessage.warning(message || '登录已过期，请重新登录')
          window.location.replace('/developer')
        }
      } else if (isAdminPage()) {
        setAdminToken(null)
        if (window.location.pathname !== '/admin') {
          ElMessage.warning(message || '登录已过期，请重新登录')
          window.location.replace('/admin')
        }
      }
    } else if (status === 403) {
      ElMessage.error(message || '没有权限执行该操作')
    } else {
      ElMessage.error(message || error.message || '网络异常，请稍后重试')
    }
    return Promise.reject(error)
  },
)

/** 通用请求封装（自动解包 code/data，直接返回 data） */
export function request<T>(config: AxiosRequestConfig): Promise<T> {
  return http.request(config) as unknown as Promise<T>
}

export default http
