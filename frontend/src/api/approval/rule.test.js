import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  RULE_ERROR_CODES,
  del,
  describeFailure,
  getPage,
  normalizeQuery,
  normalizeSaveCmd,
  save,
} from '@/api/approval/rule'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-apr' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('审批规则请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('查询条件整形：空条件省略，分页有界', () => {
    expect(normalizeQuery({ bizType: ' ', keyword: '报销', enabled: false, orgId: '7', pageNum: 0 })).toEqual({
      keyword: '报销',
      enabled: false,
      orgId: 7,
      pageNum: 1,
      pageSize: 10,
    })
    expect(normalizeQuery({ bizType: ' expense ', enabled: 'false', pageSize: 999 })).toEqual({
      bizType: 'expense',
      pageNum: 1,
      pageSize: 200,
    })
  })

  it('保存命令整形：仅下发契约字段，条件非法时回落为 {}', () => {
    expect(
      normalizeSaveCmd({
        id: 7,
        ruleCode: ' amount_rule ',
        name: ' 金额审批 ',
        bizType: ' expense ',
        orgId: '0',
        priority: '10',
        conditionJson: [],
        targetDefKey: ' expense_approval ',
        enabled: false,
        description: 'desc',
        effectiveFrom: '2026-01-01T00:00:00Z',
        effectiveTo: ' ',
        unknown: 1,
      }),
    ).toEqual({
      id: 7,
      ruleCode: 'amount_rule',
      name: '金额审批',
      bizType: 'expense',
      orgId: 0,
      priority: 10,
      conditionJson: {},
      targetDefKey: 'expense_approval',
      enabled: false,
      description: 'desc',
      effectiveFrom: '2026-01-01T00:00:00Z',
    })
  })

  it('读动作不带幂等键，写动作带幂等键', async () => {
    const readCaptured = stubServer({ records: [], total: 0, pageNum: 1, pageSize: 10 })
    await getPage({ bizType: 'expense' })
    expect(readCaptured.map((c) => c.url)).toEqual(['/approval/rule/GetPage'])
    expect(readCaptured.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)
    expect(JSON.parse(readCaptured[0].data)).toEqual({
      bizType: 'expense',
      pageNum: 1,
      pageSize: 10,
    })

    const writeCaptured = stubServer({})
    await save({ ruleCode: 'r1', name: '规则', bizType: 'expense', orgId: 0, targetDefKey: 'expense_approval' })
    await del(4)
    expect(writeCaptured.map((c) => c.url)).toEqual(['/approval/rule/Save', '/approval/rule/Del'])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writeCaptured[1].data)).toEqual({ ruleId: 4 })
  })

  it('失败提示按业务码映射', () => {
    expect(describeFailure({ code: RULE_ERROR_CODES.CODE_DUPLICATED })).toContain('24003')
    expect(describeFailure({ code: RULE_ERROR_CODES.TARGET_DEFINITION_INVALID })).toContain('24005')
    expect(describeFailure({ code: 24099, message: '其它错误', traceId: 't-1' })).toContain('24099')
  })
})
