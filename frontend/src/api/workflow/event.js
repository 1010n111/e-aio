import { action, query } from '@/api/request'

export const WORKFLOW_EVENT_PERMISSIONS = Object.freeze({
  list: 'workflow:event:list',
  retry: 'workflow:event:retry',
})

const BASE = '/workflow/event'

export function getEventPage(eventQuery = {}) {
  return query(`${BASE}/GetPage`, eventQuery)
}

export function retryEvent(id, options = {}) {
  return action(`${BASE}/Retry`, { id }, options)
}
