import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

const JOB_BASE = '/platform/job'
const JOB_RUN_BASE = '/platform/jobRun'


export const JOB_NOT_FOUND = 20020

export const JOB_RUNNING = 20021

export const JOB_CRON_INVALID = 20022

export const JOB_HANDLER_NOT_REGISTERED = 20023

export const JOB_DISABLED = 20024

export const JOB_TIMEOUT = 20025

export const JOB_RUN_STATUSES = Object.freeze(['RUNNING', 'SUCCESS', 'FAILED', 'TIMEOUT', 'RETRYING', 'SKIPPED'])

export const JOB_TRIGGER_TYPES = Object.freeze(['CRON', 'MANUAL', 'RETRY'])

export const JOB_RUN_RETRYABLE = Object.freeze(['FAILED', 'TIMEOUT', 'SUCCESS', 'SKIPPED'])

export const JOB_PERMISSIONS = Object.freeze({
  list: 'platform:job:list',
  get: 'platform:job:get',
  add: 'platform:job:add',
  up: 'platform:job:up',
  del: 'platform:job:del',
  run: 'platform:job:run',
})

const MIN_PAGE_SIZE = 1
const MAX_PAGE_SIZE = 200
const DEFAULT_PAGE_SIZE = 20

export const JOB_CODE_MAX_LENGTH = 64
export const JOB_NAME_MAX_LENGTH = 128
export const HANDLER_CODE_MAX_LENGTH = 128
export const CRON_MAX_LENGTH = 64
export const REMARK_MAX_LENGTH = 255

export const RETRY_MAX_LIMIT = 10

export const DEFAULT_TIMEOUT_SECONDS = 300
export const DEFAULT_RETRY_MAX = 3
export const DEFAULT_BACKOFF_SECONDS = 30

function optional(value) {
  const text = typeof value === 'string' ? value.trim() : value
  return text === undefined || text === null || text === '' ? undefined : text
}

function intOr(value, fallback) {
  const parsed = Math.trunc(Number(value))
  return Number.isFinite(parsed) ? parsed : fallback
}

function pageOf(input = {}) {
  return {
    pageNum: Math.max(1, Math.trunc(Number(input.pageNum) || 1)),
    pageSize: Math.min(MAX_PAGE_SIZE, Math.max(MIN_PAGE_SIZE, Math.trunc(Number(input.pageSize) || DEFAULT_PAGE_SIZE))),
  }
}

function statusOf(value) {
  const text = optional(value)
  return text !== undefined && JOB_RUN_STATUSES.includes(text) ? text : undefined
}

export function normalizeJobQuery(input = {}) {
  const body = { ...pageOf(input) }
  const jobCode = optional(input.jobCode)
  if (jobCode !== undefined) {
    body.jobCode = jobCode
  }
  if (input.enabled === true || input.enabled === false) {
    body.enabled = input.enabled
  }
  return body
}

export function normalizeJobRunQuery(input = {}) {
  const body = { ...pageOf(input) }
  const jobCode = optional(input.jobCode)
  if (jobCode !== undefined) {
    body.jobCode = jobCode
  }
  const status = statusOf(input.status)
  if (status !== undefined) {
    body.status = status
  }
  const startFrom = optional(input.startFrom)
  if (startFrom !== undefined) {
    body.startFrom = startFrom
  }
  const startTo = optional(input.startTo)
  if (startTo !== undefined) {
    body.startTo = startTo
  }
  return body
}

export function parseParamText(text) {
  const raw = optional(text)
  if (raw === undefined) {
    return null
  }
  let parsed
  try {
    parsed = JSON.parse(raw)
  } catch {
    throw new Error('任务参数必须是合法 JSON 对象，例如 {"days":"90"}')
  }
  if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error('任务参数必须是 JSON 对象（键 → 值），不能是数组或标量')
  }
  const params = {}
  for (const [key, value] of Object.entries(parsed)) {
    params[key] = typeof value === 'string' ? value : String(value)
  }
  return params
}

export function formatParams(params) {
  if (!params || Object.keys(params).length === 0) {
    return ''
  }
  return JSON.stringify(params, null, 2)
}

