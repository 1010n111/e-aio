import { describe, expect, it } from 'vitest'

import {
  QUICK_ENTRY_MAX_COUNT,
  formatInstant,
  normalizeQuickEntryDraft,
  sectionLabel,
  visibleQuickEntries,
} from './workbench-utils'

describe('工作台视图辅助函数', () => {
  it('区块标签和快捷入口上限符合设计', () => {
    expect(QUICK_ENTRY_MAX_COUNT).toBe(12)
    expect(sectionLabel('notices')).toBe('公告预览')
    expect(sectionLabel('unknown')).toBe('unknown')
  })

  it('按权限过滤快捷入口，空权限码视为可见', () => {
    const entries = [
      { id: 1, route: '/oa/todo' },
      { id: 2, route: '/iam/user', permission: 'iam:user:list' },
    ]
    expect(visibleQuickEntries(entries, () => false).map((entry) => entry.id)).toEqual([1])
    expect(visibleQuickEntries(entries, () => true).map((entry) => entry.id)).toEqual([1, 2])
    expect(visibleQuickEntries(null, () => true)).toEqual([])
  })

  it('草稿整形：去空白、保留有效 id、省略空可选项', () => {
    expect(normalizeQuickEntryDraft([
      { id: 3, name: ' 待办 ', icon: ' ', route: ' /oa/todo ', permission: ' oa:todo:list ' },
      { name: '公告', route: '/platform/notice' },
    ])).toEqual([
      { id: 3, name: '待办', route: '/oa/todo', permission: 'oa:todo:list' },
      { name: '公告', route: '/platform/notice' },
    ])
  })

  it('时间格式化对空值与非法值安全', () => {
    expect(formatInstant(null)).toBe('')
    expect(formatInstant('not-a-date')).toBe('')
    expect(formatInstant('2026-12-31T09:00:00Z')).not.toBe('')
  })
})
