export const BPMN_NS = 'http://www.omg.org/spec/BPMN/20100524/MODEL'
export const EAIO_NS = 'http://eaio.io/schema/workflow'

export const CONDITION_OPS = Object.freeze([
  'EQ',
  'NE',
  'GT',
  'GE',
  'LT',
  'LE',
  'IN',
  'NOT_IN',
  'CONTAINS',
  'IS_NULL',
  'NOT_NULL',
  'BETWEEN',
])

export const OP_LABELS = Object.freeze({
  EQ: '等于',
  NE: '不等于',
  GT: '大于',
  GE: '大于等于',
  LT: '小于',
  LE: '小于等于',
  IN: '包含于',
  NOT_IN: '不包含于',
  CONTAINS: '包含',
  IS_NULL: '为空',
  NOT_NULL: '不为空',
  BETWEEN: '介于',
})

export const GROUP_KINDS = Object.freeze(['all', 'any', 'not'])
export const GROUP_LABELS = Object.freeze({ all: '全部满足(AND)', any: '任一满足(OR)', not: '取反(NOT)' })

export const ASSIGNEE_TYPES = Object.freeze(['INITIATOR', 'ORG_MANAGER', 'USER', 'ROLE', 'POSITION_LEVEL'])
export const ASSIGNEE_TYPE_LABELS = Object.freeze({
  INITIATOR: '发起人',
  ORG_MANAGER: '组织负责人',
  USER: '指定用户',
  ROLE: '角色',
  POSITION_LEVEL: '岗位级别',
})
export const ORG_SCOPES = Object.freeze(['ORG', 'ORG_SUBTREE', 'GROUP'])
export const ORG_SCOPE_LABELS = Object.freeze({ ORG: '本组织', ORG_SUBTREE: '本组织及下级', GROUP: '集团' })
export const GATEWAY_TYPES = Object.freeze(['exclusiveGateway', 'parallelGateway'])
export const GATEWAY_TYPE_LABELS = Object.freeze({ exclusiveGateway: '排他网关', parallelGateway: '并行网关' })

export function parseSchemaFields(schema) {
  let parsed = schema
  if (typeof schema === 'string') {
    try {
      parsed = JSON.parse(schema || '{}')
    } catch {
      return []
    }
  }
  const properties = parsed?.properties
  if (!properties || typeof properties !== 'object' || Array.isArray(properties)) {
    return []
  }
  return Object.entries(properties).map(([name, definition]) => ({
    name,
    type: definition?.type ?? 'string',
  }))
}

export function createLeaf(fields) {
  return { field: fields?.[0]?.name ?? '', op: 'EQ', value: '' }
}

export function createGroup(kind, fields) {
  if (kind === 'not') {
    return { not: createLeaf(fields) }
  }
  return { [kind]: [createLeaf(fields)] }
}

export function groupKind(node) {
  if (!node || typeof node !== 'object' || Array.isArray(node)) {
    return null
  }
  const kinds = GROUP_KINDS.filter((kind) => Object.prototype.hasOwnProperty.call(node, kind))
  return kinds.length === 1 ? kinds[0] : null
}

function isPlainObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

function isEmptyValue(value) {
  return value === undefined || value === null || value === ''
}

export function validateConditionNode(node, fields = [], depth = 1) {
  if (!isPlainObject(node)) {
    return '条件节点必须是 JSON 对象'
  }
  const present = GROUP_KINDS.filter((kind) => Object.prototype.hasOwnProperty.call(node, kind))
  if (present.length > 1) {
    return '条件组不能同时包含 all、any、not'
  }
  if (present.length === 1) {
    if (depth > 3) {
      return '条件嵌套深度超过 3 层'
    }
    const kind = present[0]
    if (kind === 'not') {
      if (!isPlainObject(node.not)) {
        return 'not 条件节点必须是对象'
      }
      return validateConditionNode(node.not, fields, depth + 1)
    }
    if (!Array.isArray(node[kind]) || node[kind].length === 0) {
      return `${kind} 条件组至少包含一个条件`
    }
    for (const child of node[kind]) {
      const error = validateConditionNode(child, fields, depth + 1)
      if (error) {
        return error
      }
    }
    return null
  }
  if (typeof node.field !== 'string' || node.field.trim() === '') {
    return '条件字段必填'
  }
  if (fields.length > 0 && !fields.some((item) => item.name === node.field)) {
    return `字段 ${node.field} 未在变量 schema 中定义`
  }
  if (!CONDITION_OPS.includes(node.op)) {
    return `不支持的运算符: ${node.op}`
  }
  if (node.op === 'IS_NULL' || node.op === 'NOT_NULL') {
    return null
  }
  if (node.op === 'IN' || node.op === 'NOT_IN') {
    if (!Array.isArray(node.value) || node.value.length === 0 || node.value.some(isEmptyValue)) {
      return 'IN/NOT_IN 的 value 必须是非空数组'
    }
    return null
  }
  if (node.op === 'BETWEEN') {
    if (!Array.isArray(node.value) || node.value.length !== 2 || node.value.some(isEmptyValue)) {
      return 'BETWEEN 的 value 必须是两个元素组成的数组'
    }
    return null
  }
  if (isEmptyValue(node.value)) {
    return `运算符 ${node.op} 的 value 必填`
  }
  return null
}

