import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  MEETING_PERMISSIONS,
  bookMeeting,
  cancelMeeting,
  deleteRoom,
  getMeeting,
  getMeetingPage,
  getMeetingTimeline,
  getMinutes,
  getRoomPage,
  normalizeBookCmd,
  normalizeMeetingQuery,
  normalizeMinutesSave,
  normalizeRoomSave,
  normalizeTimelineQuery,
  publishMinutes,
  saveMinutes,
  saveRoom,
} from './meeting'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-oa-meeting' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('OA 会议与纪要模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限常量覆盖 8 个会议权限点', () => {
    expect(Object.values(MEETING_PERMISSIONS)).toHaveLength(8)
    expect(Object.values(MEETING_PERMISSIONS)).toContain('oa:meeting:minutes')
    expect(Object.values(MEETING_PERMISSIONS)).toContain('oa:meetingRoom:delete')
  })

  it('会议室与会议查询整形', () => {
    expect(normalizeRoomSave({ code: 'A-1', name: ' 一号会议室 ', capacity: '12' })).toEqual({
      code: 'A-1',
      name: '一号会议室',
      capacity: 12,
    })
    expect(() => normalizeRoomSave({ code: 'A-1' })).toThrow('名称')
    expect(normalizeMeetingQuery({ scope: 'all', keyword: '评审', pageNum: 3 })).toEqual({
      scope: 'ALL',
      keyword: '评审',
      pageNum: 3,
      pageSize: 10,
    })
    expect(() => normalizeMeetingQuery({ scope: 'BAD' })).toThrow('ORGANIZED')
    expect(normalizeTimelineQuery({ roomId: '2', date: '2026-03-01' })).toEqual({
      roomId: 2,
      date: '2026-03-01',
    })
    expect(() => normalizeTimelineQuery({ roomId: 2, date: '2026/03/01' })).toThrow('YYYY-MM-DD')
  })

  it('预定与纪要命令整形', () => {
    expect(
      normalizeBookCmd({
        roomId: 2,
        title: ' 周会 ',
        startTime: '2026-03-01T01:00:00Z',
        endTime: '2026-03-01T02:00:00Z',
        attendeeIds: ['4', 5],
      }),
    ).toMatchObject({ roomId: 2, title: '周会', attendeeIds: [4, 5] })
    expect(() =>
      normalizeBookCmd({ roomId: 2, title: 'x', startTime: 'a', endTime: 'b' }),
    ).toThrow('时间')
    expect(
      normalizeMinutesSave({
        bookingId: 9,
        content: '讨论结论',
        actionItems: [{ content: ' 跟进 ', assigneeId: '7', dueDate: '2026-03-05' }, { content: '' }],
      }),
    ).toEqual({
      bookingId: 9,
      content: '讨论结论',
      actionItems: [{ content: '跟进', assigneeId: 7, dueDate: '2026-03-05' }],
    })
  })

  it('请求路径与幂等头：查询无键，写入有键', async () => {
    const reads = stubServer({ records: [] })
    await getRoomPage({})
    await getMeetingPage({})
    await getMeeting(1)
    await getMeetingTimeline({ roomId: 1, date: '2026-03-01' })
    await getMinutes(1)
    expect(reads.map((c) => c.url)).toEqual([
      '/oa/meetingRoom/GetPage',
      '/oa/meeting/GetPage',
      '/oa/meeting/Get',
      '/oa/meeting/GetTimeline',
      '/oa/meetingMinutes/Get',
    ])
    expect(reads.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)

    const writes = stubServer({})
    await saveRoom({ code: 'A', name: 'A室' })
    await deleteRoom(1)
    await bookMeeting({ roomId: 1, title: '会', startTime: '2026-03-01T01:00:00Z', endTime: '2026-03-01T02:00:00Z' })
    await cancelMeeting(1)
    await saveMinutes({ bookingId: 1, content: 'x' })
    await publishMinutes(1)
    expect(writes.map((c) => c.url)).toEqual([
      '/oa/meetingRoom/Save',
      '/oa/meetingRoom/Delete',
      '/oa/meeting/Book',
      '/oa/meeting/Cancel',
      '/oa/meetingMinutes/Save',
      '/oa/meetingMinutes/Publish',
    ])
    expect(writes.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
  })
})
