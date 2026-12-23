import { FORBIDDEN_CODE } from '@/api/codes'
import { query } from '@/api/request'

export const STATS_PERMISSIONS = Object.freeze({
  view: 'approval:stats:view',
})

export const STATS_ERROR_CODES = Object.freeze({
  INVALID: 24002,
  RANGE_TOO_LARGE: 24012,
  VIEW_DENIED: 24013,
})

const BASE = '/approval/stats'

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

function optionalInstant(value) {
  if (value instanceof Date) {
    return value.toISOString()
  }
  return optional(value)
}

export function normalizeStatsQuery(input = {}) {
  const body = {}
  const bizType = optional(input.bizType)
  if (bizType !== undefined) {
    body.bizType = bizType
  }
  const defKey = optional(input.defKey)
  if (defKey !== undefined) {
    body.defKey = defKey
  }
  const orgId = Number(input.orgId)
  if (Number.isFinite(orgId) && input.orgId !== '' && input.orgId !== null && input.orgId !== undefined) {
    body.orgId = Math.trunc(orgId)
  }
  const from = optionalInstant(input.from)
  if (from !== undefined) {
    body.from = from
  }
  const to = optionalInstant(input.to)
  if (to !== undefined) {
    body.to = to
  }
  return body
}

export function getStats(statsQuery) {
  return query(`${BASE}/Get`, normalizeStatsQuery(statsQuery))
}

const CODE_HINTS = Object.freeze({
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配审批统计权限点',
  [STATS_ERROR_CODES.INVALID]: '统计时间窗非法（code=24002）：开始时间不能晚于结束时间',
  [STATS_ERROR_CODES.RANGE_TOO_LARGE]: '统计时间窗过大（code=24012）：时间跨度不能超过 366 天',
  [STATS_ERROR_CODES.VIEW_DENIED]: '无权查看该组织统计（code=24013）：仅可见组织范围内数据',
})

export function describeStatsFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
