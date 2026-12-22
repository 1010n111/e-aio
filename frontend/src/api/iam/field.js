import { read, write } from './shared'

const BASE = '/iam/field'

export function list(query = {}) {
  return read(BASE, 'List', query)
}

export function save(cmd, options = {}) {
  return write(BASE, 'Save', cmd, options)
}

export function del(target, options = {}) {
  return write(BASE, 'Del', typeof target === 'object' && target !== null ? target : { id: target }, options)
}

export default { list, save, del }
