<template>
  <el-card shadow="never">
    <template #header>MFA 绑定与恢复码</template>
    <el-alert
      class="mfa__notice"
      type="info"
      :closable="false"
      title="个人 MFA 自助绑定"
      description="绑定后登录需输入认证器动态码；恢复码仅在生成时展示一次，请离线妥善保存。"
    />
    <el-button
      class="mfa__link"
      link
      type="primary"
      @click="router.push('/iam/session')"
    >
      我的会话
    </el-button>
    <div v-if="enroll">
      <p>认证器密钥：<code>{{ enroll.secret }}</code></p>
      <p v-if="enroll.otpauthUri">
        OTPAuth URI：<code>{{ enroll.otpauthUri }}</code>
      </p>
      <el-form
        class="mfa__form"
        :model="form"
        @submit.prevent="confirm"
      >
        <el-form-item label="动态码">
          <el-input
            v-model="form.totpCode"
            maxlength="6"
            placeholder="请输入认证器中的 6 位动态码"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="submitting"
            @click="confirm"
          >
            确认绑定
          </el-button>
        </el-form-item>
      </el-form>
    </div>
    <el-button
      v-else
      type="primary"
      :loading="loading"
      @click="start"
    >
      开始绑定 MFA
    </el-button>
    <div
      v-if="recoveryCodes.length > 0"
      class="mfa__codes"
    >
      <p>请立即保存以下恢复码（仅显示一次）：</p>
      <ul>
        <li
          v-for="code in recoveryCodes"
          :key="code"
        >
          <code>{{ code }}</code>
        </li>
      </ul>
    </div>
  </el-card>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { mfaEnroll, mfaEnrollConfirm } from '@/api/iam/auth'

const router = useRouter()
const enroll = ref(null)
const form = reactive({ totpCode: '' })
const recoveryCodes = ref([])
const loading = ref(false)
const submitting = ref(false)

async function start() {
  loading.value = true
  try {
    const { data } = await mfaEnroll()
    enroll.value = data ?? null
    recoveryCodes.value = data?.recoveryCodes ?? []
  } catch (error) {
    ElMessage.error(error?.message ?? '获取 MFA 绑定信息失败')
  } finally {
    loading.value = false
  }
}

async function confirm() {
  const totpCode = form.totpCode.trim()
  if (!/^\d{6}$/.test(totpCode)) {
    ElMessage.warning('请输入 6 位动态码')
    return
  }
  submitting.value = true
  try {
    const { data } = await mfaEnrollConfirm({ totpCode })
    recoveryCodes.value = data ?? []
    enroll.value = null
    form.totpCode = ''
  } catch (error) {
    ElMessage.error(error?.message ?? 'MFA 绑定失败')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.mfa__notice {
  margin-bottom: 16px;
}

.mfa__form {
  max-width: 360px;
}

.mfa__link {
  margin-bottom: 8px;
}

.mfa__codes {
  margin-top: 16px;
}

.mfa__codes ul {
  padding-left: 20px;
}
</style>
