import { read, write } from './shared'

const BASE = '/iam/event'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

export function retry(eventId, options = {}) {
  return write(BASE, 'Retry', { eventId }, options)
}

export default { getPage, retry }
