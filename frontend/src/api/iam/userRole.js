import { write } from './shared'

/**
 * 用户-角色 / 角色-用户 分配（P1-4 册 5.2 第 27、31 行）。
 * 与 `user.js` / `role.js` 的同名动作指向同一后端端点，单独成文件便于「角色分配」页面只依赖本文件。
 */
const USER_BASE = '/iam/user'
const ROLE_BASE = '/iam/role'

/** 给用户分配角色（`/iam/user/AssignRoles`，SoD 校验点 1）。 */
export function assignRoles(cmd, options = {}) {
  return write(USER_BASE, 'AssignRoles', cmd, options)
}

/** 回收用户角色（`/iam/user/RevokeRoles`）。 */
export function revokeRoles(cmd, options = {}) {
  return write(USER_BASE, 'RevokeRoles', cmd, options)
}

/** 按角色批量分配用户（`/iam/role/AssignUsers`，SoD 校验点 1）。 */
export function assignUsers(cmd, options = {}) {
  return write(ROLE_BASE, 'AssignUsers', cmd, options)
}

export default { assignRoles, revokeRoles, assignUsers }
