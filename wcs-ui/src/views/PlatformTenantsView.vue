<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { label } from '../utils/labels'
import type {
  PlatformTenantCreatePayload, PlatformTenantRow, PlatformTenantStats, PlatformTenantStatus,
  ServicePlan, SubscriptionInvoice, TenantSubscription
} from '../types'

const rows = ref<PlatformTenantRow[]>([])
const stats = ref<PlatformTenantStats>({ total: 0, active: 0, suspended: 0, closed: 0 })
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
const servicePlans = ref<ServicePlan[]>([])
const plansLoading = ref(true)
const planLoadError = ref('')
const loading = ref(true)
const error = ref('')
const keyword = ref('')
const statusFilter = ref<'ALL' | PlatformTenantStatus>('ALL')
const createDialog = ref(false)
const lifecycleDialog = ref(false)
const planDialog = ref(false)
const subscriptionDialog = ref(false)
const creating = ref(false)
const savingLifecycle = ref(false)
const editing = ref<PlatformTenantRow | null>(null)
const subscription = ref<TenantSubscription | null>(null)
const invoices = ref<SubscriptionInvoice[]>([])
const subscriptionLoading = ref(false)
const renewalForm = reactive({ billingCycles: 1, invoiceTitle: '', taxNo: '', email: '', downloadUrl: '',
  paymentChannel: 'OFFLINE', paymentReference: '' })
const planForm = reactive({ planCode: 'STANDARD', maxMembers: 10000, maxProducts: 2000,
  maxStaff: 20, maxStores: 1, maxStorageMb: 2048 })

const createForm = reactive({
  code: '',
  name: '',
  ownerUsername: '',
  ownerPassword: '',
  ownerDisplayName: '',
  expiresAt: '',
  planCode: ''
})
const selectedPlanAvailable = computed(() => servicePlans.value.some(plan => plan.code === createForm.planCode))
const createDisabled = computed(() => creating.value || plansLoading.value || !selectedPlanAvailable.value)

const lifecycleForm = reactive<{ status: PlatformTenantStatus; expiresAt: string }>({
  status: 'ACTIVE',
  expiresAt: ''
})

const statusOptions: Array<{ value: PlatformTenantStatus; label: string }> = [
  { value: 'ACTIVE', label: '服务中' },
  { value: 'SUSPENDED', label: '已停用' },
  { value: 'CLOSED', label: '已关闭' }
]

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
    const result = await api.platformTenants({
      page: page.value,
      size: pageSize.value,
      keyword: keyword.value.trim() || undefined,
      status: statusFilter.value
    })
    rows.value = result.content
    total.value = result.totalElements
  } catch (err) {
    error.value = err instanceof Error ? err.message : '租户列表加载失败'
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  try { stats.value = await api.platformTenantStats() } catch { /* table error is shown by load */ }
}

function search() {
  page.value = 1
  void load()
}

function pageChanged(value: number) {
  page.value = value
  void load()
}

function openCreate() {
  Object.assign(createForm, {
    code: '',
    name: '',
    ownerUsername: '',
    ownerPassword: '',
    ownerDisplayName: '',
    expiresAt: '',
    planCode: servicePlans.value[0]?.code || ''
  })
  createDialog.value = true
}

