import {
  normalizePage,
  oaAction,
  oaQuery,
  oaUpload,
  optionalText,
  requireEnum,
  requirePositive,
  stringList,
} from './shared'

export const DOC_PERMISSIONS = Object.freeze({
  list: 'oa:doc:list',
  read: 'oa:doc:read',
  create: 'oa:doc:create',
  edit: 'oa:doc:edit',
  upload: 'oa:doc:upload',
  permission: 'oa:doc:permission',
  download: 'oa:doc:download',
  delete: 'oa:doc:delete',
})

export const DOC_VISIBILITIES = Object.freeze(['PRIVATE', 'ORG', 'SPECIFIED'])
export const DOC_PERMISSION_TYPES = Object.freeze(['USER', 'ORG', 'ROLE'])
export const DOC_GRANT_ACTIONS = Object.freeze(['READ', 'WRITE', 'MANAGE'])
export const DOC_ALLOWED_EXTENSIONS = Object.freeze([
  'pdf',
  'doc',
  'docx',
  'xls',
  'xlsx',
  'ppt',
  'pptx',
  'txt',
  'md',
  'png',
  'jpg',
  'jpeg',
  'zip',
])
export const DOC_MAX_SIZE = 50 * 1024 * 1024

const BASE = '/oa/doc'

export function docFileExtension(filename) {
  const name = String(filename ?? '')
  const index = name.lastIndexOf('.')
  if (index < 0 || index === name.length - 1) {
    return ''
  }
  return name.slice(index + 1).toLowerCase()
}

export function validateDocFile(file) {
  if (!file) {
    return '请选择要上传的文件'
  }
  const ext = docFileExtension(file.name)
  if (!DOC_ALLOWED_EXTENSIONS.includes(ext)) {
    return `不支持的文件类型 .${ext || '未知'}，允许：${DOC_ALLOWED_EXTENSIONS.join('、')}`
  }
  if (typeof file.size === 'number' && file.size > DOC_MAX_SIZE) {
    return '文件大小不能超过 50MB'
  }
  return null
}

export function normalizeDocQuery(input = {}) {
  const body = {}
  const keyword = optionalText(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  const visibility = optionalText(input.visibility)
  if (visibility !== undefined) {
    body.visibility = requireEnum(visibility, DOC_VISIBILITIES, '文档可见性不合法')
  }
  const status = optionalText(input.status)
  if (status !== undefined) {
    body.status = status
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeDocUpdate(input = {}) {
  const id = requirePositive(input.id, '编辑文档缺少 id')
  const body = { id }
  const name = optionalText(input.name)
  if (name !== undefined) {
    body.name = name
  }
  const summary = optionalText(input.summary)
  if (summary !== undefined) {
    body.summary = summary
  }
  const visibility = optionalText(input.visibility)
  if (visibility !== undefined) {
    body.visibility = requireEnum(visibility, DOC_VISIBILITIES, '文档可见性不合法')
  }
  const tags = stringList(input.tags)
  if (tags !== undefined) {
    body.tags = tags
  }
  return body
}

export function normalizeGrantCmd(input = {}) {
  const docId = requirePositive(input.docId, '授权缺少 docId')
  const subjectType = requireEnum(input.subjectType, DOC_PERMISSION_TYPES, '授权主体类型仅支持 USER/ORG/ROLE')
  const subjectId = requirePositive(input.subjectId, '授权缺少 subjectId')
  const permission = requireEnum(input.permission, DOC_GRANT_ACTIONS, '文档权限仅支持 READ/WRITE/MANAGE')
  return { docId, subjectType, subjectId, permission }
}

export function buildDocFormData(input = {}) {
  const file = input.file
  const fileError = validateDocFile(file)
  if (fileError) {
    throw new Error(fileError)
  }
  const formData = new FormData()
  formData.append('name', optionalText(input.name) ?? file.name)
  const summary = optionalText(input.summary)
  if (summary !== undefined) {
    formData.append('summary', summary)
  }
  const visibility = optionalText(input.visibility) ?? 'PRIVATE'
  formData.append('visibility', visibility)
  const tags = Array.isArray(input.tags)
    ? input.tags.map((tag) => optionalText(tag)).filter(Boolean).join(',')
    : optionalText(input.tags) ?? ''
  formData.append('tags', tags)
  formData.append('file', file)
  return formData
}

export function buildVersionFormData(input = {}) {
  const docId = requirePositive(input.docId, '上传版本缺少 docId')
  const file = input.file
  const fileError = validateDocFile(file)
  if (fileError) {
    throw new Error(fileError)
  }
  const formData = new FormData()
  formData.append('id', String(docId))
  const comment = optionalText(input.comment)
  if (comment !== undefined) {
    formData.append('comment', comment)
  }
  formData.append('file', file)
  return formData
}

export function getDocPage(query = {}) {
  return oaQuery(BASE, 'GetPage', normalizeDocQuery(query))
}

export function getDoc(id) {
  const docId = requirePositive(id, '文档详情缺少 id')
  return oaQuery(BASE, 'Get', { id: docId })
}

export function createDoc(input, options = {}) {
  return oaUpload(BASE, 'Create', buildDocFormData(input), options)
}

export function updateDoc(cmd, options = {}) {
  return oaAction(BASE, 'Update', normalizeDocUpdate(cmd), options)
}

export function deleteDoc(id, options = {}) {
  const docId = requirePositive(id, '删除文档缺少 id')
  return oaAction(BASE, 'Delete', { id: docId }, options)
}

export function uploadDocVersion(input, options = {}) {
  return oaUpload(BASE, 'UploadVersion', buildVersionFormData(input), options)
}

export function getDocVersions(docId) {
  const id = requirePositive(docId, '版本列表缺少 docId')
  return oaQuery(BASE, 'GetVersions', { docId: id })
}

export function restoreDocVersion(cmd, options = {}) {
  const docId = requirePositive(cmd?.docId, '恢复版本缺少 docId')
  const versionId = requirePositive(cmd?.versionId, '恢复版本缺少 versionId')
  return oaAction(BASE, 'RestoreVersion', { docId, versionId }, options)
}

export function grantDoc(cmd, options = {}) {
  return oaAction(BASE, 'Grant', normalizeGrantCmd(cmd), options)
}

export function revokeDoc(cmd, options = {}) {
  return oaAction(BASE, 'Revoke', normalizeGrantCmd(cmd), options)
}

export function getDocPermissions(docId) {
  const id = requirePositive(docId, '授权列表缺少 docId')
  return oaQuery(BASE, 'GetPermissions', { docId: id })
}

export function downloadDoc(id) {
  const docId = requirePositive(id, '下载文档缺少 id')
  return oaQuery(BASE, 'Download', { id: docId })
}
