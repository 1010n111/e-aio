import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  FORM_ERROR_CODES,
  archive,
  describeFailure,
  get,
  getData,
  getPage,
  normalizeQuery,
  normalizeSaveCmd,
  parseJsonObject,
  publish,
  save,
  validate,
  validateSchema,
  validateUiSchema,
} from '@/api/workflow/form'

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

const validSchema = {
  type: 'object',
  required: ['amount'],
  properties: {
    amount: { type: 'number', minimum: 0 },
    memo: { type: 'string', maxLength: 10 },
  },
}

describe('表单模板请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('查询条件整形：空条件省略，分页有界', () => {
    expect(normalizeQuery({ formKey: ' ', status: 'BAD', keyword: null, pageNum: 0 })).toEqual({
      pageNum: 1,
      pageSize: 10,
    })
    expect(normalizeQuery({ formKey: ' expense ', status: 'PUBLISHED', keyword: '报销', pageSize: 999 })).toEqual({
      formKey: 'expense',
      status: 'PUBLISHED',
      keyword: '报销',
      pageNum: 1,
      pageSize: 200,
    })
  })

  it('保存命令整形：仅下发契约字段，非法 Schema 回落为空对象', () => {
    expect(
      normalizeSaveCmd({
        id: 7,
        formKey: ' expense ',
        name: ' 报销单 ',
        schemaJson: [],
        uiSchemaJson: { sections: [] },
        description: ' desc ',
        unknown: 1,
      }),
    ).toEqual({
      id: 7,
      formKey: 'expense',
      name: '报销单',
      schemaJson: {},
      uiSchemaJson: { sections: [] },
      description: 'desc',
    })
    expect(normalizeSaveCmd({ formKey: 'leave', name: '请假', schemaJson: validSchema })).toEqual({
      formKey: 'leave',
      name: '请假',
      schemaJson: validSchema,
    })
  })

  it('读动作不带幂等键，写动作带幂等键', async () => {
    const readCaptured = stubServer({ records: [], total: 0, pageNum: 1, pageSize: 10 })
    await getPage({ formKey: 'expense' })
    await get(3)
    await validate(3, { amount: 1 })
    await getData(10, 'START')
    expect(readCaptured.map((c) => c.url)).toEqual([
      '/workflow/form/GetPage',
      '/workflow/form/Get',
      '/workflow/form/Validate',
      '/workflow/form/GetData',
    ])
    expect(readCaptured.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)
    expect(JSON.parse(readCaptured[2].data)).toEqual({ templateId: 3, data: { amount: 1 } })
    expect(JSON.parse(readCaptured[3].data)).toEqual({ instanceId: 10, nodeKey: 'START' })

    const writeCaptured = stubServer({})
    await save({ formKey: 'expense', name: '报销', schemaJson: validSchema })
    await publish(2)
    await archive(3)
    expect(writeCaptured.map((c) => c.url)).toEqual([
      '/workflow/form/Save',
      '/workflow/form/Publish',
      '/workflow/form/Archive',
    ])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writeCaptured[1].data)).toEqual({ id: 2 })
    expect(JSON.parse(writeCaptured[2].data)).toEqual({ id: 3 })
  })

  it('解析 JSON 对象', () => {
    expect(parseJsonObject('{"type":"object"}')).toEqual({
      ok: true,
      value: { type: 'object' },
      error: '',
    })
    expect(parseJsonObject('').ok).toBe(false)
    expect(parseJsonObject('[]').ok).toBe(false)
    expect(parseJsonObject('{bad').ok).toBe(false)
  })

  it('客户端 Schema 校验覆盖白名单关键字与字段类型', () => {
    expect(validateSchema(validSchema)).toEqual([])
    expect(validateSchema({ type: 'string' })).toContain('$ 顶层必须 type=object')
    expect(validateSchema({ type: 'object', $ref: '#/x' })).toEqual(
      expect.arrayContaining([expect.stringContaining('$ref')]),
    )
    expect(validateSchema({ type: 'object', required: ['nope'], properties: {} })).toEqual(
      expect.arrayContaining([expect.stringContaining('nope')]),
    )
    expect(validateSchema({ type: 'object', properties: { code: { type: 'string', pattern: '[' } } })).toEqual(
      expect.arrayContaining([expect.stringContaining('pattern')]),
    )
    expect(validateUiSchema({ sections: [{ fields: [{ field: 'amount', widget: 'markdown' }] }] })).toEqual(
      expect.arrayContaining([expect.stringContaining('markdown')]),
    )
    expect(validateUiSchema({ sections: [{ fields: [{ field: 'amount', widget: 'number', span: 30 }] }] })).toEqual(
      expect.arrayContaining([expect.stringContaining('span')]),
    )
  })

  it('失败提示按业务码映射', () => {
    expect(describeFailure({ code: FORM_ERROR_CODES.SCHEMA_INVALID })).toContain('23015')
    expect(describeFailure({ code: FORM_ERROR_CODES.DATA_INVALID })).toContain('23016')
    expect(describeFailure({ code: FORM_ERROR_CODES.STATUS_INVALID })).toContain('23017')
    expect(describeFailure({ code: 23099, message: '其它错误', traceId: 't-1' })).toContain('23099')
  })
})
