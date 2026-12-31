import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

import { describe, expect, it, vi } from 'vitest'

import { EMPLOYEE_PERMISSIONS, POSITION_PERMISSIONS } from './permissions'
import { add, assign, del, get, getPage, unassign, up } from './position'
import { enabledSsoProviders, ssoProviders } from './auth'
import { authState } from '@/auth/session'
import { hasPermi } from '@/directives/hasPermi'

vi.mock('@/api/request', () => ({
  action: vi.fn(() => Promise.resolve({ data: {} })),
  query: vi.fn(() => Promise.resolve({ data: {} })),
}))

import { action, query } from '@/api/request'

const currentDir = dirname(fileURLToPath(import.meta.url))
const backend = resolve(currentDir, '../../../../backend/e-aio/e-aio-iam/src/main')

function readBackend(relativePath) {
  return readFileSync(resolve(backend, relativePath), 'utf8')
}

describe('iam 岗位/员工 API 路径与幂等约定', () => {
  it('读接口走 query，写接口走 action 并携带幂等键', async () => {
    await get(42)
    await getPage({ keyword: '经理' })
    expect(query).toHaveBeenNthCalledWith(1, '/iam/position/Get', { id: 42 })
    expect(query).toHaveBeenNthCalledWith(2, '/iam/position/GetPage', { pageNum: 1, pageSize: 20, keyword: '经理' })

    await add({ code: 'MGR', name: '经理' })
    await up({ id: 1, code: 'MGR', name: '经理' })
    await del(1)
    await assign({ orgId: 2, positionId: 1, headcount: 3, status: 'ENABLED' })
    await unassign({ orgId: 2, positionId: 1 })
    expect(action.mock.calls.map(([path]) => path)).toEqual([
      '/iam/position/Add',
      '/iam/position/Up',
      '/iam/position/Del',
      '/iam/position/Assign',
      '/iam/position/Unassign',
    ])
    expect(action.mock.calls.every(([, , options]) => options?.idempotencyKey !== null)).toBe(true)
  })

  it('SSO 展示列表走公开只读入口并仅保留启用的 OIDC/SAML 条目', async () => {
    await ssoProviders()
    expect(query).toHaveBeenCalledWith('/iam/auth/SsoProviders', {})

    const providers = [
      { code: 'oidc-1', name: '企业 OIDC', protocol: 'OIDC', domain: 'corp.example.com', clientSecretCipher: 'secret' },
      { code: 'saml-1', name: '企业 SAML', protocol: 'SAML2', domain: 'corp.example.com' },
      { code: 'ldap-1', name: ' LDAP', protocol: 'LDAP', enabled: true },
      { code: 'oidc-off', name: '停用', protocol: 'OIDC', enabled: false },
    ]
    const enabled = enabledSsoProviders(providers)
    expect(enabled.map((item) => item.code)).toEqual(['oidc-1', 'saml-1'])
    expect(enabled.every((item) => !('clientSecretCipher' in item))).toBe(true)
  })
})

describe('iam 岗位/员工权限码一致性', () => {
  it('前端权限常量与 V14 权限种子及后端 @PreAuthorize 逐字一致', () => {
    const sql = readBackend('resources/db/migration/iam/V14__seed_baseline.sql')
    const seedCodes = new Set(
      [...sql.matchAll(/'(iam:(?:position|employee):[a-z]+)'/g)].map((match) => match[1]),
    )
    const controllers = [
      'java/com/eaio/iam/infrastructure/web/PositionController.java',
      'java/com/eaio/iam/infrastructure/web/EmployeeController.java',
    ].map(readBackend).join('\n')
    const controllerCodes = new Set(
      [...controllers.matchAll(/hasAuthority\('(iam:(?:position|employee):[a-z]+)'\)/g)].map((match) => match[1]),
    )

    const frontendCodes = Object.values(POSITION_PERMISSIONS).concat(Object.values(EMPLOYEE_PERMISSIONS)).sort()
    expect([...new Set(frontendCodes)]).toHaveLength(6)
    expect(frontendCodes).toEqual([...seedCodes].sort())
    expect(frontendCodes).toEqual([...controllerCodes].sort())
  })

  it('v-hasPermi 在无对应权限时移除按钮，在持有权限时保留按钮', () => {
    const host = document.createElement('div')
    const button = document.createElement('button')
    host.appendChild(button)
    document.body.appendChild(host)

    authState.permissions = ['iam:position:list']
    hasPermi.mounted(button, { value: [POSITION_PERMISSIONS.add] })
    expect(button.parentNode).toBeNull()

    const allowed = document.createElement('button')
    host.appendChild(allowed)
    authState.permissions = [POSITION_PERMISSIONS.add]
    hasPermi.mounted(allowed, { value: [POSITION_PERMISSIONS.add] })
    expect(allowed.parentNode).toBe(host)
    document.body.removeChild(host)
  })
})
