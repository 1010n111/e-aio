import { action, query } from '@/api/request'

const BASE = '/portal'

export const QUICK_ENTRY_PERMISSION = 'portal:quickEntry:manage'

export function getWorkbench() {
  return query(`${BASE}/workbench/Get`, {})
}

export function getQuickEntries() {
  return query(`${BASE}/quickEntry/GetList`, {})
}

export function saveQuickEntries(entries, options = {}) {
  return action(`${BASE}/quickEntry/Save`, entries ?? [], options)
}

export function deleteQuickEntry(id, options = {}) {
  return action(`${BASE}/quickEntry/Delete`, { id }, options)
}
