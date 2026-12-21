import { reactive } from 'vue'

/** 登录页路径（与路由一致）。 */
export const LOGIN_PATH = '/login'

const STORAGE_KEY = 'eaio.loggedIn'
const TOKEN_KEY = 'eaio.accessToken'
const REFRESH_KEY = 'eaio.refreshToken'
const ORG_KEY = 'eaio.orgId'
const PROFILE_KEY = 'eaio.profile'

function readStorage(key) {
  try {
    return globalThis.localStorage?.getItem(key) ?? null
  } catch {
    return null
  }
}

function writeStorage(key, value) {
  try {
    if (value === null || value === undefined) {
      globalThis.localStorage?.removeItem(key)
    } else {
      globalThis.localStorage?.setItem(key, String(value))
    }
  } catch {
    // 隐私模式下 localStorage 不可用：内存态仍然有效
  }
}

function readJson(key) {
  const raw = readStorage(key)
  if (!raw) {
    return null
  }
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

const initialToken = readStorage(TOKEN_KEY)

/**
 * 登录态（P1 iam 落地）：
 * - token/refreshToken 与当前组织落 localStorage，刷新页面后仍可恢复；
 * - profile/permissions/menus 放内存（页面刷新后由 Profile/ListPermissions/MenuTree 重新拉取）；
 * - 组织切换后的组织相关本地缓存由 `invalidateOrgScopedCache()` 清空（页面可订阅 `orgScopeEpoch`）。
 */
export const authState = reactive({
  loggedIn: Boolean(initialToken) || readStorage(STORAGE_KEY) === '1',
  accessToken: initialToken ?? null,
  refreshToken: readStorage(REFRESH_KEY),
  orgId: readStorage(ORG_KEY) ? Number(readStorage(ORG_KEY)) : null,
  profile: readJson(PROFILE_KEY),
  permissions: [],
  menus: [],
  orgScopeEpoch: 0,
})

export function isLoggedIn() {
  return Boolean(getAccessToken()) || authState.loggedIn || readStorage(STORAGE_KEY) === '1'
}

/** 占位登录沿用（P0 测试/兼容）：只立"已登录"标记，不发令牌。 */
export function markLoggedIn() {
  authState.loggedIn = true
  writeStorage(STORAGE_KEY, '1')
}

export function getAccessToken() {
  return authState.accessToken ?? readStorage(TOKEN_KEY)
}

export function getRefreshToken() {
  return authState.refreshToken ?? readStorage(REFRESH_KEY)
}

/** 登录/刷新成功：写入令牌与（可选）组织上下文。 */
export function setTokens(tokens = {}) {
  if (tokens.accessToken !== undefined) {
    authState.accessToken = tokens.accessToken ?? null
    writeStorage(TOKEN_KEY, tokens.accessToken ?? null)
  }
  if (tokens.refreshToken !== undefined) {
    authState.refreshToken = tokens.refreshToken ?? null
    writeStorage(REFRESH_KEY, tokens.refreshToken ?? null)
  }
  if (tokens.orgId !== undefined && tokens.orgId !== null) {
    authState.orgId = Number(tokens.orgId)
    writeStorage(ORG_KEY, authState.orgId)
  }
  if (tokens.accessToken) {
    markLoggedIn()
  }
}

export function getCurrentOrgId() {
  const value = authState.orgId ?? readStorage(ORG_KEY)
  return value === null || value === undefined || value === '' ? null : Number(value)
}

/** 切换当前组织：更新持久化 orgId 并清空依赖组织的本地缓存。 */
export function setCurrentOrgId(orgId) {
  const next = orgId === null || orgId === undefined || orgId === '' ? null : Number(orgId)
  if (next === authState.orgId) {
    return
  }
  authState.orgId = next
  writeStorage(ORG_KEY, next)
  invalidateOrgScopedCache()
}

/** 清空依赖组织的本地缓存（角色/组织树等页面级缓存可监听 epoch 重新加载）。 */
export function invalidateOrgScopedCache() {
  authState.orgScopeEpoch += 1
}

export function setProfile(profile) {
  authState.profile = profile ?? null
  writeStorage(PROFILE_KEY, profile ? JSON.stringify(profile) : null)
}

export function getProfile() {
  return authState.profile ?? readJson(PROFILE_KEY)
}

export function setPermissions(permissions) {
  authState.permissions = Array.isArray(permissions) ? [...permissions] : []
}

export function getPermissions() {
  return authState.permissions
}

export function setMenus(menus) {
  authState.menus = Array.isArray(menus) ? [...menus] : []
}

export function getMenus() {
  return authState.menus
}

/** 权限判定：`*` / `*:*:*` 视为超级管理员。权限点仅控制展示，后端仍独立判定。 */
export function hasPermission(required) {
  const codes = Array.isArray(required) ? required : [required]
  if (codes.length === 0) {
    return true
  }
  const owned = authState.permissions
  if (owned.includes('*') || owned.includes('*:*:*')) {
    return true
  }
  return codes.some((code) => owned.includes(code))
}

/** 是否有任意一个权限点（`hasAnyPermission` 与 `hasPermission` 同义，保留语义化入口）。 */
export function hasAnyPermission(required) {
  return hasPermission(required)
}

export function clearLogin() {
  authState.loggedIn = false
  authState.accessToken = null
  authState.refreshToken = null
  authState.orgId = null
  authState.profile = null
  authState.permissions = []
  authState.menus = []
  writeStorage(STORAGE_KEY, null)
  writeStorage(TOKEN_KEY, null)
  writeStorage(REFRESH_KEY, null)
  writeStorage(ORG_KEY, null)
  writeStorage(PROFILE_KEY, null)
}

/**
 * 登录失效时跳登录页。用 location 跳转而不是 router：请求层不依赖路由实例，
 * 这样它在任何入口（含单测）都能工作，也不会形成 router → request → router 的循环依赖。
 */
export function redirectToLogin() {
  if (typeof window === 'undefined') {
    return
  }
  if (window.location.pathname !== LOGIN_PATH) {
    window.location.assign(LOGIN_PATH)
  }
}
