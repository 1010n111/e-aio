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

export const MEETING_PERMISSIONS = Object.freeze({
  list: 'oa:meeting:list',
  roomList: 'oa:meetingRoom:list',
  roomCreate: 'oa:meetingRoom:create',
  roomEdit: 'oa:meetingRoom:edit',
  roomDelete: 'oa:meetingRoom:delete',
  book: 'oa:meeting:book',
  cancel: 'oa:meeting:cancel',
  minutes: 'oa:meeting:minutes',
})

export const MEETING_SCOPES = Object.freeze(['ORGANIZED', 'PARTICIPATED', 'ALL'])
export const ROOM_STATUSES = Object.freeze(['ENABLED', 'DISABLED'])
export const BOOKING_STATUSES = Object.freeze(['BOOKED', 'CANCELLED', 'FINISHED'])

const ROOM_BASE = '/oa/meetingRoom'
const MEETING_BASE = '/oa/meeting'
const MINUTES_BASE = '/oa/meetingMinutes'
const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/

export function normalizeRoomQuery(input = {}) {
  const body = {}
  const keyword = optionalText(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  const status = optionalText(input.status)
  if (status !== undefined) {
    body.status = status
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeRoomSave(input = {}) {
  const code = optionalText(input.code)
  if (code === undefined) {
    throw new Error('会议室编码不能为空')
  }
  const name = optionalText(input.name)
  if (name === undefined) {
    throw new Error('会议室名称不能为空')
  }
  const body = { code, name }
  const id = positiveInteger(input.id)
  if (id !== undefined) {
    body.id = id
  }
  const orgId = positiveInteger(input.orgId)
  if (orgId !== undefined) {
    body.orgId = orgId
  }
  const capacity = positiveInteger(input.capacity)
  if (capacity !== undefined) {
    body.capacity = capacity
  }
  const location = optionalText(input.location)
  if (location !== undefined) {
    body.location = location
  }
  const equipment = optionalText(input.equipment)
  if (equipment !== undefined) {
    body.equipment = equipment
  }
  const status = optionalText(input.status)
  if (status !== undefined) {
    body.status = requireEnum(status, ROOM_STATUSES, '会议室状态仅支持 ENABLED/DISABLED')
  }
  return body
}

export function normalizeMeetingQuery(input = {}) {
  const body = {}
  const scope = optionalText(input.scope)
  if (scope !== undefined) {
    body.scope = requireEnum(scope, MEETING_SCOPES, '会议范围仅支持 ORGANIZED/PARTICIPATED/ALL')
  }
  const status = optionalText(input.status)
  if (status !== undefined) {
    body.status = status
  }
  const keyword = optionalText(input.keyword)
  if (keyword !== undefined) {
    body.keyword = keyword
  }
  return { ...body, ...normalizePage(input) }
}

export function normalizeTimelineQuery(input = {}) {
  const roomId = requirePositive(input.roomId, '时间线查询缺少 roomId')
  const date = optionalText(input.date)
  if (date === undefined || !DATE_PATTERN.test(date)) {
    throw new Error('时间线日期格式应为 YYYY-MM-DD')
  }
  return { roomId, date }
}

export function normalizeBookCmd(input = {}) {
  const roomId = requirePositive(input.roomId, '预定会议缺少 roomId')
  const title = optionalText(input.title)
  if (title === undefined) {
    throw new Error('会议主题不能为空')
  }
  const startTime = optionalInstant(input.startTime)
  const endTime = optionalInstant(input.endTime)
  if (startTime === undefined || endTime === undefined) {
    throw new Error('会议开始/结束时间不能为空')
  }
  const startMs = Date.parse(startTime)
  const endMs = Date.parse(endTime)
  if (!Number.isFinite(startMs) || !Number.isFinite(endMs)) {
    throw new Error('会议开始/结束时间格式不合法')
  }
  if (endMs <= startMs) {
    throw new Error('会议结束时间必须晚于开始时间')
  }
  const body = { roomId, title, startTime, endTime }
  const attendeeIds = integerList(input.attendeeIds)
  if (attendeeIds !== undefined) {
    body.attendeeIds = attendeeIds
  }
  const remark = optionalText(input.remark)
  if (remark !== undefined) {
    body.remark = remark
  }
  return body
}

export function normalizeMinutesSave(input = {}) {
  const bookingId = requirePositive(input.bookingId, '会议纪要缺少 bookingId')
  const content = optionalText(input.content) ?? ''
  const actionItems = Array.isArray(input.actionItems)
    ? input.actionItems
        .map((item) => {
          if (!item || typeof item !== 'object') {
            return null
          }
          const actionContent = optionalText(item.content)
          if (actionContent === undefined) {
            return null
          }
          const normalized = { content: actionContent }
          const assigneeId = positiveInteger(item.assigneeId)
          if (assigneeId !== undefined) {
            normalized.assigneeId = assigneeId
          }
          const dueDate = optionalText(item.dueDate)
          if (dueDate !== undefined) {
            normalized.dueDate = dueDate
          }
          return normalized
        })
        .filter((item) => item !== null)
    : []
  return { bookingId, content, actionItems }
}

export function getRoomPage(query = {}) {
  return oaQuery(ROOM_BASE, 'GetPage', normalizeRoomQuery(query))
}

export function saveRoom(cmd, options = {}) {
  return oaAction(ROOM_BASE, 'Save', normalizeRoomSave(cmd), options)
}

export function deleteRoom(id, options = {}) {
  const roomId = requirePositive(id, '删除会议室缺少 id')
  return oaAction(ROOM_BASE, 'Delete', { id: roomId }, options)
}

export function getMeetingPage(query = {}) {
  return oaQuery(MEETING_BASE, 'GetPage', normalizeMeetingQuery(query))
}

export function getMeeting(id) {
  const bookingId = requirePositive(id, '会议详情缺少 id')
  return oaQuery(MEETING_BASE, 'Get', { id: bookingId })
}

export function getMeetingTimeline(query = {}) {
  return oaQuery(MEETING_BASE, 'GetTimeline', normalizeTimelineQuery(query))
}

export function bookMeeting(cmd, options = {}) {
  return oaAction(MEETING_BASE, 'Book', normalizeBookCmd(cmd), options)
}

export function cancelMeeting(id, options = {}) {
  const bookingId = requirePositive(id, '取消会议缺少 id')
  return oaAction(MEETING_BASE, 'Cancel', { id: bookingId }, options)
}

export function getMinutes(bookingId) {
  const id = requirePositive(bookingId, '会议纪要缺少 bookingId')
  return oaQuery(MINUTES_BASE, 'Get', { bookingId: id })
}

export function saveMinutes(cmd, options = {}) {
  return oaAction(MINUTES_BASE, 'Save', normalizeMinutesSave(cmd), options)
}

export function publishMinutes(bookingId, options = {}) {
  const id = requirePositive(bookingId, '发布纪要缺少 bookingId')
  return oaAction(MINUTES_BASE, 'Publish', { bookingId: id }, options)
}
