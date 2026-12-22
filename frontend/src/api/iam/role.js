import { read, write } from './shared'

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

export function assignPermissions(cmd, options = {}) {
  return write(BASE, 'AssignPermissions', cmd, options)
}

export function assignUsers(cmd, options = {}) {
  return write(BASE, 'AssignUsers', cmd, options)
}

export function inheritedRoles(id) {
  return read(BASE, 'InheritedRoles', { id })
}

export default { get, getPage, add, up, del, assignPermissions, assignUsers, inheritedRoles }
