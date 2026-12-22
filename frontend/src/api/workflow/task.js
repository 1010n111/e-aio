import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

export const TASK_PERMISSIONS = Object.freeze({
  all: 'workflow:task:all',
  list: 'workflow:task:list',
  done: 'workflow:task:done',
  complete: 'workflow:task:complete',
  transfer: 'workflow:task:transfer',
  addSign: 'workflow:task:addsign',
  urge: 'workflow:task:urge',
})

export const TASK_ACTIONS = Object.freeze(['APPROVE', 'REJECT'])
export const TASK_STATUSES = Object.freeze(['PENDING', 'COMPLETED', 'CANCELLED'])

const BASE = '/workflow/task'

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

function positiveInteger(value) {
  if (value === undefined || value === null || value === '') {
    return undefined
  }
  const numeric = Number(value)
  return Number.isFinite(numeric) && numeric > 0 ? Math.trunc(numeric) : undefined
}

function plainObject(value) {
  return value && typeof value === 'object' && !Array.isArray(value) ? value : undefined
}

export function normalizeCompleteCmd(input = {}) {
  const body = {
    taskId: positiveInteger(input.taskId),
    action: TASK_ACTIONS.includes(input.action) ? input.action : undefined,
  }
  if (!body.taskId || !body.action) {
    throw new Error('任务同意/驳回命令缺少 taskId 或 action')
  }
  const comment = optional(input.comment)
  if (comment !== undefined) {
    body.comment = comment
  }
  if (Array.isArray(input.attachmentIds) && input.attachmentIds.length > 0) {
    body.attachmentIds = input.attachmentIds
  }
  const formData = plainObject(input.formData)
  if (formData !== undefined) {
    body.formData = formData
  }
  const variables = plainObject(input.variables)
  if (variables !== undefined) {
    body.variables = variables
  }
  if (input.version !== undefined && input.version !== null) {
    body.version = input.version
  }
  return body
}

export function normalizeTransferCmd(input = {}) {
  const taskId = positiveInteger(input.taskId)
  const targetUserId = positiveInteger(input.targetUserId)
  if (!taskId || !targetUserId) {
    throw new Error('转办命令缺少 taskId 或 targetUserId')
  }
  const body = { taskId, targetUserId }
  const comment = optional(input.comment)
  if (comment !== undefined) {
    body.comment = comment
  }
  if (input.version !== undefined && input.version !== null) {
    body.version = input.version
  }
  return body
}

export function normalizeAddSignCmd(input = {}) {
  const taskId = positiveInteger(input.taskId)
  const userId = positiveInteger(input.userId)
  if (!taskId || !userId) {
    throw new Error('加签命令缺少 taskId 或 userId')
  }
  const body = { taskId, userId }
  const comment = optional(input.comment)
  if (comment !== undefined) {
    body.comment = comment
  }
  if (input.version !== undefined && input.version !== null) {
    body.version = input.version
  }
  return body
}

export function getByInstance(instanceId) {
  return query(`${BASE}/GetByInstance`, { instanceId })
}

export function complete(cmd, options = {}) {
  return action(`${BASE}/Complete`, normalizeCompleteCmd(cmd), options)
}

export function transfer(cmd, options = {}) {
  return action(`${BASE}/Transfer`, normalizeTransferCmd(cmd), options)
}

export function addSign(cmd, options = {}) {
  return action(`${BASE}/AddSign`, normalizeAddSignCmd(cmd), options)
}

export function urge(taskId, options = {}) {
  const id = positiveInteger(taskId)
  if (!id) {
    throw new Error('催办命令缺少 taskId')
  }
  return action(`${BASE}/Urge`, { taskId: id }, options)
}

export const TASK_ERROR_CODES = Object.freeze({
  NOT_FOUND: 23009,
  NOT_ASSIGNEE: 23010,
  STATE_CONFLICT: 23011,
  ADD_SIGN_NOT_ALLOWED: 23021,
  TRANSFER_TARGET_INVALID: 23022,
  URGE_TOO_FREQUENT: 23025,
  FLOWABLE_ERROR: 23020,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），请重新提交一次',
  [DATA_CONFLICT]: '任务已被他人处理或修改（code=10003）：请刷新后用最新版本重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配流程任务权限点',
  [TASK_ERROR_CODES.NOT_FOUND]: '任务不存在（code=23009）：可能已被删除，请刷新',
  [TASK_ERROR_CODES.NOT_ASSIGNEE]: '非当前办理人（code=23010）：无权处理该任务',
  [TASK_ERROR_CODES.STATE_CONFLICT]: '任务已被处理或状态冲突（code=23011）：请刷新最新结果',
  [TASK_ERROR_CODES.ADD_SIGN_NOT_ALLOWED]: '当前节点不允许加签（code=23021）',
  [TASK_ERROR_CODES.TRANSFER_TARGET_INVALID]: '转办目标非法（code=23022）：目标用户需在职且不能重复待办',
  [TASK_ERROR_CODES.URGE_TOO_FREQUENT]: '催办过于频繁（code=23025）：10 分钟内只能催办一次',
  [TASK_ERROR_CODES.FLOWABLE_ERROR]: '流程引擎执行失败（code=23020）',
})

export function describeTaskFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
