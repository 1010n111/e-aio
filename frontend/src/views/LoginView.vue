<template>
  <div class="login">
    <main class="login__wrap">
      <div class="login__brand">
        <svg
          class="login__mark"
          viewBox="0 0 28 28"
          role="img"
          aria-label="e-aio"
        >
          <rect
            x="1"
            y="1"
            width="12"
            height="12"
            rx="3"
            fill="#1f4ed8"
          />
          <rect
            x="15"
            y="1"
            width="12"
            height="12"
            rx="3"
            fill="#587ce4"
          />
          <rect
            x="1"
            y="15"
            width="12"
            height="12"
            rx="3"
            fill="#13202d"
          />
          <rect
            x="15"
            y="15"
            width="12"
            height="12"
            rx="3"
            fill="#b07a22"
          />
        </svg>
        <span class="login__brand-name">
          <strong>e-aio</strong>
          <small>企业级一体化运营平台</small>
        </span>
      </div>

      <el-card
        class="login__card"
        shadow="never"
      >
        <PageError
          v-if="inlineError"
          class="login__error"
          title="登录失败"
          :message="inlineError"
          :retry="false"
        />
        <template v-if="!mfa.needed">
          <div class="login__head">
            <h1>欢迎回来</h1>
            <p>使用企业账号登录 e-aio 工作台。</p>
          </div>
          <el-form
            class="login__form"
            label-position="top"
            @submit.prevent="handleLogin"
          >
            <el-form-item label="用户名">
              <el-input
                v-model="form.username"
                placeholder="请输入用户名"
                autocomplete="username"
                size="large"
              >
                <template #prefix>
                  <svg
                    class="login__icon"
                    viewBox="0 0 24 24"
                    aria-hidden="true"
                  >
                    <path d="M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0" />
                    <path d="M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2" />
                  </svg>
                </template>
              </el-input>
            </el-form-item>
            <el-form-item label="密码">
              <el-input
                v-model="form.password"
                type="password"
                show-password
                placeholder="请输入密码"
                autocomplete="current-password"
                size="large"
                @keyup.enter="handleLogin"
              >
                <template #prefix>
                  <svg
                    class="login__icon"
                    viewBox="0 0 24 24"
                    aria-hidden="true"
                  >
                    <path d="M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6" />
                    <path d="M8 11v-4a4 4 0 1 1 8 0v4" />
                    <path d="M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0" />
                  </svg>
                </template>
              </el-input>
            </el-form-item>
            <el-form-item
              v-if="captchaState.required"
              label="验证码"
            >
              <div class="login__captcha">
                <el-input
                  v-model="captchaState.code"
                  placeholder="请输入验证码"
                  size="large"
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
          </el-form>
          <el-button
            class="login__button"
            type="primary"
            size="large"
            :loading="submitting"
            @click="handleLogin"
          >
            登录
          </el-button>
          <p class="login__hint">
            <svg
              class="login__hint-icon"
              viewBox="0 0 24 24"
              aria-hidden="true"
            >
              <path d="M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0" />
              <path d="M12 9h.01" />
              <path d="M11 12h1v4h1" />
            </svg>
            登录后可能需要完成两步验证，请提前打开身份验证器。
          </p>
          <div
            v-if="ssoOptions.length"
            class="login__sso"
          >
            <div class="login__sso-divider">企业单点登录</div>
            <div class="login__sso-list">
              <el-button
                v-for="provider in ssoOptions"
                :key="provider.code"
                class="login__sso-button"
                size="large"
                @click="handleSso(provider)"
              >
                {{ provider.name }}（{{ provider.protocol }}）
              </el-button>
            </div>
          </div>
        </template>

        <template v-else>
          <div class="login__head">
            <h1>两步验证</h1>
            <p>请输入身份验证器应用中的 6 位动态验证码，以完成登录。</p>
          </div>
          <el-alert
            class="login__alert"
            type="info"
            :closable="false"
            title="该账号已开启 MFA，请输入认证器中的 6 位动态码"
          />
          <el-form
            class="login__form login__mfa"
            label-position="top"
            @submit.prevent="handleMfaVerify"
          >
            <el-form-item label="动态验证码">
              <el-input
                v-model="mfa.totpCode"
                class="login__totp"
                maxlength="6"
                placeholder="000000"
                autocomplete="one-time-code"
                size="large"
                @keyup.enter="handleMfaVerify"
              />
            </el-form-item>
          </el-form>
          <el-button
            class="login__button"
            type="primary"
            size="large"
            :loading="submitting"
            @click="handleMfaVerify"
          >
            验证并登录
          </el-button>
          <el-button
            class="login__back"
            link
            :disabled="submitting"
            @click="mfa.needed = false"
          >
            返回账号密码
          </el-button>
        </template>
      </el-card>
    </main>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { captcha, enabledSsoProviders, exchangeSsoCode, login, mfaVerify, saml2SsoUrl, ssoProviders } from '@/api/iam/auth'