export function normalizeJobSaveCmd(input = {}) {
  const params = typeof input.params === 'string' ? parseParamText(input.params) : (input.params ?? null)
  const body = {
    jobCode: typeof input.jobCode === 'string' ? input.jobCode.trim() : input.jobCode,
    jobName: typeof input.jobName === 'string' ? input.jobName.trim() : input.jobName,
    handlerCode: typeof input.handlerCode === 'string' ? input.handlerCode.trim() : input.handlerCode,
    cron: typeof input.cron === 'string' ? input.cron.trim() : input.cron,
    params,
    enabled: input.enabled !== false,
    timeoutSeconds: intOr(input.timeoutSeconds, DEFAULT_TIMEOUT_SECONDS),
    retryMax: Math.min(RETRY_MAX_LIMIT, Math.max(0, intOr(input.retryMax, DEFAULT_RETRY_MAX))),
    backoffSeconds: Math.max(0, intOr(input.backoffSeconds, DEFAULT_BACKOFF_SECONDS)),
    allowConcurrent: input.allowConcurrent === true,
  }
  const remark = optional(input.remark)
  if (remark !== undefined) {
    body.remark = remark
  }
  const version = Number(optional(input.version))
  body.version = Number.isFinite(version) ? Math.trunc(version) : null
  return body
}

export function getPage(jobQuery) {
  return query(`${JOB_BASE}/GetPage`, normalizeJobQuery(jobQuery))
}

export function get(jobCode) {
  return query(`${JOB_BASE}/Get`, { jobCode })
}

export function add(cmd, options = {}) {
  return action(`${JOB_BASE}/Add`, normalizeJobSaveCmd(cmd), options)
}

export function up(cmd, options = {}) {
  return action(`${JOB_BASE}/Up`, normalizeJobSaveCmd(cmd), options)
}

export function del(jobCode, version, options = {}) {
  return action(`${JOB_BASE}/Del`, { jobCode, version }, options)
}

export function run(jobCode, params = null, options = {}) {
  const body = { jobCode }
  if (params && Object.keys(params).length > 0) {
    body.params = params
  }
  return action(`${JOB_BASE}/Run`, body, options)
}

export function pause(jobCode, options = {}) {
  return action(`${JOB_BASE}/Pause`, { jobCode }, options)
}

export function resume(jobCode, options = {}) {
  return action(`${JOB_BASE}/Resume`, { jobCode }, options)
}

export function getRunPage(runQuery) {
  return query(`${JOB_RUN_BASE}/GetPage`, normalizeJobRunQuery(runQuery))
}

export function getRun(runId) {
  return query(`${JOB_RUN_BASE}/Get`, { runId })
}

export function retryRun(runId, options = {}) {
  return action(`${JOB_RUN_BASE}/Retry`, { runId }, options)
}

export const job = Object.freeze({
  getPage,
  get,
  add,
  up,
  del,
  run,
  pause,
  resume,
})

export const jobRun = Object.freeze({
  getPage: getRunPage,
  get: getRun,
  retry: retryRun,
})

const CODE_HINTS = Object.freeze({
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001），这是前端问题：请重新提交一次',
  [DATA_CONFLICT]: '该记录已被他人修改或任务编码已存在（code=10003）：请刷新后用最新版本重试',
  [FORBIDDEN_CODE]: '无权限（code=10403）：后端按权限点拒绝，请联系管理员分配 platform:job:* 权限',
  [JOB_NOT_FOUND]: '任务或运行记录不存在（code=20020）：可能已被删除，请刷新列表',
  [JOB_RUNNING]: '任务正在执行（code=20021）：未允许并发的任务不能重复触发；可到运行日志看进度，或稍后重试',
  [JOB_CRON_INVALID]: 'Cron 表达式非法（code=20022）：必须是 6 段 Spring 表达式（秒 分 时 日 月 周），不支持 Quartz 的 ? / L / W / #',
  [JOB_HANDLER_NOT_REGISTERED]: '处理点未注册（code=20023）：可执行点只能来自代码里注册的 JobHandler，编码写错或该能力尚未发版',
  [JOB_DISABLED]: '任务已停用（code=20024）：停用后既不会按 cron 触发，也拒绝手动触发；只想临时停 cron 用「暂停」',
  [JOB_TIMEOUT]: '任务执行超时（code=20025）：已中断并进入重试判定；要放宽请调大 timeoutSeconds',
})

export function describeWriteFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}

export const RUN_STATUS_LABELS = Object.freeze({
  RUNNING: '执行中',
  SUCCESS: '成功',
  FAILED: '失败',
  TIMEOUT: '超时',
  RETRYING: '待重投',
  SKIPPED: '已跳过',
})

export const TRIGGER_TYPE_LABELS = Object.freeze({
  CRON: '定时触发',
  MANUAL: '手动触发',
  RETRY: '失败重试',
})
