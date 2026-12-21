import { read, write } from './shared'

/** 组织节点（P1-4 册 5.2 第 13–20 行）。 */
const BASE = '/iam/org'

export function get(id) {
  return read(BASE, 'Get', { id })
}

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

/** 组织树：`{ rootId, depth }`，depth 必填（1..6，默认 3）。 */
export function tree(params = {}) {
  return read(BASE, 'Tree', { depth: 3, ...params })
}

export function children(id) {
  return read(BASE, 'Children', { id })
}

export function descendants(id) {
  return read(BASE, 'Descendants', { id })
}

export function subtreeIds(id) {
  return read(BASE, 'SubtreeIds', { id })
}

export function pathOf(id) {
  return read(BASE, 'PathOf', { id })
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

/** 移动子树：`{ nodeId, newParentId, sortOrder }`（21011 成环 / 21016 过大 / 21017 超深）。 */
export function move(cmd, options = {}) {
  return write(BASE, 'Move', cmd, options)
}

/** 生命周期流转：`{ nodeId, targetState, reason }`。 */
export function transition(cmd, options = {}) {
  return write(BASE, 'Transition', cmd, options)
}

/** 注销影响面预览（只读）。 */
export function deregisterPreview(id) {
  return read(BASE, 'DeregisterPreview', { id })
}

export default {
  get,
  getPage,
  tree,
  children,
  descendants,
  subtreeIds,
  pathOf,
  add,
  up,
  del,
  move,
  transition,
  deregisterPreview,
}
