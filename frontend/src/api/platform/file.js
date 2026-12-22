import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, download as requestDownload, query, upload as requestUpload } from '@/api/request'

const FILE_BASE = '/platform/file'


export const FILE_EMPTY = 20010

export const FILE_TOO_LARGE = 20011
export const FILE_CHUNK_INVALID = 20013

export const FILE_TYPE_NOT_ALLOWED = 20012

export const FILE_NOT_FOUND = 20014

export const FILE_STORAGE_ERROR = 20015

export const FILE_SIGNATURE_INVALID = 20016

export const FILE_ACCESS_DENIED = 20017
export const FILE_SESSION_NOT_FOUND = 20018

export const FILE_SOURCES = Object.freeze(['UPLOAD', 'CHUNK', 'EXPORT', 'IMPORT_ERROR', 'TEMPLATE'])

export const FILE_STORAGE_TYPES = Object.freeze(['LOCAL', 'S3'])

export const FILE_PERMISSIONS = Object.freeze({
  list: 'platform:file:list',
  get: 'platform:file:get',
  upload: 'platform:file:upload',
  download: 'platform:file:download',
  del: 'platform:file:del',
  bind: 'platform:file:bind',
})

const MIN_PAGE_SIZE = 1
const MAX_PAGE_SIZE = 200
const DEFAULT_PAGE_SIZE = 20

export const FILE_MAX_SIZE_BYTES = 52_428_800

export const FILE_ALLOWED_EXTENSIONS = Object.freeze([
  'jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp',
  'pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx',
  'txt', 'csv', 'zip', '7z',
])

export const FILE_CHUNK_SIZE_BYTES = 5 * 1024 * 1024

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

function positiveInt(value) {
  const parsed = Number(optional(value))
  return Number.isInteger(parsed) && parsed > 0 ? parsed : undefined
}

function pageOf(input = {}) {
  return {
    pageNum: Math.max(1, Math.trunc(Number(input.pageNum) || 1)),
    pageSize: Math.min(MAX_PAGE_SIZE, Math.max(MIN_PAGE_SIZE, Math.trunc(Number(input.pageSize) || DEFAULT_PAGE_SIZE))),
  }
}

function sourceOf(value) {
  return FILE_SOURCES.includes(value) ? value : undefined
}

export function normalizeFileQuery(input = {}) {
  const body = { ...pageOf(input) }
  const originalName = optional(input.originalName)
  if (originalName !== undefined) {
    body.originalName = originalName
  }
  const bizType = optional(input.bizType)
  const bizId = positiveInt(input.bizId)
  if (bizType !== undefined && bizId !== undefined) {
    body.bizType = bizType
    body.bizId = bizId
  }
  const uploaderId = positiveInt(input.uploaderId)
  if (uploaderId !== undefined) {
    body.uploaderId = uploaderId
  }
  const uploaderOrgId = positiveInt(input.uploaderOrgId)
  if (uploaderOrgId !== undefined) {
    body.uploaderOrgId = uploaderOrgId
  }
  const source = sourceOf(input.source)
  if (source !== undefined) {
    body.source = source
  }
  const createdFrom = optional(input.createdFrom)
  if (createdFrom !== undefined) {
    body.createdFrom = createdFrom
  }
  const createdTo = optional(input.createdTo)
  if (createdTo !== undefined) {
    body.createdTo = createdTo
  }
  return body
}

export function normalizeBindCmd({ bizType, bizId, fileIds } = {}) {
  const type = optional(bizType)
  if (type === undefined) {
    throw new Error('绑定对象的业务类型必填（bizType），例如 crm.customer')
  }
  const id = positiveInt(bizId)
  if (id === undefined) {
    throw new Error('绑定对象的业务 ID 必须是正整数（bizId）')
  }
  const ids = [...new Set((Array.isArray(fileIds) ? fileIds : []).map(positiveInt).filter((id) => id !== undefined))]
  if (ids.length === 0) {
    throw new Error('至少需要一个有效的文件 ID（fileIds）')
  }
  return { bizType: type, bizId: id, fileIds: ids }
}

export function formatSize(bytes) {
  if (bytes === null || bytes === undefined || bytes === '') {
    return '-'
  }
  const value = Number(bytes)
  if (!Number.isFinite(value) || value < 0) {
    return '-'
  }
  if (value < 1024) {
    return `${Math.trunc(value)} B`
  }
  const units = ['KB', 'MB', 'GB']
  let scaled = value / 1024
  let unit = units[0]
  for (let i = 0; i < units.length; i += 1) {
    scaled = value / 1024 ** (i + 1)
    unit = units[i]
    if (scaled < 1024) {
      break
    }
  }
  return `${scaled.toFixed(1)} ${unit}`
}

export function upload(file, { bizType, bizId } = {}, options = {}) {
  const form = new window.FormData()
  form.append('file', file)
  const type = optional(bizType)
  if (type !== undefined) {
    form.append('bizType', type)
  }
  const id = positiveInt(bizId)
  if (id !== undefined) {
    form.append('bizId', String(id))
  }
  return requestUpload(`${FILE_BASE}/Upload`, form, options)
}

