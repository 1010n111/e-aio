import { read, write } from './shared'

/** 数据行级权限规则与资源登记（P1-4 册 5.2 第 36–37 行）。 */
const BASE = '/iam/dataScope'

/** 查询规则：`{ roleId }` 或 `{ userId }` 二选一。 */
export function rules(query = {}) {
  return read(BASE, 'Rules', query)
}

export function save(cmd, options = {}) {
  return write(BASE, 'Save', cmd, options)
}

export function del(ruleId, options = {}) {
  return write(BASE, 'Del', { ruleId }, options)
}

/** 资源白名单登记查询（唯一开关）。 */
export function resource(query = {}) {
  return read(BASE, 'Resource', query)
}

export function resourceSave(cmd, options = {}) {
  return write(BASE, 'ResourceSave', cmd, options)
}

export default { rules, save, del, resource, resourceSave }
