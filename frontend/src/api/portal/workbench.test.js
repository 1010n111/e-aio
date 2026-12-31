import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  QUICK_ENTRY_PERMISSION,
  deleteQuickEntry,
  getQuickEntries,
  getWorkbench,
  saveQuickEntries,
} from './workbench'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-portal' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('portal 工作台请求模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('查询接口走统一 POST 且不携带幂等键', async () => {
    const captured = stubServer({ degradedSections: [] })
    await getWorkbench()
    await getQuickEntries()
    expect(captured.map((config) => config.url)).toEqual([
      '/portal/workbench/Get',
      '/portal/quickEntry/GetList',
    ])
    expect(captured.every((config) => config.method === 'post')).toBe(true)
    expect(captured.every((config) => config.headers[IDEMPOTENCY_KEY_HEADER] === undefined)).toBe(true)
    expect(QUICK_ENTRY_PERMISSION).toBe('portal:quickEntry:manage')
  })

  it('写入接口携带幂等键并按约定路径提交', async () => {
    const captured = stubServer(null)
    const entries = [{ name: '待办', route: '/oa/todo' }]
    await saveQuickEntries(entries)
    await deleteQuickEntry(7)
    expect(captured.map((config) => config.url)).toEqual([
      '/portal/quickEntry/Save',
      '/portal/quickEntry/Delete',
    ])
    expect(JSON.parse(captured[0].data)).toEqual(entries)
    expect(JSON.parse(captured[1].data)).toEqual({ id: 7 })
    expect(captured.every((config) => typeof config.headers[IDEMPOTENCY_KEY_HEADER] === 'string')).toBe(true)
  })
})
