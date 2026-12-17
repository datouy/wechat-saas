<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const error = ref('')
const demo = {
  tenantCode: String(import.meta.env.VITE_DEMO_TENANT || ''),
  username: String(import.meta.env.VITE_DEMO_USERNAME || ''),
  password: String(import.meta.env.VITE_DEMO_PASSWORD || '')
}
const showDevHint = import.meta.env.DEV
  && Boolean(demo.tenantCode && demo.username && demo.password)
const remembered = (() => {
  try {
    const value = JSON.parse(localStorage.getItem('wechat_saas_login_hint') || '{}')
    return {
      tenantCode: typeof value.tenantCode === 'string' ? value.tenantCode : '',
      username: typeof value.username === 'string' ? value.username : ''
    }
  } catch {
    localStorage.removeItem('wechat_saas_login_hint')
    return { tenantCode: '', username: '' }
  }
})()
const form = reactive({
  tenantCode: showDevHint ? demo.tenantCode : remembered.tenantCode,
  username: showDevHint ? demo.username : remembered.username,
  password: showDevHint ? demo.password : '',
  mfaCode: '',
  remember: Boolean(remembered.tenantCode || remembered.username)
})

async function submit() {
  loading.value = true
  error.value = ''
  try {
    const tenantCode = form.tenantCode.trim()
    const username = form.username.trim()
    await auth.login(tenantCode, username, form.password, form.mfaCode.trim())
    if (form.remember) {
      localStorage.setItem('wechat_saas_login_hint', JSON.stringify({ tenantCode, username }))
    } else {
      localStorage.removeItem('wechat_saas_login_hint')
    }
    router.replace(auth.user?.role === 'PLATFORM_ADMIN' ? '/platform/tenants' : '/dashboard')
  } catch (err) {
    error.value = err instanceof Error ? err.message : '登录失败'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-copy">
      <p class="eyebrow">社区零售经营系统</p>
      <h1>让社区经营<br />回到人的尺度。</h1>
      <p>邻里团把商品、订单、会员和经营洞察放进一块温润的玻璃工作台。</p>
      <div class="login-benefits">
        <span>多租户隔离</span><span>订单履约</span><span>会员积分</span><span>审计留痕</span>
      </div>
    </div>
    <form class="login-panel glass-card" @submit.prevent="submit">
      <div class="login-mark">邻</div>
      <p class="eyebrow">欢迎登录</p>
      <h2>进入经营台</h2>
      <label class="field">
        <span>租户标识</span>
        <input v-model="form.tenantCode" autocomplete="organization" autocapitalize="none" spellcheck="false" maxlength="64" required />
      </label>
      <label class="field">
        <span>用户名</span>
        <input v-model="form.username" autocomplete="username" autocapitalize="none" spellcheck="false" maxlength="64" required />
      </label>
      <label class="field">
        <span>密码</span>
        <input v-model="form.password" type="password" autocomplete="current-password" maxlength="64" required />
      </label>
      <label class="field">
        <span>动态验证码</span>
        <input v-model="form.mfaCode" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="启用 MFA 后填写" />
      </label>
      <label class="remember-row">
        <input v-model="form.remember" type="checkbox" />
        <span>记住登录入口（不保存凭据）</span>
      </label>
      <p v-if="showDevHint" class="login-hint">开发演示账号来自本机环境变量，密码不会写入前端构建产物。</p>
      <p v-if="error" class="form-error">{{ error }}</p>
      <button class="button primary full" type="submit" :disabled="loading">{{ loading ? '正在进入…' : '登录' }}</button>
    </form>
  </div>
</template>

