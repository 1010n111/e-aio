import { read, write } from './shared'

/** ABAC 策略与试算（P1-4 册 5.2 第 39 行）。 */
const BASE = '/iam/abac'

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

export function add(cmd, options = {}) {
  return write(BASE, 'Add', cmd, options)
}

export function up(cmd, options = {}) {
  return write(BASE, 'Up', cmd, options)
}

export function del(id, options = {}) {
  return write(BASE, 'Del', { id }, options)
}

/** 策略试算（幂等：是）：`AbacTestCmd` → `AbacTestResult`。 */
export function test(cmd, options = {}) {
  return write(BASE, 'Test', cmd, options)
}

export default { getPage, add, up, del, test }
