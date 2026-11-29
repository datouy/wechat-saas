<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type { GroupBuyRow, ProductRow, ProductSkuRow } from '../types'

const rows = ref<GroupBuyRow[]>([])
const products = ref<ProductRow[]>([])
const skuOptions = ref<ProductSkuRow[]>([])
const loading = ref(true)
const error = ref('')
const dialog = ref(false)
const form = reactive({
  title: '', productId: null as number | null, skuId: null as number | null,
  description: '', coverImageUrl: '', groupPriceYuan: 9.9,
  minParticipants: 2, maxParticipants: 50, sessionExpireMinutes: 1440,
  endAt: ''
})

function money(cents: number) { return '¥' + (Number(cents || 0) / 100).toFixed(2) }
function time(value: string) { return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '' }
function statusLabel(status: string) { return ({ OPEN: '拼团中', SUCCESS: '已成团', FAILED: '未成团', CANCELLED: '已取消' } as Record<string,string>)[status] || status }

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [groups, productPage] = await Promise.all([api.groupBuys(), api.products({ page: 1, size: 100, onSale: true })])
    rows.value = groups
    products.value = productPage.content
  } catch (err) { error.value = err instanceof Error ? err.message : '团购加载失败' }
  finally { loading.value = false }
}

async function productChanged() {
  form.skuId = null
  skuOptions.value = []
  if (!form.productId) return
  try {
    const detail = await api.product(form.productId)
    skuOptions.value = (detail.skus || []).filter(sku => sku.enabled)
    form.skuId = skuOptions.value[0]?.id || null
    const sku = skuOptions.value[0]
    if (sku) form.groupPriceYuan = sku.priceCent / 100
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : 'SKU 加载失败') }
}

function openCreate() {
  Object.assign(form, { title: '', productId: null, skuId: null, description: '', coverImageUrl: '', groupPriceYuan: 9.9, minParticipants: 2, maxParticipants: 50, sessionExpireMinutes: 1440, endAt: '' })
  skuOptions.value = []
  dialog.value = true
}

async function save() {
  if (!form.title.trim() || !form.productId || !form.skuId || form.groupPriceYuan <= 0) {
    ElMessage.warning('请选择商品和 SKU，并填写活动标题与团购价')
    return
  }
  try {
    await api.createGroupBuy({
      title: form.title.trim(), productId: form.productId, skuId: form.skuId,
      description: form.description, coverImageUrl: form.coverImageUrl,
      groupPriceCent: Math.round(form.groupPriceYuan * 100),
      minParticipants: form.minParticipants, maxParticipants: form.maxParticipants,
      maxPerMember: 1, sessionExpireMinutes: form.sessionExpireMinutes,
      endAt: form.endAt ? new Date(form.endAt).toISOString() : null
    })
    ElMessage.success('团购活动已创建')
    dialog.value = false
    await load()
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '创建失败') }
}