async function sha256Hex(blob) {
  const digest = await window.crypto.subtle.digest('SHA-256', await blob.arrayBuffer())
  return [...new Uint8Array(digest)].map((value) => value.toString(16).padStart(2, '0')).join('')
}

export async function uploadLarge(file, { bizType, bizId, chunkSize = FILE_CHUNK_SIZE_BYTES, onProgress } = {}) {
  const total = Math.ceil(file.size / chunkSize)
  const resumeKey = 'eaio:file-upload:' + file.name + ':' + file.size + ':' + file.lastModified
  const readState = () => {
    try {
      return JSON.parse(window.localStorage.getItem(resumeKey) ?? '{}')
    } catch {
      return {}
    }
  }
  const writeState = (state) => window.localStorage.setItem(resumeKey, JSON.stringify(state))
  let state = readState()
  if (!state.uploadId || state.total !== total) {
    state = { uploadId: crypto.randomUUID(), total, done: [] }
  }
  const done = new Set(state.done ?? [])
  try {
    for (let index = 0; index < total; index += 1) {
      if (done.has(index)) {
        onProgress?.((done.size / total) * 100)
        continue
      }
      const part = file.slice(index * chunkSize, Math.min(file.size, (index + 1) * chunkSize))
      const form = new window.FormData()
      form.append('chunk', part, file.name)
      form.append('uploadId', state.uploadId)
      form.append('chunkIndex', String(index))
      form.append('chunkTotal', String(total))
      form.append('chunkSize', String(chunkSize))
      form.append('chunkSha256', await sha256Hex(part))
      form.append('fileName', file.name)
      form.append('expectedSize', String(file.size))
      await requestUpload(FILE_BASE + '/UploadChunk', form)
      done.add(index)
      writeState({ uploadId: state.uploadId, total, done: [...done] })
      onProgress?.((done.size / total) * 100)
    }
    const body = { uploadId: state.uploadId }
    const type = optional(bizType)
    const id = positiveInt(bizId)
    if (type !== undefined && id !== undefined) {
      body.bizType = type
      body.bizId = id
    }
    const result = await action(FILE_BASE + '/MergeChunks', body, { idempotencyKey: null })
    window.localStorage.removeItem(resumeKey)
    return result
  } catch (error) {
    if (error?.code === FILE_SESSION_NOT_FOUND) {
      window.localStorage.removeItem(resumeKey)
    }
    throw error
  }
}

export function getMeta(fileId) {
  return query(`${FILE_BASE}/GetMeta`, { fileId })
}

export function getUrl(fileId, expireSeconds) {
  const body = { fileId }
  const ttl = positiveInt(expireSeconds)
  if (ttl !== undefined) {
    body.expireSeconds = ttl
  }
  return query(`${FILE_BASE}/GetUrl`, body)
}

export function download(fileId) {
  return requestDownload(`${FILE_BASE}/Download`, { fileId })
}

export function bind(cmd, options = {}) {
  return action(`${FILE_BASE}/Bind`, normalizeBindCmd(cmd), options)
}

export function del(fileId, version, options = {}) {
  return action(`${FILE_BASE}/Del`, { fileId, version }, options)
}

export function getPage(fileQuery) {
  return query(`${FILE_BASE}/GetPage`, normalizeFileQuery(fileQuery))
}

export function triggerBrowserDownload({ data: blob, filename } = {}) {
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  if (filename) {
    link.download = filename
  }
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  window.URL.revokeObjectURL(url)
}

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），这是前端问题：请重新提交一次',
  [DATA_CONFLICT]: '该文件已被他人修改或删除（code=10003）：请刷新列表后用最新版本重试',
  [FILE_EMPTY]: '上传内容为空（code=20010）：请重新选择文件',
  [FILE_TOO_LARGE]: '文件超过大小上限（code=20011）：上限由参数 platform.file.max-size 控制（默认 50MB），请压缩后再传',
  [FILE_TYPE_NOT_ALLOWED]: '文件类型不在白名单（code=20012）：判据是扩展名，白名单由参数 platform.file.allowed-ext 控制（改 Content-Type 没用）',
  [FILE_NOT_FOUND]: '文件不存在（code=20014）：可能已被删除，请刷新列表',
  [FILE_STORAGE_ERROR]: '文件存储读写失败（code=20015）：磁盘或 S3 异常，请稍后重试或联系运维（不会自动换另一种存储）',
  [FILE_SIGNATURE_INVALID]: '下载链接签名无效或已过期（code=20016）：重新生成一次链接即可（本地盘链接带时效签名）',
  [FILE_ACCESS_DENIED]: '无权访问该文件（code=20017）：上传者本人、同组织或持有 platform:file:download 的管理员才能下载',
  [FILE_CHUNK_INVALID]: '分片校验失败（code=20013）：请重传提示的分片后再合并',
  [FILE_SESSION_NOT_FOUND]: '分片会话不存在或已过期（code=20018）：请重新选择文件上传',
  [FORBIDDEN_CODE]: '无权限（code=10403）：后端按权限点拒绝，请联系管理员分配 platform:file:* 权限',
})

export function describeWriteFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
