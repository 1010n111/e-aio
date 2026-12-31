import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { cwd } from 'node:process'
import { createApp, h } from 'vue'
import ElementPlus from 'element-plus'
import { describe, expect, it, vi } from 'vitest'

import FilterBar from './FilterBar.vue'
import PageEmpty from './PageEmpty.vue'
import PageError from './PageError.vue'
import PageHeader from './PageHeader.vue'
import { emptyStateFor, hasActiveFilter } from './pageState'

const tokensCss = readFileSync(resolve(cwd(), 'src/styles/tokens.css'), 'utf8')

function mount(component, props = {}, slots = {}) {
  const host = document.createElement('div')
  document.body.appendChild(host)
  const app = createApp({
    render: () => h(component, props, slots),
  })
  app.use(ElementPlus)
  app.mount(host)
  return {
    host,
    unmount() {
      app.unmount()
      host.remove()
    },
  }
}

describe('共享设计令牌', () => {
  it('覆盖色板/状态色/字号/间距/圆角/阴影且不写死色值', () => {
    for (const token of [
      '--eaio-color-primary',
      '--eaio-color-success',
      '--eaio-color-warning',
      '--eaio-color-danger',
      '--eaio-text-primary',
      '--eaio-bg-page',
      '--eaio-font-md',
      '--eaio-space-4',
      '--eaio-radius-md',
      '--eaio-shadow-card',
    ]) {
      expect(tokensCss).toContain(`${token}:`)
    }
    expect(tokensCss).not.toMatch(/#[0-9a-fA-F]{3,8}\b/)
  })
})

describe('空态与错误态文案', () => {
  it('区分无数据与筛选无匹配两种下一步动作', () => {
    expect(emptyStateFor('用户', false)).toEqual({
      description: '暂无用户',
      hint: '使用页面主动作创建第一条记录',
    })
    expect(emptyStateFor('用户', true).description).toBe('没有匹配的用户')
    expect(emptyStateFor('用户', true).hint).toContain('清空筛选')
  })

  it('忽略空筛选值，保留 0 与 false 之外的有效条件', () => {
    expect(hasActiveFilter({ keyword: '', status: null, ownerId: undefined })).toBe(false)
    expect(hasActiveFilter({ keyword: '', status: 'ACTIVE' })).toBe(true)
    expect(hasActiveFilter({ ownerId: 0 })).toBe(true)
  })
})

describe('页面状态组件', () => {
  it('页内错误持久展示原因并可触发重试', () => {
    const retry = vi.fn()
    const { host, unmount } = mount(PageError, { message: '接口超时', onRetry: retry })
    expect(host.querySelector('[role="alert"]').textContent).toContain('接口超时')
    host.querySelector('.page-error__retry').click()
    expect(retry).toHaveBeenCalledTimes(1)
    unmount()
  })

  it('筛选区固定查询→重置顺序并在加载中锁定重置', () => {
    const query = vi.fn()
    const reset = vi.fn()
    const { host, unmount } = mount(FilterBar, { loading: true, onQuery: query, onReset: reset })
    const buttons = [...host.querySelectorAll('.filter-bar button')]
    expect(buttons.map((button) => button.textContent.trim())).toEqual(['查询', '重置'])
    expect(buttons[0].classList.contains('is-loading')).toBe(true)
    expect(buttons[1].disabled).toBe(true)
    unmount()
  })

  it('标题与空态组件渲染标题、说明和下一步提示', () => {
    const header = mount(PageHeader, { title: '用户管理' })
    expect(header.host.querySelector('.page-header__title').textContent).toBe('用户管理')
    header.unmount()
    const empty = mount(PageEmpty, { description: '暂无用户', hint: '新增用户' })
    expect(empty.host.textContent).toContain('暂无用户')
    expect(empty.host.textContent).toContain('新增用户')
    empty.unmount()
  })
})
