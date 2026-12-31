import { createRouter, createWebHashHistory } from 'vue-router'

import { loadAuthContext } from '@/auth/bootstrap'
import { flattenMenuNodes, normalizeRoutePath } from '@/auth/menus'
import { hasPermission, isLoggedIn, LOGIN_PATH } from '@/auth/session'
import AppLayout from '@/layout/AppLayout.vue'
import ForbiddenView from '@/views/ForbiddenView.vue'

export const FORBIDDEN_PATH = '/403'
export const LAYOUT_ROUTE_NAME = 'layout'

export const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { public: true },
  },
  {
    path: '/',
    name: LAYOUT_ROUTE_NAME,
    component: AppLayout,
    children: [
      {
        path: '',
        name: 'home',
        component: () => import('@/views/HomeView.vue'),
      },
      {
        path: 'portal/workbench',
        name: 'portal-workbench',
        component: () => import('@/views/portal/workbench/WorkbenchView.vue'),
        meta: { title: '工作台' },
      },
      {
        path: 'platform/param',
        name: 'platform-param',
        component: () => import('@/views/platform/param/ParamList.vue'),
        meta: {
          title: '参数管理',
          permission: 'platform:param:list',
        },
      },
      {
        path: 'platform/dict',
        name: 'platform-dict',
        component: () => import('@/views/platform/dict/DictList.vue'),
        meta: {
          title: '字典管理',
          permission: 'platform:dict:list',
        },
      },
      {
        path: 'platform/job',
        name: 'platform-job',
        component: () => import('@/views/platform/job/JobList.vue'),
        meta: {
          title: '定时任务',
          permission: 'platform:job:list',
        },
      },
      {
        path: 'platform/file',
        name: 'platform-file',
        component: () => import('@/views/platform/file/FileList.vue'),
        meta: {
          title: '文件中心',
          permission: 'platform:file:list',
        },
      },
      {
        path: 'platform/excelTask',
        name: 'platform-excel',
        component: () => import('@/views/platform/excel/ExcelTaskList.vue'),
        meta: {
          title: 'Excel 任务',
          permission: 'platform:excelTask:list',
        },
      },
      {
        path: 'platform/notice',
        name: 'platform-notice',
        component: () => import('@/views/platform/notice/NoticeList.vue'),
        meta: { title: '公告管理', permission: 'platform:notice:list' },
      },
      {
        path: 'platform/template',
        alias: 'platform/notifyTemplate',
        name: 'platform-notify-template',
        component: () => import('@/views/platform/notice/TemplateList.vue'),
        meta: { title: '通知模板', permission: 'platform:notifyTemplate:list' },
      },
      {
        path: 'platform/monitor',
        name: 'platform-monitor',
        component: () => import('@/views/platform/monitor/MonitorView.vue'),
        meta: { title: '监测与告警', permission: 'platform:monitor:metrics' },
      },
      {
        path: 'iam/org',
        name: 'iam-org',
        component: () => import('@/views/iam/org/OrgList.vue'),
        meta: { title: '组织管理', permission: 'iam:org:list' },
      },
      {
        path: 'iam/position',
        name: 'iam-position',
        component: () => import('@/views/iam/position/PositionList.vue'),
        meta: { title: '岗位管理', permission: 'iam:position:list' },
      },
      {
        path: 'iam/employee',
        name: 'iam-employee',
        component: () => import('@/views/iam/employee/EmployeeList.vue'),
        meta: { title: '员工档案', permission: 'iam:employee:list' },
      },
      {
        path: 'workflow/definition',
        name: 'workflow-definition',
        component: () => import('@/views/workflow/definition/DefinitionList.vue'),
        meta: { title: '流程定义', permission: 'workflow:definition:list' },
      },
      {
        path: 'mdm/type',
        name: 'mdm-type',
        component: () => import('@/views/mdm/type/TypeConfig.vue'),
        meta: { title: '主数据配置', permission: 'mdm:type:list' },
      },
      {
        path: 'mdm/instance',
        name: 'mdm-instance',
        component: () => import('@/views/mdm/instance/InstanceList.vue'),
        meta: { title: '主数据实例', permission: 'mdm:instance:list' },
      },
      {
        path: 'mdm/change',
        name: 'mdm-change',
        component: () => import('@/views/mdm/change/ChangeList.vue'),
        meta: { title: '变更申请', permission: 'mdm:change:list' },
      },
      {
        path: 'mdm/quality',
        name: 'mdm-quality',
        component: () => import('@/views/mdm/quality/QualityReport.vue'),
        meta: { title: '质量报告', permission: 'mdm:quality:report' },
      },
      {
        path: 'workflow/form',
        name: 'workflow-form',
        component: () => import('@/views/workflow/form/FormList.vue'),
        meta: { title: '表单模板', permission: 'workflow:form:list' },
      },
      {
        path: 'workflow/instance',
        name: 'workflow-instance',
        component: () => import('@/views/workflow/instance/InstanceList.vue'),
        meta: { title: '流程实例', permission: 'workflow:instance:list' },
      },
      {
        path: 'approval/center',
        name: 'approval-center',
        component: () => import('@/views/approval/center/ApprovalCenter.vue'),
        meta: { title: '审批中心', permission: 'approval:task:list' },
      },
      {
        path: 'approval/rule',
        name: 'approval-rule',
        component: () => import('@/views/approval/rule/RuleList.vue'),
        meta: { title: '审批规则', permission: 'approval:rule:list' },
      },
      {
        path: 'approval/stats',
        name: 'approval-stats',
        component: () => import('@/views/approval/stats/ApprovalStats.vue'),
        meta: { title: '审批统计', permission: 'approval:stats:view' },
      },
      {
        path: 'iam/user',
        name: 'iam-user',
        component: () => import('@/views/iam/user/UserList.vue'),
        meta: { title: '用户管理', permission: 'iam:user:list' },
      },
      {
        path: 'iam/role',
        name: 'iam-role',
        component: () => import('@/views/iam/role/RoleList.vue'),
        meta: { title: '角色管理', permission: 'iam:role:list' },
      },
      {
        path: 'iam/permission',
        name: 'iam-permission',
        component: () => import('@/views/iam/permission/PermissionList.vue'),
        meta: { title: '权限点与菜单', permission: 'iam:permission:list' },
      },
      {
        path: 'iam/dataScope',
        name: 'iam-dataScope',
        component: () => import('@/views/iam/dataScope/DataScopeList.vue'),
        meta: { title: '数据范围', permission: 'iam:dataScope:list' },
      },
      {
        path: 'iam/field',
        name: 'iam-field',
        component: () => import('@/views/iam/field/FieldPermissionList.vue'),
        meta: { title: '字段权限', permission: 'iam:field:list' },
      },
      {
        path: 'iam/abac',
        name: 'iam-abac',
        component: () => import('@/views/iam/abac/AbacPolicyList.vue'),
        meta: { title: 'ABAC 策略', permission: 'iam:abac:list' },
      },
      {
        path: 'iam/sod',
        name: 'iam-sod',
        component: () => import('@/views/iam/sod/SodRuleList.vue'),
        meta: { title: '职责分离', permission: 'iam:sod:list' },
      },
      {
        path: 'iam/idp',
        name: 'iam-idp',
        component: () => import('@/views/iam/idp/IdpList.vue'),
        meta: { title: '身份源', permission: 'iam:idp:list' },
      },
      {
        path: 'iam/session',
        name: 'iam-session',
        component: () => import('@/views/iam/session/SessionList.vue'),
        meta: { title: '会话管理', permission: 'iam:session:list' },
      },
      {
        path: 'iam/contact',
        name: 'iam-contact',
        component: () => import('@/views/iam/contact/ContactList.vue'),
        meta: { title: '通讯录', permission: 'iam:contact:list' },
      },
      {
        path: 'iam/event',
        name: 'iam-event',
        component: () => import('@/views/iam/event/EventList.vue'),
        meta: { title: 'IAM 事件', permission: 'iam:event:list' },
      },
      {
        path: 'iam/mfa',
        name: 'iam-mfa',
        component: () => import('@/views/iam/mfa/MfaEnrollView.vue'),
        meta: { title: 'MFA 绑定与恢复码' },
      },
      {
        path: 'oa/todo',
        name: 'oa-todo',
        component: () => import('@/views/oa/todo/TodoList.vue'),
        meta: { title: '待办中心', permission: 'oa:todo:list' },
      },
      {
        path: 'oa/schedule',
        name: 'oa-schedule',
        component: () => import('@/views/oa/schedule/ScheduleView.vue'),
        meta: { title: '日程', permission: 'oa:schedule:list' },
      },
      {
        path: 'oa/meeting',
        name: 'oa-meeting',
        component: () => import('@/views/oa/meeting/MeetingView.vue'),
        meta: { title: '会议', permission: 'oa:meeting:list' },
      },
      {
        path: 'oa/doc',
        name: 'oa-doc',
        component: () => import('@/views/oa/doc/DocView.vue'),
        meta: { title: '文档', permission: 'oa:doc:list' },
      },
      {
        path: 'oa/kb',
        name: 'oa-kb',
        component: () => import('@/views/oa/kb/KbView.vue'),
        meta: { title: '知识库', permission: 'oa:kb:list' },
      },
      {
        path: 'oa/message',
        name: 'oa-message',
        component: () => import('@/views/oa/message/MessageView.vue'),
        meta: { title: '消息', permission: 'oa:message:list' },
      },
      {
        path: 'portal/profile',
        name: 'portal-profile',
        component: () => import('@/views/portal/profile/ProfileView.vue'),
        meta: { title: '个人中心' },
      },
      {
        path: 'portal/message',
        name: 'portal-message',
        component: () => import('@/views/portal/message/MessageCenter.vue'),
        meta: { title: '消息中心', permission: 'portal:message:list' },
      },
      {
        path: 'portal/notify',
        name: 'portal-notify',
        component: () => import('@/views/portal/notify/NotifyTaskList.vue'),
        meta: { title: '通知任务', permission: 'portal:notify:list' },
      },
      {
        path: ':pathMatch(.*)*',
        name: 'not-found',
        component: ForbiddenView,
        meta: { public: true },
      },
    ],
  },
  {
    path: FORBIDDEN_PATH,
    name: 'forbidden',
    component: ForbiddenView,
    meta: { public: true },
  },
]

