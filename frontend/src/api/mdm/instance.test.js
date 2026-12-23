import axios from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { http } from '@/api/request'
import {
  addInstance,
  getInstance,
  instanceHistory,
  instancePage,
  normalizeInstanceCreate,
  normalizeInstanceQuery,
  normalizeInstanceUpdate,
  updateInstance,
} from '@/api/mdm/instance'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-mdm' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('主数据实例请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('查询参数整形：过滤键、分类、排序与分页上限', () => {
    expect(
      normalizeInstanceQuery({
        typeCode: ' material ',
        code: ' M001 ',
        keyword: ' 螺丝 ',
        categoryId: '12',
        status: 'BAD',
        attrFilters: { color: ' red ', blank: ' ', '': 'x' },
        sortBy: ' code ',
        sortOrder: 'asc',
        pageNum: 0,
        pageSize: 999,
      }),
    ).toEqual({
      typeCode: 'material',
      code: 'M001',
      keyword: '螺丝',
      categoryId: 12,
      attrFilters: { color: 'red' },
      sortBy: 'code',
      sortOrder: 'ASC',
      pageNum: 1,
      pageSize: 200,
    })
    expect(normalizeInstanceQuery()).toEqual({ pageNum: 1, pageSize: 10 })
  })

  it('新增与更新参数整形', () => {
    expect(
      normalizeInstanceCreate({
        typeCode: ' material ',
        name: ' 物料 ',
        code: 'M1',
        categoryId: '5',
        visibility: 'BAD',
        attributes: { color: 'red' },
        reason: ' 初始化 ',
      }),
    ).toEqual({
      typeCode: 'material',
      name: '物料',
      code: 'M1',
      categoryId: 5,
      visibility: 'ORG',
      attributes: { color: 'red' },
      reason: '初始化',
    })
    expect(
      normalizeInstanceUpdate({ instanceId: 9, version: '2', name: ' 新名 ', attributes: { a: 1 } }),
    ).toEqual({ instanceId: 9, version: 2, name: '新名', attributes: { a: 1 } })
  })

  it('调用端点与历史接口', async () => {
    const captured = stubServer([])
    await instancePage({ typeCode: 'material', keyword: 'a', pageSize: 20 })
    await getInstance(9)
    await instanceHistory(9)
    await addInstance(
      { typeCode: 'material', name: '物料', attributes: {} },
      { idempotencyKey: 'key-1' },
    )
    await updateInstance(
      { instanceId: 9, version: 1, name: '物料', attributes: {} },
      { idempotencyKey: 'key-2' },
    )
    expect(captured.map((c) => c.url)).toEqual([
      '/mdm/instance/GetPage',
      '/mdm/instance/Get',
      '/mdm/instance/History',
      '/mdm/instance/Add',
      '/mdm/instance/Up',
    ])
    expect(JSON.parse(captured[2].data)).toEqual({ id: 9 })
    expect(captured[3].headers['X-Idempotency-Key']).toBe('key-1')
    expect(captured[4].headers['X-Idempotency-Key']).toBe('key-2')
  })
})
