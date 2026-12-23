import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

export const MAINTAIN_SCOPES = Object.freeze(['GLOBAL', 'ORG', 'ORG_AND_SUB'])
export const MDM_VISIBILITIES = Object.freeze(['GLOBAL', 'ORG'])
export const MDM_INSTANCE_STATUSES = Object.freeze(['DRAFT', 'PENDING', 'ACTIVE', 'DISABLED', 'ARCHIVED', 'MERGED'])
export const MDM_CHANGE_STATUSES = Object.freeze(['PENDING', 'APPLIED', 'REJECTED', 'WITHDRAWN', 'FAILED'])
export const MDM_CHANGE_TYPES = Object.freeze(['CREATE', 'UPDATE', 'MERGE'])
export const MDM_OPERATIONS = Object.freeze(['CREATE', 'UPDATE', 'DISABLE', 'ENABLE', 'ARCHIVE', 'MERGE'])
export const MDM_ATTR_DATA_TYPES = Object.freeze([
  'STRING',
  'TEXT',
  'NUMBER',
  'DECIMAL',
  'DATE',
  'DATETIME',
  'BOOL',
  'ENUM',
  'REF',
  'JSON',
])
export const MDM_STATUSES = Object.freeze(['ENABLED', 'DISABLED'])
export const MDM_CODE_RULE_STATUSES = Object.freeze(['ENABLED', 'DISABLED'])
export const MDM_CODE_DATE_FORMATS = Object.freeze(['YYYY', 'YYYYMM', 'YYYYMMDD', 'NONE'])

export const MAINTAIN_SCOPE_LABELS = Object.freeze({
  GLOBAL: '全局',
  ORG: '组织',
  ORG_AND_SUB: '组织及下级',
})

export const MDM_ATTR_DATA_TYPE_LABELS = Object.freeze({
  STRING: '字符串',
  TEXT: '长文本',
  NUMBER: '整数',
  DECIMAL: '小数',
  DATE: '日期',
  DATETIME: '日期时间',
  BOOL: '布尔',
  ENUM: '枚举',
  REF: '引用',
  JSON: 'JSON',
})

export const MDM_STATUS_LABELS = Object.freeze({
  ENABLED: '启用',
  DISABLED: '停用',
})

export const MDM_ERROR_CODES = Object.freeze({
  TYPE_NOT_FOUND: 25001,
  TYPE_CODE_DUPLICATE: 25002,
  ATTRIBUTE_NOT_FOUND: 25005,
  ATTRIBUTE_CODE_DUPLICATE: 25006,
  ATTRIBUTE_IN_USE: 25007,
  CATEGORY_NOT_FOUND: 25009,
  CATEGORY_CODE_DUPLICATE: 25010,
  CATEGORY_HAS_CHILDREN: 25011,
  CODE_RULE_NOT_FOUND: 25021,
  CODE_RULE_INVALID: 25022,
  CODE_DUPLICATE: 25023,
  CODE_GENERATE_FAILED: 25024,
  CODE_MANUAL_NOT_ALLOWED: 25025,
  INSTANCE_NOT_FOUND: 25031,
  INSTANCE_STATUS_INVALID: 25032,
  VERSION_CONFLICT: 25041,
  ORG_FORBIDDEN: 25071,
  ORG_REQUIRED: 25072,
  VISIBILITY_FORBIDDEN: 25073,
  CHANGE_NOT_FOUND: 25051,
  CHANGE_STATUS_INVALID: 25052,
  CHANGE_APPROVAL_MISSING: 25053,
  CHANGE_APPLY_FAILED: 25054,
  CHANGE_NOT_WITHDRAWABLE: 25055,
  MERGE_SELF: 25061,
  MERGE_STATUS_INVALID: 25062,
  MERGE_ALREADY_MERGED: 25063,
  MERGE_SURVIVOR_NOT_ACTIVE: 25064,
  DEDUP_QUERY_INVALID: 25065,
  APPROVAL_UNAVAILABLE: 25091,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001）：请重新提交',
  [DATA_CONFLICT]: '数据已被他人修改（code=10003）：请刷新后重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配对应权限点',
  [MDM_ERROR_CODES.INSTANCE_NOT_FOUND]: '实例不存在或当前组织不可见（code=25031）：请切换组织或刷新列表',
  [MDM_ERROR_CODES.INSTANCE_STATUS_INVALID]: '当前实例状态不允许该操作（code=25032）：请刷新后重试',
  [MDM_ERROR_CODES.ORG_FORBIDDEN]: '当前组织无权维护该主数据（code=25071）：请切换组织或联系管理员',
  [MDM_ERROR_CODES.ORG_REQUIRED]: '缺少组织上下文（code=25072）：请先选择组织',
  [MDM_ERROR_CODES.VISIBILITY_FORBIDDEN]: '当前组织不允许设置该可见性（code=25073）：请联系管理员',
  [MDM_ERROR_CODES.CHANGE_NOT_FOUND]: '变更申请不存在（code=25051）',
  [MDM_ERROR_CODES.CHANGE_STATUS_INVALID]: '当前变更状态不允许该操作（code=25052）',
  [MDM_ERROR_CODES.CHANGE_APPROVAL_MISSING]: '该变更申请未关联审批实例（code=25053）',
  [MDM_ERROR_CODES.CHANGE_APPLY_FAILED]: '变更应用失败，数据可能已被修改（code=25054）',
  [MDM_ERROR_CODES.CHANGE_NOT_WITHDRAWABLE]: '仅申请人可撤回收到的待审批申请（code=25055）',
  [MDM_ERROR_CODES.MERGE_SELF]: '不能将实例合并到自身（code=25061）',
  [MDM_ERROR_CODES.MERGE_STATUS_INVALID]: '合并对象状态不允许（code=25062）：仅生效或停用实例可被合并',
  [MDM_ERROR_CODES.MERGE_ALREADY_MERGED]: '实例已被合并（code=25063）：请使用保留实例',
  [MDM_ERROR_CODES.MERGE_SURVIVOR_NOT_ACTIVE]: '仅生效状态实例可发起合并（code=25064）',
  [MDM_ERROR_CODES.DEDUP_QUERY_INVALID]: '查重参数非法（code=25065）',
  [MDM_ERROR_CODES.APPROVAL_UNAVAILABLE]: '审批服务暂不可用，请稍后重试（code=25091）',
})

