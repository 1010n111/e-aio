import { read, write } from './shared'

const BASE = '/iam/contact'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

export function exportContacts(cmd = {}, options = {}) {
  return write(BASE, 'Export', cmd, options)
}

export default { getPage, exportContacts }
