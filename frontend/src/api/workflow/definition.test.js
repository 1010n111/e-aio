import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  DEFINITION_ERROR_CODES,
  changeState,
  copy,
  del,
  describeFailure,
  diff,
  get,
  getPage,
  getVersions,
  normalizeQuery,
  normalizeSaveCmd,
  publish,
  save,
} from '@/api/workflow/definition'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-wf' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('流程定义请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('查询条件整形：空条件省略，分页有界', () => {
    expect(normalizeQuery({ defKey: ' ', category: 'BAD', status: null, pageNum: 0 })).toEqual({
      pageNum: 1,
      pageSize: 10,
    })
    expect(
      normalizeQuery({ defKey: ' expense ', category: 'APPROVAL', status: 'DRAFT', keyword: '报销', pageSize: 999 }),
    ).toEqual({
      defKey: 'expense',
      category: 'APPROVAL',
      status: 'DRAFT',
      keyword: '报销',
      pageNum: 1,
      pageSize: 200,
    })
  })

  it('保存命令整形：仅下发契约字段，variableSchema 非法时回落为 {}', () => {
    expect(
      normalizeSaveCmd({
        id: 7,
        defKey: ' expense ',
        name: ' 报销审批 ',
        category: 'BAD',
        bpmnXml: '<definitions/>',
        variableSchema: [],
        bizResourceCode: ' ',
        description: 'desc',
        unknown: 1,
      }),
    ).toEqual({
      id: 7,
      defKey: 'expense',
      name: '报销审批',
      category: 'GENERIC',
      bpmnXml: '<definitions/>',
      variableSchema: {},
      description: 'desc',
    })
  })

  it('读动作不带幂等键，写动作带幂等键', async () => {
    const readCaptured = stubServer({ records: [], total: 0, pageNum: 1, pageSize: 10 })
    await getPage({ defKey: 'expense' })
    await get(3)
    await getVersions('expense')
    await diff(1, 2)
    expect(readCaptured.map((c) => c.url)).toEqual([
      '/workflow/definition/GetPage',
      '/workflow/definition/Get',
      '/workflow/definition/GetVersions',
      '/workflow/definition/Diff',
    ])
    expect(readCaptured.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)
    expect(JSON.parse(readCaptured[3].data)).toEqual({ fromId: 1, toId: 2 })

    const writeCaptured = stubServer({})
    await save({ defKey: 'expense', name: '报销', bpmnXml: '<definitions/>', variableSchema: {} })
    await copy(1)
    await publish(2)
    await changeState(3, 'SUSPEND')
    await del(4)
    expect(writeCaptured.map((c) => c.url)).toEqual([
      '/workflow/definition/Save',
      '/workflow/definition/Copy',
      '/workflow/definition/Publish',
      '/workflow/definition/State',
      '/workflow/definition/Del',
    ])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writeCaptured[3].data)).toEqual({ id: 3, action: 'SUSPEND' })
  })

  it('失败提示按业务码映射', () => {
    expect(describeFailure({ code: DEFINITION_ERROR_CODES.VALIDATION_FAILED })).toContain('23003')
    expect(describeFailure({ code: DEFINITION_ERROR_CODES.CONDITION_INVALID })).toContain('23018')
    expect(describeFailure({ code: 23099, message: '其它错误', traceId: 't-1' })).toContain('23099')
  })
})
