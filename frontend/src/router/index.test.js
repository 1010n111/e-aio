import { beforeEach, describe, expect, it, vi } from 'vitest'

import { createMemoryHistory } from 'vue-router'

vi.mock('@/api/iam/auth', () => ({
  profile: vi.fn(),
  logout: vi.fn(),
}))
vi.mock('@/api/iam/permission', () => ({
  listPermissions: vi.fn(),
  menuTree: vi.fn(),
}))

import { profile } from '@/api/iam/auth'
import { listPermissions, menuTree } from '@/api/iam/permission'
import { authExpiry } from '@/api/request'
import { invalidateAuthContext } from '@/auth/bootstrap'
import { authState, clearLogin, setPermissions, setTokens } from '@/auth/session'
import { buildDynamicRoutes, createAppRouter, FORBIDDEN_PATH } from '@/router'

const demoLoaders = {
  '/src/views/dynamic/demo/DemoView.vue': () => Promise.resolve({ default: { name: 'DemoView' } }),
}
const createTestRouter = () => createAppRouter(demoLoaders, createMemoryHistory())

const demoMenu = [
  {
    code: 'platform:param:list',
    name: '平台菜单',
    routePath: '/platform/param',
    children: [{ code: 'dynamic:demo:list', name: '动态页面', routePath: '/dynamic/demo' }],
  },
  { code: 'unknown:view:list', name: '无视图菜单', routePath: '/unknown/view' },
]

function login(permissions = [], menus = []) {
  setTokens({ accessToken: 'token-test' })
  setPermissions(permissions)
  listPermissions.mockResolvedValue({ data: permissions })
  menuTree.mockResolvedValue({ data: menus })
}

beforeEach(() => {
  clearLogin()
  invalidateAuthContext()
  vi.clearAllMocks()
  profile.mockResolvedValue({ data: { username: 'admin' } })
  listPermissions.mockResolvedValue({ data: [] })
  menuTree.mockResolvedValue({ data: [] })
})

describe('menuTree 动态业务路由与权限守卫', () => {
  it('从菜单树扁平化路径生成路由并过滤无视图菜单', () => {
    const generated = buildDynamicRoutes(demoMenu, demoLoaders)
    expect(generated.map((route) => route.name)).toEqual(['dynamic-platform-param', 'dynamic-dynamic-demo'])
    expect(generated[0].meta).toMatchObject({
      title: '平台菜单',
      permission: 'platform:param:list',
      dynamic: true,
    })
    expect(generated[1].meta).toMatchObject({
      title: '动态页面',
      permission: 'dynamic:demo:list',
      dynamic: true,
    })
  })

  it('登录后按 menuTree 注入动态路由，重复导航不重复添加，清理后不可达', async () => {
    login(['dynamic:demo:list'], demoMenu)
    const router = createTestRouter()

    await router.push('/dynamic/demo')
    expect(router.currentRoute.value.path).toBe('/dynamic/demo')
    expect(router.currentRoute.value.name).toBe('dynamic-dynamic-demo')
    expect(router.hasRoute('dynamic-dynamic-demo')).toBe(true)

    await router.push('/platform/param')
    await router.push('/dynamic/demo')
    expect(router.getRoutes().filter((route) => route.name === 'dynamic-dynamic-demo')).toHaveLength(1)

    router.clearDynamicRoutes()
    expect(router.hasRoute('dynamic-dynamic-demo')).toBe(false)
    expect(router.resolve('/dynamic/demo').name).toBe('not-found')
    clearLogin()
    invalidateAuthContext()
    await router.push('/iam/session')
    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('菜单树权限码优先于静态 meta，无权限跳转 403；菜单树为空时静态路由兜底', async () => {
    login(['dynamic:demo:list'], demoMenu)
    const router = createTestRouter()

    await router.push('/platform/param')
    expect(router.currentRoute.value.path).toBe(FORBIDDEN_PATH)
    expect(router.permissionFor('/platform/param')).toBe('platform:param:list')

    const fallbackRouter = createTestRouter()
    authState.permissions = ['platform:param:list']
    listPermissions.mockResolvedValue({ data: ['platform:param:list'] })
    await fallbackRouter.push('/platform/param')
    expect(fallbackRouter.currentRoute.value.path).toBe('/platform/param')
    expect(menuTree).toHaveBeenCalled()
  })

  it('10401 统一清登录并跳 #/login，未登录访问受保护页面回登录页', async () => {
    login(['platform:param:list'], demoMenu)
    const router = createTestRouter()
    await router.push('/platform/param')
    expect(router.currentRoute.value.path).toBe('/platform/param')

    authExpiry.reset()
    authExpiry.handle()
    expect(authState.loggedIn).toBe(false)
    expect(window.location.hash).toBe('#/login')
    await router.push('/login')
    expect(router.currentRoute.value.path).toBe('/login')

    expect(menuTree).toHaveBeenCalled()

    await router.push('/iam/session')
    expect(router.currentRoute.value.path).toBe('/login')
  })
})
