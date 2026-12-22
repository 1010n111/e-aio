import { read, write } from './shared'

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

export function batchGet(ids) {
  return read(BASE, 'BatchGet', ids)
}

export function disable(cmd, options = {}) {
  return write(BASE, 'Disable', cmd, options)
}

export function unlock(userId, reason = '', options = {}) {
  return write(BASE, 'Unlock', { userId, reason }, options)
}

export function resetPassword(userId, options = {}) {
  return write(BASE, 'ResetPassword', { userId }, options)
}

export function assignRoles(cmd, options = {}) {
  return write(BASE, 'AssignRoles', cmd, options)
}

export function revokeRoles(cmd, options = {}) {
  return write(BASE, 'RevokeRoles', cmd, options)
}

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
