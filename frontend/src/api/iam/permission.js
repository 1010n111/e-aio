import { read, write } from './shared'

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

export function check(permissionCode) {
  return read(BASE, 'Check', { permissionCode })
}

export function checkAll(codes) {
  return read(BASE, 'CheckAll', { codes })
}

export function listPermissions() {
  return read(BASE, 'ListPermissions')
}

export function menuTree() {
  return read(BASE, 'MenuTree')
}

export default { getPage, tree, add, up, del, check, checkAll, listPermissions, menuTree }
