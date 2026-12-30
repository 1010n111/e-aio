import {
  integerList,
  oaAction,
  oaQuery,
  positiveInteger,
  requirePositive,
} from './shared'

export const MESSAGE_PERMISSIONS = Object.freeze({
  list: 'oa:message:list',
  send: 'oa:message:send',
  group: 'oa:message:group',
})

export const CONVERSATION_TYPES = Object.freeze(['SINGLE', 'GROUP'])
export const MESSAGE_PAGE_LIMIT = 50

const BASE = '/oa/message'

export function newClientMsgId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  const random = Math.random().toString(36).slice(2, 10)
  const random2 = Math.random().toString(36).slice(2, 10)
  return `m-${Date.now()}-${random}-${random2}`
}

export function normalizeCreateGroupCmd(input = {}) {
  const name = typeof input.name === 'string' ? input.name.trim() : ''
  if (name === '') {
    throw new Error('群名称不能为空')
  }
  const memberIds = integerList(input.memberIds)
  if (!memberIds || memberIds.length === 0) {
    throw new Error('请至少选择一名群成员')
  }
  return { name, memberIds }
}

export function normalizeSendCmd(input = {}) {
  const conversationId = requirePositive(input.conversationId, '发送消息缺少 conversationId')
  const content = typeof input.content === 'string' ? input.content.trim() : ''
  if (content === '') {
    throw new Error('消息内容不能为空')
  }
  const clientMsgId = typeof input.clientMsgId === 'string' && input.clientMsgId.trim() !== ''
    ? input.clientMsgId.trim()
    : newClientMsgId()
  return { conversationId, content, clientMsgId }
}

export function normalizeMessagesQuery(input = {}) {
  const conversationId = requirePositive(input.conversationId, '消息查询缺少 conversationId')
  const body = { conversationId }
  const beforeId = positiveInteger(input.beforeId)
  if (beforeId !== undefined) {
    body.beforeId = beforeId
  }
  const limit = positiveInteger(input.limit)
  if (limit !== undefined) {
    body.limit = Math.min(MESSAGE_PAGE_LIMIT, limit)
  }
  return body
}

export function getConversations() {
  return oaQuery(BASE, 'GetConversations', {})
}

export function getOrCreateSingle(targetUserId) {
  const userId = requirePositive(targetUserId, '单聊缺少 targetUserId')
  return oaQuery(BASE, 'GetOrCreateSingle', { targetUserId: userId })
}

export function createGroup(cmd, options = {}) {
  return oaAction(BASE, 'CreateGroup', normalizeCreateGroupCmd(cmd), options)
}

export function sendMessage(cmd, options = {}) {
  return oaAction(BASE, 'Send', normalizeSendCmd(cmd), options)
}

export function getMessages(query = {}) {
  return oaQuery(BASE, 'GetMessages', normalizeMessagesQuery(query))
}

export function markRead(conversationId, options = {}) {
  const id = requirePositive(conversationId, '已读上报缺少 conversationId')
  return oaAction(BASE, 'MarkRead', { conversationId: id }, options)
}
