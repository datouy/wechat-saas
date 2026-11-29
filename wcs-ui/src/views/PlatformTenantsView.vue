<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { PlatformTenantCreatePayload, PlatformTenantRow, PlatformTenantStatus } from '../types'

const rows = ref<PlatformTenantRow[]>([])
const loading = ref(true)
const error = ref('')
const keyword = ref('')
const statusFilter = ref<'ALL' | PlatformTenantStatus>('ALL')
const createDialog = ref(false)
const lifecycleDialog = ref(false)
const planDialog = ref(false)
const creating = ref(false)
const savingLifecycle = ref(false)
const editing = ref<PlatformTenantRow | null>(null)
const planForm = reactive({ planCode: 'STANDARD', maxMembers: 10000, maxProducts: 2000,
  maxStaff: 20, maxStores: 1, maxStorageMb: 2048 })

const createForm = reactive({
  code: '',
  name: '',
  ownerUsername: '',
  ownerPassword: '',
  ownerDisplayName: '',
  expiresAt: ''
})

const lifecycleForm = reactive<{ status: PlatformTenantStatus; expiresAt: string }>({
  status: 'ACTIVE',
  expiresAt: ''
})

const statusOptions: Array<{ value: PlatformTenantStatus; label: string }> = [
  { value: 'ACTIVE', label: '服务中' },
  { value: 'SUSPENDED', label: '已停用' },
  { value: 'CLOSED', label: '已关闭' }
]

const stats = computed(() => ({
  total: rows.value.length,
  active: rows.value.filter(item => item.status === 'ACTIVE').length,
  suspended: rows.value.filter(item => item.status === 'SUSPENDED').length,
  closed: rows.value.filter(item => item.status === 'CLOSED').length
}))

const filteredRows = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return rows.value.filter(item => {
    const matchesStatus = statusFilter.value === 'ALL' || item.status === statusFilter.value
    const matchesKeyword = !query || item.code.toLowerCase().includes(query) || item.name.toLowerCase().includes(query)
    return matchesStatus && matchesKeyword
  })
})

function statusLabel(status: string) {
  return statusOptions.find(item => item.value === status)?.label || status
}

function time(value: string | null) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '长期有效'
}

function toLocalInput(value: string | null) {
  if (!value) return ''
  const date = new Date(value)
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 16)
}

function toInstant(value: string) {
  return value ? new Date(value).toISOString() : null
}

function expiryTone(row: PlatformTenantRow) {
  if (!row.expiresAt) return 'permanent'
  const remaining = new Date(row.expiresAt).getTime() - Date.now()
  if (remaining <= 0) return 'expired'
  if (remaining <= 30 * 24 * 60 * 60 * 1000) return 'soon'
  return 'normal'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    rows.value = await api.platformTenants()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '租户列表加载失败'
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(createForm, {
    code: '',
    name: '',
    ownerUsername: '',
    ownerPassword: '',
    ownerDisplayName: '',
    expiresAt: ''
  })
  createDialog.value = true
}

async function createTenant() {
  if (!/^[a-z0-9][a-z0-9-]{1,39}$/.test(createForm.code.trim())) {
    ElMessage.warning('租户标识需为 2-40 位小写字母、数字或连字符')
    return
  }
  if (!createForm.name.trim() || !createForm.ownerUsername.trim() || !createForm.ownerDisplayName.trim()) {
    ElMessage.warning('请完善租户和负责人信息')
    return
  }
  if (createForm.ownerPassword.length < 8) {
    ElMessage.warning('负责人密码至少 8 位')
    return
  }

  const payload: PlatformTenantCreatePayload = {
    code: createForm.code.trim(),
    name: createForm.name.trim(),
    ownerUsername: createForm.ownerUsername.trim(),
    ownerPassword: createForm.ownerPassword,
    ownerDisplayName: createForm.ownerDisplayName.trim(),
    expiresAt: toInstant(createForm.expiresAt)
  }

  creating.value = true
  try {
    const created = await api.createPlatformTenant(payload)
    ElMessage.success(`租户 ${created.name} 已创建`)
    createDialog.value = false
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '租户创建失败')
  } finally {
    creating.value = false
  }
}

