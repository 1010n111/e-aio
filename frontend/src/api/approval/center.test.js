import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  CENTER_ERROR_CODES,
  addSign,
  approve,
  describeCenterFailure,
  getDetail,
  getDone,
  getInitiated,
  getPending,
  getTimeline,
  normalizeActionCmd,
  normalizeAddSignCmd,
  normalizeInstanceQuery,
  normalizeTaskQuery,
  normalizeTransferCmd,
  reject,
  transfer,
  urge,
  withdraw,
} from '@/api/approval/center'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-center' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('统一审批中心请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('待办与已办查询整形：空条件省略，分页有界', () => {
    expect(normalizeTaskQuery({ bizType: ' ', title: '报销', orgId: '7', overdueOnly: false, pageNum: 0 })).toEqual({
      title: '报销',
      orgId: 7,
      overdueOnly: false,
      pageNum: 1,
      pageSize: 10,
    })
    expect(normalizeTaskQuery({ bizType: ' expense ', overdueOnly: 'true', pageSize: 999 })).toEqual({
      bizType: 'expense',
      pageNum: 1,
      pageSize: 200,
    })
  })

  it('我发起查询与动作命令只下发契约字段', () => {
    expect(
      normalizeInstanceQuery({
        title: '差旅',
        status: 'RUNNING',
        startedFrom: new Date('2026-01-01T00:00:00Z'),
        startedTo: ' ',
        unknown: 1,
      }),
    ).toEqual({
      title: '差旅',
      status: 'RUNNING',
      startedFrom: '2026-01-01T00:00:00.000Z',
      pageNum: 1,
      pageSize: 10,
    })
    expect(
      normalizeActionCmd({
        taskId: '12',
        comment: ' 同意 ',
        attachmentIds: ['5', null, 0],
        formData: { amount: 10 },
        variables: [],
        version: '3',
        extra: true,
      }),
    ).toEqual({
      taskId: 12,
      comment: '同意',
      attachmentIds: [5],
      formData: { amount: 10 },
      version: 3,
    })
    expect(() => normalizeActionCmd({})).toThrow('taskId')
    expect(normalizeTransferCmd({ taskId: 3, targetUserId: '9' })).toEqual({ taskId: 3, targetUserId: 9 })
    expect(normalizeAddSignCmd({ taskId: 3, userId: '9', comment: '  ' })).toEqual({ taskId: 3, userId: 9 })
  })

  it('读动作不带幂等键，写动作带幂等键', async () => {
    const readCaptured = stubServer({ records: [], total: 0, pageNum: 1, pageSize: 10 })
    await getPending({ title: '报销' })
    await getDone({ title: '报销' })
    await getInitiated({ status: 'RUNNING' })
    await getDetail(5)
    await getTimeline(5)
    expect(readCaptured.map((c) => c.url)).toEqual([
      '/approval/task/GetPending',
      '/approval/task/GetDone',
      '/approval/instance/GetInitiated',
      '/approval/instance/GetDetail',
      '/approval/instance/GetTimeline',
    ])
    expect(readCaptured.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)

    const writeCaptured = stubServer({})
    await approve({ taskId: 1 })
    await reject({ taskId: 1, comment: '不通过' })
    await transfer({ taskId: 1, targetUserId: 2 })
    await addSign({ taskId: 1, userId: 2 })
    await urge(1)
    await withdraw(3, ' 不需要了 ')
    expect(writeCaptured.map((c) => c.url)).toEqual([
      '/approval/task/Approve',
      '/approval/task/Reject',
      '/approval/task/Transfer',
      '/approval/task/AddSign',
      '/approval/task/Urge',
      '/approval/instance/Withdraw',
    ])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writeCaptured[5].data)).toEqual({ instanceId: 3, reason: '不需要了' })
  })

  it('失败提示按业务码映射', () => {
    expect(describeCenterFailure({ code: CENTER_ERROR_CODES.COMMENT_REQUIRED })).toContain('24008')
    expect(describeCenterFailure({ code: CENTER_ERROR_CODES.VIEW_DENIED })).toContain('24013')
    expect(describeCenterFailure({ code: 24099, message: '其它错误', traceId: 't-1' })).toContain('24099')
  })
})