export function validateConditionJson(jsonText, fields = []) {
  if (typeof jsonText !== 'string' || jsonText.trim() === '') {
    return '条件 JSON 为空'
  }
  let parsed
  try {
    parsed = JSON.parse(jsonText)
  } catch {
    return '条件 JSON 格式非法'
  }
  return validateConditionNode(parsed, fields)
}

export function validateAssigneeConfig(type, config) {
  if (!ASSIGNEE_TYPES.includes(type)) {
    return `未知办理人类型: ${type}`
  }
  if (type === 'INITIATOR') {
    return null
  }
  if (!isPlainObject(config)) {
    return '办理人配置必须是 JSON 对象'
  }
  if (type === 'ORG_MANAGER') {
    const levelsUp = config.levelsUp
    if (!Number.isInteger(levelsUp) || levelsUp < 1 || levelsUp > 6) {
      return 'ORG_MANAGER 的 levelsUp 必须是 1-6 的整数'
    }
    return null
  }
  if (type === 'USER') {
    if (
      !Array.isArray(config.userIds) ||
      config.userIds.length === 0 ||
      config.userIds.some((id) => !Number.isInteger(id) || id <= 0)
    ) {
      return 'USER 的 userIds 必须是非空的正整数数组'
    }
    return null
  }
  if (type === 'ROLE') {
    if (typeof config.roleCode !== 'string' || config.roleCode.trim() === '') {
      return 'ROLE 的 roleCode 必填'
    }
    if (config.orgScope !== undefined && config.orgScope !== null && !ORG_SCOPES.includes(config.orgScope)) {
      return `ROLE 的 orgScope 非法: ${config.orgScope}`
    }
    return null
  }
  const minLevel = config.minLevel
  if (!Number.isInteger(minLevel) || minLevel < 1 || minLevel > 99) {
    return 'POSITION_LEVEL 的 minLevel 必须是 1-99 的整数'
  }
  if (config.orgScope !== undefined && config.orgScope !== null && !ORG_SCOPES.includes(config.orgScope)) {
    return `POSITION_LEVEL 的 orgScope 非法: ${config.orgScope}`
  }
  return null
}

function elementsByLocalName(root, name) {
  return Array.from(root.getElementsByTagName('*')).filter((element) => element.localName === name)
}

function firstChildByLocalName(element, name) {
  return Array.from(element.childNodes).find(
    (node) => node.nodeType === 1 && (node.localName === name || node.nodeName.split(':').pop() === name),
  )
}

function firstDescendantByLocalName(element, name) {
  return elementsByLocalName(element, name)[0]
}

function parseXmlDocument(xml) {
  if (!xml || !String(xml).trim()) {
    throw new Error('BPMN XML 为空')
  }
  let doc
  try {
    doc = new DOMParser().parseFromString(String(xml), 'text/xml')
  } catch (error) {
    throw new Error(`BPMN XML 解析失败: ${error.message}`)
  }
  if (doc?.getElementsByTagName('parsererror')?.length > 0) {
    throw new Error('BPMN XML 解析失败')
  }
  const root = doc?.documentElement
  if (!root || root.localName !== 'definitions' || root.namespaceURI !== BPMN_NS) {
    throw new Error('BPMN XML 根节点必须是 bpmn:definitions')
  }
  return doc
}

function serializeXml(doc) {
  return new XMLSerializer().serializeToString(doc)
}

function parseConditionText(conditionElement) {
  if (!conditionElement) {
    return { conditionText: '', conditionJson: null }
  }
  const text = conditionElement.textContent?.trim() ?? ''
  if (!text) {
    return { conditionText: '', conditionJson: null }
  }
  try {
    return { conditionText: text, conditionJson: JSON.parse(text) }
  } catch {
    return { conditionText: text, conditionJson: undefined }
  }
}