function openLifecycle(row: PlatformTenantRow) {
  editing.value = row
  lifecycleForm.status = row.status
  lifecycleForm.expiresAt = toLocalInput(row.expiresAt)
  lifecycleDialog.value = true
}

async function saveLifecycle() {
  if (!editing.value) return
  savingLifecycle.value = true
  try {
    const updated = await api.updatePlatformTenantLifecycle(
      editing.value.id,
      lifecycleForm.status,
      toInstant(lifecycleForm.expiresAt)
    )
    ElMessage.success(`租户 ${updated.name} 状态已更新`)
    lifecycleDialog.value = false
    editing.value = null
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '租户状态更新失败')
  } finally {
    savingLifecycle.value = false
  }
}

function openPlan(row: PlatformTenantRow) {
  editing.value = row
  Object.assign(planForm, {
    planCode: row.planCode || 'STANDARD', maxMembers: row.maxMembers || 10000,
    maxProducts: row.maxProducts || 2000, maxStaff: row.maxStaff || 20,
    maxStores: row.maxStores || 1, maxStorageMb: row.maxStorageMb || 2048
  })
  planDialog.value = true
}

async function savePlan() {
  if (!editing.value) return
  try {
    await api.updatePlatformTenantPlan(editing.value.id, { ...planForm })
    ElMessage.success('租户套餐配额已更新')
    planDialog.value = false
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '套餐更新失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="view-stack platform-page">
    <section class="platform-hero glass-card">
      <div class="platform-copy">
        <p class="eyebrow">SAAS CONTROL PLANE</p>
        <h2>租户与生命周期</h2>
        <p>在一个控制台内完成商户开通、负责人初始化、服务启停和到期管理。</p>
      </div>
      <button type="button" class="button primary" @click="openCreate">创建租户</button>
      <span class="hero-mark">租</span>
    </section>

    <section class="platform-metrics">
      <article class="metric-tile glass-card"><span>全部租户</span><strong>{{ stats.total }}</strong><small>已接入平台</small></article>
      <article class="metric-tile glass-card"><span>服务中</span><strong>{{ stats.active }}</strong><small>可正常登录经营</small></article>
      <article class="metric-tile glass-card"><span>已停用</span><strong>{{ stats.suspended }}</strong><small>登录会被拦截</small></article>
      <article class="metric-tile glass-card"><span>已关闭</span><strong>{{ stats.closed }}</strong><small>历史数据保留</small></article>
    </section>

    <section class="view-head glass-card tenant-toolbar">
      <div>
        <p class="eyebrow">TENANTS</p>
        <h2>租户列表</h2>
        <p>创建新商户后，系统会同步生成一个 OWNER 负责人账号。</p>
      </div>
      <div class="tenant-filters">
        <input v-model="keyword" class="glass-input" placeholder="搜索名称或租户标识" />
        <select v-model="statusFilter" class="status-select" aria-label="租户状态筛选">
          <option value="ALL">全部状态</option>
          <option v-for="item in statusOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
    </section>

    <p v-if="error" class="form-error">{{ error }}</p>
    <el-skeleton v-if="loading" :rows="5" animated />
    <section v-else class="glass-card table-card" v-tilt>
      <el-table :data="filteredRows" class="glass-table" empty-text="没有匹配的租户">
        <el-table-column label="租户" min-width="210">
          <template #default="{ row }">
            <div class="tenant-name-cell">
              <span>{{ row.name.slice(0, 1) }}</span>
              <div><strong>{{ row.name }}</strong><small>{{ row.code }}</small></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }"><span class="tenant-status" :class="row.status.toLowerCase()">{{ statusLabel(row.status) }}</span></template>
        </el-table-column>
        <el-table-column label="服务到期" min-width="185">
          <template #default="{ row }"><span class="expiry" :class="expiryTone(row)">{{ time(row.expiresAt) }}</span></template>
        </el-table-column>
        <el-table-column label="套餐" width="150">
          <template #default="{ row }"><span class="plan-chip">{{ row.planCode }}</span><small class="quota-hint">{{ row.maxMembers }} 会员 · {{ row.maxStores }} 门店</small></template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="175">
          <template #default="{ row }">{{ time(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" align="right">
          <template #default="{ row }"><button type="button" class="text-link" @click="openPlan(row)">套餐配额</button><button type="button" class="text-link" @click="openLifecycle(row)">生命周期</button></template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="createDialog" title="创建商户租户" width="520px" :close-on-click-modal="false">
      <div class="dialog-intro">创建后，负责人可直接使用租户标识和初始密码登录经营台。</div>
      <el-form label-position="top">
        <div class="form-grid">
          <el-form-item label="租户名称">
            <el-input v-model="createForm.name" maxlength="80" placeholder="例如：青禾社区店" />
          </el-form-item>
          <el-form-item label="租户标识">
            <el-input v-model="createForm.code" maxlength="40" placeholder="例如：qinghe" />
          </el-form-item>
          <el-form-item label="负责人姓名">
            <el-input v-model="createForm.ownerDisplayName" maxlength="80" placeholder="显示名称" />
          </el-form-item>
          <el-form-item label="负责人账号">
            <el-input v-model="createForm.ownerUsername" maxlength="80" placeholder="登录用户名" />
          </el-form-item>
        </div>
        <el-form-item label="初始密码">
          <el-input v-model="createForm.ownerPassword" type="password" show-password placeholder="至少 8 位" />
        </el-form-item>
        <el-form-item label="服务到期时间">
          <el-date-picker v-model="createForm.expiresAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" placeholder="留空表示长期有效" style="width: 100%" clearable />
        </el-form-item>
      </el-form>
      <template #footer>
        <button type="button" class="button" @click="createDialog = false">取消</button>
        <button type="button" class="button primary" :disabled="creating" @click="createTenant">{{ creating ? '正在创建…' : '创建租户' }}</button>
      </template>
    </el-dialog>

    <el-dialog v-model="lifecycleDialog" title="租户生命周期" width="480px" :close-on-click-modal="false">
      <div v-if="editing" class="lifecycle-target">
        <span>{{ editing.name.slice(0, 1) }}</span>
        <div><strong>{{ editing.name }}</strong><small>{{ editing.code }}</small></div>
      </div>
      <el-form label-position="top">
        <el-form-item label="租户状态">
          <el-select v-model="lifecycleForm.status" style="width: 100%">
            <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务到期时间">
          <el-date-picker v-model="lifecycleForm.expiresAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" placeholder="留空表示长期有效" style="width: 100%" clearable />
        </el-form-item>
      </el-form>
      <div class="soft-note">停用或关闭后，该租户现有账号将无法继续访问经营接口；已关闭租户仍可在本页恢复为服务中。</div>
      <template #footer>
        <button type="button" class="button" @click="lifecycleDialog = false">取消</button>
        <button type="button" class="button primary" :disabled="savingLifecycle" @click="saveLifecycle">{{ savingLifecycle ? '正在保存…' : '保存状态' }}</button>
      </template>
    </el-dialog>

    <el-dialog v-model="planDialog" title="租户套餐与配额" width="620px" :close-on-click-modal="false">
      <div class="dialog-intro">{{ editing?.name }} · {{ editing?.code }}</div>
      <el-form label-position="top" class="form-grid">
        <el-form-item label="套餐代码"><el-input v-model="planForm.planCode" /></el-form-item>
        <el-form-item label="会员上限"><el-input-number v-model="planForm.maxMembers" :min="1" /></el-form-item>
        <el-form-item label="商品上限"><el-input-number v-model="planForm.maxProducts" :min="1" /></el-form-item>
        <el-form-item label="员工上限"><el-input-number v-model="planForm.maxStaff" :min="1" /></el-form-item>
        <el-form-item label="门店上限"><el-input-number v-model="planForm.maxStores" :min="1" /></el-form-item>
        <el-form-item label="素材空间 MB"><el-input-number v-model="planForm.maxStorageMb" :min="1" /></el-form-item>
      </el-form>
      <template #footer><button class="button" type="button" @click="planDialog = false">取消</button><button class="button primary" type="button" @click="savePlan">保存配额</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.platform-page { gap: 16px; }
.platform-hero { min-height: 190px; padding: 34px 38px; display: flex; align-items: center; justify-content: space-between; gap: 28px; overflow: hidden; }
.platform-copy { position: relative; z-index: 1; max-width: 620px; }
.platform-copy h2 { margin: 0 0 10px; font-family: Georgia, "Songti SC", serif; font-size: 38px; font-weight: 400; letter-spacing: -.04em; }
.platform-copy p:last-child { margin: 0; color: var(--muted); font-size: 13px; line-height: 1.8; }
.hero-mark { position: absolute; right: 150px; bottom: -72px; color: rgba(196,91,60,.07); font-family: Georgia, "Songti SC", serif; font-size: 230px; pointer-events: none; }
.platform-metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.metric-tile { min-height: 118px; padding: 20px 22px; display: grid; align-content: center; }
.metric-tile span { color: var(--muted); font-size: 10px; }
.metric-tile strong { margin: 4px 0 2px; font-family: Georgia, serif; font-size: 32px; font-weight: 400; }
.metric-tile small { color: var(--muted); font-size: 9px; }
.tenant-toolbar { align-items: center; }
.tenant-filters { min-width: min(480px, 100%); display: flex; gap: 8px; }
.tenant-filters .glass-input { flex: 1; }
.status-select { min-height: 42px; padding: 0 34px 0 14px; border: 1px solid var(--stroke); border-radius: 14px; background: rgba(255,255,255,.52); color: var(--ink); outline: none; }
.tenant-name-cell { display: flex; align-items: center; gap: 10px; }
.tenant-name-cell > span, .lifecycle-target > span { width: 34px; height: 34px; display: grid; place-items: center; flex: 0 0 auto; border-radius: 12px; background: rgba(196,91,60,.15); color: var(--accent-deep); font-family: Georgia, serif; font-size: 16px; }
.tenant-name-cell strong, .lifecycle-target strong { display: block; font-size: 12px; }
.tenant-name-cell small, .lifecycle-target small { display: block; margin-top: 2px; color: var(--muted); font-size: 9px; }
.tenant-status { display: inline-flex; padding: 5px 9px; border-radius: 999px; font-size: 9px; font-weight: 650; }
.tenant-status.active { background: rgba(78,159,100,.14); color: #397a4c; }
.tenant-status.suspended { background: rgba(196,145,60,.16); color: #8a641f; }
.tenant-status.closed { background: rgba(43,31,26,.09); color: var(--muted); }
.expiry.expired { color: #9f3f32; }
.expiry.soon { color: #8a641f; }
.expiry.permanent { color: var(--muted); }
.plan-chip { display: inline-flex; padding: 5px 9px; border-radius: 999px; background: rgba(196,91,60,.1); color: var(--accent-deep); font-size: 9px; font-weight: 700; }
.quota-hint { margin-top: 4px; display: block; color: var(--muted); font-size: 9px; }
.dialog-intro { margin: -8px 0 18px; padding: 12px 14px; border-radius: 14px; background: rgba(255,255,255,.42); color: var(--muted); font-size: 11px; line-height: 1.7; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 14px; }
.lifecycle-target { margin-bottom: 18px; padding: 16px; display: flex; align-items: center; gap: 12px; border: 1px solid var(--stroke-soft); border-radius: 16px; background: rgba(255,255,255,.36); }
.lifecycle-target > span { width: 42px; height: 42px; border-radius: 14px; font-size: 20px; }
@media (max-width: 900px) {
  .platform-metrics { grid-template-columns: 1fr 1fr; }
  .tenant-toolbar { align-items: flex-start; flex-direction: column; }
  .tenant-filters { width: 100%; }
}
@media (max-width: 620px) {
  .platform-hero { align-items: flex-start; flex-direction: column; }
  .form-grid { grid-template-columns: 1fr; }
  .tenant-filters { flex-direction: column; }
}
</style>
