import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  changeProfilePassword,
  getPreferences,
  getProfile,
  savePreferences,
  updateProfile,
} from './profile'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-portal-profile' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('portal 个人中心请求模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('读取端点使用 POST 且不带幂等键', async () => {
    const captured = stubServer({ userId: 7 })
    await getProfile()
    await getPreferences()

    expect(captured.map((config) => config.url)).toEqual(['/portal/profile/Get', '/portal/preference/Get'])
    expect(captured.every((config) => config.method === 'post')).toBe(true)
    expect(captured.every((config) => !config.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)
  })

  it('写入端点携带幂等键与请求体', async () => {
    const captured = stubServer(null)
    await updateProfile({ nickname: '新昵称' })
    await changeProfilePassword({ oldPassword: 'a', newPassword: 'b' })
    await savePreferences({ theme: 'dark' })

    expect(captured.map((config) => config.url)).toEqual([
      '/portal/profile/Update',
      '/portal/profile/ChangePassword',
      '/portal/preference/Save',
    ])
    expect(captured.every((config) => Boolean(config.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(captured.map((config) => JSON.parse(config.data))).toEqual([
      { nickname: '新昵称' },
      { oldPassword: 'a', newPassword: 'b' },
      { values: { theme: 'dark' } },
    ])
  })
})
