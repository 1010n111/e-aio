import { read, write } from './shared'

/** 角色与继承（P1-4 册 5.2 第 30–32 行）。 */
const BASE = '/iam/role'

export function get(id) {
  return read(BASE, 'Get', { id })
}

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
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

/** 角色权限点（含 effect=REVOKE 覆盖）：`{ roleId, permissionIds }`。 */
export function assignPermissions(cmd, options = {}) {
  return write(BASE, 'AssignPermissions', cmd, options)
}

/** 按角色批量分配用户：`{ roleId, userIds, orgScopeId, startAt, endAt }`。 */
export function assignUsers(cmd, options = {}) {
  return write(BASE, 'AssignUsers', cmd, options)
}

/** 继承链（含有效权限合并结果）。 */
export function inheritedRoles(id) {
  return read(BASE, 'InheritedRoles', { id })
}

export default { get, getPage, add, up, del, assignPermissions, assignUsers, inheritedRoles }