async function createTenant() {
  if (plansLoading.value) {
    ElMessage.info('正在加载可选套餐，请稍候')
    return
  }
  if (!selectedPlanAvailable.value) {
    ElMessage.warning(planLoadError.value || '暂无可用开业套餐，请先初始化套餐后再创建商户')
    return
  }
  if (!/^[a-z0-9][a-z0-9-]{1,39}$/.test(createForm.code.trim())) {
    ElMessage.warning('租户标识需为 2-40 位小写字母、数字或连字符')
    return
  }
  if (!createForm.name.trim() || !createForm.ownerUsername.trim() || !createForm.ownerDisplayName.trim()) {
    ElMessage.warning('请完善租户和负责人信息')
    return
  }
  if (createForm.ownerPassword.length < 10) {
    ElMessage.warning('负责人密码至少 10 位，并同时包含字母和数字')
    return
  }

  const payload: PlatformTenantCreatePayload = {
    code: createForm.code.trim(),
    name: createForm.name.trim(),
    ownerUsername: createForm.ownerUsername.trim(),
    ownerPassword: createForm.ownerPassword,
    ownerDisplayName: createForm.ownerDisplayName.trim(),
    expiresAt: toInstant(createForm.expiresAt),
    planCode: createForm.planCode
  }

  creating.value = true
  try {
    const created = await api.createPlatformTenant(payload)
    ElMessage.success(`租户 ${created.name} 已创建`)
    createDialog.value = false
    page.value = 1
    await Promise.all([load(), loadStats()])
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
    await Promise.all([load(), loadStats()])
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

function planLabel(code: string) {
  const plan = servicePlans.value.find(item => item.code === code)
  return plan ? `${plan.name} · ¥${(plan.priceCent / 100).toFixed(2)}/${plan.billingMonths}月` : code
}

function money(cent: number) {
  return `¥${(cent / 100).toFixed(2)}`
}

function subscriptionLabel(status: string) {
  return ({ TRIAL: '试用中', ACTIVE: '服务中', GRACE: '宽限期', EXPIRED: '已到期', CANCELLED: '已取消' } as Record<string, string>)[status] || status
}

async function loadPlans() {
  plansLoading.value = true
  planLoadError.value = ''
  try {
    const rows = await api.servicePlans()
    servicePlans.value = (rows || []).filter(plan => plan.active !== false && plan.code)
    if (!servicePlans.value.some(plan => plan.code === createForm.planCode)) {
      createForm.planCode = servicePlans.value[0]?.code || ''
    }
  } catch (err) {
    servicePlans.value = []
    createForm.planCode = ''
    planLoadError.value = err instanceof Error ? err.message : '可选套餐加载失败'
  } finally {
    plansLoading.value = false
  }
}

async function openSubscription(row: PlatformTenantRow) {
  editing.value = row
  subscription.value = null
  invoices.value = []
  renewalForm.billingCycles = 1
  renewalForm.invoiceTitle = row.name + ' SaaS 服务费'
  renewalForm.taxNo = ''
  renewalForm.email = ''
  renewalForm.downloadUrl = ''
  subscriptionDialog.value = true
  await loadSubscription()
}

async function loadSubscription() {
  if (!editing.value) return
  subscriptionLoading.value = true
  try {
    const [current, rows] = await Promise.all([
      api.tenantSubscription(editing.value.id),
      api.tenantSubscriptionInvoices(editing.value.id)
    ])
    subscription.value = current
    invoices.value = rows
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '订阅信息加载失败')
  } finally {
    subscriptionLoading.value = false
  }
}

async function toggleAutoRenew() {
  if (!editing.value || !subscription.value) return
  try {
    subscription.value = await api.setTenantAutoRenew(editing.value.id, !subscription.value.autoRenew)
    ElMessage.success(subscription.value.autoRenew ? '已启用到期自动出账，仍需确认收款' : '已关闭到期自动出账')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '自动出账设置失败')
  }
}

async function issueRenewalInvoice() {
  if (!editing.value) return
  try {
    await api.issueTenantRenewalInvoice(editing.value.id, {
      billingCycles: renewalForm.billingCycles,
      invoiceTitle: renewalForm.invoiceTitle || undefined,
      taxNo: renewalForm.taxNo || undefined,
      email: renewalForm.email || undefined
    })
    ElMessage.success('续费账单已生成')
    await loadSubscription()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '账单生成失败')
  }
}

async function payInvoice(invoice: SubscriptionInvoice) {
  if (!editing.value) return
  if (!renewalForm.paymentChannel.trim() || !renewalForm.paymentReference.trim()) {
    ElMessage.warning('请填写收款渠道和交易流水号')
    return
  }
  try {
    await api.payTenantRenewalInvoice(editing.value.id, invoice.id, {
      downloadUrl: renewalForm.downloadUrl || undefined,
      paymentChannel: renewalForm.paymentChannel.trim(), paymentReference: renewalForm.paymentReference.trim()
    })
    ElMessage.success('已确认收款并延长服务期')
    await Promise.all([loadSubscription(), load(), loadStats()])
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '确认收款失败')
  }
}

async function savePlan() {
  if (!editing.value) return
  try {
    await api.updatePlatformTenantPlan(editing.value.id, { ...planForm })
    ElMessage.success('租户套餐配额已更新')
    planDialog.value = false
    await Promise.all([load(), loadStats()])
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '套餐更新失败')
  }
}

onMounted(() => Promise.all([load(), loadStats(), loadPlans()]))
</script>

