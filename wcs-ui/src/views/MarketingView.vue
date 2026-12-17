<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { FullReductionRow, MarketingActivityRow, ProductRow, ProductSkuRow, SeckillRequestRow } from '../types'
import { label } from '../utils/labels'

const loading = ref(true)
const activeTab = ref('activities')
const activities = ref<MarketingActivityRow[]>([])
const reductions = ref<FullReductionRow[]>([])
const products = ref<ProductRow[]>([])
const skuOptions = ref<ProductSkuRow[]>([])
const seckillRequests = ref<SeckillRequestRow[]>([])

const activityDialog = ref(false)
const activityForm = reactive({
  id: null as number | null, activityType: 'SECKILL', title: '', productId: null as number | null,
  skuId: null as number | null, priceYuan: 0, stock: 100, perMember: 1,
  startAt: '', endAt: '', costYuan: 0, configText: '{}', enabled: true
})
const reductionDialog = ref(false)
const reductionForm = reactive({
  id: null as number | null, title: '', thresholdYuan: 0, discountYuan: 0,
  startAt: '', endAt: '', enabled: true
})

const typeLabels = computed(() => ({ SECKILL: '秒杀', PRESALE: '预售', BARGAIN: '砍价' } as Record<string, string>))

function money(cents: number) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value: string) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-'
}

function toInstant(value: string) {
  return value ? new Date(value).toISOString() : null
}

function activityStatus(row: MarketingActivityRow) {
  if (!row.enabled) return '已停用'
  const now = Date.now()
  if (new Date(row.startAt).getTime() > now) return '未开始'
  if (new Date(row.endAt).getTime() < now) return '已结束'
  return '进行中'
}

async function loadAll() {
  loading.value = true
  const results = await Promise.allSettled([
    api.marketingActivities(), api.fullReductions(), api.products({ page: 1, size: 100, onSale: true }), api.seckillRequests()
  ])
  if (results[0].status === 'fulfilled') activities.value = results[0].value
  if (results[1].status === 'fulfilled') reductions.value = results[1].value
  if (results[2].status === 'fulfilled') products.value = results[2].value.content
  if (results[3].status === 'fulfilled') seckillRequests.value = results[3].value
  loading.value = false
}

async function productChanged() {
  activityForm.skuId = null
  skuOptions.value = []
  if (!activityForm.productId) return
  try {
    const product = await api.product(activityForm.productId)
    skuOptions.value = (product.skus || []).filter(sku => sku.enabled)
    activityForm.skuId = skuOptions.value[0]?.id || null
    if (skuOptions.value[0]) activityForm.priceYuan = skuOptions.value[0].priceCent / 100
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '商品规格加载失败')
  }
}

async function openActivity(row?: MarketingActivityRow) {
  if (row) {
    Object.assign(activityForm, {
      id: row.id, activityType: row.activityType, title: row.title, productId: row.productId,
      skuId: row.skuId, priceYuan: row.priceCent / 100, stock: row.stock, perMember: row.perMember,
      startAt: row.startAt, endAt: row.endAt, costYuan: row.costCent / 100,
      configText: row.configJson || '{}', enabled: row.enabled
    })
    const product = await api.product(row.productId)
    skuOptions.value = (product.skus || []).filter(sku => sku.enabled)
  } else {
    Object.assign(activityForm, {
      id: null, activityType: 'SECKILL', title: '', productId: null, skuId: null,
      priceYuan: 0, stock: 100, perMember: 1, startAt: '', endAt: '', costYuan: 0,
      configText: '{}', enabled: true
    })
    skuOptions.value = []
  }
  activityDialog.value = true
}

