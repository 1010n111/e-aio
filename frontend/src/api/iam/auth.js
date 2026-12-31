import { action, query } from '@/api/request'
import { authExpiry } from '@/api/request'
import {
  getRefreshToken,
  setTokens,
} from '@/auth/session'
import { REFRESH_TOKEN_INVALID, read, write } from './shared'

const BASE = '/iam/auth'

export async function login(cmd) {
  const res = await query(`${BASE}/Login`, cmd)
  if (res.data && res.data.mfaRequired !== true) {
    storeTokens(res.data)
  }
  return res
}

export function captcha() {
  return read(BASE, 'Captcha')
}

export function ssoProviders() {
  return read(BASE, 'SsoProviders')
}

export function enabledSsoProviders(providers) {
  return (providers ?? []).filter(
    (provider) => provider?.enabled !== false && (provider?.protocol === 'OIDC' || provider?.protocol === 'SAML2'),
  ).map((provider) => ({
    code: provider.code,
    name: provider.name,
    protocol: provider.protocol,
    domain: provider.domain,
  }))
}

export function saml2SsoUrl(code) {
  return `/api/saml2/sso?configCode=${encodeURIComponent(code)}`
}

export async function exchangeSsoCode(ssoCode) {
  const res = await query(`${BASE}/SsoExchange`, { ssoCode })
  if (res.data) {
    storeTokens(res.data)
  }
  return res
}

export async function refresh(refreshToken = getRefreshToken()) {
  try {
    const res = await query(`${BASE}/Refresh`, { refreshToken })
    if (res.data) {
      storeTokens(res.data)
    }
    return res
  } catch (error) {
    if (error?.code === REFRESH_TOKEN_INVALID) {
      authExpiry.handle()
    }
    throw error
  }
}

export function logout(options = {}) {
  return action(`${BASE}/Logout`, { refreshToken: getRefreshToken() }, options)
}

export function changePassword(cmd, options = {}) {
  return write(BASE, 'ChangePassword', cmd, options)
}

export function profile() {
  return read(BASE, 'Profile')
}

export function mfaEnroll() {
  return read(BASE, 'MfaEnroll')
}

export function mfaEnrollConfirm(cmd, options = {}) {
  return write(BASE, 'MfaEnrollConfirm', cmd, options)
}

export async function mfaVerify(cmd) {
  const res = await query(`${BASE}/MfaVerify`, cmd)
  if (res.data && res.data.mfaRequired !== true) {
    storeTokens(res.data)
  }
  return res
}

export function mfaReset(cmd, options = {}) {
  return write(BASE, 'MfaReset', cmd, options)
}

function storeTokens(data) {
  setTokens({
    accessToken: data.accessToken,
    refreshToken: data.refreshToken,
    orgId: data.orgId ?? undefined,
  })
  authExpiry.reset()
}

export default {
  login,
  captcha,
  ssoProviders,
  enabledSsoProviders,
  saml2SsoUrl,
  exchangeSsoCode,
  refresh,
  logout,
  changePassword,
  profile,
  mfaEnroll,
  mfaEnrollConfirm,
  mfaVerify,
  mfaReset,
}
