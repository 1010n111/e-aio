import { profile } from '@/api/iam/auth'
import { listPermissions, menuTree } from '@/api/iam/permission'
import { authState, getAccessToken, getCurrentOrgId, isLoggedIn, setMenus, setPermissions, setProfile } from '@/auth/session'

let pending = null
let loadedKey = null

export function invalidateAuthContext() {
  pending = null
  loadedKey = null
  authState.permissions = []
  authState.menus = []
}

export function loadAuthContext() {
  if (!isLoggedIn()) {
    return Promise.resolve(null)
  }
  const key = `${getAccessToken() ?? ''}|${getCurrentOrgId() ?? ''}`
  if (pending && loadedKey === key) {
    return pending
  }
  loadedKey = key
  pending = Promise.allSettled([profile(), listPermissions(), menuTree()]).then(([profileResult, permResult, menuResult]) => {
    if (profileResult.status === 'fulfilled') {
      setProfile(profileResult.value?.data ?? null)
    }
    if (permResult.status === 'fulfilled') {
      setPermissions(permResult.value?.data ?? [])
    }
    if (menuResult.status === 'fulfilled') {
      setMenus(menuResult.value?.data ?? [])
    }
    return {
      profile: profileResult.status === 'fulfilled' ? profileResult.value?.data ?? null : null,
      permissions: permResult.status === 'fulfilled' ? permResult.value?.data ?? [] : [],
      menus: menuResult.status === 'fulfilled' ? menuResult.value?.data ?? [] : [],
    }
  }).finally(() => {
    pending = null
  })
  return pending
}
