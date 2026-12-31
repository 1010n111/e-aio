import { describe, expect, it } from 'vitest'

import { FALLBACK_MENUS, resolveStageLabel, visibleMenuItems } from './menu'

const menuTree = [
  {
    code: 'platform:param:list',
    name: '参数管理',
    routePath: '/platform/param',
    children: [{ code: 'dynamic:demo:list', name: '动态页面', routePath: '/dynamic/demo' }],
  },
]

describe('菜单兜底与动态头部标签', () => {
  it('兜底菜单覆盖 platform 八页与个人中心入口', () => {
    const paths = FALLBACK_MENUS.map((item) => item.path)
    expect(paths).toEqual(expect.arrayContaining([
      '/platform/param',
      '/platform/dict',
      '/platform/job',
      '/platform/file',
      '/platform/excelTask',
      '/platform/notice',
      '/platform/template',
      '/platform/monitor',
      '/iam/session',
      '/iam/mfa',
    ]))
  })

  it('按当前路由/菜单树计算头部模块标签，不硬编码 IAM', () => {
    expect(resolveStageLabel('/iam/org', menuTree)).toBe('IAM · 身份与权限')
    expect(resolveStageLabel('/platform/param', menuTree)).toBe('平台服务')
    expect(resolveStageLabel('/dynamic/demo', menuTree)).toBe('动态页面')
    expect(resolveStageLabel('/unknown/page', menuTree)).toBe('工作台')
  })

  it('菜单树优先，空菜单树时按权限过滤兜底菜单', () => {
    expect(visibleMenuItems(menuTree, []).map((item) => item.path)).toEqual(['/platform/param', '/dynamic/demo'])
    const fallback = visibleMenuItems([], ['platform:dict:list']).map((item) => item.path)
    expect(fallback).toContain('/platform/dict')
    expect(fallback).toContain('/iam/mfa')
    expect(fallback).not.toContain('/platform/param')
  })
})
