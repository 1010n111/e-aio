import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  TASK_ERROR_CODES,
  addSign,
  complete,
  describeTaskFailure,
  getByInstance,
  normalizeAddSignCmd,
  normalizeCompleteCmd,
  normalizeTransferCmd,
  transfer,
  urge,
} from '@/api/workflow/task'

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

describe('流程任务请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('命令整形：可选字段省略、拒绝非法动作与缺失目标', () => {
    expect(normalizeCompleteCmd({ taskId: 7, action: 'APPROVE', comment: ' 同意 ', version: 2 })).toEqual({
      taskId: 7,
      action: 'APPROVE',
      comment: '同意',
      version: 2,
    })
    expect(normalizeCompleteCmd({ taskId: 7, action: 'REJECT', variables: { ok: false } })).toEqual({
      taskId: 7,
      action: 'REJECT',
      variables: { ok: false },
    })
    expect(() => normalizeCompleteCmd({ taskId: 7, action: 'TRANSFER' })).toThrow()
    expect(() => normalizeCompleteCmd({ taskId: 0, action: 'APPROVE' })).toThrow()
    expect(normalizeTransferCmd({ taskId: '7', targetUserId: '88', comment: ' ' })).toEqual({
      taskId: 7,
      targetUserId: 88,
    })
    expect(() => normalizeTransferCmd({ taskId: 7 })).toThrow()
    expect(normalizeAddSignCmd({ taskId: 7, userId: 88, version: 1 })).toEqual({
      taskId: 7,
      userId: 88,
      version: 1,
    })
    expect(() => normalizeAddSignCmd({ taskId: 7, userId: 0 })).toThrow()
  })

  it('调用路径与幂等头正确', async () => {
    const readCaptured = stubServer([])
    await getByInstance(7)
    expect(readCaptured).toHaveLength(1)
    expect(readCaptured[0].url).toBe('/workflow/task/GetByInstance')
    expect(readCaptured[0].headers[IDEMPOTENCY_KEY_HEADER]).toBeUndefined()
    expect(JSON.parse(readCaptured[0].data)).toEqual({ instanceId: 7 })

    const writeCaptured = stubServer({})
    await complete({ taskId: 7, action: 'APPROVE', comment: '同意', version: 1 })
    await transfer({ taskId: 7, targetUserId: 88, comment: '转办', version: 1 })
    await addSign({ taskId: 7, userId: 88, comment: '加签', version: 1 })
    await urge(7)
    expect(writeCaptured.map((c) => c.url)).toEqual([
      '/workflow/task/Complete',
      '/workflow/task/Transfer',
      '/workflow/task/AddSign',
      '/workflow/task/Urge',
    ])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writeCaptured[0].data)).toEqual({
      taskId: 7,
      action: 'APPROVE',
      comment: '同意',
      version: 1,
    })
    expect(JSON.parse(writeCaptured[1].data)).toEqual({
      taskId: 7,
      targetUserId: 88,
      comment: '转办',
      version: 1,
    })
    expect(JSON.parse(writeCaptured[2].data)).toEqual({
      taskId: 7,
      userId: 88,
      comment: '加签',
      version: 1,
    })
    expect(JSON.parse(writeCaptured[3].data)).toEqual({ taskId: 7 })
    expect(() => urge(0)).toThrow()
  })

  it('失败提示按业务码映射', () => {
    expect(describeTaskFailure({ code: TASK_ERROR_CODES.NOT_ASSIGNEE })).toContain('23010')
    expect(describeTaskFailure({ code: TASK_ERROR_CODES.STATE_CONFLICT })).toContain('23011')
    expect(describeTaskFailure({ code: TASK_ERROR_CODES.TRANSFER_TARGET_INVALID })).toContain('23022')
    expect(describeTaskFailure({ code: TASK_ERROR_CODES.URGE_TOO_FREQUENT })).toContain('23025')
    expect(describeTaskFailure({ code: 23099, message: '其它错误', traceId: 't-1' })).toContain('23099')
  })
})
