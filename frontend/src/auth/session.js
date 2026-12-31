import { reactive } from 'vue'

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

export function setCurrentOrgId(orgId) {
  const next = orgId === null || orgId === undefined || orgId === '' ? null : Number(orgId)
  if (next === authState.orgId) {
    return
  }
  authState.orgId = next
  writeStorage(ORG_KEY, next)
  invalidateOrgScopedCache()
}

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

export function redirectToLogin() {
  if (typeof window === 'undefined') {
    return
  }
  if (window.location.hash !== `#${LOGIN_PATH}`) {
    window.location.hash = `#${LOGIN_PATH}`
  }
}
