<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useAuthStore } from '../store/auth'
import { roleLabel } from '../utils/labels'

const auth = useAuthStore()
const saving = ref(false)
const form = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const mfa = reactive({ enabled: false, secret: '', uri: '', code: '', password: '', loading: false })
const isPlatformAdmin = auth.user?.role === 'PLATFORM_ADMIN'

async function loadMfa() {
  if (!isPlatformAdmin) return
  try { mfa.enabled = (await api.mfaStatus()).enabled } catch { /* account page remains usable if MFA status is unavailable */ }
}

async function setupMfa() {
  mfa.loading = true
  try {
    const result = await api.setupMfa()
    mfa.secret = result.secret
    mfa.uri = result.otpauthUri
    ElMessage.success('密钥已生成，请用验证器扫码或手工录入后确认')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '生成失败') }
  finally { mfa.loading = false }
}

async function enableMfa() {
  mfa.loading = true
  try {
    mfa.enabled = (await api.enableMfa(mfa.code)).enabled
    mfa.code = ''
    ElMessage.success('动态验证码已启用')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '启用失败') }
  finally { mfa.loading = false }
}

async function disableMfa() {
  mfa.loading = true
  try {
    mfa.enabled = (await api.disableMfa(mfa.password, mfa.code)).enabled
    mfa.password = ''
    mfa.code = ''
    auth.logout()
    location.href = '/login'
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '关闭失败') }
  finally { mfa.loading = false }
}

onMounted(loadMfa)

async function submit() {
  if (!form.currentPassword) {
    ElMessage.warning('请输入当前密码')
    return
  }
  if (form.newPassword.length < 8) {
    ElMessage.warning('新密码至少 8 位')
    return
  }
  if (form.newPassword !== form.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  saving.value = true
  try {
    await api.changePassword(form.currentPassword, form.newPassword)
    Object.assign(form, { currentPassword: '', newPassword: '', confirmPassword: '' })
    ElMessage.success('密码已更新，请重新登录')
    auth.logout()
    location.href = '/login'
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '密码修改失败')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="view-stack account-page">
    <section class="view-head glass-card">
      <div><p class="eyebrow">账号安全</p><h2>账号安全</h2><p>修改密码或敏感权限后，旧访问令牌和刷新令牌会立即失效。</p></div>
    </section>
    <section class="settings-grid">
      <article class="glass-card panel-card" v-tilt>
        <p class="eyebrow">个人资料</p>
        <h3>{{ auth.user?.displayName || auth.user?.username }}</h3>
        <dl class="settings-list">
          <div><dt>登录账号</dt><dd>{{ auth.user?.username }}</dd></div>
          <div><dt>当前角色</dt><dd>{{ roleLabel(auth.user?.role) }}</dd></div>
          <div><dt>所属租户</dt><dd>{{ auth.tenant?.name || '平台控制面' }}</dd></div>
        </dl>
      </article>
      <article v-if="isPlatformAdmin" class="glass-card panel-card mfa-card">
        <p class="eyebrow">多因素验证</p>
        <h3>动态验证码 {{ mfa.enabled ? '已启用' : '未启用' }}</h3>
        <template v-if="!mfa.enabled">
          <p class="mfa-copy">使用支持 TOTP 的验证器保存密钥，启用后平台登录还需要输入 6 位动态验证码。</p>
          <button class="button secondary" type="button" :disabled="mfa.loading" @click="setupMfa">生成绑定密钥</button>
          <div v-if="mfa.secret" class="mfa-secret"><code>{{ mfa.secret }}</code></div>
          <el-input v-if="mfa.secret" v-model="mfa.code" maxlength="6" placeholder="输入 6 位动态验证码" />
          <button v-if="mfa.secret" class="button primary" type="button" :disabled="mfa.loading" @click="enableMfa">确认启用</button>
        </template>
        <template v-else>
          <el-input v-model="mfa.password" type="password" show-password placeholder="当前密码" />
          <el-input v-model="mfa.code" maxlength="6" placeholder="当前 6 位动态验证码" />
          <button class="button secondary" type="button" :disabled="mfa.loading" @click="disableMfa">关闭动态验证码</button>
        </template>
      </article>
      <article class="glass-card panel-card password-card">
        <p class="eyebrow">登录密码</p>
        <h3>修改密码</h3>
        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="当前密码"><el-input v-model="form.currentPassword" type="password" show-password autocomplete="current-password" /></el-form-item>
          <el-form-item label="新密码"><el-input v-model="form.newPassword" type="password" show-password autocomplete="new-password" placeholder="至少 8 位" /></el-form-item>
          <el-form-item label="确认新密码"><el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" /></el-form-item>
          <button type="button" class="button primary" :disabled="saving" @click="submit">{{ saving ? '正在保存…' : '更新密码' }}</button>
        </el-form>
      </article>
    </section>
  </div>
</template>

<style scoped>
.account-page { max-width: 1050px; }
.password-card { max-width: 560px; }
.password-card :deep(.el-form-item) { margin-bottom: 18px; }
.mfa-card { max-width: 560px; }
.mfa-copy { color: #7d685e; line-height: 1.65; }
.mfa-secret { margin: 14px 0; padding: 14px; overflow-wrap: anywhere; border-radius: 14px; background: #f5eee8; }
.mfa-card .el-input { margin: 10px 0; }
</style>
