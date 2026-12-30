import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  MESSAGE_PERMISSIONS,
  createGroup,
  getConversations,
  getMessages,
  getOrCreateSingle,
  markRead,
  newClientMsgId,
  normalizeCreateGroupCmd,
  normalizeMessagesQuery,
  normalizeSendCmd,
  sendMessage,
} from './message'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-oa-message' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('OA 消息模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限常量覆盖 3 个消息权限点', () => {
    expect(Object.values(MESSAGE_PERMISSIONS).sort()).toEqual([
      'oa:message:group',
      'oa:message:list',
      'oa:message:send',
    ])
  })

  it('clientMsgId 生成与命令整形', () => {
    const id1 = newClientMsgId()
    const id2 = newClientMsgId()
    expect(typeof id1).toBe('string')
    expect(id1.length).toBeGreaterThan(0)
    expect(id1).not.toBe(id2)
    expect(normalizeCreateGroupCmd({ name: ' 项目群 ', memberIds: ['2', 3] })).toEqual({
      name: '项目群',
      memberIds: [2, 3],
    })
    expect(() => normalizeCreateGroupCmd({ name: '', memberIds: [1] })).toThrow('群名称')
    expect(() => normalizeCreateGroupCmd({ name: 'g', memberIds: [] })).toThrow('成员')
    const sent = normalizeSendCmd({ conversationId: '5', content: ' 你好 ' })
    expect(sent.conversationId).toBe(5)
    expect(sent.content).toBe('你好')
    expect(sent.clientMsgId).toBeTruthy()
    expect(normalizeSendCmd({ conversationId: 5, content: 'x', clientMsgId: 'fixed-id' }).clientMsgId).toBe(
      'fixed-id',
    )
    expect(() => normalizeSendCmd({ conversationId: 5, content: ' ' })).toThrow('内容')
    expect(normalizeMessagesQuery({ conversationId: '5', beforeId: '9', limit: 999 })).toEqual({
      conversationId: 5,
      beforeId: 9,
      limit: 50,
    })
  })

  it('请求路径与幂等头：会话/消息读取无键，发送/建群/已读有键', async () => {
    const reads = stubServer([])
    await getConversations()
    await getOrCreateSingle(8)
    await getMessages({ conversationId: 5 })
    expect(reads.map((c) => c.url)).toEqual([
      '/oa/message/GetConversations',
      '/oa/message/GetOrCreateSingle',
      '/oa/message/GetMessages',
    ])
    expect(reads.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)
    expect(JSON.parse(reads[1].data)).toEqual({ targetUserId: 8 })

    const writes = stubServer({})
    await createGroup({ name: 'g', memberIds: [1] })
    await sendMessage({ conversationId: 5, content: 'hi', clientMsgId: 'c-1' })
    await markRead(5)
    expect(writes.map((c) => c.url)).toEqual([
      '/oa/message/CreateGroup',
      '/oa/message/Send',
      '/oa/message/MarkRead',
    ])
    expect(writes.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writes[1].data)).toEqual({ conversationId: 5, content: 'hi', clientMsgId: 'c-1' })
  })
})
