import {
  normalizePage,
  oaAction,
  oaQuery,
  optionalInstant,
  optionalText,
  positiveInteger,
  requirePositive,
} from './shared'

export const TODO_PERMISSIONS = Object.freeze({
  list: 'oa:todo:list',
  create: 'oa:todo:create',
  complete: 'oa:todo:complete',
  cancel: 'oa:todo:cancel',
})

export const TODO_SOURCE_TYPES = Object.freeze([
  'SCHEDULE',
  'MEETING',
  'DOC',
  'KNOWLEDGE',
  'PORTAL_HANDOVER',
  'EXTERNAL',
  'APPROVAL',
])

export const TODO_STATUSES = Object.freeze(['PENDING', 'COMPLETED', 'CANCELED'])

export const TODO_SOURCE_LABELS = Object.freeze({
  SCHEDULE: '日程',
  MEETING: '会议',
  DOC: '文档',
  KNOWLEDGE: '知识库',
  PORTAL_HANDOVER: '交接待办',
  EXTERNAL: '外部',
  APPROVAL: '审批',
})

const BASE = '/oa/todo'

export function normalizeTodoQuery(input = {}) {
  const body = {}
  const status = optionalText(input.status)
  if (status !== undefined) {
    body.status = status
  }
  const sourceType = optionalText(input.sourceType)
  if (sourceType !== undefined) {
    body.sourceType = sourceType
  }
  const keyword = optionalText(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeExternalTodo(input = {}) {
  const userId = requirePositive(input.userId, '外部待办缺少 userId')
  const sourceType = optionalText(input.sourceType)
  if (sourceType === undefined) {
    throw new Error('外部待办缺少 sourceType')
  }
  const sourceId = optionalText(input.sourceId)
  if (sourceId === undefined) {
    throw new Error('外部待办缺少 sourceId')
  }
  const title = optionalText(input.title)
  if (title === undefined) {
    throw new Error('外部待办缺少 title')
  }
  const body = { userId, sourceType, sourceId, title }
  const content = optionalText(input.content)
  if (content !== undefined) {
    body.content = content
  }
  const link = optionalText(input.link)
  if (link !== undefined) {
    body.link = link
  }
  const bizType = optionalText(input.bizType)
  if (bizType !== undefined) {
    body.bizType = bizType
  }
  const bizId = positiveInteger(input.bizId)
  if (bizId !== undefined) {
    body.bizId = bizId
  }
  const priority = optionalText(input.priority)
  if (priority !== undefined) {
    body.priority = priority
  }
  const dueAt = optionalInstant(input.dueAt)
  if (dueAt !== undefined) {
    body.dueAt = dueAt
  }
  return body
}

export function normalizeSourceCmd(input = {}) {
  const sourceType = optionalText(input.sourceType)
  if (sourceType === undefined) {
    throw new Error('待办操作缺少 sourceType')
  }
  const sourceId = optionalText(input.sourceId)
  if (sourceId === undefined) {
    throw new Error('待办操作缺少 sourceId')
  }
  return { sourceType, sourceId }
}

export function getMyTodos(query = {}) {
  return oaQuery(BASE, 'GetMy', normalizeTodoQuery(query))
}

export function getTodoCounts() {
  return oaQuery(BASE, 'GetCounts', {})
}

export function createExternalTodo(cmd, options = {}) {
  return oaAction(BASE, 'CreateExternal', normalizeExternalTodo(cmd), options)
}

export function completeTodo(sourceType, sourceId, options = {}) {
  return oaAction(BASE, 'Complete', normalizeSourceCmd({ sourceType, sourceId }), options)
}

export function cancelTodo(sourceType, sourceId, options = {}) {
  return oaAction(BASE, 'Cancel', normalizeSourceCmd({ sourceType, sourceId }), options)
}
