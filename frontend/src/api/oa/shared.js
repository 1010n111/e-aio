import { newIdempotencyKey } from '@/api/idempotency'
import { action, query, upload } from '@/api/request'

export function oaQuery(base, actionName, body = {}) {
  return query(`${base}/${actionName}`, body ?? {})
}

export function oaAction(base, actionName, body = {}, options = {}) {
  return action(`${base}/${actionName}`, body ?? {}, options)
}

export function oaUpload(base, actionName, formData, options = {}) {
  return upload(`${base}/${actionName}`, formData, {
    idempotencyKey: options.idempotencyKey ?? newIdempotencyKey(),
  })
}

export function optionalText(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

export function positiveInteger(value) {
  if (value === undefined || value === null || value === '') {
    return undefined
  }
  const numeric = Number(value)
  return Number.isFinite(numeric) && numeric > 0 ? Math.trunc(numeric) : undefined
}

export function requirePositive(value, label) {
  const id = positiveInteger(value)
  if (!id) {
    throw new Error(label)
  }
  return id
}

export function optionalInstant(value) {
  const text = optionalText(value)
  if (text === undefined) {
    return undefined
  }
  if (text instanceof Date) {
    return text.toISOString()
  }
  return text
}

export function normalizePage(input = {}, defaultSize = 10) {
  return {
    pageNum: Math.max(1, Math.trunc(Number(input.pageNum) || 1)),
    pageSize: Math.min(200, Math.max(1, Math.trunc(Number(input.pageSize) || defaultSize))),
  }
}

export function integerList(value) {
  if (!Array.isArray(value)) {
    return undefined
  }
  const ids = value.map(positiveInteger).filter((id) => id !== undefined)
  return ids.length > 0 ? ids : undefined
}

export function stringList(value) {
  if (!Array.isArray(value)) {
    return undefined
  }
  const items = value.map((item) => optionalText(item)).filter((item) => item !== undefined)
  return items.length > 0 ? items : []
}

export function requireEnum(value, allowed, label) {
  const text = optionalText(value)
  if (text === undefined) {
    throw new Error(label)
  }
  const normalized = text.toUpperCase()
  if (!allowed.includes(normalized)) {
    throw new Error(label)
  }
  return normalized
}
