import axios from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { http } from '@/api/request'
import {
  addInstance,
  archiveInstance,
  changePage,
  deleteInstance,
  detectDuplicates,
  disableInstance,
  enableInstance,
  getChange,
  getInstance,
  instanceHistory,
  instancePage,
  normalizeChangeQuery,
  normalizeChangeWithdraw,
  normalizeInstanceCreate,
  normalizeInstanceQuery,
  normalizeInstanceUpdate,
  submitInstance,
  updateInstance,
  withdrawChange,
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

  it('生命周期端点携带幂等键与可选原因', async () => {
    const captured = stubServer(null)
    await submitInstance(9, ' 提交说明 ', { idempotencyKey: 'k1' })
    await disableInstance(9, ' 停用原因 ', { idempotencyKey: 'k2' })
    await enableInstance(9, { idempotencyKey: 'k3' })
    await archiveInstance(9, '', { idempotencyKey: 'k4' })
    await deleteInstance(9, { idempotencyKey: 'k5' })
    expect(captured.map((c) => c.url)).toEqual([
      '/mdm/instance/Submit',
      '/mdm/instance/Disable',
      '/mdm/instance/Enable',
      '/mdm/instance/Archive',
      '/mdm/instance/Del',
    ])
    expect(JSON.parse(captured[0].data)).toEqual({ instanceId: 9, comment: '提交说明' })
    expect(JSON.parse(captured[1].data)).toEqual({ instanceId: 9, reason: '停用原因' })
    expect(JSON.parse(captured[2].data)).toEqual({ instanceId: 9 })
    expect(JSON.parse(captured[3].data)).toEqual({ instanceId: 9 })
    expect(JSON.parse(captured[4].data)).toEqual({ instanceId: 9 })
    expect(captured.map((c) => c.headers['X-Idempotency-Key'])).toEqual(['k1', 'k2', 'k3', 'k4', 'k5'])
  })

  it('变更申请查询与撤回参数整形', async () => {
    expect(
      normalizeChangeQuery({
        typeCode: ' material ',
        instanceId: '9',
        status: 'BAD',
        pageNum: 0,
        pageSize: 999,
      }),
    ).toEqual({ typeCode: 'material', instanceId: 9, pageNum: 1, pageSize: 200 })
    expect(normalizeChangeQuery()).toEqual({ pageNum: 1, pageSize: 10 })
    expect(normalizeChangeWithdraw({ id: 3, reason: ' 不需要了 ' })).toEqual({
      id: 3,
      reason: '不需要了',
    })
    expect(normalizeChangeWithdraw({ id: 3, reason: ' ' })).toEqual({ id: 3 })
  })

  it('变更申请端点与幂等键', async () => {
    const captured = stubServer([])
    await changePage({ typeCode: 'material', instanceId: '9', status: 'PENDING' })
    await getChange(3)
    await withdrawChange({ id: 3, reason: ' 撤回 ' }, { idempotencyKey: 'k6' })
    expect(captured.map((c) => c.url)).toEqual([
      '/mdm/change/GetPage',
      '/mdm/change/Get',
      '/mdm/change/Withdraw',
    ])
    expect(JSON.parse(captured[0].data)).toEqual({
      typeCode: 'material',
      instanceId: 9,
      status: 'PENDING',
      pageNum: 1,
      pageSize: 10,
    })
    expect(JSON.parse(captured[1].data)).toEqual({ id: 3 })
    expect(JSON.parse(captured[2].data)).toEqual({ id: 3, reason: '撤回' })
    expect(captured[2].headers['X-Idempotency-Key']).toBe('k6')
  })

  it('查重按查询发送且不带幂等键', async () => {
    const captured = stubServer([])
    await detectDuplicates({ typeCode: ' material ', instanceId: '9', fuzzy: true })
    expect(captured[0].url).toBe('/mdm/instance/DetectDuplicates')
    expect(JSON.parse(captured[0].data)).toEqual({ typeCode: 'material', fuzzy: true, instanceId: 9 })
    expect(captured[0].headers['X-Idempotency-Key']).toBeUndefined()
  })
})
