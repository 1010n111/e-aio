import { read, write } from './shared'

/** 事件发件箱查询与死信重投（P1-4 册 5.2 第 44 行，运维端点）。 */
const BASE = '/iam/event'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

/** 重投死信（幂等：是）：`{ eventId }`。 */
export function retry(eventId, options = {}) {
  return write(BASE, 'Retry', { eventId }, options)
}

export default { getPage, retry }
