<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useAuthStore } from '../store/auth'

const auth = useAuthStore()
const saving = ref(false)
const form = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })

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
    ElMessage.success('密码已更新，请妥善保管')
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
      <div><p class="eyebrow">ACCOUNT SECURITY</p><h2>账号安全</h2><p>修改当前登录密码。修改后现有会话保持有效，其余新登录必须使用新密码。</p></div>
    </section>
    <section class="settings-grid">
      <article class="glass-card panel-card" v-tilt>
        <p class="eyebrow">PROFILE</p>
        <h3>{{ auth.user?.displayName || auth.user?.username }}</h3>
        <dl class="settings-list">
          <div><dt>登录账号</dt><dd>{{ auth.user?.username }}</dd></div>
          <div><dt>当前角色</dt><dd>{{ auth.user?.role }}</dd></div>
          <div><dt>所属租户</dt><dd>{{ auth.tenant?.name || '平台控制面' }}</dd></div>
        </dl>
      </article>
      <article class="glass-card panel-card password-card">
        <p class="eyebrow">PASSWORD</p>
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
</style>
