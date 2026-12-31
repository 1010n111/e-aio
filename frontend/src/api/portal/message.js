import { newIdempotencyKey } from '@/api/idempotency'
import { action, query } from '@/api/request'
import { optionalText, requireEnum, requirePositive } from '@/api/oa/shared'

export const PORTAL_MESSAGE_PERMISSIONS = Object.freeze({
  list: 'portal:message:list',
  receipt: 'portal:message:receipt',
})

export const PORTAL_MESSAGE_CATEGORIES = Object.freeze([
  'SYSTEM',
  'APPROVAL',
  'TODO',
  'NOTICE',
  'OA',
  'SECURITY',
])

export const PORTAL_MESSAGE_LABELS = Object.freeze({
  SYSTEM: '系统消息',
  APPROVAL: '审批消息',
  TODO: '待办消息',
  NOTICE: '公告通知',
  OA: '协同消息',
  SECURITY: '安全消息',
})

export const PORTAL_MESSAGE_PAGE_SIZE_MAX = 100
export const PORTAL_MESSAGE_POLL_INTERVAL_MS = 30000

const BASE = '/portal/message'

function portalQuery(actionName, body = {}) {
  return query(`${BASE}/${actionName}`, body ?? {})
}

function portalAction(actionName, body = {}, options = {}) {
  return action(`${BASE}/${actionName}`, body ?? {}, options)
}

export function normalizeMessagePage(input = {}) {
  const rawNum = Number(input.pageNum)
  const rawSize = Number(input.pageSize)
  return {
    pageNum: Number.isFinite(rawNum) && rawNum > 0 ? Math.trunc(rawNum) : 1,
    pageSize: Number.isFinite(rawSize) && rawSize > 0
      ? Math.min(PORTAL_MESSAGE_PAGE_SIZE_MAX, Math.trunc(rawSize))
      : 20,
  }
}

export function normalizeMessageQuery(input = {}) {
  const page = normalizeMessagePage(input)
  const body = { ...page }
  const category = optionalText(input.category)
  if (category) {
    body.category = requireEnum(category, PORTAL_MESSAGE_CATEGORIES, '消息分类非法')
  }
  const read = optionalText(input.read)
  if (read) {
    const normalized = read.toUpperCase()
    if (normalized !== 'READ' && normalized !== 'UNREAD') {
      throw new Error('已读状态非法')
    }
    body.read = normalized
  }
  const keyword = optionalText(input.keyword)
  if (keyword) {
    body.keyword = keyword.length > 128 ? keyword.slice(0, 128) : keyword
  }
  return body
}

export function normalizeMessage(input = {}) {
  return {
    id: input.id ?? null,
    category: input.category ?? 'SYSTEM',
    title: input.title ?? '',
    content: input.content ?? '',
    link: input.link ?? '',
    priority: input.priority ?? 'NORMAL',
    senderId: input.senderId ?? null,
    senderName: input.senderName ?? '',
    bizType: input.bizType ?? '',
    bizId: input.bizId ?? null,
    publishedAt: input.publishedAt ?? null,
    read: Boolean(input.read),
    readAt: input.readAt ?? null,
    mentioned: Boolean(input.mentioned),
  }
}

export function normalizeMessageReceipt(input = {}) {
  return {
    userId: input.userId ?? null,
    userName: input.userName ?? '',
    read: Boolean(input.read),
    readAt: input.readAt ?? null,
    mentioned: Boolean(input.mentioned),
  }
}

export function normalizeUnreadCount(input = {}) {
  const categories = Array.isArray(input.categories) ? input.categories : []
  const counts = {}
  let total = 0
  for (const item of categories) {
    if (!item || !item.category) continue
    const count = Number(item.count) || 0
    counts[item.category] = count
    total += count
  }
  const explicitTotal = Number(input.total)
  return {
    total: Number.isFinite(explicitTotal) ? explicitTotal : total,
    byCategory: counts,
  }
}

export function normalizeMessagePageResult(input = {}) {
  const page = normalizeMessagePage(input)
  const records = Array.isArray(input.records) ? input.records : []
  return {
    total: Number(input.total) || 0,
    pageNum: Number(input.pageNum) || page.pageNum,
    pageSize: Number(input.pageSize) || page.pageSize,
    records: records.map(normalizeMessage),
  }
}

export function getPortalMessagePage(queryInput = {}) {
  return portalQuery('GetPage', normalizeMessageQuery(queryInput))
}

export function getPortalMessage(id) {
  return portalQuery('Get', { id: requirePositive(id, '消息编号非法') })
}

export function readPortalMessage(id, options = {}) {
  return portalAction('Read', { id: requirePositive(id, '消息编号非法') }, {
    idempotencyKey: options.idempotencyKey ?? newIdempotencyKey(),
  })
}

export function readAllPortalMessages(category = null, options = {}) {
  const body = {}
  if (category) {
    body.category = requireEnum(category, PORTAL_MESSAGE_CATEGORIES, '消息分类非法')
  }
  return portalAction('ReadAll', body, {
    idempotencyKey: options.idempotencyKey ?? newIdempotencyKey(),
  })
}

export function getPortalMessageUnreadCount() {
  return portalQuery('GetUnreadCount', {})
}

export function deletePortalMessage(id, options = {}) {
  return portalAction('Delete', { id: requirePositive(id, '消息编号非法') }, {
    idempotencyKey: options.idempotencyKey ?? newIdempotencyKey(),
  })
}

export function getPortalMessageReceipts(queryInput = {}) {
  const page = normalizeMessagePage(queryInput)
  return portalAction('Receipts', {
    messageId: requirePositive(queryInput.messageId, '消息编号非法'),
    ...page,
  }, { idempotencyKey: null })
}
