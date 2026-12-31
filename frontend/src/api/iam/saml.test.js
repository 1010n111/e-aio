import { beforeEach, describe, expect, it } from 'vitest'
import axios from 'axios'

import { http, IDEMPOTENCY_KEY_HEADER, authExpiry } from '@/api/request'
import { getAccessToken, getRefreshToken } from '@/auth/session'
import { exchangeSsoCode, enabledSsoProviders, saml2SsoUrl } from '@/api/iam/auth'

function stubServer(data = null) {
  const captured = []
  http.defaults.adapter = async (config) => {
    captured.push(config)
    return {
      data: { code: 0, message: '成功', data, traceId: 't-1' },
      status: 200,
      statusText: 'OK',
      headers: new axios.AxiosHeaders(),
      config,
    }
  }
  return captured
}

describe('SAML2 令牌换取 API 封装', () => {
  beforeEach(() => {
    localStorage.clear()
    authExpiry.reset()
    stubServer()
  })

  it('exchangeSsoCode POST 到 /api/iam/auth/SsoExchange 且不带幂等键', async () => {
    const captured = stubServer({
      accessToken: 'access-saml',
      refreshToken: 'refresh-saml',
      tokenType: 'Bearer',
      orgId: 1,
    })

    await exchangeSsoCode('one-time-code')

    expect(captured).toHaveLength(1)
    expect(`${captured[0].baseURL ?? ''}${captured[0].url}`).toBe('/api/iam/auth/SsoExchange')
    expect(captured[0].method).toBe('post')
    expect(captured[0].headers[IDEMPOTENCY_KEY_HEADER]).toBeUndefined()
    expect(JSON.parse(captured[0].data)).toEqual({ ssoCode: 'one-time-code' })
    expect(getAccessToken()).toBe('access-saml')
    expect(getRefreshToken()).toBe('refresh-saml')
  })

  it('enabledSsoProviders 保留 SAML2 协议入口', () => {
    expect(enabledSsoProviders([
      { code: 'corp', name: '企业 IdP', protocol: 'SAML2', enabled: true },
      { code: 'oidc', name: 'OIDC', protocol: 'OIDC', enabled: true },
      { code: 'off', name: '停用', protocol: 'SAML2', enabled: false },
    ]).map((item) => item.code)).toEqual(['corp', 'oidc'])
  })

  it('saml2SsoUrl 生成 SP 单点登录入口地址', () => {
    expect(saml2SsoUrl('saml-corp')).toBe('/api/saml2/sso?configCode=saml-corp')
    expect(saml2SsoUrl('a b')).toBe('/api/saml2/sso?configCode=a%20b')
  })
})
