import { beforeEach, describe, expect, it, vi } from 'vitest'
import axios from 'axios'

import { http } from '@/api/request'
import {
  STATS_ERROR_CODES,
  describeStatsFailure,
  getStats,
  normalizeStatsQuery,
} from '@/api/approval/stats'

function stubServer(data) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-stats' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('审批统计请求模块', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('查询整形：空条件省略、组织取整、时间转 ISO', () => {
    expect(
      normalizeStatsQuery({
        bizType: ' expense ',
        defKey: ' ',
        orgId: '7',
        from: new Date('2026-01-01T00:00:00Z'),
        to: '2026-02-01T00:00:00Z',
      }),
    ).toEqual({
      bizType: 'expense',
      orgId: 7,
      from: '2026-01-01T00:00:00.000Z',
      to: '2026-02-01T00:00:00Z',
    })
    expect(normalizeStatsQuery({ orgId: '' })).toEqual({})
  })

  it('统计查询以 POST 请求 /approval/stats/Get 并带回数据', async () => {
    const payload = { totalStarted: 3, approved: 2, pending: 1, overdue: 0, byDefinition: [] }
    const captured = stubServer(payload)

    const result = await getStats({
      bizType: 'expense',
      from: '2026-01-01T00:00:00Z',
      to: '2026-01-31T00:00:00Z',
    })

    expect(result).toEqual({ data: payload, message: '成功', traceId: 't-stats' })
    expect(captured).toHaveLength(1)
    expect(captured[0].url).toBe('/approval/stats/Get')
    expect(captured[0].method).toBe('post')
    expect(JSON.parse(captured[0].data)).toEqual({
      bizType: 'expense',
      from: '2026-01-01T00:00:00Z',
      to: '2026-01-31T00:00:00Z',
    })
  })

  it('错误码给出可读提示', () => {
    expect(describeStatsFailure({ code: STATS_ERROR_CODES.RANGE_TOO_LARGE })).toContain('24012')
    expect(describeStatsFailure({ code: STATS_ERROR_CODES.VIEW_DENIED })).toContain('24013')
    expect(describeStatsFailure({ code: 999, message: 'x', traceId: 't' })).toBe('x（code=999，traceId=t）')
  })
})
