import { DATA_CONFLICT, FORBIDDEN_CODE, IDEMPOTENCY_KEY_MISSING } from '@/api/codes'
import { action, query } from '@/api/request'

export const IAM_PERMISSION_DENIED = 21031
export const TENANT_CONTEXT_INVALID = 21085
export const TENANT_CONTEXT_MISSING = 21084
export const DATA_SCOPE_DENIED = 21014
export const FIELD_PERMISSION_DENIED = 21032
export const REFRESH_TOKEN_INVALID = 21006
export const DUPLICATE_SUBMIT = 10501
export const RETRY_LATER = 10502

const CODE_HINTS = Object.freeze({
  [FORBIDDEN_CODE]: '无权限（code=10403）：请联系管理员分配对应权限点',
  [IAM_PERMISSION_DENIED]: '无权限（code=21031）：请联系管理员分配对应权限点',
  [DATA_SCOPE_DENIED]: '当前数据范围不足（code=21014）：请联系管理员调整授权范围',
  [FIELD_PERMISSION_DENIED]: '该字段不可编辑（code=21032）：请刷新后重试',
  [TENANT_CONTEXT_MISSING]: '缺少组织上下文（code=21084）：请选择公司后重试',
  [TENANT_CONTEXT_INVALID]: '当前组织上下文无效（code=21085）：请切换公司或重新登录',
  [REFRESH_TOKEN_INVALID]: '刷新令牌无效或已被使用（code=21006）：请重新登录',
  [IDEMPOTENCY_KEY_MISSING]: '请求缺少幂等键（code=10001）：请重新提交',
  [DATA_CONFLICT]: '数据已被他人修改（code=10003）：请刷新后重试',
  [DUPLICATE_SUBMIT]: '请勿重复提交（code=10501）',
  [RETRY_LATER]: '操作过于频繁，请稍后重试（code=10502）',
})

export function describeIamFailure(error) {
  const hint = CODE_HINTS[error?.code]
  if (hint) {
    return hint
  }
  return `${error?.message ?? '操作失败'}（code=${error?.code ?? 'unknown'}，traceId=${error?.traceId ?? '-'}）`
}

export function read(base, actionName, body = {}) {
  return query(`${base}/${actionName}`, body ?? {})
}

export function write(base, actionName, body = {}, options = {}) {
  return action(`${base}/${actionName}`, body ?? {}, options)
}
