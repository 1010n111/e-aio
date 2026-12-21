import { read, write } from './shared'

/** 权限点与菜单（P1-4 册 5.2 第 33–35 行）。 */
const BASE = '/iam/permission'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

export function tree(query = {}) {
  return read(BASE, 'Tree', query)
}

export function add(cmd, options = {}) {
  return write(BASE, 'Add', cmd, options)
}

export function up(cmd, options = {}) {
  return write(BASE, 'Up', cmd, options)
}

export function del(id, options = {}) {
  return write(BASE, 'Del', { id }, options)
}

/** 当前用户是否拥有某权限码。 */
export function check(permissionCode) {
  return read(BASE, 'Check', { permissionCode })
}

/** 当前用户是否同时拥有多个权限码。 */
export function checkAll(codes) {
  return read(BASE, 'CheckAll', { codes })
}

/** 当前用户的权限码集合（登录即可）。 */
export function listPermissions() {
  return read(BASE, 'ListPermissions')
}

/** 当前用户的菜单树（登录即可；空树表示无可用菜单）。 */
export function menuTree() {
  return read(BASE, 'MenuTree')
}

export default { getPage, tree, add, up, del, check, checkAll, listPermissions, menuTree }