const layoutChildren = routes.find((route) => route.name === LAYOUT_ROUTE_NAME).children
const componentByPath = new Map()
for (const child of layoutChildren) {
  if (!child.component) {
    continue
  }
  componentByPath.set(normalizeRoutePath(child.path), child.component)
  for (const alias of Array.isArray(child.alias) ? child.alias : child.alias ? [child.alias] : []) {
    componentByPath.set(normalizeRoutePath(alias), child.component)
  }
}

const globViewLoaders = import.meta.glob('@/views/**/*.vue')

function resolveView(path, loaders) {
  if (componentByPath.has(path)) {
    return componentByPath.get(path)
  }
  const segments = path.split('/').filter(Boolean)
  if (segments.length < 2) {
    return null
  }
  const prefix = `/src/views/${segments.join('/')}/`
  const candidates = Object.keys(loaders)
    .filter((key) => key.startsWith(prefix) && key.endsWith('.vue'))
    .sort((a, b) => {
      const rank = (key) => (key.includes('View.vue') ? 0 : key.includes('List.vue') ? 1 : 2)
      return rank(a) - rank(b) || a.localeCompare(b)
    })
  return candidates.length > 0 ? loaders[candidates[0]] : null
}

export function buildDynamicRoutes(menus, loaders = globViewLoaders) {
  const seen = new Set()
  const dynamicRoutes = []
  for (const item of flattenMenuNodes(menus)) {
    const name = `dynamic-${item.path.slice(1).replace(/[^\w]/g, '-')}`
    const component = resolveView(item.path, loaders)
    if (!component || seen.has(name)) {
      continue
    }
    seen.add(name)
    dynamicRoutes.push({
      path: item.path.slice(1),
      name,
      component,
      meta: { title: item.title, permission: item.permission, dynamic: true },
    })
  }
  return dynamicRoutes
}

