import { read, write } from './shared'

/** 通讯录（P1-4 册 5.2 第 43 行，3.13）。 */
const BASE = '/iam/contact'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

/** 通讯录导出（幂等：是）：走 Excel 任务，返回任务 ID，由调用方轮询进度。 */
export function exportContacts(cmd = {}, options = {}) {
  return write(BASE, 'Export', cmd, options)
}

export default { getPage, exportContacts }