export function parseBpmnConfig(bpmnXml, schema) {
  const fields = parseSchemaFields(schema)
  const result = { gateways: [], approvers: [], errors: [], valid: false }
  let doc
  try {
    doc = parseXmlDocument(bpmnXml)
  } catch (error) {
    result.errors.push(error.message)
    return result
  }
  const root = doc.documentElement
  const flows = elementsByLocalName(root, 'sequenceFlow')

  for (const gateway of [...elementsByLocalName(root, 'exclusiveGateway'), ...elementsByLocalName(root, 'parallelGateway')]) {
    const id = gateway.getAttribute('id') ?? ''
    const type = gateway.localName
    const defaultFlow = gateway.getAttribute('default') ?? ''
    const outgoing = flows.filter((flow) => flow.getAttribute('sourceRef') === id)
    const branches = outgoing.map((flow) => {
      const targetNodeKey = flow.getAttribute('targetRef') ?? ''
      const flowId = flow.getAttribute('id') ?? ''
      const extension = firstChildByLocalName(flow, 'extensionElements')
      const conditionElement = extension ? firstDescendantByLocalName(extension, 'condition') : null
      const { conditionText, conditionJson } = parseConditionText(conditionElement)
      const branch = {
        flowId,
        targetNodeKey,
        conditionText,
        conditionJson,
        isDefault: flowId === defaultFlow,
        error: null,
      }
      if (conditionJson === undefined) {
        branch.error = '条件 JSON 格式非法'
      } else if (conditionJson !== null) {
        branch.error = validateConditionNode(conditionJson, fields)
      } else if (type === 'parallelGateway') {
        branch.error = '并行网关分支不应配置条件'
      } else if (!branch.isDefault) {
        branch.error = '排他网关非默认分支缺少条件'
      }
      if (branch.error) {
        result.errors.push(`网关 ${id} 分支 ${targetNodeKey || flowId}: ${branch.error}`)
      }
      return branch
    })
    result.gateways.push({
      id,
      name: gateway.getAttribute('name') ?? '',
      type,
      defaultFlow,
      branches,
    })
  }

  for (const userTask of elementsByLocalName(root, 'userTask')) {
    const id = userTask.getAttribute('id') ?? ''
    const extension = firstChildByLocalName(userTask, 'extensionElements')
    const assignee = extension ? firstDescendantByLocalName(extension, 'assignee') : null
    const type = assignee?.getAttribute('type') ?? ''
    const configText = assignee?.getAttribute('config') ?? ''
    let config = null
    let error = null
    if (!assignee) {
      error = `userTask ${id} 缺少 eaio:assignee`
    } else if (configText.trim() === '') {
      error = validateAssigneeConfig(type, null)
    } else {
      try {
        config = JSON.parse(configText)
      } catch {
        error = `userTask ${id} 的办理人配置不是合法 JSON`
      }
      if (!error) {
        error = validateAssigneeConfig(type, config)
      }
    }
    if (error) {
      result.errors.push(`审批节点 ${id}: ${error}`)
    }
    result.approvers.push({
      id,
      name: userTask.getAttribute('name') ?? '',
      assigneeType: type,
      config,
      configText,
      error,
    })
  }

  result.valid = result.errors.length === 0
  return result
}

function findUserTask(doc, nodeKey) {
  const target = elementsByLocalName(doc.documentElement, 'userTask').find(
    (element) => element.getAttribute('id') === nodeKey,
  )
  if (!target) {
    throw new Error(`未找到审批节点: ${nodeKey}`)
  }
  return target
}

function ensureExtensionElements(doc, element, owner) {
  let extension = firstChildByLocalName(element, 'extensionElements')
  if (!extension) {
    extension = doc.createElementNS(BPMN_NS, 'bpmn:extensionElements')
    element.insertBefore(extension, element.firstChild)
  }
  if (!extension) {
    throw new Error(`节点 ${owner} 无法创建扩展元素`)
  }
  return extension
}

function findGateway(doc, gatewayId) {
  const target = [
    ...elementsByLocalName(doc.documentElement, 'exclusiveGateway'),
    ...elementsByLocalName(doc.documentElement, 'parallelGateway'),
  ].find((element) => element.getAttribute('id') === gatewayId)
  if (!target) {
    throw new Error(`未找到网关: ${gatewayId}`)
  }
  return target
}

function findFlow(doc, gatewayId, targetNodeKey) {
  const flow = elementsByLocalName(doc.documentElement, 'sequenceFlow').find(
    (element) => element.getAttribute('sourceRef') === gatewayId && element.getAttribute('targetRef') === targetNodeKey,
  )
  if (!flow) {
    throw new Error(`未找到网关 ${gatewayId} 到节点 ${targetNodeKey} 的分支`)
  }
  return flow
}

