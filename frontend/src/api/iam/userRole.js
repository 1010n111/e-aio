import { write } from './shared'

const USER_BASE = '/iam/user'
const ROLE_BASE = '/iam/role'

export function assignRoles(cmd, options = {}) {
  return write(USER_BASE, 'AssignRoles', cmd, options)
}

export function revokeRoles(cmd, options = {}) {
  return write(USER_BASE, 'RevokeRoles', cmd, options)
}

export function assignUsers(cmd, options = {}) {
  return write(ROLE_BASE, 'AssignUsers', cmd, options)
}

export default { assignRoles, revokeRoles, assignUsers }
