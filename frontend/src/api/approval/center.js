import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

export const CENTER_PERMISSIONS = Object.freeze({
  submit: 'approval:submit',
  allTasks: 'approval:task:all',
  allInstances: 'approval:instance:all',
  recordList: 'approval:record:list',
  list: 'approval:task:list',
  done: 'approval:task:done',
  approve: 'approval:task:approve',
  reject: 'approval:task:reject',
  transfer: 'approval:task:transfer',
  addSign: 'approval:task:addsign',
  urge: 'approval:task:urge',
  initiated: 'approval:instance:list',
  detail: 'approval:instance:detail',
  withdraw: 'approval:instance:withdraw',
})

export const CENTER_STATUSES = Object.freeze(['RUNNING', 'SUSPENDED', 'COMPLETED', 'TERMINATED', 'WITHDRAWN'])
export const CENTER_ACTION_TYPES = Object.freeze([
  'SUBMIT',
  'APPROVE',
  'REJECT',
  'TRANSFER',
  'ADD_SIGN',
  'URGE',
  'WITHDRAW',
  'TERMINATE',
])

const BASE = '/approval'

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

function optionalInstant(value) {
  const text = optional(value)
  if (text === undefined) {
    return undefined
  }
  if (text instanceof Date) {
    return text.toISOString()
  }
  return text
}

function attachmentIds(value) {
  if (!Array.isArray(value)) {
    return undefined
  }
  const ids = value.map(positiveInteger).filter((id) => id !== undefined)
  return ids.length > 0 ? ids : undefined
}

function normalizePage(input = {}) {
  return {
    pageNum: Math.max(1, Math.trunc(Number(input.pageNum) || 1)),
    pageSize: Math.min(200, Math.max(1, Math.trunc(Number(input.pageSize) || 10))),
  }
}

