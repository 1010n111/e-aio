import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

export const RULE_PERMISSIONS = Object.freeze({
  list: 'approval:rule:list',
  save: 'approval:rule:save',
  del: 'approval:rule:del',
})

const BASE = '/approval/rule'

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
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

export function normalizeQuery(input = {}) {
  const body = {}
  const bizType = optional(input.bizType)
  if (bizType !== undefined) {
    body.bizType = bizType
  }
  const keyword = optional(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  if (typeof input.enabled === 'boolean') {
    body.enabled = input.enabled
  }
  const orgId = Number(input.orgId)
  if (Number.isFinite(orgId) && input.orgId !== '' && input.orgId !== null) {
    body.orgId = Math.trunc(orgId)
  }
  body.pageNum = Math.max(1, Math.trunc(Number(input.pageNum) || 1))
  body.pageSize = Math.min(200, Math.max(1, Math.trunc(Number(input.pageSize) || 10)))
  return body
}

export function normalizeSaveCmd(input = {}) {
  const body = {
    ruleCode: typeof input.ruleCode === 'string' ? input.ruleCode.trim() : input.ruleCode,
    name: typeof input.name === 'string' ? input.name.trim() : input.name,
    bizType: typeof input.bizType === 'string' ? input.bizType.trim() : input.bizType,
    orgId: Number(input.orgId),
    priority: Number.isFinite(Number(input.priority)) ? Math.trunc(Number(input.priority)) : 100,
    conditionJson:
      input.conditionJson && typeof input.conditionJson === 'object' && !Array.isArray(input.conditionJson)
        ? input.conditionJson
        : {},
    targetDefKey: typeof input.targetDefKey === 'string' ? input.targetDefKey.trim() : input.targetDefKey,
    enabled: input.enabled === undefined ? true : Boolean(input.enabled),
  }
  if (input.id !== undefined && input.id !== null) {
    body.id = input.id
  }
  const description = optional(input.description)
  if (description !== undefined) {
    body.description = description
  }
  const effectiveFrom = optionalInstant(input.effectiveFrom)
  if (effectiveFrom !== undefined) {
    body.effectiveFrom = effectiveFrom
  }
  const effectiveTo = optionalInstant(input.effectiveTo)
  if (effectiveTo !== undefined) {
    body.effectiveTo = effectiveTo
  }
  return body
}

export function getPage(ruleQuery) {
  return query(`${BASE}/GetPage`, normalizeQuery(ruleQuery))
}

export function save(cmd, options = {}) {
  return action(`${BASE}/Save`, normalizeSaveCmd(cmd), options)
}

export function del(ruleId, options = {}) {
  return action(`${BASE}/Del`, { ruleId }, options)
}

export const RULE_ERROR_CODES = Object.freeze({
  NOT_FOUND: 24001,
  INVALID: 24002,
  CODE_DUPLICATED: 24003,
  TARGET_DEFINITION_INVALID: 24005,
  ORG_INVALID: 24015,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），请重新提交一次',
  [DATA_CONFLICT]: '审批规则已被他人修改（code=10003）：请刷新后用最新版本重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配审批规则权限点',
  [RULE_ERROR_CODES.NOT_FOUND]: '审批规则不存在（code=24001）：可能已被删除，请刷新列表',
  [RULE_ERROR_CODES.INVALID]: '审批规则非法（code=24002）：请检查条件、优先级与生效时间',
  [RULE_ERROR_CODES.CODE_DUPLICATED]: '规则编码重复（code=24003）：请更换 ruleCode',
  [RULE_ERROR_CODES.TARGET_DEFINITION_INVALID]: '目标流程定义非法（code=24005）：必须是已发布的 APPROVAL 流程',
  [RULE_ERROR_CODES.ORG_INVALID]: '规则组织不可见或不存在（code=24015）',
})

export function describeFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
