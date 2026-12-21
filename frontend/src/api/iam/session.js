import { read, write } from './shared'

/** 会话管理（P1-4 册 5.2 第 11–12 行）。 */
const BASE = '/iam/session'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

/** 强制下线（幂等：是）：`{ sessionId, reason }`，理由必填。 */
export function revoke(cmd, options = {}) {
  return write(BASE, 'Revoke', cmd, options)
}

/** 撤销某用户全部会话（后端 SessionRevokeAllCmd）。 */
export function revokeAll(cmd, options = {}) {
  return write(BASE, 'RevokeAll', cmd, options)
}

export default { getPage, revoke, revokeAll }
