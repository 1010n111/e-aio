import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { http } from '@/api/request'
import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { describeIamFailure, IAM_PERMISSION_DENIED } from '@/api/iam/shared'
import { captcha, profile } from '@/api/iam/auth'
import { del as delSod, save as saveSod, check as checkSod } from '@/api/iam/sod'
import { retry } from '@/api/iam/event'
import { revoke } from '@/api/iam/session'
import { exportContacts } from '@/api/iam/contact'
import { delSso, saveLdap } from '@/api/iam/idp'

function stubServer(data = null) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-1' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

function bodyOf(config) {
  return typeof config.data === 'string' ? JSON.parse(config.data) : config.data
}

function urlOf(config) {
  return `${config.baseURL ?? ''}${config.url ?? ''}`
}

describe('IAM API 封装：路径、幂等与请求体', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
    stubServer()
  })

  it('读动作 POST 到 /api/iam/... 且不带幂等键', async () => {
    const captured = stubServer()
    await profile()
    await captcha()

    expect(captured.map(urlOf)).toEqual([
      '/api/iam/auth/Profile',
      '/api/iam/auth/Captcha',
    ])
    expect(captured.every((item) => item.method === 'post')).toBe(true)
    expect(captured[0].headers[IDEMPOTENCY_KEY_HEADER]).toBeUndefined()
  })

  it('SoD 删除发送 ruleId，SoD 保存与试算路径正确', async () => {
    const captured = stubServer()

    await delSod(12)
    await checkSod({ userId: 3, permissionCodes: ['iam:user:up'] })
    await saveSod({ code: 'SOD-1', groups: [{ mutualGroup: 1, permissionCodes: ['a'] }] })

    expect(captured.map(urlOf)).toEqual([
      '/api/iam/sod/Del',
      '/api/iam/sod/Check',
      '/api/iam/sod/Save',
    ])
    expect(bodyOf(captured[0])).toEqual({ ruleId: 12 })
    expect(bodyOf(captured[1])).toEqual({ userId: 3, permissionCodes: ['iam:user:up'] })
    expect(captured[0].headers[IDEMPOTENCY_KEY_HEADER]).toMatch(/^[0-9a-f-]{36}$/)
    expect(captured[2].headers[IDEMPOTENCY_KEY_HEADER]).toMatch(/^[0-9a-f-]{36}$/)
    expect(captured[1].headers[IDEMPOTENCY_KEY_HEADER]).toBeUndefined()
  })

  it('事件重投、会话下线、通讯录导出、身份源写动作路径与请求体', async () => {
    const captured = stubServer()

    await retry('evt-1')
    await revoke({ sessionId: 's-1', reason: '异常登录' })
    await exportContacts({ keyword: '张' })
    await delSso(7)
    await saveLdap({ code: 'ldap-a', host: 'ldap.local' })

    expect(captured.map(urlOf)).toEqual([
      '/api/iam/event/Retry',
      '/api/iam/session/Revoke',
      '/api/iam/contact/Export',
      '/api/iam/idp/DelSso',
      '/api/iam/idp/SaveLdap',
    ])
    expect(bodyOf(captured[0])).toEqual({ eventId: 'evt-1' })
    expect(bodyOf(captured[1])).toEqual({ sessionId: 's-1', reason: '异常登录' })
    expect(bodyOf(captured[2])).toEqual({ keyword: '张' })
    expect(bodyOf(captured[3])).toEqual({ id: 7 })
  })

  it('错误提示只按 code 分支：已知码给人话，未知码回落 message + code + traceId', () => {
    expect(describeIamFailure({ code: IAM_PERMISSION_DENIED })).toContain('21031')
    expect(
      describeIamFailure({ code: 99999, message: '后端提示', traceId: 'tr-1' }),
    ).toBe('后端提示（code=99999，traceId=tr-1）')
  })
})