const BASE = '/mdm'

function trimOrUndefined(value) {
  if (typeof value !== 'string') {
    return value === null || value === undefined ? undefined : value
  }
  const text = value.trim()
  return text === '' ? undefined : text
}

function bool(value) {
  return value === true || value === 'true' || value === 1 || value === '1'
}

function intOr(value, fallback) {
  const num = Number(value)
  return Number.isFinite(num) ? Math.trunc(num) : fallback
}

function pageOf(input = {}) {
  return {
    pageNum: Math.max(1, intOr(input.pageNum, 1)),
    pageSize: Math.min(200, Math.max(1, intOr(input.pageSize, 10))),
  }
}

export function normalizeTypeQuery(input = {}) {
  const body = {}
  const keyword = trimOrUndefined(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  if (MDM_STATUSES.includes(input.status)) {
    body.status = input.status
  }
  return { ...body, ...pageOf(input) }
}

export function normalizeTypeSave(input = {}) {
  const body = {
    code: typeof input.code === 'string' ? input.code.trim() : input.code,
    name: trimOrUndefined(input.name) ?? '',
    maintainScope: MAINTAIN_SCOPES.includes(input.maintainScope) ? input.maintainScope : 'GLOBAL',
    approvalRequired: bool(input.approvalRequired),
    dedupEnabled: bool(input.dedupEnabled),
    dedupKeys: Array.isArray(input.dedupKeys)
      ? [...new Set(input.dedupKeys.map((v) => trimOrUndefined(v)).filter((v) => typeof v === 'string'))]
      : [],
    codeRuleEnabled: bool(input.codeRuleEnabled),
  }
  if (input.id !== undefined && input.id !== null) {
    body.id = input.id
  }
  const description = trimOrUndefined(input.description)
  if (description !== undefined) {
    body.description = description
  }
  return body
}

export function normalizeAttributeQuery(input = {}) {
  const body = { ...pageOf(input) }
  const typeCode = trimOrUndefined(input.typeCode)
  if (typeCode !== undefined) {
    body.typeCode = typeCode
  }
  return body
}

export function normalizeAttributeSave(input = {}) {
  const body = {
    typeCode: trimOrUndefined(input.typeCode) ?? '',
    attrCode: typeof input.attrCode === 'string' ? input.attrCode.trim() : input.attrCode,
    name: trimOrUndefined(input.name) ?? '',
    dataType: MDM_ATTR_DATA_TYPES.includes(input.dataType) ? input.dataType : 'STRING',
    required: bool(input.required),
    uniqueFlag: bool(input.uniqueFlag),
    editable: input.editable === undefined ? true : bool(input.editable),
    validation:
      input.validation && typeof input.validation === 'object' && !Array.isArray(input.validation)
        ? input.validation
        : {},
    sensitive: bool(input.sensitive),
    indexed: bool(input.indexed),
    sortOrder: intOr(input.sortOrder, 0),
  }
  if (input.id !== undefined && input.id !== null) {
    body.id = input.id
  }
  const defaultValue = trimOrUndefined(input.defaultValue)
  if (defaultValue !== undefined) {
    body.defaultValue = defaultValue
  }
  const unit = trimOrUndefined(input.unit)
  if (unit !== undefined) {
    body.unit = unit
  }
  return body
}

export function normalizeCategorySave(input = {}) {
  const body = {
    typeCode: trimOrUndefined(input.typeCode) ?? '',
    code: typeof input.code === 'string' ? input.code.trim() : input.code,
    name: trimOrUndefined(input.name) ?? '',
    sortOrder: intOr(input.sortOrder, 0),
  }
  if (input.id !== undefined && input.id !== null) {
    body.id = input.id
  }
  if (input.parentId !== undefined && input.parentId !== null && input.parentId !== '') {
    const parentId = Number(input.parentId)
    if (Number.isFinite(parentId)) {
      body.parentId = parentId
    }
  }
  return body
}

export function normalizeCodeRuleSave(input = {}) {
  const body = {
    typeCode: trimOrUndefined(input.typeCode) ?? '',
    pattern: typeof input.pattern === 'string' ? input.pattern.trim() : input.pattern,
    prefix: trimOrUndefined(input.prefix),
    dateFormat: trimOrUndefined(input.dateFormat),
    seqLength: intOr(input.seqLength, 4),
    seqStart: intOr(input.seqStart, 1),
    seqStep: intOr(input.seqStep, 1),
    allowManual: bool(input.allowManual),
  }
  if (input.id !== undefined && input.id !== null) {
    body.id = input.id
  }
  return body
}

export function typePage(params) {
  return query(`${BASE}/type/GetPage`, normalizeTypeQuery(params))
}

export function getType(code) {
  return query(`${BASE}/type/Get`, { code })
}

export function addType(cmd, options = {}) {
  return action(`${BASE}/type/Add`, normalizeTypeSave(cmd), options)
}

export function updateType(cmd, options = {}) {
  return action(`${BASE}/type/Up`, normalizeTypeSave(cmd), options)
}

export function disableType(code, options = {}) {
  return action(`${BASE}/type/Disable`, { code }, options)
}

export function enableType(code, options = {}) {
  return action(`${BASE}/type/Enable`, { code }, options)
}

export function deleteType(code, options = {}) {
  return action(`${BASE}/type/Del`, { code }, options)
}

export function attributePage(params) {
  return query(`${BASE}/attribute/GetPage`, normalizeAttributeQuery(params))
}

export function addAttribute(cmd, options = {}) {
  return action(`${BASE}/attribute/Add`, normalizeAttributeSave(cmd), options)
}

export function updateAttribute(cmd, options = {}) {
  return action(`${BASE}/attribute/Up`, normalizeAttributeSave(cmd), options)
}

export function deleteAttribute(typeCode, attrCode, options = {}) {
  return action(`${BASE}/attribute/Del`, { typeCode, attrCode }, options)
}

export function categoryTree(typeCode) {
  return query(`${BASE}/category/Tree`, { typeCode })
}

export function addCategory(cmd, options = {}) {
  return action(`${BASE}/category/Add`, normalizeCategorySave(cmd), options)
}

export function updateCategory(cmd, options = {}) {
  return action(`${BASE}/category/Up`, normalizeCategorySave(cmd), options)
}

export function deleteCategory(id, options = {}) {
  return action(`${BASE}/category/Del`, { id }, options)
}

export function getCodeRule(typeCode) {
  return query(`${BASE}/codeRule/Get`, { typeCode })
}

export function saveCodeRule(cmd, options = {}) {
  return action(`${BASE}/codeRule/Save`, normalizeCodeRuleSave(cmd), options)
}

export function metaEnums() {
  return query(`${BASE}/meta/Enums`, {})
}

export function qualityReport(typeCode) {
  return query(`${BASE}/quality/Report`, { typeCode: String(typeCode ?? '').trim() })
}

export function describeMdmFailure(error) {
  if (CODE_HINTS[error?.code]) {
    return CODE_HINTS[error.code]
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}

export default {
  typePage,
  getType,
  addType,
  updateType,
  disableType,
  enableType,
  deleteType,
  attributePage,
  addAttribute,
  updateAttribute,
  deleteAttribute,
  categoryTree,
  addCategory,
  updateCategory,
  deleteCategory,
  getCodeRule,
  saveCodeRule,
  metaEnums,
  qualityReport,
}
