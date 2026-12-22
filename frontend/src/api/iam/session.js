import { read, write } from './shared'

const BASE = '/iam/session'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

export function revoke(cmd, options = {}) {
  return write(BASE, 'Revoke', cmd, options)
}

export function revokeAll(cmd, options = {}) {
  return write(BASE, 'RevokeAll', cmd, options)
}

export default { getPage, revoke, revokeAll }
