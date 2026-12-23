import { query } from '@/api/request'

export const WORKFLOW_STATS_PERMISSIONS = Object.freeze({
  view: 'workflow:stats:view',
})

export function getWorkflowStats(statsQuery = {}) {
  return query('/workflow/stats/Get', statsQuery)
}
