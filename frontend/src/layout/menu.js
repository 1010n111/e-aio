import { flattenMenuNodes, normalizeRoutePath } from '@/auth/menus'

export const MODULE_LABELS = {
  platform: '平台服务',
  iam: 'IAM · 身份与权限',
  workflow: '工作流引擎',
  mdm: '主数据管理',
  approval: '统一审批中心',
  oa: '协同办公',
  portal: '门户工作台',
}

export const FALLBACK_MENUS = [
  { path: '/portal/workbench', title: '工作台', permission: '' },
  { path: '/portal/message', title: '消息中心', permission: 'portal:message:list' },
  { path: '/portal/notify', title: '通知任务', permission: 'portal:notify:list' },
  { path: '/portal/profile', title: '门户/个人中心', permission: '' },
  { path: '/mdm/type', title: '主数据配置', permission: 'mdm:type:list' },
  { path: '/mdm/instance', title: '主数据实例', permission: 'mdm:instance:list' },
  { path: '/mdm/change', title: '变更申请', permission: 'mdm:change:list' },
  { path: '/mdm/quality', title: '质量报告', permission: 'mdm:quality:report' },
  { path: '/iam/org', title: '组织管理', permission: 'iam:org:list' },
  { path: '/iam/position', title: '岗位管理', permission: 'iam:position:list' },
  { path: '/iam/employee', title: '员工档案', permission: 'iam:employee:list' },
  { path: '/iam/user', title: '用户管理', permission: 'iam:user:list' },
  { path: '/iam/role', title: '角色管理', permission: 'iam:role:list' },
  { path: '/iam/permission', title: '权限点与菜单', permission: 'iam:permission:list' },
  { path: '/iam/dataScope', title: '数据范围', permission: 'iam:dataScope:list' },
  { path: '/iam/field', title: '字段权限', permission: 'iam:field:list' },
  { path: '/iam/abac', title: 'ABAC 策略', permission: 'iam:abac:list' },
  { path: '/iam/sod', title: '职责分离', permission: 'iam:sod:list' },
  { path: '/iam/idp', title: '身份源', permission: 'iam:idp:list' },
  { path: '/iam/session', title: '会话管理', permission: 'iam:session:list' },
  { path: '/iam/event', title: 'IAM 事件', permission: 'iam:event:list' },
  { path: '/iam/contact', title: '通讯录', permission: 'iam:contact:list' },
  { path: '/iam/mfa', title: 'MFA 绑定与恢复码', permission: '' },
  { path: '/workflow/definition', title: '流程定义', permission: 'workflow:definition:list' },
  { path: '/workflow/form', title: '表单模板', permission: 'workflow:form:list' },
  { path: '/workflow/instance', title: '流程实例', permission: 'workflow:instance:list' },
  { path: '/approval/center', title: '审批中心', permission: 'approval:task:list' },
  { path: '/approval/rule', title: '审批规则', permission: 'approval:rule:list' },
  { path: '/approval/stats', title: '审批统计', permission: 'approval:stats:view' },
  { path: '/oa/todo', title: '待办中心', permission: 'oa:todo:list' },
  { path: '/oa/schedule', title: '日程', permission: 'oa:schedule:list' },
  { path: '/oa/meeting', title: '会议', permission: 'oa:meeting:list' },
  { path: '/oa/doc', title: '文档', permission: 'oa:doc:list' },
  { path: '/oa/kb', title: '知识库', permission: 'oa:kb:list' },
  { path: '/oa/message', title: '消息', permission: 'oa:message:list' },
  { path: '/platform/notice', title: '公告', permission: 'platform:notice:list' },
  { path: '/platform/param', title: '参数管理', permission: 'platform:param:list' },
  { path: '/platform/dict', title: '字典管理', permission: 'platform:dict:list' },
  { path: '/platform/job', title: '定时任务', permission: 'platform:job:list' },
  { path: '/platform/file', title: '文件中心', permission: 'platform:file:list' },
  { path: '/platform/excelTask', title: 'Excel 任务', permission: 'platform:excelTask:list' },
  { path: '/platform/template', title: '通知模板', permission: 'platform:notifyTemplate:list' },
  { path: '/platform/monitor', title: '监测与告警', permission: 'platform:monitor:metrics' },
]

export function resolveStageLabel(path, menus = []) {
  const normalized = normalizeRoutePath(path)
  const module = normalized.split('/').filter(Boolean)[0]
  if (MODULE_LABELS[module]) {
    return MODULE_LABELS[module]
  }
  const matched = flattenMenuNodes(menus).find((item) => item.path === normalized)
  return matched?.title ?? '工作台'
}

export function visibleMenuItems(menus = [], permissions = []) {
  const dynamic = flattenMenuNodes(menus)
  if (dynamic.length > 0) {
    return dynamic
  }
  const owned = permissions ?? []
  const wildcard = owned.includes('*') || owned.includes('*:*:*')
  return FALLBACK_MENUS.filter(
    (item) => !item.permission || wildcard || owned.includes(item.permission),
  )
}
