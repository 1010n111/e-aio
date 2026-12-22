import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

export const FORM_PERMISSIONS = Object.freeze({
  list: 'workflow:form:list',
  query: 'workflow:form:query',
  save: 'workflow:form:save',
  publish: 'workflow:form:publish',
  archive: 'workflow:form:archive',
})

export const FORM_STATUSES = Object.freeze(['DRAFT', 'PUBLISHED', 'ARCHIVED'])

export const FORM_TYPES = Object.freeze(['object', 'string', 'number', 'integer', 'boolean', 'array', 'date'])

export const FORM_WIDGETS = Object.freeze([
  'text',
  'textarea',
  'number',
  'select',
  'radio',
  'checkbox',
  'date',
  'datetime',
  'switch',
])

const SCHEMA_KEYWORDS = Object.freeze([
  'type',
  'properties',
  'required',
  'enum',
  'minimum',
  'maximum',
  'minLength',
  'maxLength',
  'pattern',
  'format',
  'items',
  'default',
  'readOnly',
  'title',
  'description',
])

const BASE = '/workflow/form'

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

export function normalizeQuery(input = {}) {
  const body = {}
  const formKey = optional(input.formKey)
  if (formKey !== undefined) {
    body.formKey = formKey
  }
  if (FORM_STATUSES.includes(input.status)) {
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

export function normalizeSaveCmd(input = {}) {
  const body = {
    formKey: typeof input.formKey === 'string' ? input.formKey.trim() : input.formKey,
    name: typeof input.name === 'string' ? input.name.trim() : input.name,
    schemaJson:
      input.schemaJson && typeof input.schemaJson === 'object' && !Array.isArray(input.schemaJson)
        ? input.schemaJson
        : {},
  }
  if (input.id !== undefined && input.id !== null && input.id !== '') {
    body.id = input.id
  }
  if (input.uiSchemaJson && typeof input.uiSchemaJson === 'object' && !Array.isArray(input.uiSchemaJson)) {
    body.uiSchemaJson = input.uiSchemaJson
  }
  const description = optional(input.description)
  if (description !== undefined) {
    body.description = description
  }
  return body
}

export function parseJsonObject(text) {
  const source = typeof text === 'string' ? text.trim() : ''
  if (source === '') {
    return { ok: false, value: null, error: 'JSON 不能为空' }
  }
  try {
    const parsed = JSON.parse(source)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return { ok: false, value: null, error: '必须是 JSON 对象' }
    }
    return { ok: true, value: parsed, error: '' }
  } catch (e) {
    return { ok: false, value: null, error: `JSON 解析失败: ${e.message}` }
  }
}

function validateSchemaNode(node, path, errors) {
  if (!node || typeof node !== 'object' || Array.isArray(node)) {
    errors.push(`${path} 必须是对象`)
    return
  }
  Object.keys(node).forEach((key) => {
    if (!SCHEMA_KEYWORDS.includes(key)) {
      errors.push(`${path} 含不支持的关键字: ${key}`)
    }
  })
  if (!FORM_TYPES.includes(node.type)) {
    errors.push(`${path}.type 非法或缺失`)
    return
  }
  if (path === '$' && node.type !== 'object') {
    errors.push('$ 顶层必须 type=object')
  }
  if (node.properties !== undefined) {
    if (node.type !== 'object' || !node.properties || typeof node.properties !== 'object') {
      errors.push(`${path}.properties 必须为对象`)
    } else {
      Object.keys(node.properties).forEach((name) => {
        if (!name.trim()) {
          errors.push(`${path}.properties 字段名不能为空`)
          return
        }
        validateSchemaNode(node.properties[name], `${path}.properties.${name}`, errors)
      })
    }
  }
  if (node.required !== undefined) {
    if (!Array.isArray(node.required) || node.required.some((f) => typeof f !== 'string' || !f.trim())) {
      errors.push(`${path}.required 必须为非空字符串数组`)
    } else if (node.properties && typeof node.properties === 'object') {
      node.required.forEach((field) => {
        if (!(field in node.properties)) {
          errors.push(`${path}.required 引用了未声明字段: ${field}`)
        }
      })
    }
  }
  if (node.enum !== undefined && (!Array.isArray(node.enum) || node.enum.length === 0)) {
    errors.push(`${path}.enum 必须为非空数组`)
  }
  if (node.minimum !== undefined && typeof node.minimum !== 'number') {
    errors.push(`${path}.minimum 必须为数字`)
  }
  if (node.maximum !== undefined && typeof node.maximum !== 'number') {
    errors.push(`${path}.maximum 必须为数字`)
  }
  if (typeof node.minimum === 'number' && typeof node.maximum === 'number' && node.minimum > node.maximum) {
    errors.push(`${path} minimum 不能大于 maximum`)
  }
  if (node.minLength !== undefined && (!Number.isInteger(node.minLength) || node.minLength < 0)) {
    errors.push(`${path}.minLength 必须为非负整数`)
  }
  if (node.maxLength !== undefined && (!Number.isInteger(node.maxLength) || node.maxLength < 0)) {
    errors.push(`${path}.maxLength 必须为非负整数`)
  }
  if (typeof node.minLength === 'number' && typeof node.maxLength === 'number' && node.minLength > node.maxLength) {
    errors.push(`${path} minLength 不能大于 maxLength`)
  }
  if (node.pattern !== undefined) {
    if (typeof node.pattern !== 'string' || node.pattern.length > 200) {
      errors.push(`${path}.pattern 必须为不超过 200 字符的字符串`)
    } else {
      try {
        new RegExp(node.pattern)
      } catch (e) {
        errors.push(`${path}.pattern 正则非法: ${e.message}`)
      }
    }
  }
  if (node.format !== undefined && !['date', 'date-time'].includes(node.format)) {
    errors.push(`${path}.format 仅支持 date/date-time`)
  }
  if (node.items !== undefined) {
    if (node.type !== 'array') {
      errors.push(`${path}.items 仅允许用于 type=array`)
    } else {
      validateSchemaNode(node.items, `${path}.items`, errors)
    }
  }
  if (node.readOnly !== undefined && typeof node.readOnly !== 'boolean') {
    errors.push(`${path}.readOnly 必须为布尔值`)
  }
}

export function validateSchema(schema) {
  const errors = []
  if (!schema || typeof schema !== 'object' || Array.isArray(schema)) {
    return ['Schema 必须是 JSON 对象']
  }
  validateSchemaNode(schema, '$', errors)
  return errors
}

export function validateUiSchema(uiSchema) {
  const errors = []
  if (uiSchema === undefined || uiSchema === null) {
    return errors
  }
  if (typeof uiSchema !== 'object' || Array.isArray(uiSchema)) {
    return ['uiSchema 必须是 JSON 对象']
  }
  if (!Array.isArray(uiSchema.sections)) {
    return ['uiSchema.sections 必须为数组']
  }
  uiSchema.sections.forEach((section, index) => {
    if (!section || typeof section !== 'object' || !Array.isArray(section.fields)) {
      errors.push(`uiSchema.sections[${index}].fields 必须为数组`)
      return
    }
    section.fields.forEach((field, fieldIndex) => {
      const path = `uiSchema.sections[${index}].fields[${fieldIndex}]`
      if (!field || typeof field.field !== 'string' || !field.field.trim()) {
        errors.push(`${path}.field 必须为非空字符串`)
      }
      if (field.widget !== undefined && !FORM_WIDGETS.includes(field.widget)) {
        errors.push(`${path}.widget 不支持: ${field.widget}`)
      }
      if (field.span !== undefined && (!Number.isInteger(field.span) || field.span < 1 || field.span > 24)) {
        errors.push(`${path}.span 必须为 1-24 的整数`)
      }
    })
  })
  return errors
}

export function getPage(formQuery) {
  return query(`${BASE}/GetPage`, normalizeQuery(formQuery))
}

export function get(id) {
  return query(`${BASE}/Get`, { id })
}

export function save(cmd, options = {}) {
  return action(`${BASE}/Save`, normalizeSaveCmd(cmd), options)
}

export function publish(id, options = {}) {
  return action(`${BASE}/Publish`, { id }, options)
}

export function archive(id, options = {}) {
  return action(`${BASE}/Archive`, { id }, options)
}

export function validate(templateId, data) {
  return query(`${BASE}/Validate`, { templateId, data: data || {} })
}

export function getData(instanceId, nodeKey) {
  return query(`${BASE}/GetData`, { instanceId, nodeKey })
}

export const FORM_ERROR_CODES = Object.freeze({
  NOT_FOUND: 23014,
  SCHEMA_INVALID: 23015,
  DATA_INVALID: 23016,
  STATUS_INVALID: 23017,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），请重新提交一次',
  [DATA_CONFLICT]: '表单模板已被他人修改（code=10003）：请刷新后用最新版本重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配表单模板权限点',
  [FORM_ERROR_CODES.NOT_FOUND]: '表单模板不存在（code=23014）：可能已被删除，请刷新列表',
  [FORM_ERROR_CODES.SCHEMA_INVALID]: '表单 Schema 非法（code=23015）：请检查白名单关键字与字段类型',
  [FORM_ERROR_CODES.DATA_INVALID]: '表单数据校验失败（code=23016）：请按字段错误修正',
  [FORM_ERROR_CODES.STATUS_INVALID]: '当前模板状态不允许该操作（code=23017）：已发布版本不可修改',
})

export function describeFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}
