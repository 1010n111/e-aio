import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import { clearLogin, setPermissions } from '@/auth/session'
import {
  INSTANCE_ERROR_CODES,
  canResumeInstance,
  canSuspendInstance,
  describeFailure,
  get,
  getPage,
  getTimeline,
  normalizeQuery,
  normalizeStartCmd,
  resume,
  start,
  suspend,
  terminate,
  withdraw,
} from '@/api/workflow/instance'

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

describe('流程实例请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
    clearLogin()
    setPermissions([])
  })

  it('查询条件整形：空条件省略，分页有界', () => {
    expect(normalizeQuery({ bizType: ' ', status: 'BAD', source: 'BAD', pageNum: 0 })).toEqual({
      pageNum: 1,
      pageSize: 10,
    })
    expect(
      normalizeQuery({
        bizType: ' expense ',
        bizId: 'E-1',
        defKey: 'expense',
        status: 'RUNNING',
        source: 'DIRECT',
        orgId: 12,
        keyword: '报销',
        pageSize: 999,
      }),
    ).toEqual({
      bizType: 'expense',
      bizId: 'E-1',
      defKey: 'expense',
      status: 'RUNNING',
      source: 'DIRECT',
      orgId: 12,
      keyword: '报销',
      pageNum: 1,
      pageSize: 200,
    })
  })

  it('发起命令整形：只下发契约字段', () => {
    expect(
      normalizeStartCmd({
        defKey: ' expense ',
        defVersion: 2,
        bizType: 'expense',
        bizId: 'E-1',
        title: ' 报销审批 ',
        summary: { amount: 100 },
        bizUrl: ' ',
        variables: { amount: 100 },
        formData: [],
        unknown: 1,
      }),
    ).toEqual({
      defKey: 'expense',
      defVersion: 2,
      bizType: 'expense',
      bizId: 'E-1',
      title: '报销审批',
      summary: { amount: 100 },
      variables: { amount: 100 },
    })
  })

  it('读动作不带幂等键，写动作带幂等键', async () => {
    const readCaptured = stubServer({ records: [], total: 0, pageNum: 1, pageSize: 10 })
    await getPage({ bizType: 'expense' })
    await get(7)
    await getTimeline(7)
    expect(readCaptured.map((c) => c.url)).toEqual([
      '/workflow/instance/GetPage',
      '/workflow/instance/Get',
      '/workflow/instance/GetTimeline',
    ])
    expect(readCaptured.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)
    expect(JSON.parse(readCaptured[2].data)).toEqual({ instanceId: 7 })

    const writeCaptured = stubServer({})
    await start({ defKey: 'expense', bizType: 'expense', bizId: 'E-1', title: '报销' })
    await suspend(7, '维护')
    await resume(7)
    await terminate(7, '取消')
    await withdraw(7, '撤回')
    expect(writeCaptured.map((c) => c.url)).toEqual([
      '/workflow/instance/Start',
      '/workflow/instance/Suspend',
      '/workflow/instance/Resume',
      '/workflow/instance/Terminate',
      '/workflow/instance/Withdraw',
    ])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writeCaptured[1].data)).toEqual({ instanceId: 7, reason: '维护' })
    expect(JSON.parse(writeCaptured[2].data)).toEqual({ instanceId: 7 })
  })

  it('失败提示按业务码映射', () => {
    expect(describeFailure({ code: INSTANCE_ERROR_CODES.NOT_FOUND })).toContain('23006')
    expect(describeFailure({ code: INSTANCE_ERROR_CODES.STATE_INVALID })).toContain('23007')
    expect(describeFailure({ code: 23099, message: '其它错误', traceId: 't-1' })).toContain('23099')
  })

  it('发起人无需权限即可挂起或恢复自己的实例', () => {
    const instance = { initiatorId: 99, status: 'RUNNING' }
    expect(canSuspendInstance(instance, 99)).toBe(true)
    expect(canResumeInstance(instance, '99')).toBe(true)
    expect(canSuspendInstance(instance, null)).toBe(false)
    expect(canResumeInstance({ initiatorId: null }, 99)).toBe(false)
  })

  it('非发起人需具备对应权限才可挂起或恢复', () => {
    const instance = { initiatorId: 1234, status: 'SUSPENDED' }
    expect(canSuspendInstance(instance, 99)).toBe(false)
    expect(canResumeInstance(instance, 99)).toBe(false)
    setPermissions(['workflow:instance:suspend'])
    expect(canSuspendInstance(instance, 99)).toBe(true)
    expect(canResumeInstance(instance, 99)).toBe(false)
    setPermissions(['workflow:instance:resume'])
    expect(canSuspendInstance(instance, 99)).toBe(false)
    expect(canResumeInstance(instance, 99)).toBe(true)
    setPermissions(['*:*:*'])
    expect(canSuspendInstance(instance, 99)).toBe(true)
    expect(canResumeInstance(instance, 99)).toBe(true)
  })
})
