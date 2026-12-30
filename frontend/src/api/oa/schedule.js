import {
  integerList,
  normalizePage,
  oaAction,
  oaQuery,
  optionalInstant,
  optionalText,
  positiveInteger,
  requireEnum,
  requirePositive,
} from './shared'

export const SCHEDULE_PERMISSIONS = Object.freeze({
  list: 'oa:schedule:list',
  create: 'oa:schedule:create',
  edit: 'oa:schedule:edit',
  delete: 'oa:schedule:delete',
  respond: 'oa:schedule:respond',
})

export const SCHEDULE_SCOPES = Object.freeze(['MY', 'TEAM', 'ORG'])
export const SCHEDULE_RESPONSES = Object.freeze(['ACCEPTED', 'DECLINED', 'TENTATIVE'])
export const SCHEDULE_STATUSES = Object.freeze(['DRAFT', 'CONFIRMED', 'CANCELLED'])
export const SCHEDULE_VISIBILITIES = Object.freeze(['PRIVATE', 'TEAM', 'ORG'])

const CALENDAR_MAX_SPAN_MS = 366 * 24 * 60 * 60 * 1000
const BASE = '/oa/schedule'

export function normalizeScheduleQuery(input = {}) {
  const body = {}
  const status = optionalText(input.status)
  if (status !== undefined) {
    body.status = status
  }
  const scope = optionalText(input.scope)
  if (scope !== undefined) {
    body.scope = requireEnum(scope, SCHEDULE_SCOPES, '日程范围仅支持 MY/TEAM/ORG')
  }
  const keyword = optionalText(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeCalendarQuery(input = {}) {
  const start = optionalInstant(input.start)
  const end = optionalInstant(input.end)
  if (start === undefined || end === undefined) {
    throw new Error('日历查询缺少 start 或 end')
  }
  const startMs = Date.parse(start)
  const endMs = Date.parse(end)
  if (!Number.isFinite(startMs) || !Number.isFinite(endMs) || endMs <= startMs) {
    throw new Error('日历查询时间范围不合法')
  }
  if (endMs - startMs > CALENDAR_MAX_SPAN_MS) {
    throw new Error('日历查询跨度不能超过 366 天')
  }
  const body = { start, end }
  const scope = optionalText(input.scope)
  if (scope !== undefined) {
    body.scope = requireEnum(scope, SCHEDULE_SCOPES, '日程范围仅支持 MY/TEAM/ORG')
  }
  const userId = positiveInteger(input.userId)
  if (userId !== undefined) {
    body.userId = userId
  }
  return body
}

export function normalizeScheduleSave(input = {}) {
  const title = optionalText(input.title)
  if (title === undefined) {
    throw new Error('日程标题不能为空')
  }
  const startTime = optionalInstant(input.startTime)
  const endTime = optionalInstant(input.endTime)
  if (startTime === undefined || endTime === undefined) {
    throw new Error('日程开始/结束时间不能为空')
  }
  const startMs = Date.parse(startTime)
  const endMs = Date.parse(endTime)
  if (!Number.isFinite(startMs) || !Number.isFinite(endMs)) {
    throw new Error('日程开始/结束时间格式不合法')
  }
  if (endMs <= startMs) {
    throw new Error('日程结束时间必须晚于开始时间')
  }
  const body = {
    title,
    startTime,
    endTime,
    allDay: input.allDay === true,
  }
  const id = positiveInteger(input.id)
  if (id !== undefined) {
    body.id = id
  }
  const description = optionalText(input.description)
  if (description !== undefined) {
    body.description = description
  }
  const location = optionalText(input.location)
  if (location !== undefined) {
    body.location = location
  }
  const visibility = optionalText(input.visibility)
  if (visibility !== undefined) {
    body.visibility = requireEnum(visibility, SCHEDULE_VISIBILITIES, '日程可见性不合法')
  }
  const reminderMinutes = positiveInteger(input.reminderMinutes)
  if (reminderMinutes !== undefined) {
    body.reminderMinutes = reminderMinutes
  }
  const participantIds = integerList(input.participantIds)
  if (participantIds !== undefined) {
    body.participantIds = participantIds
  }
  return body
}

export function normalizeRespondCmd(input = {}) {
  const scheduleId = requirePositive(input.scheduleId, '响应邀请缺少 scheduleId')
  const response = requireEnum(input.response, SCHEDULE_RESPONSES, '响应状态仅支持 ACCEPTED/DECLINED/TENTATIVE')
  return { scheduleId, response }
}

export function getSchedulePage(query = {}) {
  return oaQuery(BASE, 'GetPage', normalizeScheduleQuery(query))
}

export function getCalendar(query = {}) {
  return oaQuery(BASE, 'GetCalendar', normalizeCalendarQuery(query))
}

export function getSchedule(id) {
  const scheduleId = requirePositive(id, '日程详情缺少 id')
  return oaQuery(BASE, 'Get', { id: scheduleId })
}

export function saveSchedule(cmd, options = {}) {
  return oaAction(BASE, 'Save', normalizeScheduleSave(cmd), options)
}

export function deleteSchedule(id, options = {}) {
  const scheduleId = requirePositive(id, '删除日程缺少 id')
  return oaAction(BASE, 'Delete', { id: scheduleId }, options)
}

export function respondSchedule(cmd, options = {}) {
  return oaAction(BASE, 'Respond', normalizeRespondCmd(cmd), options)
}
