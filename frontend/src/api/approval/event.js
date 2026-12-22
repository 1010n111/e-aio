import { action, query } from '@/api/request'

export const APPROVAL_EVENT_PERMISSIONS = Object.freeze({
  list: 'approval:event:list',
  retry: 'approval:event:retry',
})

const BASE = '/approval/event'

export function getEventPage(eventQuery = {}) {
  return query(`${BASE}/GetPage`, eventQuery)
}

export function retryEvent(id, options = {}) {
  return action(`${BASE}/Retry`, { id }, options)
}
