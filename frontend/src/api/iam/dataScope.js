import { read, write } from './shared'

const BASE = '/iam/dataScope'

export function rules(query = {}) {
  return read(BASE, 'Rules', query)
}

export function save(cmd, options = {}) {
  return write(BASE, 'Save', cmd, options)
}

export function del(ruleId, options = {}) {
  return write(BASE, 'Del', { ruleId }, options)
}

export function resource(query = {}) {
  return read(BASE, 'Resource', query)
}

export function resourceSave(cmd, options = {}) {
  return write(BASE, 'ResourceSave', cmd, options)
}

export default { rules, save, del, resource, resourceSave }