export function setAssigneeConfig(bpmnXml, nodeKey, type, config) {
  const error = validateAssigneeConfig(type, config)
  if (error) {
    throw new Error(error)
  }
  const doc = parseXmlDocument(bpmnXml)
  const task = findUserTask(doc, nodeKey)
  const extension = ensureExtensionElements(doc, task, nodeKey)
  let assignee = firstDescendantByLocalName(extension, 'assignee')
  if (!assignee) {
    assignee = doc.createElementNS(EAIO_NS, 'eaio:assignee')
    extension.appendChild(assignee)
  }
  assignee.setAttribute('type', type)
  if (config === null || config === undefined) {
    assignee.removeAttribute('config')
  } else {
    assignee.setAttribute('config', JSON.stringify(config))
  }
  return serializeXml(doc)
}

function clearFlowCondition(doc, flow) {
  const extension = firstChildByLocalName(flow, 'extensionElements')
  if (!extension) {
    return
  }
  const condition = firstDescendantByLocalName(extension, 'condition')
  if (condition) {
    condition.parentNode.removeChild(condition)
  }
}

export function setGatewayType(bpmnXml, gatewayId, type) {
  if (!GATEWAY_TYPES.includes(type)) {
    throw new Error(`未知网关类型: ${type}`)
  }
  const doc = parseXmlDocument(bpmnXml)
  const gateway = findGateway(doc, gatewayId)
  if (gateway.localName === type) {
    return bpmnXml
  }
  const replacement = doc.createElementNS(BPMN_NS, `bpmn:${type}`)
  for (const attribute of Array.from(gateway.attributes)) {
    if (type === 'parallelGateway' && attribute.name === 'default') {
      continue
    }
    replacement.setAttribute(attribute.name, attribute.value)
  }
  for (const child of Array.from(gateway.childNodes)) {
    replacement.appendChild(child.cloneNode(true))
  }
  gateway.parentNode.replaceChild(replacement, gateway)
  if (type === 'parallelGateway') {
    const flows = elementsByLocalName(doc.documentElement, 'sequenceFlow').filter(
      (flow) => flow.getAttribute('sourceRef') === gatewayId,
    )
    for (const flow of flows) {
      clearFlowCondition(doc, flow)
    }
  }
  return serializeXml(doc)
}

export function setGatewayCondition(bpmnXml, gatewayId, targetNodeKey, conditionNode, schema) {
  const fields = parseSchemaFields(schema)
  const error = validateConditionNode(conditionNode, fields)
  if (error) {
    throw new Error(error)
  }
  const doc = parseXmlDocument(bpmnXml)
  const gateway = findGateway(doc, gatewayId)
  if (gateway.localName === 'parallelGateway') {
    throw new Error('并行网关分支不支持条件')
  }
  const flow = findFlow(doc, gatewayId, targetNodeKey)
  if (gateway.getAttribute('default') === flow.getAttribute('id')) {
    throw new Error('默认分支不能再配置条件')
  }
  const extension = ensureExtensionElements(doc, flow, `${gatewayId}->${targetNodeKey}`)
  let condition = firstDescendantByLocalName(extension, 'condition')
  if (!condition) {
    condition = doc.createElementNS(EAIO_NS, 'eaio:condition')
    extension.appendChild(condition)
  }
  condition.textContent = JSON.stringify(conditionNode)
  return serializeXml(doc)
}

export function removeGatewayCondition(bpmnXml, gatewayId, targetNodeKey) {
  const doc = parseXmlDocument(bpmnXml)
  const flow = findFlow(doc, gatewayId, targetNodeKey)
  clearFlowCondition(doc, flow)
  return serializeXml(doc)
}

export function setGatewayDefault(bpmnXml, gatewayId, targetNodeKey) {
  const doc = parseXmlDocument(bpmnXml)
  const gateway = findGateway(doc, gatewayId)
  if (gateway.localName !== 'exclusiveGateway') {
    throw new Error('仅排他网关支持默认分支')
  }
  const flow = findFlow(doc, gatewayId, targetNodeKey)
  clearFlowCondition(doc, flow)
  gateway.setAttribute('default', flow.getAttribute('id'))
  return serializeXml(doc)
}

export function clearGatewayDefault(bpmnXml, gatewayId) {
  const doc = parseXmlDocument(bpmnXml)
  const gateway = findGateway(doc, gatewayId)
  gateway.removeAttribute('default')
  return serializeXml(doc)
}
