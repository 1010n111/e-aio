import { action, query } from '@/api/request'
import { authExpiry } from '@/api/request'
import {
  getRefreshToken,
  setTokens,
} from '@/auth/session'
import { REFRESH_TOKEN_INVALID, read, write } from './shared'

/** 认证与当前用户（P1-4 册 5.2 第 1–10 行；`/api` 由 request baseURL 承载）。 */
const BASE = '/iam/auth'

/** 账号密码登录：返回 `TokenDTO`；`mfaRequired=true` 时需继续调用 `mfaVerify`。 */
export async function login(cmd) {
  const res = await query(`${BASE}/Login`, cmd)
  if (res.data && res.data.mfaRequired !== true) {
    storeTokens(res.data)
  }
  return res
}

/** 验证码（登录失败达阈值后后端要求）：`captchaId` + base64 图片。 */
export function captcha() {
  return read(BASE, 'Captcha')
}

/** 刷新令牌（一次性轮换）：成功写入新令牌；21006 说明 refresh 已被使用/失效，清登录态跳登录。 */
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

/** 登出（幂等：是）：撤销当前会话。 */
export function logout(options = {}) {
  return action(`${BASE}/Logout`, { refreshToken: getRefreshToken() }, options)
}

/** 改密（幂等：是）：成功后保留当前会话、撤销其他会话。 */
export function changePassword(cmd, options = {}) {
  return write(BASE, 'ChangePassword', cmd, options)
}

/** 当前用户信息 + 可切换组织列表（登录即可）。 */
export function profile() {
  return read(BASE, 'Profile')
}

/** 生成 TOTP 秘钥与 otpauth URI（未生效，幂等列 —）。 */
export function mfaEnroll() {
  return read(BASE, 'MfaEnroll')
}

/** 校验一次 TOTP 码并激活 MFA（幂等：是），返回恢复码。 */
export function mfaEnrollConfirm(cmd, options = {}) {
  return write(BASE, 'MfaEnrollConfirm', cmd, options)
}

/** MFA 登录挑战：`mfaChallengeId` + `totpCode` 换取令牌（幂等列 —）。 */
export async function mfaVerify(cmd) {
  const res = await query(`${BASE}/MfaVerify`, cmd)
  if (res.data && res.data.mfaRequired !== true) {
    storeTokens(res.data)
  }
  return res
}

/** 管理员重置某用户 MFA（幂等：是）。 */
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
  refresh,
  logout,
  changePassword,
  profile,
  mfaEnroll,
  mfaEnrollConfirm,
  mfaVerify,
  mfaReset,
}
