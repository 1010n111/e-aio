import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'
import { hasPermission } from '@/auth/session'

export const INSTANCE_PERMISSIONS = Object.freeze({
  all: 'workflow:instance:all',
  list: 'workflow:instance:list',
  query: 'workflow:instance:query',
  start: 'workflow:instance:start',
  suspend: 'workflow:instance:suspend',
  resume: 'workflow:instance:resume',
  terminate: 'workflow:instance:terminate',
  withdraw: 'workflow:instance:withdraw',
})

export const INSTANCE_STATUSES = Object.freeze(['RUNNING', 'SUSPENDED', 'COMPLETED', 'TERMINATED', 'WITHDRAWN'])
export const INSTANCE_SOURCES = Object.freeze(['APPROVAL', 'DIRECT'])

const BASE = '/workflow/instance'

function isInstanceInitiator(instance, currentUserId) {
  const initiatorId = instance?.initiatorId
  if (initiatorId === undefined || initiatorId === null || currentUserId === undefined || currentUserId === null) {
    return false
  }
  return Number(initiatorId) === Number(currentUserId)
}

export function canSuspendInstance(instance, currentUserId) {
  return hasPermission(INSTANCE_PERMISSIONS.suspend) || isInstanceInitiator(instance, currentUserId)
}

export function canResumeInstance(instance, currentUserId) {
  return hasPermission(INSTANCE_PERMISSIONS.resume) || isInstanceInitiator(instance, currentUserId)
}

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

export function normalizeQuery(input = {}) {
  const body = {}
  const bizType = optional(input.bizType)
  if (bizType !== undefined) {
    body.bizType = bizType
  }
  const bizId = optional(input.bizId)
  if (bizId !== undefined) {
    body.bizId = bizId
  }
  const defKey = optional(input.defKey)
  if (defKey !== undefined) {
    body.defKey = defKey
  }
  if (INSTANCE_STATUSES.includes(input.status)) {
    body.status = input.status
  }
  if (INSTANCE_SOURCES.includes(input.source)) {
    body.source = input.source
  }
  if (input.initiatorId !== undefined && input.initiatorId !== null && input.initiatorId !== '') {
    body.initiatorId = input.initiatorId
  }
  if (input.orgId !== undefined && input.orgId !== null && input.orgId !== '') {
    body.orgId = input.orgId
  }
  const keyword = optional(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  const startedFrom = optional(input.startedFrom)
  if (startedFrom !== undefined) {
    body.startedFrom = startedFrom
  }
  const startedTo = optional(input.startedTo)
  if (startedTo !== undefined) {
    body.startedTo = startedTo
  }
  body.pageNum = Math.max(1, Math.trunc(Number(input.pageNum) || 1))
  body.pageSize = Math.min(200, Math.max(1, Math.trunc(Number(input.pageSize) || 10)))
  return body
}

export function normalizeStartCmd(input = {}) {
  const body = {
    defKey: typeof input.defKey === 'string' ? input.defKey.trim() : input.defKey,
    bizType: typeof input.bizType === 'string' ? input.bizType.trim() : input.bizType,
    bizId: typeof input.bizId === 'string' ? input.bizId.trim() : input.bizId,
    title: typeof input.title === 'string' ? input.title.trim() : input.title,
  }
  if (input.defVersion !== undefined && input.defVersion !== null) {
    body.defVersion = input.defVersion
  }
  if (input.summary && typeof input.summary === 'object' && !Array.isArray(input.summary)) {
    body.summary = input.summary
  }
  const bizUrl = optional(input.bizUrl)
  if (bizUrl !== undefined) {
    body.bizUrl = bizUrl
  }
  if (input.variables && typeof input.variables === 'object' && !Array.isArray(input.variables)) {
    body.variables = input.variables
  }
  if (input.formData && typeof input.formData === 'object' && !Array.isArray(input.formData)) {
    body.formData = input.formData
  }
  return body
}

export function getPage(instanceQuery) {
  return query(`${BASE}/GetPage`, normalizeQuery(instanceQuery))
}

export function get(instanceId) {
  return query(`${BASE}/Get`, { instanceId })
}

export function getTimeline(instanceId) {
  return query(`${BASE}/GetTimeline`, { instanceId })
}

export function start(cmd, options = {}) {
  return action(`${BASE}/Start`, normalizeStartCmd(cmd), options)
}

export function suspend(instanceId, reason, options = {}) {
  return action(`${BASE}/Suspend`, { instanceId, reason: optional(reason) }, options)
}

export function resume(instanceId, options = {}) {
  return action(`${BASE}/Resume`, { instanceId }, options)
}

export function terminate(instanceId, reason, options = {}) {
  return action(`${BASE}/Terminate`, { instanceId, reason: optional(reason) }, options)
}

export function withdraw(instanceId, reason, options = {}) {
  return action(`${BASE}/Withdraw`, { instanceId, reason: optional(reason) }, options)
}

export const INSTANCE_ERROR_CODES = Object.freeze({
  NOT_FOUND: 23006,
  STATE_INVALID: 23007,
  ACTIVE_DUPLICATED: 23008,
  BIZ_RESOURCE_REQUIRED: 23026,
  WITHDRAW_NOT_ALLOWED: 23027,
  FLOWABLE_ERROR: 23020,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），请重新提交一次',
  [DATA_CONFLICT]: '流程实例已被他人修改（code=10003）：请刷新后用最新版本重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配流程实例权限点',
  [INSTANCE_ERROR_CODES.NOT_FOUND]: '流程实例不存在（code=23006）：可能已被删除，请刷新列表',
  [INSTANCE_ERROR_CODES.STATE_INVALID]: '当前实例状态不允许该操作（code=23007）',
  [INSTANCE_ERROR_CODES.ACTIVE_DUPLICATED]: '同一单据已存在活动流程实例（code=23008）',
  [INSTANCE_ERROR_CODES.BIZ_RESOURCE_REQUIRED]: '流程定义缺少业务资源码（code=23026）',
  [INSTANCE_ERROR_CODES.WITHDRAW_NOT_ALLOWED]: '当前实例不允许撤回（code=23027）',
  [INSTANCE_ERROR_CODES.FLOWABLE_ERROR]: '流程引擎执行失败（code=23020）',
})

export function describeFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
