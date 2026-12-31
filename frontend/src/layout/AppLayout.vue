<template>
  <el-container class="layout">
    <el-aside
      width="208px"
      class="layout__aside"
    >
      <div class="layout__brand">e-aio</div>
      <el-menu
        :default-active="route.path"
        router
        class="layout__menu"
      >
        <el-menu-item index="/">
          首页
        </el-menu-item>
        <el-menu-item
          v-for="item in menuItems"
          :key="item.path"
          :index="item.path"
        >
          {{ item.title }}
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="layout__header">
        <span class="layout__stage">IAM · 身份与权限</span>
        <el-select
          v-if="orgOptions.length > 0"
          :model-value="currentOrgId"
          class="layout__org"
          placeholder="切换组织"
          @change="handleOrgChange"
        >
          <el-option
            v-for="org in orgOptions"
            :key="org.id"
            :label="org.name"
            :value="org.id"
          />
        </el-select>
        <span class="layout__user">{{ userName }}</span>
        <el-button
          link
          type="primary"
          :disabled="!isLoggedIn()"
          @click="handleLogout"
        >
          退出登录
        </el-button>
      </el-header>
      <el-main class="layout__main">
        <router-view v-if="ready" />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { logout, profile as fetchProfile } from '@/api/iam/auth'
import { listPermissions, menuTree } from '@/api/iam/permission'
import { authState, clearLogin, getCurrentOrgId, hasPermission, isLoggedIn, setCurrentOrgId, setMenus, setPermissions, setProfile } from '@/auth/session'

const route = useRoute()
const router = useRouter()
const ready = ref(false)

const FALLBACK_MENUS = [
  { path: '/mdm/type', title: '主数据配置', permission: 'mdm:type:list' },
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
  { path: '/oa/todo', title: '待办中心', permission: 'oa:todo:list' },
  { path: '/oa/schedule', title: '日程', permission: 'oa:schedule:list' },
  { path: '/oa/meeting', title: '会议', permission: 'oa:meeting:list' },
  { path: '/oa/doc', title: '文档', permission: 'oa:doc:list' },
  { path: '/oa/kb', title: '知识库', permission: 'oa:kb:list' },
  { path: '/oa/message', title: '消息', permission: 'oa:message:list' },
  { path: '/platform/notice', title: '公告', permission: 'platform:notice:list' },
  { path: '/platform/param', title: '参数管理', permission: 'platform:param:list' },
  { path: '/platform/excelTask', title: 'Excel 任务', permission: 'platform:excelTask:list' },
  { path: '/platform/template', title: '通知模板', permission: 'platform:notifyTemplate:list' },
  { path: '/platform/monitor', title: '监测与告警', permission: 'platform:monitor:metrics' },
  { path: '/iam/contact', title: '通讯录', permission: 'iam:contact:list' },
]

function flattenMenus(nodes, out = []) {
  for (const node of nodes ?? []) {
    const path = node?.routePath ?? node?.path
    if (path) {
      out.push({
        path: String(path).startsWith('/') ? String(path) : `/${path}`,
        title: node.name ?? node.title ?? path,
        permission: node.permission ?? node.permissionCode ?? '',
      })
    }
    if (Array.isArray(node?.children)) {
      flattenMenus(node.children, out)
    }
  }
  return out
}

const menuItems = computed(() => {
  const dynamic = flattenMenus(authState.menus)
  const source = dynamic.length > 0 ? dynamic : FALLBACK_MENUS
  return source.filter((item) => !item.permission || hasPermission(item.permission))
})

const profileInfo = computed(() => authState.profile)
const userName = computed(
  () => profileInfo.value?.nickname ?? profileInfo.value?.user?.nickname ?? profileInfo.value?.username ?? '未登录',
)

const orgOptions = computed(() => {
  const orgs = profileInfo.value?.orgs ?? profileInfo.value?.user?.orgs ?? []
  return orgs
    .map((org) => ({
      id: Number(org.orgId ?? org.id),
      name: org.orgName ?? org.name ?? `组织 ${org.orgId ?? org.id}`,
    }))
    .filter((org) => Number.isFinite(org.id))
})

const currentOrgId = computed(() => getCurrentOrgId())

async function bootstrap() {
  if (!isLoggedIn()) {
    ready.value = true
    return
  }
  const [profileRes, permRes, menuRes] = await Promise.allSettled([
    fetchProfile(),
    listPermissions(),
    menuTree(),
  ])
  if (profileRes.status === 'fulfilled') {
    setProfile(profileRes.value.data ?? null)
  }
  if (permRes.status === 'fulfilled') {
    setPermissions(permRes.value.data ?? [])
  }
  if (menuRes.status === 'fulfilled') {
    setMenus(menuRes.value.data ?? [])
  }
  if (profileRes.status === 'rejected' && permRes.status === 'rejected') {
    ElMessage.warning('IAM 会话信息加载失败，请检查后端 IAM 接口或重新登录')
  }
  ready.value = true
}

async function handleOrgChange(orgId) {
  setCurrentOrgId(orgId)
  ready.value = false
  await bootstrap()
}

async function handleLogout() {
  try {
    await logout()
  } catch {
  }
  clearLogin()
  router.push('/login')
}

onMounted(bootstrap)
</script>

<style scoped>
.layout {
  min-height: 100vh;
}

.layout__aside {
  border-right: 1px solid var(--el-border-color-light);
  background: var(--el-bg-color);
}

.layout__brand {
  height: 56px;
  display: flex;
  align-items: center;
  padding: 0 16px;
  font-size: 18px;
  font-weight: 600;
}

.layout__menu {
  border-right: none;
}

.layout__header {
  display: flex;
  align-items: center;
  gap: 12px;
  border-bottom: 1px solid var(--el-border-color-light);
}

.layout__stage {
  flex: 1;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.layout__org {
  width: 180px;
}

.layout__user {
  font-size: 14px;
}
</style>
