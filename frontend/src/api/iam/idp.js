import { read, write } from './shared'

const BASE = '/iam/idp'

export function listSso(query = {}) {
  return read(BASE, 'ListSso', query)
}

export function saveSso(cmd, options = {}) {
  return write(BASE, 'SaveSso', cmd, options)
}

export function delSso(id, options = {}) {
  return write(BASE, 'DelSso', { id }, options)
}

export function testSso(cmd, options = {}) {
  return write(BASE, 'TestSso', cmd, options)
}

export function listLdap(query = {}) {
  return read(BASE, 'ListLdap', query)
}

export function saveLdap(cmd, options = {}) {
  return write(BASE, 'SaveLdap', cmd, options)
}

export function delLdap(id, options = {}) {
  return write(BASE, 'DelLdap', { id }, options)
}

export function syncLdap(id, options = {}) {
  return write(BASE, 'SyncLdap', { id }, options)
}

export default {
  listSso,
  saveSso,
  delSso,
  testSso,
  listLdap,
  saveLdap,
  delLdap,
  syncLdap,
}
