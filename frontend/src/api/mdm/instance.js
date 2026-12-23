import { action, query } from '@/api/request'

import {
  MDM_CHANGE_STATUSES,
  MDM_INSTANCE_STATUSES,
  MDM_VISIBILITIES,
} from '@/api/mdm/config'

const BASE = '/mdm'

function trimOrUndefined(value) {
  if (typeof value !== 'string') {
    return value === null || value === undefined ? undefined : value
  }
  const text = value.trim()
  return text === '' ? undefined : text
}

function intOr(value, fallback) {
  const num = Number(value)
  return Number.isFinite(num) ? Math.trunc(num) : fallback
}

export function normalizeInstanceQuery(input = {}) {
  const body = {}
  const typeCode = trimOrUndefined(input.typeCode)
  if (typeCode !== undefined) {
    body.typeCode = typeCode
  }
  const code = trimOrUndefined(input.code)
  if (code !== undefined) {
    body.code = code
  }
  const keyword = trimOrUndefined(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  if (input.categoryId !== undefined && input.categoryId !== null && input.categoryId !== '') {
    const categoryId = Number(input.categoryId)
    if (Number.isFinite(categoryId)) {
      body.categoryId = categoryId
    }
  }
  if (MDM_INSTANCE_STATUSES.includes(input.status)) {
    body.status = input.status
  }
  if (input.attrFilters && typeof input.attrFilters === 'object' && !Array.isArray(input.attrFilters)) {
    const filters = {}
    for (const [key, value] of Object.entries(input.attrFilters)) {
      const attrCode = trimOrUndefined(key)
      const attrValue = trimOrUndefined(value)
      if (attrCode !== undefined && attrValue !== undefined) {
        filters[attrCode] = attrValue
      }
    }
    if (Object.keys(filters).length > 0) {
      body.attrFilters = filters
    }
  }
  const sortBy = trimOrUndefined(input.sortBy)
  if (sortBy !== undefined) {
    body.sortBy = sortBy
  }
  const sortOrder = trimOrUndefined(input.sortOrder)
  if (sortOrder !== undefined) {
    body.sortOrder = sortOrder.toUpperCase()
  }
  return {
    ...body,
    pageNum: Math.max(1, intOr(input.pageNum, 1)),
    pageSize: Math.min(200, Math.max(1, intOr(input.pageSize, 10))),
  }
}

function normalizeAttributes(attributes) {
  if (!attributes || typeof attributes !== 'object' || Array.isArray(attributes)) {
    return {}
  }
  return { ...attributes }
}

export function normalizeInstanceCreate(input = {}) {
  const body = {
    typeCode: trimOrUndefined(input.typeCode) ?? '',
    name: trimOrUndefined(input.name) ?? '',
    visibility: MDM_VISIBILITIES.includes(input.visibility) ? input.visibility : 'ORG',
    attributes: normalizeAttributes(input.attributes),
  }
  const code = trimOrUndefined(input.code)
  if (code !== undefined) {
    body.code = code
  }
  if (input.categoryId !== undefined && input.categoryId !== null && input.categoryId !== '') {
    const categoryId = Number(input.categoryId)
    if (Number.isFinite(categoryId)) {
      body.categoryId = categoryId
    }
  }
  const reason = trimOrUndefined(input.reason)
  if (reason !== undefined) {
    body.reason = reason
  }
  return body
}

export function normalizeInstanceUpdate(input = {}) {
  const body = {
    instanceId: input.instanceId,
    version: intOr(input.version, 0),
    name: trimOrUndefined(input.name) ?? '',
    attributes: normalizeAttributes(input.attributes),
  }
  if (input.categoryId !== undefined && input.categoryId !== null && input.categoryId !== '') {
    const categoryId = Number(input.categoryId)
    if (Number.isFinite(categoryId)) {
      body.categoryId = categoryId
    }
  }
  const reason = trimOrUndefined(input.reason)
  if (reason !== undefined) {
    body.reason = reason
  }
  return body
}

export function instancePage(params) {
  return query(`${BASE}/instance/GetPage`, normalizeInstanceQuery(params))
}

export function getInstance(id) {
  return query(`${BASE}/instance/Get`, { id })
}

export function addInstance(cmd, options = {}) {
  return action(`${BASE}/instance/Add`, normalizeInstanceCreate(cmd), options)
}

export function updateInstance(cmd, options = {}) {
  return action(`${BASE}/instance/Up`, normalizeInstanceUpdate(cmd), options)
}

export function instanceHistory(id) {
  return query(`${BASE}/instance/History`, { id })
}

function lifecycleBody(instanceId, field, value) {
  const body = { instanceId }
  const text = trimOrUndefined(value)
  if (text !== undefined) {
    body[field] = text
  }
  return body
}

export function submitInstance(instanceId, comment, options = {}) {
  return action(`${BASE}/instance/Submit`, lifecycleBody(instanceId, 'comment', comment), options)
}

export function disableInstance(instanceId, reason, options = {}) {
  return action(`${BASE}/instance/Disable`, lifecycleBody(instanceId, 'reason', reason), options)
}

export function enableInstance(instanceId, options = {}) {
  return action(`${BASE}/instance/Enable`, { instanceId }, options)
}

export function archiveInstance(instanceId, reason, options = {}) {
  return action(`${BASE}/instance/Archive`, lifecycleBody(instanceId, 'reason', reason), options)
}

export function deleteInstance(instanceId, options = {}) {
  return action(`${BASE}/instance/Del`, { instanceId }, options)
}

export function detectDuplicates(cmd = {}, options = {}) {
  const body = {
    typeCode: trimOrUndefined(cmd.typeCode) ?? '',
    fuzzy: Boolean(cmd.fuzzy),
  }
  if (cmd.instanceId !== undefined && cmd.instanceId !== null && cmd.instanceId !== '') {
    const instanceId = Number(cmd.instanceId)
    if (Number.isFinite(instanceId)) {
      body.instanceId = Math.trunc(instanceId)
    }
  }
  const code = trimOrUndefined(cmd.code)
  if (code !== undefined) {
    body.code = code
  }
  const name = trimOrUndefined(cmd.name)
  if (name !== undefined) {
    body.name = name
  }
  if (cmd.attributes && typeof cmd.attributes === 'object' && Object.keys(cmd.attributes).length > 0) {
    body.attributes = { ...cmd.attributes }
  }
  return action(`${BASE}/instance/DetectDuplicates`, body, options)
}

export function mergeInstances(cmd = {}, options = {}) {
  const mergedIds = (Array.isArray(cmd.mergedIds) ? cmd.mergedIds : [])
    .map((id) => Number(id))
    .filter((id) => Number.isFinite(id))
  return action(
    `${BASE}/instance/Merge`,
    {
      survivorId: cmd.survivorId,
      mergedIds,
      copyAttributes: Boolean(cmd.copyAttributes),
      reason: trimOrUndefined(cmd.reason) ?? '',
    },
    options,
  )
}

export function normalizeChangeQuery(input = {}) {
  const body = {}
  const typeCode = trimOrUndefined(input.typeCode)
  if (typeCode !== undefined) {
    body.typeCode = typeCode
  }
  if (input.instanceId !== undefined && input.instanceId !== null && input.instanceId !== '') {
    const instanceId = Number(input.instanceId)
    if (Number.isFinite(instanceId)) {
      body.instanceId = Math.trunc(instanceId)
    }
  }
  if (MDM_CHANGE_STATUSES.includes(input.status)) {
    body.status = input.status
  }
  return {
    ...body,
    pageNum: Math.max(1, intOr(input.pageNum, 1)),
    pageSize: Math.min(200, Math.max(1, intOr(input.pageSize, 10))),
  }
}

export function normalizeChangeWithdraw(input = {}) {
  const body = { id: input.id }
  const reason = trimOrUndefined(input.reason)
  if (reason !== undefined) {
    body.reason = reason
  }
  return body
}

export function changePage(params) {
  return query(`${BASE}/change/GetPage`, normalizeChangeQuery(params))
}

export function getChange(id) {
  return query(`${BASE}/change/Get`, { id })
}

export function withdrawChange(cmd, options = {}) {
  return action(`${BASE}/change/Withdraw`, normalizeChangeWithdraw(cmd), options)
}

export default {
  instancePage,
  getInstance,
  addInstance,
  updateInstance,
  instanceHistory,
  submitInstance,
  disableInstance,
  enableInstance,
  archiveInstance,
  deleteInstance,
  detectDuplicates,
  mergeInstances,
  changePage,
  getChange,
  withdrawChange,
}
