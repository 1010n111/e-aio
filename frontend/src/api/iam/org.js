import { read, write } from './shared'

const BASE = '/iam/org'

export function get(id) {
  return read(BASE, 'Get', { id })
}

export function getPage(query = {}) {
  return read(BASE, 'GetPage', query)
}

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

export function move(cmd, options = {}) {
  return write(BASE, 'Move', cmd, options)
}

export function transition(cmd, options = {}) {
  return write(BASE, 'Transition', cmd, options)
}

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