import { describeIamFailure } from '@/api/iam/shared'
import PageError from '@/components/PageError.vue'

const CAPTCHA_INVALID = 21004

const router = useRouter()
const submitting = ref(false)
const inlineError = ref('')
const form = reactive({ username: '', password: '' })
const mfa = reactive({ needed: false, mfaChallengeId: '', totpCode: '' })
const captchaState = reactive({ required: false, captchaId: '', code: '', image: '' })
const ssoOptions = ref([])
const ssoCallbackHandled = ref(false)

async function loadSsoProviders() {
  try {
    const { data } = await ssoProviders()
    ssoOptions.value = enabledSsoProviders(Array.isArray(data) ? data : data?.records)
  } catch {
    ssoOptions.value = []
  }
}

function handleSso(provider) {
  if (provider.protocol === 'SAML2') {
    window.location.assign(saml2SsoUrl(provider.code))
    return
  }
  ElMessage.info(`${provider.name}（${provider.protocol}）单点登录回调尚未接入，请联系管理员`)
}

async function handleSsoCallback() {
  const { ssoCode, ssoError } = router.currentRoute.value.query
  if (ssoError) {
    inlineError.value = describeIamFailure({ code: ssoError, message: '单点登录失败' })
    await router.replace({ path: '/login', query: {} })
    return
  }
  if (!ssoCode || ssoCallbackHandled.value) {
    return
  }
  ssoCallbackHandled.value = true
  try {
    await exchangeSsoCode(String(ssoCode))
    await router.replace('/')
  } catch (error) {
    inlineError.value = describeIamFailure(error)
    await router.replace({ path: '/login', query: {} })
  }
}

onMounted(() => {
  loadSsoProviders()
  handleSsoCallback()
})

async function loadCaptcha() {
  inlineError.value = ''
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
    inlineError.value = describeIamFailure(error)
  }
}

async function handleLogin() {
  if (!form.username.trim() || !form.password) {
    inlineError.value = '请输入用户名和密码'
    return
  }
  inlineError.value = ''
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
    inlineError.value = describeIamFailure(error)
  } finally {
    submitting.value = false
  }
}

