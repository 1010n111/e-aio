import { read, write } from './shared'

/** 用户管理（P1-4 册 5.2 第 23–28 行）。 */
const BASE = '/iam/user'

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

/** 批量取用户摘要：body 为 id 数组。 */
export function batchGet(ids) {
  return read(BASE, 'BatchGet', ids)
}

/** 停用/启用：`{ userId, disabled, reason }`。 */
export function disable(cmd, options = {}) {
  return write(BASE, 'Disable', cmd, options)
}

/** 解锁：`{ userId, disabled: false, reason }`（清 fail_count/locked_until）。 */
export function unlock(userId, reason = '', options = {}) {
  return write(BASE, 'Unlock', { userId, reason }, options)
}

/** 管理员重置口令（幂等：是），返回一次性初始口令。 */
export function resetPassword(userId, options = {}) {
  return write(BASE, 'ResetPassword', { userId }, options)
}

/** 角色分配/回收（SoD 校验点 1）：`{ userId, roleIds, orgScopeId, startAt, endAt }`。 */
export function assignRoles(cmd, options = {}) {
  return write(BASE, 'AssignRoles', cmd, options)
}

export function revokeRoles(cmd, options = {}) {
  return write(BASE, 'RevokeRoles', cmd, options)
}

/** 多组织挂载变更（SoD 校验点 2）：`{ userId, orgId, primaryOrg, positionId }`。 */
export function assignOrg(cmd, options = {}) {
  return write(BASE, 'AssignOrg', cmd, options)
}

export function unassignOrg(cmd, options = {}) {
  return write(BASE, 'UnassignOrg', cmd, options)
}

export default {
  get,
  getPage,
  add,
  up,
  del,
  batchGet,
  disable,
  unlock,
  resetPassword,
  assignRoles,
  revokeRoles,
  assignOrg,
  unassignOrg,
}
