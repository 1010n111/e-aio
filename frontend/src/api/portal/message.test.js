import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  PORTAL_MESSAGE_PAGE_SIZE_MAX,
  PORTAL_MESSAGE_PERMISSIONS,
  deletePortalMessage,
  getPortalMessage,
  getPortalMessagePage,
  getPortalMessageReceipts,
  getPortalMessageUnreadCount,
  normalizeMessagePage,
  normalizeMessageQuery,
  normalizeUnreadCount,
  readAllPortalMessages,
  readPortalMessage,
} from './message'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-portal-message' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('门户消息 API 封装', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限与分页上限符合设计', () => {
    expect(PORTAL_MESSAGE_PERMISSIONS).toEqual({
      list: 'portal:message:list',
      receipt: 'portal:message:receipt',
    })
    expect(PORTAL_MESSAGE_PAGE_SIZE_MAX).toBe(100)
    expect(normalizeMessagePage({ pageNum: 0, pageSize: 999 })).toEqual({ pageNum: 1, pageSize: 100 })
  })

  it('查询体规范化分类、已读与关键字', () => {
    expect(normalizeMessageQuery({ category: 'todo', read: 'unread', keyword: ' 50% ', pageNum: 2, pageSize: 30 }))
      .toEqual({ category: 'TODO', read: 'UNREAD', keyword: '50%', pageNum: 2, pageSize: 30 })
    expect(() => normalizeMessageQuery({ category: 'UNKNOWN' })).toThrow('消息分类非法')
    expect(() => normalizeMessageQuery({ read: 'PENDING' })).toThrow('已读状态非法')
  })

  it('未读数聚合总数与分类', () => {
    expect(normalizeUnreadCount({ categories: [{ category: 'TODO', count: 2 }, { category: 'SYSTEM', count: 3 }] }))
      .toEqual({ total: 5, byCategory: { TODO: 2, SYSTEM: 3 } })
  })

  it('分页查询不发送幂等键', async () => {
    const captured = stubServer({ total: 0, records: [] })
    await getPortalMessagePage({ category: 'SYSTEM', read: 'UNREAD', pageNum: 1, pageSize: 20 })

    expect(captured).toHaveLength(1)
    expect(captured[0].url).toBe('/portal/message/GetPage')
    expect(JSON.parse(captured[0].data)).toEqual({
      category: 'SYSTEM', read: 'UNREAD', pageNum: 1, pageSize: 20,
    })
    expect(captured[0].headers[IDEMPOTENCY_KEY_HEADER]).toBeUndefined()
  })

  it('详情与未读数走只读 Action', async () => {
    const captured = stubServer({ total: 2, categories: [{ category: 'SYSTEM', count: 2 }] })
    await getPortalMessage(12)
    await getPortalMessageUnreadCount()

    expect(captured.map((item) => item.url)).toEqual(['/portal/message/Get', '/portal/message/GetUnreadCount'])
    expect(JSON.parse(captured[0].data)).toEqual({ id: 12 })
    expect(captured.every((item) => item.headers[IDEMPOTENCY_KEY_HEADER] === undefined)).toBe(true)
  })

  it('已读、全部已读、删除与回执走正确 Action 与幂等头', async () => {
    const captured = stubServer({})
    await readPortalMessage(12)
    await readAllPortalMessages('TODO')
    await deletePortalMessage(12)
    await getPortalMessageReceipts({ messageId: 12, pageNum: 1, pageSize: 20 })

    expect(captured.map((item) => item.url)).toEqual([
      '/portal/message/Read',
      '/portal/message/ReadAll',
      '/portal/message/Delete',
      '/portal/message/Receipts',
    ])
    expect(JSON.parse(captured[1].data)).toEqual({ category: 'TODO' })
    expect(JSON.parse(captured[3].data)).toEqual({ messageId: 12, pageNum: 1, pageSize: 20 })
    expect(captured[0].headers[IDEMPOTENCY_KEY_HEADER]).toBeTruthy()
    expect(captured[1].headers[IDEMPOTENCY_KEY_HEADER]).toBeTruthy()
    expect(captured[2].headers[IDEMPOTENCY_KEY_HEADER]).toBeTruthy()
    expect(captured[3].headers[IDEMPOTENCY_KEY_HEADER]).toBeUndefined()
  })
})
