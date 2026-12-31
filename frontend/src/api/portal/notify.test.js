import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  PORTAL_NOTIFY_ERROR_CODES,
  PORTAL_NOTIFY_PAGE_SIZE_MAX,
  PORTAL_NOTIFY_PERMISSIONS,
  describeFailure,
  getNotifyTaskPage,
  normalizeNotifyPage,
  normalizeNotifyPageResult,
  normalizeNotifyQuery,
  normalizeNotifySendCmd,
  retryNotifyTask,
  sendPortalNotify,
} from './notify'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-portal-notify' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('门户通知任务 API 封装', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限码、错误码与分页上限符合设计', () => {
    expect(PORTAL_NOTIFY_PERMISSIONS).toEqual({
      list: 'portal:notify:list',
      send: 'portal:notify:send',
      retry: 'portal:notify:retry',
    })
    expect(PORTAL_NOTIFY_ERROR_CODES).toMatchObject({
      TEMPLATE_MISSING: 27005,
      CHANNEL_UNSUPPORTED: 27006,
      IDEMPOTENCY_REQUIRED: 27009,
      TASK_NOT_FOUND: 27010,
      TASK_STATUS_INVALID: 27011,
    })
    expect(PORTAL_NOTIFY_PAGE_SIZE_MAX).toBe(100)
    expect(normalizeNotifyPage({ pageNum: 0, pageSize: 999 })).toEqual({ pageNum: 1, pageSize: 100 })
  })

  it('查询参数规范化渠道与状态并拒绝非法值', () => {
    expect(normalizeNotifyQuery({ channel: ' email ', status: 'failed', pageNum: 2, pageSize: 30 }))
      .toEqual({ pageNum: 2, pageSize: 30, channel: 'EMAIL', status: 'FAILED' })
    expect(() => normalizeNotifyQuery({ channel: 'TELEGRAM' })).toThrow('通知渠道非法')
    expect(() => normalizeNotifyQuery({ status: 'UNKNOWN' })).toThrow('任务状态非法')
  })

  it('分页结果保留脱敏地址与失败原因', () => {
    const result = normalizeNotifyPageResult({
      total: 1,
      pageNum: 1,
      pageSize: 20,
      records: [{ id: 7, channel: 'EMAIL', status: 'FAILED', receiverAddressMasked: 'a****@x.com', lastError: 'HTTP_500' }],
    })
    expect(result.total).toBe(1)
    expect(result.records[0]).toMatchObject({
      id: 7, status: 'FAILED', receiverAddressMasked: 'a****@x.com', lastError: 'HTTP_500',
    })
  })

  it('发送命令为异步渠道补齐幂等键且显式地址优先', () => {
    const cmd = normalizeNotifySendCmd({
      channel: 'sms', title: '标题', content: '正文', receiverAddress: '13800000000', userIds: [10],
    })
    expect(cmd.channel).toBe('SMS')
    expect(cmd.idempotencyKey).toBeTruthy()
    expect(cmd.receiverAddress).toBe('13800000000')
    expect(cmd.userIds).toEqual([10])
    expect(normalizeNotifySendCmd({ channel: 'SITE', title: '标题', content: '正文' }).idempotencyKey).toBeUndefined()
  })

  it('查询、重试与测试发送走正确端点', async () => {
    const captured = stubServer({ total: 0, records: [] })
    await getNotifyTaskPage({ channel: 'EMAIL', status: 'FAILED', pageNum: 1, pageSize: 20 })
    await retryNotifyTask(7)
    await sendPortalNotify({ channel: 'EMAIL', title: '标题', content: '正文' })

    expect(captured.map((item) => item.url)).toEqual([
      '/portal/notify/GetTaskPage', '/portal/notify/Retry', '/portal/notify/Send',
    ])
    expect(JSON.parse(captured[0].data)).toEqual({ channel: 'EMAIL', status: 'FAILED', pageNum: 1, pageSize: 20 })
    expect(JSON.parse(captured[1].data)).toEqual({ id: 7 })
    expect(JSON.parse(captured[2].data).idempotencyKey).toBeTruthy()
    expect(captured[0].headers[IDEMPOTENCY_KEY_HEADER]).toBeUndefined()
    expect(captured[1].headers[IDEMPOTENCY_KEY_HEADER]).toBeTruthy()
    expect(captured[2].headers[IDEMPOTENCY_KEY_HEADER]).toBeTruthy()
  })

  it('describeFailure 覆盖权限码、业务码与通用错误', () => {
    expect(describeFailure({ code: 10403 })).toContain('无权限')
    expect(describeFailure({ code: 27011 })).toContain('仅失败任务可以重试')
    expect(describeFailure({ code: 500, message: '失败', traceId: 't1' })).toBe('失败（code=500，traceId=t1）')
  })
})
