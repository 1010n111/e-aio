import { read, write } from './shared'

/** 字段级权限矩阵（P1-4 册 5.2 第 38 行）。 */
const BASE = '/iam/field'

/** 字段权限列表：`{ resourceCode, roleId }`。 */
export function list(query = {}) {
  return read(BASE, 'List', query)
}

/** 保存字段权限（支持单条或 `items` 批量）。 */
export function save(cmd, options = {}) {
  return write(BASE, 'Save', cmd, options)
}

export function del(target, options = {}) {
  return write(BASE, 'Del', typeof target === 'object' && target !== null ? target : { id: target }, options)
}

export default { list, save, del }
