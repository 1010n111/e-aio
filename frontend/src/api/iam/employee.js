import { read, write } from './shared'

const BASE = '/iam/employee'

export function getByUserId(userId) {
  return read(BASE, 'GetByUserId', { id: userId })
}

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

export function up(cmd, options = {}) {
  return write(BASE, 'Up', cmd, options)
}

export const get = getByUserId

export default { getByUserId, get, getPage, up }