export function createAppRouter(loaders = globViewLoaders, history = createWebHashHistory()) {
  const router = createRouter({
    history,
    routes,
  })
  const dynamicNames = new Set()
  const permissionsByPath = new Map()

  router.syncDynamicRoutes = (menus) => {
    const registered = new Set(
      router.getRoutes().filter((route) => !route.meta?.dynamic).map((route) => normalizeRoutePath(route.path)),
    )
    for (const candidate of buildDynamicRoutes(menus, loaders)) {
      const fullPath = `/${candidate.path}`
      if (registered.has(fullPath) || router.hasRoute(candidate.name)) {
        continue
      }
      router.addRoute(LAYOUT_ROUTE_NAME, candidate)
      dynamicNames.add(candidate.name)
      registered.add(fullPath)
    }
    permissionsByPath.clear()
    for (const item of flattenMenuNodes(menus)) {
      if (item.permission) {
        permissionsByPath.set(item.path, item.permission)
      }
    }
  }

  router.clearDynamicRoutes = () => {
    for (const name of dynamicNames) {
      if (router.hasRoute(name)) {
        router.removeRoute(name)
      }
    }
    dynamicNames.clear()
    permissionsByPath.clear()
  }

  router.permissionFor = (path) => permissionsByPath.get(normalizeRoutePath(path))

  router.beforeEach(async (to) => {
    if (to.path === LOGIN_PATH) {
      return true
    }
    if (!isLoggedIn()) {
      return { path: LOGIN_PATH, query: { redirect: to.fullPath } }
    }
    const context = await loadAuthContext()
    if (!isLoggedIn()) {
      return { path: LOGIN_PATH, query: { redirect: to.fullPath } }
    }
    if (context) {
      router.syncDynamicRoutes(context.menus)
    }
    if (to.name === 'not-found' && router.resolve(to.fullPath).name !== 'not-found') {
      return { path: to.fullPath }
    }
    const required = router.permissionFor(to.path) ?? to.meta?.permission
    if (required && !hasPermission(required)) {
      return { path: FORBIDDEN_PATH, query: { from: to.path } }
    }
    return true
  })

  return router
}

export default createAppRouter()
