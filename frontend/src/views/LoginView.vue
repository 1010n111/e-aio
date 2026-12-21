<template>
  <div class="login">
    <el-card
      class="login__card"
      shadow="never"
    >
      <h2 class="login__title">e-aio</h2>

      <template v-if="!mfa.needed">
        <el-form
          label-width="72px"
          @submit.prevent="handleLogin"
        >
          <el-form-item label="用户名">
            <el-input
              v-model="form.username"
              placeholder="用户名"
              autocomplete="username"
            />
          </el-form-item>
          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="密码"
              autocomplete="current-password"
              @keyup.enter="handleLogin"
            />
          </el-form-item>
          <template v-if="captchaState.required">
            <el-form-item label="验证码">
              <div class="login__captcha">
                <el-input
                  v-model="captchaState.code"
                  placeholder="验证码"
                />
                <img
                  v-if="captchaState.image"
                  class="login__captcha-img"
                  :src="captchaState.image"
                  alt="验证码"
                  @click="loadCaptcha"
                >
              </div>
            </el-form-item>
          </template>
        </el-form>
        <el-button
          class="login__button"
          type="primary"
          :loading="submitting"
          @click="handleLogin"
        >
          登录
        </el-button>
      </template>

      <template v-else>
        <el-alert
          type="info"
          :closable="false"
          title="该账号已开启 MFA，请输入认证器中的 6 位动态码"
        />
        <el-form
          label-width="72px"
          class="login__mfa"
          @submit.prevent="handleMfaVerify"
        >
          <el-form-item label="动态码">
            <el-input
              v-model="mfa.totpCode"
              maxlength="6"
              placeholder="6 位 TOTP"
              @keyup.enter="handleMfaVerify"
            />
          </el-form-item>
        </el-form>
        <el-button
          class="login__button"
          type="primary"
          :loading="submitting"
          @click="handleMfaVerify"
        >
          验证并登录
        </el-button>
        <el-button
          class="login__button"
          :disabled="submitting"
          @click="mfa.needed = false"
        >
          返回账号密码
        </el-button>
      </template>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { captcha, login, mfaVerify } from '@/api/iam/auth'
import { describeIamFailure } from '@/api/iam/shared'

const CAPTCHA_INVALID = 21004

const router = useRouter()
const submitting = ref(false)
const form = reactive({ username: '', password: '' })
const mfa = reactive({ needed: false, mfaChallengeId: '', totpCode: '' })
const captchaState = reactive({ required: false, captchaId: '', code: '', image: '' })

async function loadCaptcha() {
  try {
    const { data } = await captcha()
    captchaState.required = true
    captchaState.captchaId = data?.captchaId ?? data?.id ?? ''
    const image = data?.image ?? data?.imageBase64 ?? data?.img ?? ''
    captchaState.image = String(image).startsWith('data:') || !image
      ? image
      : `data:image/png;base64,${image}`
    captchaState.code = ''
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  }
}

async function handleLogin() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  submitting.value = true
  try {
    const payload = { username: form.username.trim(), password: form.password }
    if (captchaState.required) {
      payload.captchaId = captchaState.captchaId
      payload.captcha = captchaState.code.trim()
    }
    const { data } = await login(payload)
    if (data?.mfaRequired) {
      mfa.needed = true
      mfa.mfaChallengeId = data.mfaChallengeId ?? ''
      mfa.totpCode = ''
      return
    }
    await router.push('/')
  } catch (error) {
    if (error?.code === CAPTCHA_INVALID) {
      await loadCaptcha()
    }
    ElMessage.error(describeIamFailure(error))
  } finally {
    submitting.value = false
  }
}

async function handleMfaVerify() {
  if (!/^\d{6}$/.test(mfa.totpCode.trim())) {
    ElMessage.warning('请输入 6 位动态码')
    return
  }
  submitting.value = true
  try {
    await mfaVerify({
      mfaChallengeId: mfa.mfaChallengeId,
      totpCode: mfa.totpCode.trim(),
    })
    await router.push('/')
  } catch (error) {
    ElMessage.error(describeIamFailure(error))
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.login {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
}

.login__card {
  width: 420px;
}

.login__title {
  margin: 0 0 16px;
}

.login__button {
  margin-top: 12px;
  width: 100%;
}

.login__captcha {
  display: flex;
  gap: 8px;
  width: 100%;
}

.login__captcha-img {
  width: 112px;
  height: 32px;
  cursor: pointer;
  border: 1px solid var(--el-border-color);
}

.login__mfa {
  margin-top: 12px;
}
</style>
