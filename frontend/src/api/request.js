import axios from 'axios'

import { redirectToLogin, clearLogin, getAccessToken, getCurrentOrgId } from '@/auth/session'
import { IDEMPOTENCY_KEY_HEADER, ORG_ID_HEADER, SUCCESS_CODE, UNAUTHORIZED_CODE } from '@/api/codes'
import { newIdempotencyKey } from '@/api/idempotency'

export const ACTION_PATH_SEPARATOR = '/'

export function buildUrl(baseURL, actionPath) {
  const base = (baseURL ?? '').replace(/\/+$/, '')
  const action = String(actionPath ?? '').replace(/^\/+/, '')
  return `${base}${ACTION_PATH_SEPARATOR}${action}`
}

export class ApiError extends Error {
  constructor(code, message, traceId) {
    super(message || `请求失败（code=${code}）`)
    this.name = 'ApiError'
    this.code = code
    this.traceId = traceId
  }

  isAuthExpired() {
    return this.code === UNAUTHORIZED_CODE
  }
}

let expiryHandling = false

export const authExpiry = {
  handle: () => {
    if (expiryHandling) {
      return
    }
    expiryHandling = true
    clearLogin()
    redirectToLogin()
  },
  reset: () => {
    expiryHandling = false
  },
}

export const http = axios.create({
  baseURL: '/api',
  timeout: 30_000,
  headers: { 'Content-Type': 'application/json' },
})

http.interceptors.request.use((config) => {
  if ((config.method ?? 'post').toLowerCase() !== 'post') {
    return Promise.reject(new Error(`本工程只允许 POST 调用，收到：${config.method}`))
  }
  config.method = 'post'
  const token = getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  const orgId = getCurrentOrgId()
  if (orgId !== null && orgId !== undefined) {
    config.headers[ORG_ID_HEADER] = String(orgId)
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    if (response.config?.responseType === 'blob') {
      return response
    }
    const envelope = response.data
    if (!envelope || typeof envelope !== 'object' || typeof envelope.code !== 'number') {
      return Promise.reject(
        new ApiError(-1, '响应体不是约定的 Result 结构（缺少 code）', response.headers?.['x-trace-id']),
      )
    }
    if (envelope.code === SUCCESS_CODE) {
      return { data: envelope.data, message: envelope.message, traceId: envelope.traceId }
    }
    const error = new ApiError(envelope.code, envelope.message, envelope.traceId)
    error.data = envelope.data
    if (error.isAuthExpired()) {
      authExpiry.handle()
    }
    return Promise.reject(error)
  },
  (error) => Promise.reject(new ApiError(-1, `网络请求失败：${error.message}`)),
)

export async function action(actionPath, params = {}, options = {}) {
  const write = options.idempotencyKey !== null
  const config = {
    url: buildUrl('', actionPath),
    method: 'post',
    data: params,
    headers: {},
  }
  if (write) {
    config.headers[IDEMPOTENCY_KEY_HEADER] = options.idempotencyKey ?? newIdempotencyKey()
  }
  return http.request(config)
}

export function query(actionPath, params = {}) {
  return action(actionPath, params, { idempotencyKey: null })
}

export async function upload(actionPath, formData, options = {}) {
  const config = {
    url: buildUrl('', actionPath),
    method: 'post',
    data: formData,
    headers: { 'Content-Type': null },
  }
  if (typeof options.idempotencyKey === 'string' && options.idempotencyKey !== '') {
    config.headers[IDEMPOTENCY_KEY_HEADER] = options.idempotencyKey
  }
  return http.request(config)
}

export function parseContentDisposition(header) {
  const text = typeof header === 'string' ? header : ''
  if (text === '') {
    return null
  }
  const extended = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(text)
  if (extended) {
    const raw = extended[1].trim()
    try {
      return decodeURIComponent(raw)
    } catch {
      return raw
    }
  }
  const plain = /filename\s*=\s*"?([^";]*)"?/i.exec(text)
  const name = plain ? plain[1].trim() : ''
  return name === '' ? null : name
}

export function isJsonContentType(contentType) {
  return String(contentType ?? '')
    .toLowerCase()
    .startsWith('application/json')
}

async function failureFromBlob(blob) {
  let text = ''
  try {
    text = typeof blob?.text === 'function' ? await blob.text() : ''
  } catch {
    text = ''
  }
  let envelope
  try {
    envelope = JSON.parse(text)
  } catch {
    return new ApiError(-1, '下载失败：响应体既不是文件内容也不是 Result JSON（HTTP 恒 200，可能是网关错误页）')
  }
  if (!envelope || typeof envelope !== 'object' || typeof envelope.code !== 'number') {
    return new ApiError(-1, '响应体不是约定的 Result 结构（缺少 code）')
  }
  const error = new ApiError(envelope.code, envelope.message, envelope.traceId)
  if (error.isAuthExpired()) {
    authExpiry.handle()
  }
  return error
}

export async function download(actionPath, params = {}) {
  const response = await http.request({
    url: buildUrl('', actionPath),
    method: 'post',
    data: params,
    responseType: 'blob',
    headers: {},
  })
  const contentType = response.headers?.['content-type']
  if (isJsonContentType(contentType)) {
    throw await failureFromBlob(response.data)
  }
  return {
    data: response.data,
    filename: parseContentDisposition(response.headers?.['content-disposition']),
    contentType: contentType ?? null,
  }
}