<template>
  <div class="view-stack platform-page">
    <section class="platform-hero glass-card">
      <div class="platform-copy">
        <p class="eyebrow">平台运营控制台</p>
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
        <p class="eyebrow">租户列表</p>
        <h2>租户列表</h2>
        <p>创建新商户后，系统会同步生成一个商户负责人账号。</p>
      </div>
      <div class="tenant-filters">
        <input v-model="keyword" class="glass-input" placeholder="搜索名称或租户标识" @keyup.enter="search" />
        <select v-model="statusFilter" class="status-select" aria-label="租户状态筛选" @change="search">
          <option value="ALL">全部状态</option>
          <option v-for="item in statusOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
        <button type="button" class="button" @click="search">搜索</button>
      </div>
    </section>

    <p v-if="error" class="form-error">{{ error }}</p>
    <el-skeleton v-if="loading" :rows="5" animated />
    <section v-else class="glass-card table-card" v-tilt>
      <el-table :data="rows" class="glass-table" empty-text="没有匹配的租户">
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
          <template #default="{ row }"><span class="plan-chip">{{ label('servicePlan', row.planCode, '自定义套餐') }}</span><small class="quota-hint">{{ row.maxMembers }} 会员 · {{ row.maxStores }} 门店</small></template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="175">
          <template #default="{ row }">{{ time(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" align="right">
          <template #default="{ row }"><button type="button" class="text-link" @click="openSubscription(row)">订阅账单</button><button type="button" class="text-link" @click="openPlan(row)">套餐配额</button><button type="button" class="text-link" @click="openLifecycle(row)">生命周期</button></template>
        </el-table-column>
      </el-table>
      <el-pagination class="tenant-pagination" background layout="total, prev, pager, next, sizes"
        :current-page="page" :page-size="pageSize" :page-sizes="[10, 20, 50, 100]" :total="total"
        @current-change="pageChanged" @size-change="(value: number) => { pageSize = value; search() }" />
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
          <el-input v-model="createForm.ownerPassword" type="password" show-password placeholder="至少 10 位，包含字母和数字" />
        </el-form-item>
        <el-form-item label="开业套餐">
          <el-select v-model="createForm.planCode" style="width: 100%" :loading="plansLoading"
            :disabled="plansLoading || !servicePlans.length" placeholder="请选择开业套餐">
            <el-option v-for="plan in servicePlans" :key="plan.code" :value="plan.code"
              :label="planLabel(plan.code)" />
          </el-select>
          <div v-if="plansLoading" class="plan-state">正在加载可选套餐…</div>
          <div v-else-if="planLoadError" class="plan-state error">{{ planLoadError }}<button type="button" @click="loadPlans">重试</button></div>
          <div v-else-if="!servicePlans.length" class="plan-state error">暂无可用开业套餐，请联系平台运维初始化套餐后再创建商户。</div>
        </el-form-item>
        <el-form-item label="服务到期时间">
          <el-date-picker v-model="createForm.expiresAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" placeholder="留空表示长期有效" style="width: 100%" clearable />
        </el-form-item>
      </el-form>
      <template #footer>
        <button type="button" class="button" @click="createDialog = false">取消</button>
        <button type="button" class="button primary" :disabled="createDisabled" @click="createTenant">{{ creating ? '正在创建…' : '创建租户' }}</button>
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

    <el-dialog v-model="subscriptionDialog" title="订阅与账单" width="820px" :close-on-click-modal="false">
      <el-skeleton v-if="subscriptionLoading" :rows="5" animated />
      <template v-else-if="subscription">
        <div class="subscription-summary">
          <div class="subscription-title">
            <span class="subscription-badge" :class="subscription.status.toLowerCase()">{{ subscriptionLabel(subscription.status) }}</span>
            <div><strong>{{ subscription.planName }}</strong><small>{{ label('servicePlan', subscription.planCode, '自定义套餐') }} · 每 {{ subscription.billingMonths }} 个月 {{ money(subscription.priceCent) }}</small></div>
          </div>
          <button type="button" class="button" @click="toggleAutoRenew">{{ subscription.autoRenew ? '关闭到期自动出账' : '启用到期自动出账' }}</button>
        </div>
        <div class="subscription-dates">
          <div><span>当前周期</span><strong>{{ time(subscription.currentPeriodStart) }} — {{ time(subscription.currentPeriodEnd) }}</strong></div>
          <div><span>试用结束</span><strong>{{ time(subscription.trialEndsAt) }}</strong></div>
          <div><span>宽限截止</span><strong>{{ time(subscription.graceEndsAt) }}</strong></div>
        </div>
        <div class="form-grid renewal-form">
          <el-form-item label="续费周期数"><el-input-number v-model="renewalForm.billingCycles" :min="1" :max="24" /></el-form-item>
          <el-form-item label="发票抬头"><el-input v-model="renewalForm.invoiceTitle" maxlength="160" /></el-form-item>
          <el-form-item label="税号"><el-input v-model="renewalForm.taxNo" maxlength="64" /></el-form-item>
          <el-form-item label="接收邮箱"><el-input v-model="renewalForm.email" maxlength="120" /></el-form-item>
          <el-form-item label="发票文件地址"><el-input v-model="renewalForm.downloadUrl" maxlength="500" placeholder="确认收款时可填写" /></el-form-item>
          <el-form-item label="收款渠道"><el-select v-model="renewalForm.paymentChannel"><el-option label="线下银行转账" value="OFFLINE" /><el-option label="对公收款确认" value="CORPORATE_RECEIPT" /></el-select></el-form-item>
          <el-form-item label="交易流水号"><el-input v-model="renewalForm.paymentReference" maxlength="120" placeholder="银行回单号或内部收款凭证号" /></el-form-item>
        </div>
        <div class="renewal-actions"><button type="button" class="button primary" @click="issueRenewalInvoice">生成续费账单</button></div>
        <el-table :data="invoices" class="glass-table subscription-invoices" empty-text="暂无订阅账单">
          <el-table-column prop="invoiceNo" label="账单号" min-width="210" />
          <el-table-column label="金额" width="105"><template #default="{ row }">{{ money(row.amountCent) }}</template></el-table-column>
          <el-table-column label="覆盖周期" min-width="245"><template #default="{ row }">{{ time(row.coverageStart) }} — {{ time(row.coverageEnd) }}</template></el-table-column>
          <el-table-column label="状态" width="95"><template #default="{ row }">{{ row.status === 'PAID' ? '已收款' : '待收款' }}</template></el-table-column>
          <el-table-column label="操作" width="95" align="right">
            <template #default="{ row }"><button v-if="row.status === 'ISSUED'" type="button" class="text-link" @click="payInvoice(row)">确认收款</button><span v-else>—</span></template>
          </el-table-column>
        </el-table>
      </template>
      <template #footer><button type="button" class="button" @click="subscriptionDialog = false">关闭</button></template>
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
.tenant-pagination { margin-top: 16px; justify-content: flex-end; }
.subscription-summary { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 16px; border: 1px solid var(--stroke-soft); border-radius: 16px; background: rgba(255,255,255,.38); }
.subscription-title { display: flex; align-items: center; gap: 12px; }
.subscription-title strong { display: block; font-size: 15px; }
.subscription-title small { display: block; margin-top: 3px; color: var(--muted); font-size: 10px; }
.subscription-badge { padding: 6px 10px; border-radius: 999px; background: rgba(78,159,100,.14); color: #397a4c; font-size: 10px; font-weight: 700; }
.subscription-badge.grace { background: rgba(196,145,60,.16); color: #8a641f; }
.subscription-badge.expired, .subscription-badge.cancelled { background: rgba(159,63,50,.13); color: #9f3f32; }
.subscription-badge.trial { background: rgba(196,91,60,.12); color: var(--accent-deep); }
.subscription-dates { margin: 14px 0; display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.subscription-dates div { padding: 12px; border-radius: 13px; background: rgba(255,255,255,.32); }
.subscription-dates span, .subscription-dates strong { display: block; }
.subscription-dates span { color: var(--muted); font-size: 9px; }
.subscription-dates strong { margin-top: 4px; font-size: 10px; line-height: 1.5; }
.renewal-form { align-items: end; }
.renewal-actions { margin: -4px 0 16px; display: flex; justify-content: flex-end; }
.subscription-invoices { margin-top: 8px; }
.dialog-intro { margin: -8px 0 18px; padding: 12px 14px; border-radius: 14px; background: rgba(255,255,255,.42); color: var(--muted); font-size: 11px; line-height: 1.7; }
.plan-state { width: 100%; margin-top: 8px; display: flex; align-items: center; justify-content: space-between; gap: 8px; color: var(--muted); font-size: 11px; line-height: 1.6; }
.plan-state.error { color: #9f3f32; }
.plan-state button { padding: 0; border: 0; background: transparent; color: #a7462e; font-size: 11px; text-decoration: underline; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 14px; }
.lifecycle-target { margin-bottom: 18px; padding: 16px; display: flex; align-items: center; gap: 12px; border: 1px solid var(--stroke-soft); border-radius: 16px; background: rgba(255,255,255,.36); }
.lifecycle-target > span { width: 42px; height: 42px; border-radius: 14px; font-size: 20px; }
@media (max-width: 900px) {
  .platform-metrics { grid-template-columns: 1fr 1fr; }
  .tenant-toolbar { align-items: flex-start; flex-direction: column; }
  .tenant-filters { width: 100%; }
  .subscription-dates { grid-template-columns: 1fr; }
}
@media (max-width: 620px) {
  .platform-hero { align-items: flex-start; flex-direction: column; }
  .form-grid { grid-template-columns: 1fr; }
  .tenant-filters { flex-direction: column; }
}
</style>
