import { describe, expect, it } from 'vitest'

import {
  clearGatewayDefault,
  createLeaf,
  parseBpmnConfig,
  parseSchemaFields,
  removeGatewayCondition,
  setAssigneeConfig,
  setGatewayCondition,
  setGatewayDefault,
  setGatewayType,
  validateAssigneeConfig,
  validateConditionJson,
  validateConditionNode,
} from '@/api/workflow/config'

const SCHEMA = { type: 'object', properties: { amount: { type: 'number' }, reason: { type: 'string' } } }

const BPMN = `<?xml version="1.0" encoding="UTF-8"?>
<bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" xmlns:eaio="http://eaio.io/schema/workflow" id="defs">
  <bpmn:process id="p1" isExecutable="true">
    <bpmn:startEvent id="start"/>
    <bpmn:exclusiveGateway id="gw1" default="f_high"/>
    <bpmn:userTask id="approve" name="审批">
      <bpmn:extensionElements><eaio:assignee type="USER" config='{"userIds":[1,2]}'/></bpmn:extensionElements>
    </bpmn:userTask>
    <bpmn:endEvent id="end"/>
    <bpmn:sequenceFlow id="f1" sourceRef="start" targetRef="gw1"/>
    <bpmn:sequenceFlow id="f_high" sourceRef="gw1" targetRef="end"/>
    <bpmn:sequenceFlow id="f_low" sourceRef="gw1" targetRef="approve">
      <bpmn:extensionElements><eaio:condition>{"field":"amount","op":"GT","value":100}</eaio:condition></bpmn:extensionElements>
    </bpmn:sequenceFlow>
    <bpmn:sequenceFlow id="f2" sourceRef="approve" targetRef="end"/>
  </bpmn:process>
</bpmn:definitions>`

