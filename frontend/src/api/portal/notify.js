import { newIdempotencyKey } from '@/api/idempotency'
import { action, query } from '@/api/request'
import { optionalText, requireEnum, requirePositive } from '@/api/oa/shared'

export const PORTAL_NOTIFY_PERMISSIONS = Object.freeze({
  list: 'portal:notify:list',
  send: 'portal:notify:send',
  retry: 'portal:notify:retry',
})

export const PORTAL_NOTIFY_CHANNELS = Object.freeze([
  'SITE',
  'EMAIL',
  'SMS',
  'WECOM',
  'DINGTALK',
])

export const PORTAL_NOTIFY_ASYNC_CHANNELS = Object.freeze([
  'EMAIL',
  'SMS',
  'WECOM',
  'DINGTALK',
])

export const PORTAL_NOTIFY_STATUSES = Object.freeze([
  'PENDING',
  'SENDING',
  'SENT',
  'FAILED',
  'SKIPPED',
])

export const PORTAL_NOTIFY_LABELS = Object.freeze({
  SITE: '站内消息',
  EMAIL: '邮件',
  SMS: '短信',
  WECOM: '企业微信',
  DINGTALK: '钉钉',
  PENDING: '待发送',
  SENDING: '发送中',
  SENT: '已发送',
  FAILED: '失败',
  SKIPPED: '已跳过',
})

export const PORTAL_NOTIFY_ERROR_CODES = Object.freeze({
  TEMPLATE_MISSING: 27005,
  CHANNEL_UNSUPPORTED: 27006,
  RECEIVER_INVALID: 27007,
  CONTENT_INVALID: 27008,
  IDEMPOTENCY_REQUIRED: 27009,
  TASK_NOT_FOUND: 27010,
  TASK_STATUS_INVALID: 27011,
  CHANNEL_NOT_CONFIGURED: 27012,
})

export const PORTAL_NOTIFY_PAGE_SIZE_MAX = 100

const BASE = '/portal/notify'

const FORBIDDEN_CODE = 10403

const CODE_HINTS = Object.freeze({
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配通知任务权限点',
  [PORTAL_NOTIFY_ERROR_CODES.TEMPLATE_MISSING]: '通知模板缺失或渲染失败（code=27005）',
  [PORTAL_NOTIFY_ERROR_CODES.CHANNEL_UNSUPPORTED]: '通知渠道不支持（code=27006）',
  [PORTAL_NOTIFY_ERROR_CODES.RECEIVER_INVALID]: '收件人非法（code=27007）',
  [PORTAL_NOTIFY_ERROR_CODES.CONTENT_INVALID]: '通知内容非法（code=27008）',
  [PORTAL_NOTIFY_ERROR_CODES.IDEMPOTENCY_REQUIRED]: '异步通知必须提供幂等键（code=27009）',
  [PORTAL_NOTIFY_ERROR_CODES.TASK_NOT_FOUND]: '通知任务不存在（code=27010）',
  [PORTAL_NOTIFY_ERROR_CODES.TASK_STATUS_INVALID]: '仅失败任务可以重试（code=27011）',
  [PORTAL_NOTIFY_ERROR_CODES.CHANNEL_NOT_CONFIGURED]: '通知渠道未配置或未启用（code=27012）',
})

export function describeFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}

export function normalizeNotifyPage(input = {}) {
  const rawNum = Number(input.pageNum)
  const rawSize = Number(input.pageSize)
  return {
    pageNum: Number.isFinite(rawNum) && rawNum > 0 ? Math.trunc(rawNum) : 1,
    pageSize: Number.isFinite(rawSize) && rawSize > 0
      ? Math.min(PORTAL_NOTIFY_PAGE_SIZE_MAX, Math.trunc(rawSize))
      : 20,
  }
}

export function normalizeNotifyQuery(input = {}) {
  const body = normalizeNotifyPage(input)
  const channel = optionalText(input.channel)
  if (channel) {
    body.channel = requireEnum(channel.toUpperCase(), PORTAL_NOTIFY_CHANNELS, '通知渠道非法')
  }
  const status = optionalText(input.status)
  if (status) {
    body.status = requireEnum(status.toUpperCase(), PORTAL_NOTIFY_STATUSES, '任务状态非法')
  }
  return body
}

export function normalizeNotifyTask(input = {}) {
  return {
    id: input.id ?? null,
    channel: input.channel ?? 'EMAIL',
    templateCode: input.templateCode ?? '',
    title: input.title ?? '',
    receiverUserId: input.receiverUserId ?? null,
    receiverAddressMasked: input.receiverAddressMasked ?? '',
    status: input.status ?? 'PENDING',
    attempts: Number(input.attempts) || 0,
    maxAttempts: Number(input.maxAttempts) || 3,
    nextRetryAt: input.nextRetryAt ?? null,
    sentAt: input.sentAt ?? null,
    lastError: input.lastError ?? '',
    createdAt: input.createdAt ?? null,
  }
}

export function normalizeNotifyPageResult(input = {}) {
  const page = normalizeNotifyPage(input)
  const records = Array.isArray(input.records) ? input.records : []
  return {
    total: Number(input.total) || 0,
    pageNum: Number(input.pageNum) || page.pageNum,
    pageSize: Number(input.pageSize) || page.pageSize,
    records: records.map(normalizeNotifyTask),
  }
}

export function normalizeNotifySendCmd(input = {}) {
  const channel = requireEnum(
    optionalText(input.channel)?.toUpperCase() ?? 'EMAIL',
    PORTAL_NOTIFY_CHANNELS,
    '通知渠道非法',
  )
  const title = optionalText(input.title)
  const content = optionalText(input.content)
  const receiverAddress = optionalText(input.receiverAddress)
  const body = { channel }
  if (optionalText(input.templateCode)) {
    body.templateCode = optionalText(input.templateCode)
  } else {
    body.title = title
    body.content = content
  }
  if (receiverAddress) {
    body.receiverAddress = receiverAddress
  }
  if (Array.isArray(input.userIds) && input.userIds.length > 0) {
    body.userIds = input.userIds.map((id) => requirePositive(id, '收件用户编号非法'))
  }
  if (PORTAL_NOTIFY_ASYNC_CHANNELS.includes(channel)) {
    body.idempotencyKey = optionalText(input.idempotencyKey) ?? newIdempotencyKey()
  }
  return body
}

function notifyQuery(actionName, body = {}) {
  return query(`${BASE}/${actionName}`, body ?? {})
}

function notifyAction(actionName, body = {}, options = {}) {
  return action(`${BASE}/${actionName}`, body ?? {}, options)
}

export function getNotifyTaskPage(queryInput = {}) {
  return notifyQuery('GetTaskPage', normalizeNotifyQuery(queryInput))
}

export function retryNotifyTask(id, options = {}) {
  return notifyAction('Retry', { id: requirePositive(id, '任务编号非法') }, {
    idempotencyKey: options.idempotencyKey ?? newIdempotencyKey(),
  })
}

export function sendPortalNotify(cmdInput = {}, options = {}) {
  return notifyAction('Send', normalizeNotifySendCmd(cmdInput), {
    idempotencyKey: options.idempotencyKey ?? newIdempotencyKey(),
  })
}