async function handleMfaVerify() {
  if (!/^\d{6}$/.test(mfa.totpCode.trim())) {
    inlineError.value = '请输入 6 位动态码'
    return
  }
  inlineError.value = ''
  submitting.value = true
  try {
    await mfaVerify({
      mfaChallengeId: mfa.mfaChallengeId,
      totpCode: mfa.totpCode.trim(),
    })
    await router.push('/')
  } catch (error) {
    inlineError.value = describeIamFailure(error)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.login {
  --el-color-primary: #1f4ed8;
  --el-color-primary-light-3: #587ce4;
  --el-color-primary-light-5: #8da7ef;
  --el-color-primary-light-7: #c0d0f9;
  --el-color-primary-light-8: #d6e0fb;
  --el-color-primary-light-9: #eaf0ff;
  --el-color-primary-dark-2: #173aa6;
  --el-color-info: #5a6a7b;
  --el-color-info-light-9: #eef1f5;
  --el-text-color-primary: #13202d;
  --el-text-color-regular: #2c3a49;
  --el-text-color-secondary: #5a6a7b;
  --el-text-color-placeholder: #5a6a7b;
  --el-border-color: #ced7e1;
  --el-border-color-light: #dfe6ee;
  --el-border-color-lighter: #eaeff5;
  --el-border-color-hover: #b6c3d1;
  --el-fill-color-light: #f6f8fa;
  --el-fill-color-blank: #ffffff;
  --el-bg-color: #ffffff;
  --el-bg-color-page: #f1f4f8;
  --el-border-radius-base: 6px;
  --el-border-radius-small: 4px;
  --el-component-size-large: 38px;
  --el-font-family: "Inter", "Noto Sans SC", "Noto Sans CJK SC", "PingFang SC", "Microsoft YaHei", sans-serif;
  position: fixed;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
  overflow: auto;
  box-sizing: border-box;
  background:
    radial-gradient(circle at 18% 12%, rgba(31, 78, 216, 0.09), transparent 38%),
    radial-gradient(circle at 86% 88%, rgba(176, 122, 34, 0.08), transparent 40%),
    var(--eaio-bg-page);
  color: var(--eaio-text-regular);
  font-family: var(--eaio-font-family);
}

.login::before {
  position: absolute;
  inset: 0;
  content: "";
  background-image:
    linear-gradient(to right, rgba(13, 27, 41, 0.035) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(13, 27, 41, 0.035) 1px, transparent 1px);
  background-size: 32px 32px;
  mask-image: radial-gradient(ellipse 70% 62% at 50% 50%, #000 30%, transparent 100%);
  -webkit-mask-image: radial-gradient(ellipse 70% 62% at 50% 50%, #000 30%, transparent 100%);
  pointer-events: none;
}

.login__wrap {
  position: relative;
  width: 100%;
  max-width: 420px;
  margin: auto;
}

.login__brand {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-bottom: 18px;
}

.login__mark {
  flex: none;
  width: 32px;
  height: 32px;
}

.login__brand-name {
  display: flex;
  flex-direction: column;
  line-height: 1.15;
}

.login__brand-name strong {
  color: var(--eaio-text-primary);
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 0.01em;
}

.login__brand-name small {
  margin-top: 2px;
  color: var(--eaio-text-secondary);
  font-size: 12px;
  letter-spacing: 0.08em;
}

.login__card {
  border: 1px solid var(--eaio-border-light);
  border-radius: 14px;
  background: var(--eaio-bg-card);
  box-shadow: 0 1px 2px rgba(13, 27, 41, 0.04), 0 8px 24px -14px rgba(13, 27, 41, 0.18);
}

.login__card :deep(.el-card__body) {
  padding: 26px 28px 22px;
}

.login__head {
  margin-bottom: 18px;
}

.login__head h1 {
  margin: 0;
  color: var(--eaio-text-primary);
  font-size: 20px;
  font-weight: 600;
  line-height: 1.25;
  letter-spacing: -0.01em;
}

.login__head p {
  margin: 5px 0 0;
  color: var(--eaio-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.login__form :deep(.el-form-item) {
  margin-bottom: 14px;
}

.login__form :deep(.el-form-item__label) {
  padding: 0 0 5px;
  color: var(--eaio-text-secondary);
  font-size: 12px;
  font-weight: 500;
  line-height: 1.4;
}

.login__form :deep(.el-input) {
  --el-input-height: 38px;
}

.login__form :deep(.el-input__wrapper) {
  height: 38px;
  padding: 0 11px;
  border-radius: 6px;
  background: var(--el-fill-color-blank);
  box-shadow: 0 0 0 1px var(--eaio-border) inset;
  box-sizing: border-box;
}

.login__form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--eaio-color-primary) inset, 0 0 0 3px rgba(31, 78, 216, 0.24);
}

.login__form :deep(.el-input__inner) {
  color: var(--eaio-text-regular);
  font-size: 13px;
}

.login__form :deep(.el-input__inner::placeholder) {
  color: var(--eaio-text-placeholder);
}

.login__icon {
  width: 15px;
  height: 15px;
  color: var(--eaio-text-secondary);
  fill: none;
  stroke: currentColor;
  stroke-width: 2;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.login__captcha {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 112px;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.login__captcha-img {
  display: block;
  width: 112px;
  height: 38px;
  border: 1px solid var(--eaio-border);
  border-radius: 6px;
  background: var(--eaio-fill-light);
  cursor: pointer;
  object-fit: contain;
  box-sizing: border-box;
}

.login__button {
  width: 100%;
  margin-top: 2px;
  font-weight: 600;
  letter-spacing: 0.01em;
}

.login__hint {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin: 14px 0 0;
  color: var(--eaio-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}

.login__hint-icon {
  flex: none;
  width: 14px;
  height: 14px;
  margin-top: 2px;
  fill: none;
  stroke: currentColor;
  stroke-width: 2;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.login__sso {
  margin-top: 18px;
}

.login__sso-divider {
  position: relative;
  margin-bottom: 12px;
  color: var(--eaio-text-secondary);
  font-size: 12px;
  text-align: center;
}

.login__sso-divider::before,
.login__sso-divider::after {
  position: absolute;
  top: 50%;
  width: 34%;
  height: 1px;
  content: "";
  background: var(--eaio-border-light);
}

.login__sso-divider::before {
  left: 0;
}

.login__sso-divider::after {
  right: 0;
}

.login__sso-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.login__sso-button {
  width: 100%;
}

.login__alert {
  margin-bottom: 14px;
  border-radius: 6px;
}

.login__error {
  margin-bottom: 14px;
}

.login__mfa {
  margin-top: 4px;
}

.login__totp {
  --el-input-height: 44px;
}

.login__totp :deep(.el-input__wrapper) {
  height: 44px;
}

.login__totp :deep(.el-input__inner) {
  font-family: "JetBrains Mono", "DejaVu Sans Mono", "Noto Sans Mono CJK SC", ui-monospace, monospace;
  font-size: 20px;
  font-weight: 600;
  letter-spacing: 0.46em;
  text-align: center;
}

.login__back {
  margin: 10px auto 0;
  color: var(--eaio-text-secondary);
  font-size: 12px;
}

.login__back:hover {
  color: var(--eaio-color-primary);
}
</style>