export function normalizeTaskQuery(input = {}) {
  const body = {}
  const bizType = optional(input.bizType)
  if (bizType !== undefined) {
    body.bizType = bizType
  }
  const title = optional(input.title)
  if (title !== undefined) {
    body.title = title
  }
  const orgId = positiveInteger(input.orgId)
  if (orgId !== undefined) {
    body.orgId = orgId
  }
  if (typeof input.overdueOnly === 'boolean') {
    body.overdueOnly = input.overdueOnly
  }
  const createdFrom = optionalInstant(input.createdFrom)
  if (createdFrom !== undefined) {
    body.createdFrom = createdFrom
  }
  const createdTo = optionalInstant(input.createdTo)
  if (createdTo !== undefined) {
    body.createdTo = createdTo
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeInstanceQuery(input = {}) {
  const body = {}
  const bizType = optional(input.bizType)
  if (bizType !== undefined) {
    body.bizType = bizType
  }
  const title = optional(input.title)
  if (title !== undefined) {
    body.title = title
  }
  const status = optional(input.status)
  if (status !== undefined) {
    body.status = status
  }
  const startedFrom = optionalInstant(input.startedFrom)
  if (startedFrom !== undefined) {
    body.startedFrom = startedFrom
  }
  const startedTo = optionalInstant(input.startedTo)
  if (startedTo !== undefined) {
    body.startedTo = startedTo
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeActionCmd(input = {}) {
  const taskId = positiveInteger(input.taskId)
  if (!taskId) {
    throw new Error('审批动作缺少 taskId')
  }
  const body = { taskId }
  const comment = optional(input.comment)
  if (comment !== undefined) {
    body.comment = comment
  }
  const ids = attachmentIds(input.attachmentIds)
  if (ids !== undefined) {
    body.attachmentIds = ids
  }
  const formData = plainObject(input.formData)
  if (formData !== undefined) {
    body.formData = formData
  }
  const variables = plainObject(input.variables)
  if (variables !== undefined) {
    body.variables = variables
  }
  const version = positiveInteger(input.version)
  if (version !== undefined) {
    body.version = version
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
  const version = positiveInteger(input.version)
  if (version !== undefined) {
    body.version = version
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
  const version = positiveInteger(input.version)
  if (version !== undefined) {
    body.version = version
  }
  return body
}

export function getPending(taskQuery) {
  return query(`${BASE}/task/GetPending`, normalizeTaskQuery(taskQuery))
}

export function getDone(taskQuery) {
  return query(`${BASE}/task/GetDone`, normalizeTaskQuery(taskQuery))
}

export function getInitiated(instanceQuery) {
  return query(`${BASE}/instance/GetInitiated`, normalizeInstanceQuery(instanceQuery))
}

export function getDetail(instanceId) {
  const id = positiveInteger(instanceId)
  if (!id) {
    throw new Error('审批详情缺少 instanceId')
  }
  return query(`${BASE}/instance/GetDetail`, { instanceId: id })
}

export function getTimeline(instanceId) {
  const id = positiveInteger(instanceId)
  if (!id) {
    throw new Error('审批时间线缺少 instanceId')
  }
  return query(`${BASE}/instance/GetTimeline`, { instanceId: id })
}

export function approve(cmd, options = {}) {
  return action(`${BASE}/task/Approve`, normalizeActionCmd(cmd), options)
}

export function reject(cmd, options = {}) {
  return action(`${BASE}/task/Reject`, normalizeActionCmd(cmd), options)
}

export function transfer(cmd, options = {}) {
  return action(`${BASE}/task/Transfer`, normalizeTransferCmd(cmd), options)
}

export function addSign(cmd, options = {}) {
  return action(`${BASE}/task/AddSign`, normalizeAddSignCmd(cmd), options)
}

export function urge(taskId, options = {}) {
  const id = positiveInteger(taskId)
  if (!id) {
    throw new Error('催办命令缺少 taskId')
  }
  return action(`${BASE}/task/Urge`, { taskId: id }, options)
}

export function withdraw(instanceId, reason, options = {}) {
  const id = positiveInteger(instanceId)
  if (!id) {
    throw new Error('撤回命令缺少 instanceId')
  }
  const body = { instanceId: id }
  const text = optional(reason)
  if (text !== undefined) {
    body.reason = text
  }
  return action(`${BASE}/instance/Withdraw`, body, options)
}

export const CENTER_ERROR_CODES = Object.freeze({
  INSTANCE_NOT_FOUND: 24010,
  ACTION_NOT_ALLOWED: 24011,
  VIEW_DENIED: 24013,
  SUBMIT_DUPLICATED: 24014,
  COMMENT_REQUIRED: 24008,
  ATTACHMENT_INVALID: 24009,
  TASK_NOT_FOUND: 23009,
  TASK_NOT_ASSIGNEE: 23010,
  TASK_STATE_CONFLICT: 23011,
  INSTANCE_STATE_INVALID: 23007,
  ADD_SIGN_NOT_ALLOWED: 23021,
  TRANSFER_TARGET_INVALID: 23022,
  URGE_TOO_FREQUENT: 23025,
  WITHDRAW_NOT_ALLOWED: 23027,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），请重新提交一次',
  [DATA_CONFLICT]: '审批已被他人处理或修改（code=10003）：请刷新列表后重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配审批中心权限点',
  [CENTER_ERROR_CODES.INSTANCE_NOT_FOUND]: '审批实例不存在（code=24010）：请刷新列表',
  [CENTER_ERROR_CODES.ACTION_NOT_ALLOWED]: '当前用户或状态不允许执行该审批动作（code=24011）：请刷新详情',
  [CENTER_ERROR_CODES.VIEW_DENIED]: '无权查看该审批详情（code=24013）：仅参与者或管理员可见',
  [CENTER_ERROR_CODES.SUBMIT_DUPLICATED]: '该单据已有进行中的审批（code=24014）：请勿重复提交',
  [CENTER_ERROR_CODES.COMMENT_REQUIRED]: '驳回必须填写审批意见（code=24008）',
  [CENTER_ERROR_CODES.ATTACHMENT_INVALID]: '附件非法（code=24009）：不存在、非本人上传或数量超限',
  [CENTER_ERROR_CODES.TASK_NOT_FOUND]: '任务不存在（code=23009）：请刷新待办列表',
  [CENTER_ERROR_CODES.TASK_NOT_ASSIGNEE]: '非当前办理人（code=23010）：无权处理该任务',
  [CENTER_ERROR_CODES.TASK_STATE_CONFLICT]: '任务已处理或状态冲突（code=23011）：请刷新列表',
  [CENTER_ERROR_CODES.INSTANCE_STATE_INVALID]: '实例当前状态不允许该操作（code=23007）：请刷新详情',
  [CENTER_ERROR_CODES.ADD_SIGN_NOT_ALLOWED]: '当前节点不允许加签（code=23021）',
  [CENTER_ERROR_CODES.TRANSFER_TARGET_INVALID]: '转办目标非法（code=23022）：目标用户需在职且不能重复待办',
  [CENTER_ERROR_CODES.URGE_TOO_FREQUENT]: '催办过于频繁（code=23025）：同一任务 10 分钟内只能催办一次',
  [CENTER_ERROR_CODES.WITHDRAW_NOT_ALLOWED]: '当前实例不允许撤回（code=23027）：已有任务完成或非发起人',
})

export function describeCenterFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
