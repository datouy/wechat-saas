<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import { useAuthStore } from '../store/auth'
import { roleLabel } from '../utils/labels'
import type { AuthSessionRow } from '../types'

const auth = useAuthStore()
const saving = ref(false)
const form = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const mfa = reactive({ enabled: false, secret: '', uri: '', code: '', password: '', loading: false })
const isPlatformAdmin = auth.user?.role === 'PLATFORM_ADMIN'
const sessions = ref<AuthSessionRow[]>([])
const sessionsLoading = ref(true)
const sessionsError = ref('')
const revokingId = ref<number | null>(null)
const revokingOthers = ref(false)

function formatTime(value: string | null) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '未记录'
}

async function loadSessions() {
  sessionsLoading.value = true
  sessionsError.value = ''
  try {
    sessions.value = await api.sessions()
  } catch (err) {
    sessionsError.value = err instanceof Error ? err.message : '登录设备加载失败'
  } finally {
    sessionsLoading.value = false
  }
}

async function revokeSession(row: AuthSessionRow) {
  try {
    await ElMessageBox.confirm(
      row.current ? '退出后需要重新登录，是否继续？' : `将立即下线“${row.deviceLabel}”，是否继续？`,
      row.current ? '退出当前设备' : '下线登录设备',
      { type: 'warning', confirmButtonText: '确认下线', cancelButtonText: '取消' }
    )
    revokingId.value = row.id
    await api.revokeSession(row.id)
    if (row.current) {
      auth.logout()
      location.assign('/login')
      return
    }
    ElMessage.success('该设备已下线')
    await loadSessions()
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '下线设备失败')
  } finally {
    revokingId.value = null
  }
}

async function revokeOtherSessions() {
  if (!sessions.value.some(item => !item.current)) return
  try {
    await ElMessageBox.confirm('其他设备会立即退出登录，当前设备不受影响，是否继续？', '下线其他设备',
      { type: 'warning', confirmButtonText: '全部下线', cancelButtonText: '取消' })
    revokingOthers.value = true
    const result = await api.revokeOtherSessions()
    ElMessage.success(result.revoked > 0 ? `已下线 ${result.revoked} 台设备` : '没有需要下线的其他设备')
    await loadSessions()
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '下线其他设备失败')
  } finally {
    revokingOthers.value = false
  }
}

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

onMounted(() => {
  void loadMfa()
  void loadSessions()
})

async function submit() {
  if (!form.currentPassword) {
    ElMessage.warning('请输入当前密码')
    return
  }
  if (form.newPassword.length < 10) {
    ElMessage.warning('新密码至少 10 位，并同时包含字母和数字')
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
      <article class="glass-card panel-card sessions-card">
        <div class="sessions-head">
          <div>
            <p class="eyebrow">登录设备</p>
            <h3>设备与会话</h3>
            <p class="sessions-copy">查看当前账号的登录设备。下线后，该设备的访问令牌和刷新令牌会立即失效。</p>
          </div>
          <div class="sessions-actions">
            <button type="button" class="button ghost small" :disabled="sessionsLoading" @click="loadSessions">刷新</button>
            <button type="button" class="button secondary small" :disabled="revokingOthers || !sessions.some(item => !item.current)" @click="revokeOtherSessions">{{ revokingOthers ? '正在下线…' : '下线其他设备' }}</button>
          </div>
        </div>
        <p v-if="sessionsError" class="form-error">{{ sessionsError }} <button type="button" class="text-link" @click="loadSessions">重试</button></p>
        <div v-else-if="sessionsLoading" class="session-loading"><el-skeleton :rows="3" animated /></div>
        <div v-else class="session-list">
          <div v-for="item in sessions" :key="item.id" class="session-row">
            <div class="session-icon">{{ item.deviceLabel.includes('Windows') ? '窗' : item.deviceLabel.includes('iPhone') || item.deviceLabel.includes('Android') || item.deviceLabel.includes('鸿蒙') ? '手' : '设' }}</div>
            <div class="session-main">
              <div class="session-title"><strong>{{ item.deviceLabel }}</strong><span v-if="item.current" class="current-pill">当前设备</span></div>
              <div class="session-meta"><span>IP {{ item.ipAddress || '未记录' }}</span><span>最近活动 {{ formatTime(item.lastActiveAt) }}</span><span>有效期至 {{ formatTime(item.expiresAt) }}</span></div>
            </div>
            <button type="button" class="text-link danger" :disabled="revokingId === item.id" @click="revokeSession(item)">{{ revokingId === item.id ? '处理中…' : item.current ? '退出' : '下线' }}</button>
          </div>
          <p v-if="!sessions.length" class="sessions-empty">暂无有效登录设备</p>
        </div>
      </article>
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
          <el-form-item label="新密码"><el-input v-model="form.newPassword" type="password" show-password autocomplete="new-password" placeholder="至少 10 位，包含字母和数字" /></el-form-item>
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
.sessions-card { grid-column: 1 / -1; }
.sessions-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; }
.sessions-head h3 { margin: 0 0 6px; }
.sessions-copy, .sessions-empty { margin: 0; color: #7d685e; font-size: 12px; line-height: 1.65; }
.sessions-actions { display: flex; flex-wrap: wrap; gap: 8px; justify-content: flex-end; }
.session-loading { margin-top: 18px; }
.session-list { display: grid; gap: 10px; margin-top: 18px; }
.session-row { display: grid; grid-template-columns: 42px minmax(0, 1fr) auto; align-items: center; gap: 12px; padding: 13px 14px; border: 1px solid rgba(124, 85, 62, .12); border-radius: 16px; background: rgba(255, 255, 255, .34); }
.session-icon { width: 42px; height: 42px; display: grid; place-items: center; border-radius: 14px; background: rgba(196, 91, 60, .13); color: #a7462e; font-weight: 700; }
.session-title { display: flex; align-items: center; gap: 8px; }
.current-pill { padding: 2px 7px; border-radius: 999px; background: rgba(61, 139, 105, .14); color: #2d7657; font-size: 10px; font-weight: 700; }
.session-meta { display: flex; flex-wrap: wrap; gap: 5px 14px; margin-top: 5px; color: #7d685e; font-size: 11px; }
.session-row .danger { color: #9f3f32; }
@media (max-width: 640px) {
  .sessions-head { flex-direction: column; }
  .sessions-actions { justify-content: flex-start; }
  .session-row { grid-template-columns: 38px minmax(0, 1fr); }
  .session-row > .text-link { grid-column: 2; justify-self: start; }
}
</style>
