import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

export const PARAM_PERMISSIONS = Object.freeze({
  list: 'platform:param:list',
  get: 'platform:param:get',
  add: 'platform:param:add',
  up: 'platform:param:up',
  del: 'platform:param:del',
  refresh: 'platform:param:refresh',
})
import {
  PARAM_BUILTIN_READONLY,
  PARAM_DUPLICATED,
  PARAM_NOT_FOUND,
  PARAM_SCOPE_INVALID,
  PARAM_TYPE_MISMATCH,
} from '@/api/platform/paramCodes'

const PARAM_BASE = '/platform/param'

export const PARAM_LEVELS = Object.freeze(['SYSTEM', 'ORG', 'USER'])

export const PARAM_VALUE_TYPES = Object.freeze(['STRING', 'INT', 'BOOL', 'DECIMAL', 'JSON', 'SECRET'])

export const MASKED_PARAM_VALUE = '******'

const MIN_PAGE_SIZE = 1
const MAX_PAGE_SIZE = 200
const DEFAULT_PAGE_SIZE = 20

export const PARAM_KEY_MAX_LENGTH = 128

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

export function normalizeParamQuery(input = {}) {
  const body = {}
  const paramKey = optional(input.paramKey)
  if (paramKey !== undefined) {
    body.paramKey = paramKey
  }
  if (PARAM_LEVELS.includes(input.paramLevel)) {
    body.paramLevel = input.paramLevel
  }
  const ownerId = Number(optional(input.ownerId))
  if (Number.isFinite(ownerId)) {
    body.ownerId = ownerId
  }
  const paramGroup = optional(input.paramGroup)
  if (paramGroup !== undefined) {
    body.paramGroup = paramGroup
  }
  body.pageNum = Math.max(1, Math.trunc(Number(input.pageNum) || 1))
  body.pageSize = Math.min(
    MAX_PAGE_SIZE,
    Math.max(MIN_PAGE_SIZE, Math.trunc(Number(input.pageSize) || DEFAULT_PAGE_SIZE)),
  )
  return body
}

export function normalizeParamSaveCmd(input = {}) {
  const paramLevel = PARAM_LEVELS.includes(input.paramLevel) ? input.paramLevel : 'SYSTEM'
  const body = {
    paramKey: typeof input.paramKey === 'string' ? input.paramKey.trim() : input.paramKey,
    paramLevel,
    ownerId: paramLevel === 'SYSTEM' ? 0 : Math.trunc(Number(optional(input.ownerId)) || 0),
    paramValue: input.paramValue === undefined || input.paramValue === null ? '' : String(input.paramValue),
    valueType: input.valueType,
  }
  const paramGroup = optional(input.paramGroup)
  if (paramGroup !== undefined) {
    body.paramGroup = paramGroup
  }
  const version = Number(optional(input.version))
  body.version = Number.isFinite(version) ? Math.trunc(version) : null
  return body
}

export function getPage(paramQuery) {
  return query(`${PARAM_BASE}/GetPage`, normalizeParamQuery(paramQuery))
}

export function getAll({ paramGroup } = {}) {
  const group = optional(paramGroup)
  return query(`${PARAM_BASE}/GetAll`, group === undefined ? {} : { paramGroup: group })
}

export function get(paramKey, { paramLevel, ownerId } = {}) {
  const body = { paramKey }
  if (PARAM_LEVELS.includes(paramLevel)) {
    body.paramLevel = paramLevel
  }
  const owner = Number(optional(ownerId))
  if (Number.isFinite(owner)) {
    body.ownerId = owner
  }
  return query(`${PARAM_BASE}/Get`, body)
}

export function add(cmd, options = {}) {
  return action(`${PARAM_BASE}/Add`, normalizeParamSaveCmd(cmd), options)
}

export function up(cmd, options = {}) {
  return action(`${PARAM_BASE}/Up`, normalizeParamSaveCmd(cmd), options)
}

export function del(id, version, options = {}) {
  return action(`${PARAM_BASE}/Del`, { id, version }, options)
}

export function refresh(paramKey, options = {}) {
  const key = optional(paramKey)
  return action(`${PARAM_BASE}/Refresh`, key === undefined ? {} : { paramKey: key }, options)
}

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），这是前端问题：请重新提交一次',
  [DATA_CONFLICT]: '参数已被他人修改（code=10003）：请刷新列表后用最新版本重试',
  [PARAM_NOT_FOUND]: '参数不存在（code=20001）：可能已被他人删除，请刷新列表',
  [PARAM_TYPE_MISMATCH]: '参数值与所选类型不匹配（code=20002）：请检查值与值类型',
  [PARAM_DUPLICATED]: '该键在这一级别/归属下已存在（code=20004）',
  [PARAM_BUILTIN_READONLY]: '平台内置参数不可删除（code=20005）',
  [PARAM_SCOPE_INVALID]: '参数归属非法（code=20006）：SYSTEM 级必须 ownerId=0，ORG/USER 级必须大于 0',
  [FORBIDDEN_CODE]: '无权限（code=10403）：后端 @PreAuthorize 是权威，请联系管理员分配权限点',
})

export function describeWriteFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}

export function toParamRow(row) {
  const level = PARAM_LEVELS.includes(row?.sourceLevel) ? row.sourceLevel : 'SYSTEM'
  const candidates = row?.candidates ?? []
  const candidate = candidates
    .filter((item) => item?.paramLevel === level && item.id)
    .sort((left, right) => Number(left.ownerId ?? 0) - Number(right.ownerId ?? 0))[0]
  if (!candidate) {
    return {
      paramKey: row?.paramKey,
      paramLevel: level,
      ownerId: 0,
      paramValue: '',
      valueType: 'STRING',
      paramGroup: null,
      version: null,
      id: null,
      builtin: false,
      encrypted: false,
    }
  }
  const masked = candidate.encrypted === true || candidate.paramValue === MASKED_PARAM_VALUE
  const candidateLevel = PARAM_LEVELS.includes(candidate.paramLevel) ? candidate.paramLevel : level
  return {
    paramKey: candidate.paramKey ?? row?.paramKey,
    paramLevel: candidateLevel,
    ownerId: candidateLevel === 'SYSTEM' ? 0 : Math.trunc(Number(candidate.ownerId) || 0),
    paramValue: masked ? '' : (candidate.paramValue ?? ''),
    valueType: candidate.valueType ?? 'STRING',
    paramGroup: candidate.paramGroup ?? null,
    version: Math.trunc(Number(candidate.version) || 0),
    id: candidate.id ?? null,
    builtin: candidate.builtin === true,
    encrypted: masked,
  }
}
