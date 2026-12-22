import { read, write } from './shared'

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

export function check(cmd) {
  return read(BASE, 'Check', cmd)
}

export function exempt(cmd, options = {}) {
  return write(BASE, 'Exempt', cmd, options)
}

export default { listRules, save, del, check, exempt }
