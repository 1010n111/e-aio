import { action, query } from '@/api/request'

const BASE = '/iam/position'

export function get(id) {
  return query(`${BASE}/Get`, { id })
}

export function getPage(params = {}) {
  return query(`${BASE}/GetPage`, { pageNum: 1, pageSize: 20, ...params })
}

export function add(cmd, options = {}) {
  return action(`${BASE}/Add`, cmd, options)
}

export function up(cmd, options = {}) {
  return action(`${BASE}/Up`, cmd, options)
}

export function del(id, options = {}) {
  return action(`${BASE}/Del`, { id }, options)
}

export function assign(cmd, options = {}) {
  return action(`${BASE}/Assign`, cmd, options)
}

export function unassign(cmd, options = {}) {
  return action(`${BASE}/Unassign`, cmd, options)
}
