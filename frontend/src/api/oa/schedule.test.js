import axios from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'

import { IDEMPOTENCY_KEY_HEADER } from '@/api/codes'
import { http } from '@/api/request'
import {
  SCHEDULE_PERMISSIONS,
  deleteSchedule,
  getCalendar,
  getSchedule,
  getSchedulePage,
  normalizeCalendarQuery,
  normalizeRespondCmd,
  normalizeScheduleSave,
  normalizeScheduleQuery,
  respondSchedule,
  saveSchedule,
} from './schedule'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-oa-schedule' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('OA 日程模块', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('权限常量覆盖 5 个日程权限点', () => {
    expect(Object.values(SCHEDULE_PERMISSIONS)).toHaveLength(5)
    expect(Object.values(SCHEDULE_PERMISSIONS)).toContain('oa:schedule:respond')
  })

  it('分页查询与日历范围校验', () => {
    expect(normalizeScheduleQuery({ scope: 'team', keyword: ' 周会 ', pageNum: 2 })).toEqual({
      scope: 'TEAM',
      keyword: '周会',
      pageNum: 2,
      pageSize: 10,
    })
    expect(() => normalizeScheduleQuery({ scope: 'BAD' })).toThrow('MY/TEAM/ORG')
    const calendar = normalizeCalendarQuery({
      start: '2026-03-01T00:00:00Z',
      end: new Date('2026-03-02T00:00:00Z'),
      scope: 'MY',
      userId: '8',
    })
    expect(calendar).toEqual({
      start: '2026-03-01T00:00:00Z',
      end: '2026-03-02T00:00:00.000Z',
      scope: 'MY',
      userId: 8,
    })
    expect(() => normalizeCalendarQuery({ start: '2026-03-01T00:00:00Z' })).toThrow('start')
    expect(() =>
      normalizeCalendarQuery({ start: '2026-01-01T00:00:00Z', end: '2027-03-01T00:00:00Z' }),
    ).toThrow('366')
  })

  it('保存命令整形与响应枚举校验', () => {
    expect(
      normalizeScheduleSave({
        id: '5',
        title: ' 评审 ',
        startTime: '2026-03-01T01:00:00Z',
        endTime: '2026-03-01T02:00:00Z',
        allDay: 1,
        participantIds: ['2', 3, null],
        reminderMinutes: '15',
      }),
    ).toMatchObject({
      id: 5,
      title: '评审',
      allDay: false,
      participantIds: [2, 3],
      reminderMinutes: 15,
    })
    expect(() => normalizeScheduleSave({ title: 'x' })).toThrow('时间')
    expect(() =>
      normalizeScheduleSave({
        title: 'x',
        startTime: '2026-03-01T02:00:00Z',
        endTime: '2026-03-01T01:00:00Z',
      }),
    ).toThrow('晚于')
    expect(normalizeRespondCmd({ scheduleId: 9, response: 'accepted' })).toEqual({
      scheduleId: 9,
      response: 'ACCEPTED',
    })
    expect(() => normalizeRespondCmd({ scheduleId: 9, response: 'MAYBE' })).toThrow('ACCEPTED')
  })

  it('请求路径与幂等头：读无键、写有键', async () => {
    const reads = stubServer([])
    await getSchedulePage({})
    await getCalendar({ start: '2026-03-01T00:00:00Z', end: '2026-03-02T00:00:00Z' })
    await getSchedule(3)
    expect(reads.map((c) => c.url)).toEqual([
      '/oa/schedule/GetPage',
      '/oa/schedule/GetCalendar',
      '/oa/schedule/Get',
    ])
    expect(reads.every((c) => !c.headers[IDEMPOTENCY_KEY_HEADER])).toBe(true)

    const writes = stubServer({})
    await saveSchedule({ title: '会', startTime: '2026-03-01T01:00:00Z', endTime: '2026-03-01T02:00:00Z' })
    await deleteSchedule(3)
    await respondSchedule({ scheduleId: 3, response: 'ACCEPTED' })
    expect(writes.map((c) => c.url)).toEqual([
      '/oa/schedule/Save',
      '/oa/schedule/Delete',
      '/oa/schedule/Respond',
    ])
    expect(writes.every((c) => Boolean(c.headers[IDEMPOTENCY_KEY_HEADER]))).toBe(true)
    expect(JSON.parse(writes[1].data)).toEqual({ id: 3 })
  })
})