async function saveActivity() {
  if (!activityForm.title.trim() || !activityForm.productId || !activityForm.skuId
      || activityForm.priceYuan <= 0 || !activityForm.startAt || !activityForm.endAt) {
    ElMessage.warning('请完整填写商品、活动价和起止时间')
    return
  }
  let config: unknown
  try {
    config = JSON.parse(activityForm.configText || '{}')
  } catch {
    ElMessage.warning('活动配置必须是合法 JSON')
    return
  }
  const payload = {
    activityType: activityForm.activityType,
    title: activityForm.title,
    productId: activityForm.productId,
    skuId: activityForm.skuId,
    priceCent: Math.round(activityForm.priceYuan * 100),
    stock: activityForm.stock,
    perMember: activityForm.perMember,
    startAt: toInstant(activityForm.startAt),
    endAt: toInstant(activityForm.endAt),
    costCent: Math.round(activityForm.costYuan * 100),
    config,
    enabled: activityForm.enabled
  }
  try {
    if (activityForm.id) await api.updateMarketingActivity(activityForm.id, payload)
    else await api.createMarketingActivity(payload)
    activities.value = await api.marketingActivities()
    activityDialog.value = false
    ElMessage.success('营销活动已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

function openReduction(row?: FullReductionRow) {
  Object.assign(reductionForm, {
    id: row?.id || null, title: row?.title || '', thresholdYuan: Number(row?.thresholdCent || 0) / 100,
    discountYuan: Number(row?.discountCent || 0) / 100, startAt: row?.startAt || '',
    endAt: row?.endAt || '', enabled: row?.enabled ?? true
  })
  reductionDialog.value = true
}

async function saveReduction() {
  if (!reductionForm.title.trim() || reductionForm.thresholdYuan <= 0
      || reductionForm.discountYuan <= 0 || !reductionForm.startAt || !reductionForm.endAt) {
    ElMessage.warning('请完整填写满减门槛、优惠金额和起止时间')
    return
  }
  const payload = {
    title: reductionForm.title,
    thresholdCent: Math.round(reductionForm.thresholdYuan * 100),
    discountCent: Math.round(reductionForm.discountYuan * 100),
    startAt: toInstant(reductionForm.startAt),
    endAt: toInstant(reductionForm.endAt),
    enabled: reductionForm.enabled
  }
  try {
    if (reductionForm.id) await api.updateFullReduction(reductionForm.id, payload)
    else await api.createFullReduction(payload)
    reductions.value = await api.fullReductions()
    reductionDialog.value = false
    ElMessage.success('满减规则已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">营销活动</p><h2>营销活动</h2><p>秒杀、预售、砍价和满减自动进入结算，活动库存与每人限购可追踪。</p></div>
      <el-button :loading="loading" @click="loadAll">刷新活动</el-button>
    </section>

    <section class="glass-card marketing-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="限时活动" name="activities">
          <div class="tab-head"><div><strong>秒杀 / 预售 / 砍价</strong><p>活动价按 SKU 生效，每名会员的购买上限在服务端校验。</p></div><button class="button primary" type="button" @click="openActivity()">新建活动</button></div>
          <div class="campaign-grid">
            <article v-for="row in activities" :key="row.id" class="campaign-card">
              <div class="campaign-top"><span class="campaign-type">{{ typeLabels[row.activityType] || row.activityType }}</span><span class="status-pill">{{ activityStatus(row) }}</span></div>
              <h3>{{ row.title }}</h3><strong class="price">{{ money(row.priceCent) }}</strong>
              <p>商品 {{ row.productId }} · SKU {{ row.skuId }} · 每人限 {{ row.perMember }} 件</p>
              <div class="stock-bar"><i :style="{ width: row.stock ? Math.min(100, row.usedStock / row.stock * 100) + '%' : '0%' }"></i></div>
              <span class="campaign-meta">{{ row.usedStock }}/{{ row.stock }} 已占库存 · 成本 {{ money(row.costCent) }}</span>
              <span class="campaign-meta">{{ time(row.startAt) }} → {{ time(row.endAt) }}</span>
              <button class="text-link" type="button" @click="openActivity(row)">编辑活动</button>
            </article>
            <p v-if="!activities.length" class="muted-copy">暂无营销活动。</p>
          </div>
          <div class="queue-section"><div class="panel-head"><div><p class="eyebrow">实时队列</p><h3>秒杀请求队列</h3></div><button class="button small" type="button" @click="loadAll">刷新队列</button></div>
            <el-table :data="seckillRequests" class="glass-table" empty-text="暂无秒杀请求">
              <el-table-column prop="requestNo" label="请求号" min-width="190" />
              <el-table-column prop="activityId" label="活动" width="90" />
              <el-table-column prop="memberId" label="会员" width="90" />
              <el-table-column label="状态" width="110"><template #default="{ row }">{{ label('seckillRequestStatus', row.status) }}</template></el-table-column>
              <el-table-column label="订单" width="90"><template #default="{ row }">{{ row.orderId || '-' }}</template></el-table-column>
              <el-table-column prop="errorMessage" label="失败原因" min-width="180" show-overflow-tooltip />
              <el-table-column label="提交时间" width="170"><template #default="{ row }">{{ time(row.createdAt) }}</template></el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane label="满减规则" name="reductions">
          <div class="tab-head"><div><strong>订单满减</strong><p>同一时间命中多条规则时自动选择优惠金额最高的一条。</p></div><button class="button primary" type="button" @click="openReduction()">新建满减</button></div>
          <el-table :data="reductions" class="glass-table" empty-text="暂无满减规则">
            <el-table-column prop="title" label="规则" min-width="180" />
            <el-table-column label="门槛" width="120"><template #default="{ row }">满 {{ money(row.thresholdCent) }}</template></el-table-column>
            <el-table-column label="优惠" width="110"><template #default="{ row }">减 {{ money(row.discountCent) }}</template></el-table-column>
            <el-table-column label="有效期" min-width="260"><template #default="{ row }">{{ time(row.startAt) }} → {{ time(row.endAt) }}</template></el-table-column>
            <el-table-column label="状态" width="85"><template #default="{ row }">{{ row.enabled ? '启用' : '停用' }}</template></el-table-column>
            <el-table-column label="操作" width="80"><template #default="{ row }"><button class="text-link" type="button" @click="openReduction(row)">编辑</button></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="activityDialog" :title="activityForm.id ? '编辑营销活动' : '新建营销活动'" width="700px">
      <el-form label-position="top">
        <div class="form-grid"><el-form-item label="活动类型"><el-select v-model="activityForm.activityType"><el-option label="秒杀" value="SECKILL" /><el-option label="预售" value="PRESALE" /><el-option label="砍价" value="BARGAIN" /></el-select></el-form-item><el-form-item label="活动名称"><el-input v-model="activityForm.title" maxlength="100" /></el-form-item></div>
        <el-form-item label="参与商品"><el-select v-model="activityForm.productId" filterable style="width:100%" @change="productChanged"><el-option v-for="product in products" :key="product.id" :label="product.name + ' · ' + money(product.priceCent)" :value="product.id" /></el-select></el-form-item>
        <el-form-item label="商品规格"><el-select v-model="activityForm.skuId" style="width:100%"><el-option v-for="sku in skuOptions" :key="sku.id" :label="(sku.specName || sku.skuCode) + ' · ' + money(sku.priceCent)" :value="sku.id!" /></el-select></el-form-item>
        <div class="form-grid"><el-form-item label="活动价（元）"><el-input-number v-model="activityForm.priceYuan" :min="0.01" :precision="2" /></el-form-item><el-form-item label="活动库存"><el-input-number v-model="activityForm.stock" :min="0" /></el-form-item><el-form-item label="每人限购"><el-input-number v-model="activityForm.perMember" :min="1" /></el-form-item><el-form-item label="营销成本（元）"><el-input-number v-model="activityForm.costYuan" :min="0" :precision="2" /></el-form-item></div>
        <div class="form-grid"><el-form-item label="开始时间"><el-date-picker v-model="activityForm.startAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" style="width:100%" /></el-form-item><el-form-item label="结束时间"><el-date-picker v-model="activityForm.endAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" style="width:100%" /></el-form-item></div>
        <el-form-item label="扩展配置 JSON"><el-input v-model="activityForm.configText" type="textarea" :rows="3" /></el-form-item><el-form-item label="启用"><el-switch v-model="activityForm.enabled" /></el-form-item>
      </el-form>
      <p class="muted-copy">砍价示例：<code>{"stepDiscountCent":500,"minPriceCent":1000}</code></p>
      <template #footer><button class="button" type="button" @click="activityDialog = false">取消</button><button class="button primary" type="button" @click="saveActivity">保存活动</button></template>
    </el-dialog>

    <el-dialog v-model="reductionDialog" :title="reductionForm.id ? '编辑满减' : '新建满减'" width="520px">
      <el-form label-position="top"><el-form-item label="规则名称"><el-input v-model="reductionForm.title" /></el-form-item><div class="form-grid"><el-form-item label="满（元）"><el-input-number v-model="reductionForm.thresholdYuan" :min="0.01" :precision="2" /></el-form-item><el-form-item label="减（元）"><el-input-number v-model="reductionForm.discountYuan" :min="0.01" :precision="2" /></el-form-item><el-form-item label="开始时间"><el-date-picker v-model="reductionForm.startAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" style="width:100%" /></el-form-item><el-form-item label="结束时间"><el-date-picker v-model="reductionForm.endAt" type="datetime" value-format="YYYY-MM-DDTHH:mm" style="width:100%" /></el-form-item></div><el-form-item label="启用"><el-switch v-model="reductionForm.enabled" /></el-form-item></el-form>
      <template #footer><button class="button" type="button" @click="reductionDialog = false">取消</button><button class="button primary" type="button" @click="saveReduction">保存满减</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.marketing-card { padding: 20px 24px; }
.tab-head { margin-bottom: 16px; display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.tab-head p { margin: 4px 0 0; color: var(--muted); font-size: 12px; }
.campaign-grid { display: grid; grid-template-columns: repeat(3, minmax(0,1fr)); gap: 15px; }
.campaign-card { padding: 18px; display: grid; gap: 9px; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.3); }
.campaign-top { display: flex; align-items: center; justify-content: space-between; }
.campaign-type { padding: 5px 10px; border-radius: 999px; background: rgba(196,91,60,.12); color: var(--accent); font-size: 10px; font-weight: 700; }
.campaign-card h3 { margin: 3px 0; font-size: 17px; }
.campaign-card p, .campaign-meta { margin: 0; color: var(--muted); font-size: 10px; line-height: 1.5; }
.campaign-card .price { font-family: Georgia, 'Songti SC', serif; font-size: 25px; }
.stock-bar { height: 5px; overflow: hidden; border-radius: 999px; background: rgba(43,31,26,.08); }
.stock-bar i { display: block; height: 100%; border-radius: inherit; background: var(--accent); }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.queue-section { margin-top: 28px; padding-top: 20px; border-top: 1px solid rgba(43,31,26,.08); }
.queue-section .panel-head { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.queue-section h3 { margin: 0; font-family: Georgia, 'Songti SC', serif; font-size: 23px; font-weight: 400; }
@media (max-width: 900px) { .campaign-grid { grid-template-columns: 1fr 1fr; } }
@media (max-width: 650px) { .campaign-grid, .form-grid { grid-template-columns: 1fr; } }
</style>
