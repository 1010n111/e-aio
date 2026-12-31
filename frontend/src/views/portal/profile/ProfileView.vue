<template>
  <div class="portal-profile">
    <el-card
      v-loading="loading"
      shadow="never"
    >
      <template #header>
        <div class="portal-profile__header">
          <span>个人资料</span>
          <div class="portal-profile__actions">
            <el-button
              link
              type="primary"
              @click="router.push('/iam/session')"
            >
              我的会话
            </el-button>
            <el-button
              link
              type="primary"
              @click="router.push('/iam/mfa')"
            >
              MFA 绑定/恢复码
            </el-button>
          </div>
        </div>
      </template>
      <el-descriptions
        :column="2"
        border
      >
        <el-descriptions-item label="用户名">{{ profile.username || '-' }}</el-descriptions-item>
        <el-descriptions-item label="昵称">{{ profile.nickname || '-' }}</el-descriptions-item>
        <el-descriptions-item label="邮箱">{{ profile.email || '-' }}</el-descriptions-item>
        <el-descriptions-item label="手机">{{ profile.mobile || '-' }}</el-descriptions-item>
        <el-descriptions-item label="主组织">{{ profile.orgName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="最近登录">{{ formatTime(profile.lastLoginAt) }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never">
      <template #header>
        修改密码
      </template>
      <el-form
        :model="passwordForm"
        label-width="120px"
        @submit.prevent="handleChangePassword"
      >
        <el-form-item label="原密码">
          <el-input
            v-model="passwordForm.oldPassword"
            type="password"
            show-password
          />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input
            v-model="passwordForm.newPassword"
            type="password"
            show-password
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="changingPassword"
            @click="handleChangePassword"
          >
            修改密码
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <template #header>
        偏好设置
      </template>
      <el-form
        :model="preferenceForm"
        label-width="140px"
        @submit.prevent="handleSavePreferences"
      >
        <el-form-item label="主题">
          <el-select
            v-model="preferenceForm.theme"
            style="width: 180px"
          >
            <el-option
              label="浅色"
              value="light"
            />
            <el-option
              label="深色"
              value="dark"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="语言">
          <el-input
            v-model="preferenceForm.language"
            style="width: 180px"
          />
        </el-form-item>
        <el-form-item label="侧栏折叠">
          <el-switch v-model="preferenceForm.sidebarCollapsed" />
        </el-form-item>
        <el-form-item label="消息每页条数">
          <el-input-number
            v-model="preferenceForm.messagePageSize"
            :min="10"
            :max="100"
          />
        </el-form-item>
        <el-form-item label="消息轮询间隔（秒）">
          <el-input-number
            v-model="preferenceForm.messagePollSeconds"
            :min="10"
            :max="300"
          />
        </el-form-item>
        <el-form-item label="通知渠道">
          <el-checkbox-group v-model="preferenceForm.notifyChannels">
            <el-checkbox
              v-for="channel in CHANNELS"
              :key="channel"
              :value="channel"
            >
              {{ channel }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="savingPreferences"
            @click="handleSavePreferences"
          >
            保存偏好
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { changeProfilePassword, getPreferences, getProfile, savePreferences } from '@/api/portal/profile'

const CHANNELS = ['SITE', 'EMAIL', 'SMS', 'WECOM', 'DINGTALK']

const router = useRouter()
const loading = ref(false)
const changingPassword = ref(false)
const savingPreferences = ref(false)
const profile = ref({})

const passwordForm = reactive({ oldPassword: '', newPassword: '' })
const preferenceForm = reactive({
  theme: 'light',
  language: 'zh-CN',
  sidebarCollapsed: false,
  messagePageSize: 20,
  messagePollSeconds: 30,
  notifyChannels: ['SITE'],
})

async function load() {
  loading.value = true
  try {
    const [profileRes, preferenceRes] = await Promise.all([getProfile(), getPreferences()])
    profile.value = profileRes.data ?? {}
    Object.assign(preferenceForm, preferenceRes.data?.values ?? {})
  } catch (error) {
    ElMessage.error(error?.message ?? '个人中心加载失败')
  } finally {
    loading.value = false
  }
}

async function handleChangePassword() {
  changingPassword.value = true
  try {
    await changeProfilePassword({ ...passwordForm })
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    ElMessage.success('密码修改成功')
  } catch (error) {
    ElMessage.error(error?.message ?? '密码修改失败')
  } finally {
    changingPassword.value = false
  }
}

async function handleSavePreferences() {
  savingPreferences.value = true
  try {
    await savePreferences({ ...preferenceForm })
    ElMessage.success('偏好保存成功')
  } catch (error) {
    ElMessage.error(error?.message ?? '偏好保存失败')
  } finally {
    savingPreferences.value = false
  }
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString() : '-'
}

onMounted(load)
</script>

<style scoped>
.portal-profile {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.portal-profile__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.portal-profile__actions {
  display: flex;
  gap: 8px;
}
</style>
