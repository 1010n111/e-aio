import { read, write } from './shared'

const BASE = '/iam/abac'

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

export function test(cmd, options = {}) {
  return write(BASE, 'Test', cmd, options)
}

export default { getPage, add, up, del, test }
