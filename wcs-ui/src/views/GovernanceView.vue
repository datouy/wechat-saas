<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api } from '../api/client'
import type { PrivacyConsentRow, RiskEventRow } from '../types'
import { label } from '../utils/labels'

const activeTab = ref('risk')
const riskEvents = ref<RiskEventRow[]>([])
const consents = ref<PrivacyConsentRow[]>([])
const rules = ref<Record<string, { label: string; limit: number; window: string }>>({})
const decision = ref('')
const loading = ref(true)

function time(value: string | null) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-' }

async function load() {
  loading.value = true
  const results = await Promise.allSettled([
    api.riskEvents(decision.value || undefined), api.riskRules(), api.privacyConsents()
  ])
  if (results[0].status === 'fulfilled') riskEvents.value = results[0].value
  if (results[1].status === 'fulfilled') rules.value = results[1].value
  if (results[2].status === 'fulfilled') consents.value = results[2].value
  loading.value = false
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card"><div><p class="eyebrow">安全与隐私</p><h2>风控与隐私</h2><p>营销防刷、退款频率和会员隐私授权均保留可审计记录。</p></div><button class="button" :disabled="loading" @click="load">刷新</button></section>
    <section class="glass-card governance-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="风控事件" name="risk">
          <div class="toolbar"><div><strong>风险规则</strong><span class="rule-list"><i v-for="(rule, code) in rules" :key="code">{{ rule.label }} {{ rule.limit }} 次 / {{ rule.window }}</i></span></div><el-select v-model="decision" clearable placeholder="全部决策" style="width:140px" @change="load"><el-option label="已拦截" value="BLOCK" /><el-option label="已放行" value="ALLOW" /></el-select></div>
          <el-table :data="riskEvents" class="glass-table" empty-text="暂无风险事件" max-height="540"><el-table-column prop="memberId" label="会员" width="90" /><el-table-column prop="actionCode" label="动作" width="150" /><el-table-column label="主题" min-width="170"><template #default="{ row }">{{ label('riskSubjectType', row.subjectType, '其他对象') }} {{ row.subjectId }}</template></el-table-column><el-table-column label="决策" width="90"><template #default="{ row }">{{ label('riskDecision', row.decision) }}</template></el-table-column><el-table-column prop="riskScore" label="分值" width="80" /><el-table-column prop="reason" label="原因" min-width="200" show-overflow-tooltip /><el-table-column label="时间" width="170"><template #default="{ row }">{{ time(row.createdAt) }}</template></el-table-column></el-table>
        </el-tab-pane>
        <el-tab-pane label="隐私授权" name="privacy">
          <div class="toolbar"><div><strong>会员授权记录</strong><p>记录政策版本、授权范围、IP、终端和撤销时间。</p></div></div>
          <el-table :data="consents" class="glass-table" empty-text="暂无隐私授权记录" max-height="540"><el-table-column prop="memberId" label="会员" width="90" /><el-table-column prop="policyVersion" label="政策版本" width="110" /><el-table-column label="授权范围" min-width="240"><template #default="{ row }"><span v-for="scope in row.scopes" :key="scope" class="rule-chip">{{ label('privacyScope', scope) }}</span></template></el-table-column><el-table-column label="状态" width="100"><template #default="{ row }">{{ label('privacyStatus', row.status) }}</template></el-table-column><el-table-column label="授权时间" width="170"><template #default="{ row }">{{ time(row.grantedAt) }}</template></el-table-column><el-table-column label="撤销时间" width="170"><template #default="{ row }">{{ time(row.revokedAt) }}</template></el-table-column><el-table-column prop="ipAddress" label="IP" width="130" /></el-table>
        </el-tab-pane>
      </el-tabs>
    </section>
  </div>
</template>

<style scoped>
.governance-card { padding: 20px 24px; }.toolbar { margin-bottom: 16px; display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; }.toolbar p { margin: 4px 0 0; color: var(--muted); font-size: 11px; }.rule-list { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 6px; }.rule-list i { padding: 4px 8px; border-radius: 999px; background: rgba(196,91,60,.08); color: var(--accent); font-size: 9px; font-style: normal; }.rule-chip { margin: 2px; display: inline-flex; padding: 3px 7px; border-radius: 999px; background: rgba(43,31,26,.06); color: var(--muted); font-size: 9px; }
</style>