describe('流程条件与审批人配置模块', () => {
  it('解析变量 schema 字段列表', () => {
    expect(parseSchemaFields(SCHEMA)).toEqual([
      { name: 'amount', type: 'number' },
      { name: 'reason', type: 'string' },
    ])
    expect(parseSchemaFields('{"properties":{"a":{"type":"string"}}}')).toEqual([{ name: 'a', type: 'string' }])
    expect(parseSchemaFields('not-json')).toEqual([])
    expect(parseSchemaFields('{}')).toEqual([])
  })

  it('校验 AND/OR/NOT 条件树与字段/运算符/深度', () => {
    const fields = parseSchemaFields(SCHEMA)
    const leaf = { ...createLeaf(fields), value: 1 }
    expect(validateConditionNode(leaf, fields)).toBeNull()
    expect(validateConditionNode({ all: [{ any: [leaf] }] }, fields)).toBeNull()
    expect(validateConditionNode({ not: leaf }, fields)).toBeNull()
    expect(validateConditionNode({ not: { field: 'amount', op: 'IS_NULL' } }, fields)).toBeNull()
    expect(validateConditionNode({ field: 'missing', op: 'EQ', value: 1 }, fields)).toContain('未在变量 schema 中定义')
    expect(validateConditionNode({ field: 'amount', op: 'BAD', value: 1 }, fields)).toContain('不支持的运算符')
    expect(validateConditionNode({ field: 'amount', op: 'GT', value: '' }, fields)).toContain('必填')
    expect(validateConditionNode({ field: 'amount', op: 'IN', value: [] }, fields)).toContain('非空数组')
    expect(validateConditionNode({ field: 'amount', op: 'BETWEEN', value: [1] }, fields)).toContain('两个元素')
    expect(validateConditionNode({ all: [], any: [] }, fields)).toContain('不能同时包含')
    expect(validateConditionNode({ all: [] }, fields)).toContain('至少包含一个条件')
    const deep = { all: [{ all: [{ all: [{ all: [{ field: 'amount', op: 'GT', value: 1 }] }] }] }] }
    expect(validateConditionNode(deep, fields)).toContain('嵌套深度')
    expect(validateConditionJson('{"field":"amount","op":"GT","value":1}', fields)).toBeNull()
    expect(validateConditionJson('{bad', fields)).toContain('格式非法')
  })

  it('校验五种办理人配置', () => {
    expect(validateAssigneeConfig('INITIATOR', null)).toBeNull()
    expect(validateAssigneeConfig('ORG_MANAGER', { levelsUp: 2 })).toBeNull()
    expect(validateAssigneeConfig('ORG_MANAGER', { levelsUp: 0 })).toContain('levelsUp')
    expect(validateAssigneeConfig('ORG_MANAGER', { levelsUp: 7 })).toContain('levelsUp')
    expect(validateAssigneeConfig('USER', { userIds: [1, 2] })).toBeNull()
    expect(validateAssigneeConfig('USER', { userIds: [] })).toContain('userIds')
    expect(validateAssigneeConfig('USER', { userIds: [0] })).toContain('userIds')
    expect(validateAssigneeConfig('ROLE', { roleCode: 'MGR', orgScope: 'ORG' })).toBeNull()
    expect(validateAssigneeConfig('ROLE', { roleCode: '' })).toContain('roleCode')
    expect(validateAssigneeConfig('ROLE', { roleCode: 'MGR', orgScope: 'BAD' })).toContain('orgScope')
    expect(validateAssigneeConfig('POSITION_LEVEL', { minLevel: 3, orgScope: 'ORG_SUBTREE' })).toBeNull()
    expect(validateAssigneeConfig('POSITION_LEVEL', { minLevel: 100 })).toContain('minLevel')
    expect(validateAssigneeConfig('UNKNOWN', {})).toContain('未知办理人类型')
  })

  it('解析 BPMN 网关条件与审批人配置并给出可定位校验错误', () => {
    const result = parseBpmnConfig(BPMN, SCHEMA)
    expect(result.valid).toBe(true)
    expect(result.errors).toEqual([])
    expect(result.gateways).toHaveLength(1)
    expect(result.gateways[0]).toMatchObject({ id: 'gw1', type: 'exclusiveGateway', defaultFlow: 'f_high' })
    expect(result.gateways[0].branches.map((branch) => branch.targetNodeKey)).toEqual(['end', 'approve'])
    expect(result.gateways[0].branches[0].isDefault).toBe(true)
    expect(result.gateways[0].branches[1].conditionJson).toEqual({ field: 'amount', op: 'GT', value: 100 })
    expect(result.approvers).toHaveLength(1)
    expect(result.approvers[0]).toMatchObject({ id: 'approve', assigneeType: 'USER', config: { userIds: [1, 2] } })

    const broken = parseBpmnConfig(
      BPMN.replace('"value":100', '"value":""').replace('[1,2]', '[]'),
      SCHEMA,
    )
    expect(broken.valid).toBe(false)
    expect(broken.errors.some((error) => error.includes('网关 gw1 分支 approve'))).toBe(true)
    expect(broken.errors.some((error) => error.includes('审批节点 approve'))).toBe(true)
    expect(parseBpmnConfig('<not-xml', SCHEMA).valid).toBe(false)
    const missingCondition = parseBpmnConfig(
      BPMN.replace(
        '<bpmn:extensionElements><eaio:condition>{"field":"amount","op":"GT","value":100}</eaio:condition></bpmn:extensionElements>',
        '',
      ),
      SCHEMA,
    )
    expect(missingCondition.errors.some((error) => error.includes('缺少条件'))).toBe(true)
  })

  it('编辑网关条件、默认分支与网关类型后配置可重新解析', () => {
    const fields = parseSchemaFields(SCHEMA)
    const tree = { not: { all: [{ field: 'amount', op: 'GE', value: 500 }] } }
    const next = setGatewayCondition(BPMN, 'gw1', 'approve', tree, SCHEMA)
    expect(next).toContain('"not"')
    const reparsed = parseBpmnConfig(next, SCHEMA)
    expect(reparsed.valid).toBe(true)
    expect(reparsed.gateways[0].branches[1].conditionJson).toEqual(tree)
    expect(() => setGatewayCondition(BPMN, 'gw1', 'end', tree, SCHEMA)).toThrow('默认分支不能再配置条件')
    expect(validateConditionNode(tree, fields)).toBeNull()

    const removed = removeGatewayCondition(next, 'gw1', 'approve')
    expect(parseBpmnConfig(removed, SCHEMA).gateways[0].branches[1].conditionJson).toBeNull()

    const switched = setGatewayType(removed, 'gw1', 'parallelGateway')
    const parallel = parseBpmnConfig(switched, SCHEMA)
    expect(parallel.gateways[0].type).toBe('parallelGateway')
    expect(parallel.gateways[0].defaultFlow).toBe('')
    expect(parallel.gateways[0].branches.every((branch) => branch.conditionJson === null)).toBe(true)

    const defaulted = setGatewayDefault(removed, 'gw1', 'approve')
    expect(parseBpmnConfig(defaulted, SCHEMA).gateways[0].defaultFlow).toBe('f_low')
    const cleared = clearGatewayDefault(defaulted, 'gw1')
    expect(parseBpmnConfig(cleared, SCHEMA).gateways[0].defaultFlow).toBe('')
  })

  it('编辑审批人配置并校验非法配置', () => {
    const roleXml = setAssigneeConfig(BPMN, 'approve', 'ROLE', { roleCode: 'MGR', orgScope: 'ORG' })
    const reparsed = parseBpmnConfig(roleXml, SCHEMA)
    expect(reparsed.valid).toBe(true)
    expect(reparsed.approvers[0].assigneeType).toBe('ROLE')
    expect(reparsed.approvers[0].config).toEqual({ roleCode: 'MGR', orgScope: 'ORG' })
    expect(() => setAssigneeConfig(BPMN, 'approve', 'USER', { userIds: [] })).toThrow('userIds')
    expect(() => setAssigneeConfig(BPMN, 'missing', 'INITIATOR', null)).toThrow('未找到审批节点')
    const initiatorXml = setAssigneeConfig(roleXml, 'approve', 'INITIATOR', null)
    expect(parseBpmnConfig(initiatorXml, SCHEMA).approvers[0].config).toBeNull()
    expect(parseBpmnConfig(initiatorXml, SCHEMA).approvers[0].assigneeType).toBe('INITIATOR')
  })
})