async function cancel(row: GroupBuyRow) {
  try {
    await ElMessageBox.confirm('取消后活动将结束，已有拼团超时处理会按规则关闭并退款，是否继续？', '取消团购', { type: 'warning' })
    await api.cancelGroupBuy(row.id)
    ElMessage.success('团购已取消')
    await load()
  } catch (err) { if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '操作失败') }
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card"><div><p class="eyebrow">GROUP SESSIONS</p><h2>社区拼团</h2><p>团长开团、邀请码参团，按已支付人数成团，超时自动失败并退款。</p></div><button type="button" class="button primary" @click="openCreate">创建拼团活动</button></section>
    <div v-if="error" class="form-error">{{ error }}</div>
    <el-skeleton v-if="loading" :rows="5" animated />
    <section v-else class="group-grid">
      <article v-for="row in rows" :key="row.id" class="glass-card group-card" v-tilt>
        <div class="group-top"><span class="eyebrow">{{ row.productName }} · {{ row.skuName }}</span><span class="status-pill">{{ row.status }}</span></div>
        <h3>{{ row.title }}</h3>
        <p>{{ row.description || '邻里一起买，人齐享团购价' }}</p>
        <div class="price-line"><strong>{{ money(row.groupPriceCent) }}</strong><span>成团 {{ row.minParticipants }} 人 · 上限 {{ row.maxParticipants }} 人 · 每人限 1 单</span></div>
        <div class="session-list">
          <div v-for="session in row.sessions.slice(0, 5)" :key="session.id" class="session-row"><div><strong>{{ session.leaderName }} 的团</strong><small>邀请码 {{ session.inviteCode }}</small></div><div><span>{{ session.paidCount }}/{{ session.requiredParticipants }} 已付</span><small>{{ statusLabel(session.status) }} · {{ time(session.endAt) }}</small></div></div>
          <div v-if="!row.sessions.length" class="empty-mini">暂无团次</div>
        </div>
        <div class="group-foot"><small>活动截止 {{ time(row.endAt) }}</small><button v-if="row.status !== 'CANCELLED'" type="button" class="text-link danger" @click="cancel(row)">取消活动</button></div>
      </article>
    </section>

    <el-dialog v-model="dialog" title="创建拼团活动" width="620px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="活动标题"><el-input v-model="form.title" maxlength="80" /></el-form-item>
        <el-form-item label="商品"><el-select v-model="form.productId" filterable style="width: 100%" @change="productChanged"><el-option v-for="item in products" :key="item.id" :label="`${item.name} · ${money(item.priceCent)}`" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="SKU"><el-select v-model="form.skuId" style="width: 100%"><el-option v-for="item in skuOptions" :key="item.id" :label="`${item.specName || item.skuCode} · ${money(item.priceCent)} · 库存 ${item.stock}`" :value="item.id!" /></el-select></el-form-item>
        <el-form-item label="活动说明"><el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" /></el-form-item>
        <el-form-item label="封面图 URL"><el-input v-model="form.coverImageUrl" /></el-form-item>
        <div class="dialog-grid"><el-form-item label="团购价（元）"><el-input-number v-model="form.groupPriceYuan" :min="0.01" :precision="2" /></el-form-item><el-form-item label="团次有效期（分钟）"><el-input-number v-model="form.sessionExpireMinutes" :min="1" /></el-form-item></div>
        <div class="dialog-grid"><el-form-item label="成团人数"><el-input-number v-model="form.minParticipants" :min="2" /></el-form-item><el-form-item label="人数上限"><el-input-number v-model="form.maxParticipants" :min="2" /></el-form-item></div>
        <el-form-item label="活动总截止时间"><el-date-picker v-model="form.endAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" style="width: 100%" clearable /></el-form-item>
      </el-form>
      <template #footer><button class="button" type="button" @click="dialog = false">取消</button><button class="button primary" type="button" @click="save">创建活动</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.group-grid { display: grid; grid-template-columns: repeat(2, minmax(0,1fr)); gap: 14px; }
.group-card { padding: 22px; }
.group-top, .group-foot, .session-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.group-card h3 { margin: 7px 0; font-size: 20px; }
.group-card > p { color: var(--muted); font-size: 11px; }
.price-line { display: flex; align-items: baseline; gap: 12px; }
.price-line strong { font-size: 24px; }
.price-line span, .group-foot, .session-row small { color: var(--muted); font-size: 10px; }
.session-list { margin: 14px 0; display: grid; gap: 6px; }
.session-row { padding: 9px 10px; border-radius: 12px; background: rgba(255,255,255,.32); font-size: 11px; }
.session-row strong, .session-row small { display: block; }
.session-row > div:last-child { text-align: right; }
.empty-mini { padding: 14px; text-align: center; color: var(--muted); font-size: 10px; }
.dialog-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.danger { color: #9f3f32; }
@media (max-width: 800px) { .group-grid, .dialog-grid { grid-template-columns: 1fr; } }
</style>
