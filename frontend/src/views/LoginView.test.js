import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'

vi.mock('element-plus', () => ({
  ElMessage: {
    info: vi.fn(),
    error: vi.fn(),
    success: vi.fn(),
    warning: vi.fn(),
  },
}))

vi.mock('@/api/iam/auth', () => ({
  captcha: vi.fn(),
  enabledSsoProviders: vi.fn((providers) => providers ?? []),
  exchangeSsoCode: vi.fn(),
  login: vi.fn(),
  mfaVerify: vi.fn(),
  saml2SsoUrl: vi.fn((code) => `/api/saml2/sso?configCode=${encodeURIComponent(code)}`),
  ssoProviders: vi.fn(),
}))

import { ElMessage } from 'element-plus'
import { exchangeSsoCode, saml2SsoUrl, ssoProviders } from '@/api/iam/auth'
import LoginView from './LoginView.vue'

let host
let app
let router

async function flush() {
  await Promise.resolve()
  await nextTick()
  await Promise.resolve()
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

async function mountLogin(initialUrl = '/login') {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: LoginView },
      { path: '/', component: { template: '<div>home</div>' } },
    ],
  })
  await router.push(initialUrl)
  await router.isReady()
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp({ template: '<router-view />' })
  app.use(router)
  app.mount(host)
  await flush()
}

beforeEach(() => {
  vi.clearAllMocks()
  ssoProviders.mockResolvedValue({
    data: [
      { code: 'saml-corp', name: '企业 SSO', protocol: 'SAML2', enabled: true },
      { code: 'oidc-corp', name: 'OIDC', protocol: 'OIDC', enabled: true },
    ],
  })
  exchangeSsoCode.mockResolvedValue({
    data: { accessToken: 'access-saml', refreshToken: 'refresh-saml', tokenType: 'Bearer' },
  })
})

afterEach(() => {
  app?.unmount()
  host?.remove()
  document.body.innerHTML = ''
})

describe('LoginView SAML2 登录入口', () => {
  it('SAML2 按钮跳转到 /api/saml2/sso?configCode=...，OIDC 按钮保持提示', async () => {
    await mountLogin()
    const buttons = [...host.querySelectorAll('.login__sso-button')]
    expect(buttons.map((button) => button.textContent.trim())).toEqual([
      '企业 SSO（SAML2）',
      'OIDC（OIDC）',
    ])

    buttons[0].click()
    expect(saml2SsoUrl).toHaveBeenCalledWith('saml-corp')
    expect(ElMessage.info).not.toHaveBeenCalled()

    buttons[1].click()
    expect(ElMessage.info).toHaveBeenCalledWith('OIDC（OIDC）单点登录回调尚未接入，请联系管理员')
  })

  it('带 ssoCode 的路由仅交换一次并存储令牌跳转，随后清理一次性参数', async () => {
    await mountLogin('/login?ssoCode=one-time-code')
    expect(exchangeSsoCode).toHaveBeenCalledTimes(1)
    expect(exchangeSsoCode).toHaveBeenCalledWith('one-time-code')
    expect(router.currentRoute.value.path).toBe('/')
    expect(router.currentRoute.value.query.ssoCode).toBeUndefined()
  })

  it('ssoError 内联展示且不发起交换', async () => {
    await mountLogin('/login?ssoError=21054')
    expect(exchangeSsoCode).not.toHaveBeenCalled()
    expect(host.textContent).toContain('21054')
    expect(router.currentRoute.value.query.ssoError).toBeUndefined()
  })

  it('ssoCode 交换失败时清理参数并内联展示，不重复交换', async () => {
    exchangeSsoCode.mockRejectedValue({ code: 21052, message: '断言已使用' })
    await mountLogin('/login?ssoCode=expired-code')
    await flush()
    expect(exchangeSsoCode).toHaveBeenCalledTimes(1)
    expect(host.textContent).toContain('21052')
    expect(router.currentRoute.value.query.ssoCode).toBeUndefined()
    expect(router.currentRoute.value.path).toBe('/login')
  })
})
