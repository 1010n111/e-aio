import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  TODO_PERMISSIONS,
  cancelTodo,
  completeTodo,
  createExternalTodo,
  getMyTodos,
  getTodoCounts,
  normalizeExternalTodo,
  normalizeSourceCmd,
  normalizeTodoQuery,
} from './todo'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-oa-todo' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('OA 待办中心请求模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限常量覆盖 4 个待办权限点', () => {
    expect(Object.values(TODO_PERMISSIONS).sort()).toEqual([
      'oa:todo:cancel',
      'oa:todo:complete',
      'oa:todo:create',
      'oa:todo:list',
    ])
  })

  it('列表查询整形：空条件省略，分页有界', () => {
    expect(normalizeTodoQuery({ status: ' ', sourceType: '', keyword: ' 报销 ', pageNum: 0 })).toEqual({
      keyword: '报销',
      pageNum: 1,
      pageSize: 10,
    })
    expect(normalizeTodoQuery({ status: 'PENDING', sourceType: 'APPROVAL', pageSize: 999 })).toEqual({
      status: 'PENDING',
      sourceType: 'APPROVAL',
      pageNum: 1,
      pageSize: 200,
    })
  })

  it('外部待办命令只下发契约字段并校验必填', () => {
    expect(
      normalizeExternalTodo({
        userId: '7',
        sourceType: 'EXTERNAL',
        sourceId: 'EXT-1',
        title: ' 外部任务 ',
        content: '详情',
        bizId: '3',
        dueAt: new Date('2026-02-01T08:00:00Z'),
        unknown: 1,
      }),
    ).toEqual({
      userId: 7,
      sourceType: 'EXTERNAL',
      sourceId: 'EXT-1',
      title: '外部任务',
      content: '详情',
      bizId: 3,
      dueAt: '2026-02-01T08:00:00.000Z',
    })
    expect(() => normalizeExternalTodo({})).toThrow('userId')
    expect(() => normalizeExternalTodo({ userId: 1, sourceType: 'X' })).toThrow('sourceId')
    expect(normalizeSourceCmd({ sourceType: 'SCHEDULE', sourceId: 'S-9' })).toEqual({
      sourceType: 'SCHEDULE',
      sourceId: 'S-9',
    })
    expect(() => normalizeSourceCmd({ sourceType: 'SCHEDULE' })).toThrow('sourceId')
  })

  it('读接口无幂等头，写接口带幂等头且路径正确', async () => {
    const readCaptured = stubServer({ records: [], total: 0 })
    await getMyTodos({ keyword: 'a' })
    await getTodoCounts()
    expect(readCaptured.map((c) => c.url)).toEqual(['/oa/todo/GetMy', '/oa/todo/GetCounts'])
    expect(readCaptured.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)
    expect(JSON.parse(readCaptured[0].data)).toMatchObject({ keyword: 'a', pageNum: 1, pageSize: 10 })

    const writeCaptured = stubServer({})
    await createExternalTodo({ userId: 1, sourceType: 'EXTERNAL', sourceId: 'E1', title: 't' })
    await completeTodo('SCHEDULE', 'S1')
    await cancelTodo('DOC', 'D1')
    expect(writeCaptured.map((c) => c.url)).toEqual([
      '/oa/todo/CreateExternal',
      '/oa/todo/Complete',
      '/oa/todo/Cancel',
    ])
    expect(writeCaptured.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writeCaptured[1].data)).toEqual({ sourceType: 'SCHEDULE', sourceId: 'S1' })
  })
})
