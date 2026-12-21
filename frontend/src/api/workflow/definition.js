import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

/** 流程定义接口权限点（V16 种子）。 */
export const DEFINITION_PERMISSIONS = Object.freeze({
  list: 'workflow:definition:list',
  query: 'workflow:definition:query',
  save: 'workflow:definition:save',
  publish: 'workflow:definition:publish',
  state: 'workflow:definition:state',
  del: 'workflow:definition:del',
})

export const DEFINITION_STATUSES = Object.freeze(['DRAFT', 'PUBLISHED', 'SUSPENDED', 'ARCHIVED'])
export const DEFINITION_CATEGORIES = Object.freeze(['GENERIC', 'APPROVAL'])

const BASE = '/workflow/definition'

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

/** 查询条件整形：空条件省略，分页夹在 >=1 / 默认 10。 */
export function normalizeQuery(input = {}) {
  const body = {}
  const defKey = optional(input.defKey)
  if (defKey !== undefined) {
    body.defKey = defKey
  }
  if (DEFINITION_CATEGORIES.includes(input.category)) {
    body.category = input.category
  }
  if (DEFINITION_STATUSES.includes(input.status)) {
    body.status = input.status
  }
  const keyword = optional(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  body.pageNum = Math.max(1, Math.trunc(Number(input.pageNum) || 1))
  body.pageSize = Math.min(200, Math.max(1, Math.trunc(Number(input.pageSize) || 10)))
  return body
}

/** 保存命令整形：只下发契约字段，variableSchema 缺失时为 {}。 */
export function normalizeSaveCmd(input = {}) {
  const body = {
    defKey: typeof input.defKey === 'string' ? input.defKey.trim() : input.defKey,
    name: typeof input.name === 'string' ? input.name.trim() : input.name,
    category: DEFINITION_CATEGORIES.includes(input.category) ? input.category : 'GENERIC',
    bpmnXml: input.bpmnXml,
    variableSchema:
      input.variableSchema && typeof input.variableSchema === 'object' && !Array.isArray(input.variableSchema)
        ? input.variableSchema
        : {},
  }
  if (input.id !== undefined && input.id !== null) {
    body.id = input.id
  }
  const bizResourceCode = optional(input.bizResourceCode)
  if (bizResourceCode !== undefined) {
    body.bizResourceCode = bizResourceCode
  }
  const description = optional(input.description)
  if (description !== undefined) {
    body.description = description
  }
  return body
}

export function getPage(definitionQuery) {
  return query(`${BASE}/GetPage`, normalizeQuery(definitionQuery))
}

export function get(id) {
  return query(`${BASE}/Get`, { id })
}

export function save(cmd, options = {}) {
  return action(`${BASE}/Save`, normalizeSaveCmd(cmd), options)
}

export function copy(id, options = {}) {
  return action(`${BASE}/Copy`, { id }, options)
}

export function publish(id, options = {}) {
  return action(`${BASE}/Publish`, { id }, options)
}

export function changeState(id, stateAction, options = {}) {
  return action(`${BASE}/State`, { id, action: stateAction }, options)
}

export function del(id, options = {}) {
  return action(`${BASE}/Del`, { id }, options)
}

export function getVersions(defKey) {
  return query(`${BASE}/GetVersions`, { defKey })
}

export function diff(fromId, toId) {
  return query(`${BASE}/Diff`, { fromId, toId })
}

export const DEFINITION_ERROR_CODES = Object.freeze({
  NOT_FOUND: 23001,
  STATUS_INVALID: 23002,
  VALIDATION_FAILED: 23003,
  VERSION_CONFLICT: 23004,
  FORM_TEMPLATE_NOT_FOUND: 23014,
  FORM_TEMPLATE_STATUS_INVALID: 23017,
  CONDITION_INVALID: 23018,
  FLOWABLE_ERROR: 23020,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），请重新提交一次',
  [DATA_CONFLICT]: '流程定义已被他人修改（code=10003）：请刷新后用最新版本重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配流程定义权限点',
  [DEFINITION_ERROR_CODES.NOT_FOUND]: '流程定义不存在（code=23001）：可能已被删除，请刷新列表',
  [DEFINITION_ERROR_CODES.STATUS_INVALID]: '当前状态不允许该操作（code=23002）',
  [DEFINITION_ERROR_CODES.VALIDATION_FAILED]: 'BPMN 校验失败（code=23003）：请查看错误详情',
  [DEFINITION_ERROR_CODES.VERSION_CONFLICT]: '版本号冲突（code=23004）：请刷新后重试',
  [DEFINITION_ERROR_CODES.FORM_TEMPLATE_NOT_FOUND]: '节点引用的表单模板不存在（code=23014）',
  [DEFINITION_ERROR_CODES.FORM_TEMPLATE_STATUS_INVALID]: '节点引用的表单模板尚未发布（code=23017）',
  [DEFINITION_ERROR_CODES.CONDITION_INVALID]: '条件规则非法（code=23018）：请检查字段、运算符与值',
  [DEFINITION_ERROR_CODES.FLOWABLE_ERROR]: '流程引擎部署失败（code=23020）：请检查 BPMN 定义',
})

export function describeFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
