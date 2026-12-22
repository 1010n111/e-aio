import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

const DICT_TYPE_BASE = '/platform/dictType'
const DICT_ITEM_BASE = '/platform/dictItem'


export const DICT_TYPE_NOT_FOUND = 20003

export const DICT_BUILTIN_READONLY = 20005

export const DICT_ITEM_DUPLICATED = 20007

export const DICT_TYPE_IN_USE = 20008

export const DICT_STATUSES = Object.freeze(['ENABLED', 'DISABLED'])

export const DICT_PERMISSIONS = Object.freeze({
  list: 'platform:dict:list',
  get: 'platform:dict:get',
  add: 'platform:dict:add',
  up: 'platform:dict:up',
  del: 'platform:dict:del',
  refresh: 'platform:dict:refresh',
})

const MIN_PAGE_SIZE = 1
const MAX_PAGE_SIZE = 200
const DEFAULT_PAGE_SIZE = 20

export const TYPE_CODE_MAX_LENGTH = 64
export const ITEM_VALUE_MAX_LENGTH = 128
export const ITEM_LABEL_MAX_LENGTH = 128
export const EXT_JSON_MAX_LENGTH = 2000

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

function pageOf(input = {}) {
  return {
    pageNum: Math.max(1, Math.trunc(Number(input.pageNum) || 1)),
    pageSize: Math.min(
      MAX_PAGE_SIZE,
      Math.max(MIN_PAGE_SIZE, Math.trunc(Number(input.pageSize) || DEFAULT_PAGE_SIZE)),
    ),
  }
}

function statusOf(value) {
  return DICT_STATUSES.includes(value) ? value : undefined
}

export function normalizeTypeQuery(input = {}) {
  const body = { ...pageOf(input) }
  const typeCode = optional(input.typeCode)
  if (typeCode !== undefined) {
    body.typeCode = typeCode
  }
  const typeName = optional(input.typeName)
  if (typeName !== undefined) {
    body.typeName = typeName
  }
  const status = statusOf(input.status)
  if (status !== undefined) {
    body.status = status
  }
  return body
}

export function normalizeItemQuery(input = {}) {
  const body = { ...pageOf(input) }
  const typeCode = optional(input.typeCode)
  if (typeCode !== undefined) {
    body.typeCode = typeCode
  }
  const itemValue = optional(input.itemValue)
  if (itemValue !== undefined) {
    body.itemValue = itemValue
  }
  const status = statusOf(input.status)
  if (status !== undefined) {
    body.status = status
  }
  return body
}

export function normalizeTypeSaveCmd(input = {}) {
  const body = {
    typeCode: typeof input.typeCode === 'string' ? input.typeCode.trim() : input.typeCode,
    typeName: typeof input.typeName === 'string' ? input.typeName.trim() : input.typeName,
    status: statusOf(input.status) ?? 'ENABLED',
  }
  const remark = typeof input.remark === 'string' ? input.remark.trim() : input.remark
  if (remark !== undefined && remark !== '') {
    body.remark = remark
  }
  const version = Number(optional(input.version))
  body.version = Number.isFinite(version) ? Math.trunc(version) : null
  return body
}

export function normalizeItemSaveCmd(input = {}) {
  const extJson = optional(input.extJson)
  const body = {
    typeCode: typeof input.typeCode === 'string' ? input.typeCode.trim() : input.typeCode,
    itemValue: typeof input.itemValue === 'string' ? input.itemValue.trim() : input.itemValue,
    itemLabel: typeof input.itemLabel === 'string' ? input.itemLabel.trim() : input.itemLabel,
    sortNo: Math.trunc(Number(input.sortNo) || 0),
    status: statusOf(input.status) ?? 'ENABLED',
    isDefault: input.isDefault === true,
    extJson: extJson === undefined ? null : extJson,
  }
  const version = Number(optional(input.version))
  body.version = Number.isFinite(version) ? Math.trunc(version) : null
  return body
}

export function getTypePage(typeQuery) {
  return query(`${DICT_TYPE_BASE}/GetPage`, normalizeTypeQuery(typeQuery))
}

export function getType(id) {
  return query(`${DICT_TYPE_BASE}/Get`, { id })
}

export function addType(cmd, options = {}) {
  return action(`${DICT_TYPE_BASE}/Add`, normalizeTypeSaveCmd(cmd), options)
}

export function upType(cmd, options = {}) {
  return action(`${DICT_TYPE_BASE}/Up`, normalizeTypeSaveCmd(cmd), options)
}

export function delType(id, version, options = {}) {
  return action(`${DICT_TYPE_BASE}/Del`, { id, version }, options)
}

export function refreshType(typeCode, options = {}) {
  return action(`${DICT_TYPE_BASE}/Refresh`, { typeCode }, options)
}

export function getItems(typeCode) {
  return query(`${DICT_ITEM_BASE}/GetItems`, { typeCode })
}

export function getItemPage(itemQuery) {
  return query(`${DICT_ITEM_BASE}/GetPage`, normalizeItemQuery(itemQuery))
}

export function addItem(cmd, options = {}) {
  return action(`${DICT_ITEM_BASE}/Add`, normalizeItemSaveCmd(cmd), options)
}

export function upItem(cmd, options = {}) {
  return action(`${DICT_ITEM_BASE}/Up`, normalizeItemSaveCmd(cmd), options)
}

export function delItem(id, version, options = {}) {
  return action(`${DICT_ITEM_BASE}/Del`, { id, version }, options)
}

export const dictType = Object.freeze({
  getPage: getTypePage,
  get: getType,
  add: addType,
  up: upType,
  del: delType,
  refresh: refreshType,
})

export const dictItem = Object.freeze({
  getItems,
  getPage: getItemPage,
  add: addItem,
  up: upItem,
  del: delItem,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），这是前端问题：请重新提交一次',
  [DATA_CONFLICT]: '该记录已被他人修改（code=10003）：请刷新后用最新版本重试',
  [DICT_TYPE_NOT_FOUND]: '字典类型不存在（code=20003）：可能已被他人删除，或该编码已存在，请刷新列表',
  [DICT_BUILTIN_READONLY]: '平台内置类型及其字典项不可删除（code=20005）：建议改用停用',
  [DICT_ITEM_DUPLICATED]: '同类型下已存在该字典项值（code=20007）',
  [DICT_TYPE_IN_USE]: '该类型下仍有字典项（code=20008）：请先删除或停用项，再删除类型',
  [FORBIDDEN_CODE]: '无权限（code=10403）：后端按权限点拒绝，请联系管理员分配 platform:dict:* 权限',
})

export function describeWriteFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
