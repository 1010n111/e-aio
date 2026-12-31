<template>
  <el-container class="layout">
    <el-aside
      width="var(--eaio-aside-width)"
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
        <span class="layout__stage">{{ stageLabel }}</span>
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
        <PageError
          v-if="bootstrapError"
          title="会话信息加载失败"
          :message="bootstrapError"
          @retry="retryBootstrap"
        />
        <router-view v-if="ready" />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { logout } from '@/api/iam/auth'
import { describeIamFailure } from '@/api/iam/shared'
import { invalidateAuthContext, loadAuthContext } from '@/auth/bootstrap'
import { authState, clearLogin, getCurrentOrgId, isLoggedIn, setCurrentOrgId } from '@/auth/session'
import PageError from '@/components/PageError.vue'
import { resolveStageLabel, visibleMenuItems } from './menu'

const route = useRoute()
const router = useRouter()
const ready = ref(false)
const bootstrapError = ref('')

const menuItems = computed(() => {
  return visibleMenuItems(authState.menus, authState.permissions)
})

const stageLabel = computed(() => resolveStageLabel(route.path, authState.menus))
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
  bootstrapError.value = ''
  if (!isLoggedIn()) {
    ready.value = true
    return
  }
  try {
    const context = await loadAuthContext()
    if (!context?.profile && authState.permissions.length === 0) {
      bootstrapError.value = '请检查后端 IAM 接口或重新登录后重试'
    }
  } catch (error) {
    bootstrapError.value = describeIamFailure(error)
  } finally {
    ready.value = true
  }
}

async function retryBootstrap() {
  invalidateAuthContext()
  await bootstrap()
}

async function handleOrgChange(orgId) {
  setCurrentOrgId(orgId)
  invalidateAuthContext()
  router.clearDynamicRoutes?.()
  ready.value = false
  await bootstrap()
}

async function handleLogout() {
  try {
    await logout()
  } catch {
  }
  router.clearDynamicRoutes?.()
  invalidateAuthContext()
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
  border-right: 1px solid var(--eaio-border-light);
  background: var(--eaio-bg-card);
}

.layout__brand {
  height: var(--eaio-header-height);
  display: flex;
  align-items: center;
  padding: 0 var(--eaio-space-4);
  color: var(--eaio-text-primary);
  font-size: var(--eaio-font-xl);
  font-weight: 600;
}

.layout__menu {
  border-right: none;
}

.layout__header {
  display: flex;
  align-items: center;
  height: var(--eaio-header-height);
  gap: var(--eaio-space-3);
  border-bottom: 1px solid var(--eaio-border-light);
  background: var(--eaio-bg-card);
}

.layout__stage {
  flex: 1;
  color: var(--eaio-text-secondary);
  font-size: var(--eaio-font-sm);
}

.layout__org {
  width: 180px;
}

.layout__user {
  font-size: var(--eaio-font-md);
}
</style>
