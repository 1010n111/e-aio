import { read, write } from './shared'

/** 职责分离（SoD）规则与试算（P1-4 册 5.2 第 40 行）。 */
const BASE = '/iam/sod'

export function listRules() {
  return read(BASE, 'ListRules')
}

export function save(cmd, options = {}) {
  return write(BASE, 'Save', cmd, options)
}

export function del(ruleId, options = {}) {
  return write(BASE, 'Del', { ruleId }, options)
}

/** 试算：`{ userId, permissionCodes }` → `SoDCheckResultDTO`。 */
export function check(cmd) {
  return read(BASE, 'Check', cmd)
}

export function exempt(cmd, options = {}) {
  return write(BASE, 'Exempt', cmd, options)
}

export default { listRules, save, del, check, exempt }
