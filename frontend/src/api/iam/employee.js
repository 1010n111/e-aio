import { read, write } from './shared'

/** 员工任职（P1-4 册 5.2 第 29 行；敏感字段由后端字段权限裁剪/掩码）。 */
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

/** 兼容动作词导出：员工按 userId 取单条。 */
export const get = getByUserId

export default { getByUserId, get, getPage, up }
