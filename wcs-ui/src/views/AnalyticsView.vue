<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/client'
import type { AnalyticsReportRow } from '../types'

const loading = ref(true)
const days = ref(30)
const report = ref<AnalyticsReportRow | null>(null)
const error = ref('')
const funnelMax = computed(() => Math.max(1, ...(report.value?.funnel || []).map(item => item.count)))

function money(cents: number) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function percent(value: number) {
  return (Number(value || 0) * 100).toFixed(1) + '%'
}

function roi(value: number) {
  return (Number(value || 0) * 100).toFixed(1) + '%'
}

function campaignType(type: string) {
  return ({ SECKILL: '秒杀', PRESALE: '预售', BARGAIN: '砍价', FULL_REDUCTION: '满减' } as Record<string, string>)[type] || type
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    report.value = await api.analytics(days.value)
  } catch (err) {
    error.value = err instanceof Error ? err.message : '报表加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">BUSINESS INTELLIGENCE</p><h2>经营分析</h2><p>从浏览到支付、从首购到复购，并把营销投入与成交放在同一张报表里。</p></div>
      <div class="search-row"><el-select v-model="days" style="width:120px" @change="load"><el-option label="近 7 天" :value="7" /><el-option label="近 30 天" :value="30" /><el-option label="近 90 天" :value="90" /></el-select><button class="button" type="button" :disabled="loading" @click="load">{{ loading ? '计算中' : '刷新报表' }}</button></div>
    </section>
    <div v-if="error" class="form-error">{{ error }}</div>

    <template v-if="report">
      <section class="analytics-metrics">
        <div class="metric-card glass-card"><span class="eyebrow">REVENUE</span><strong>{{ money(report.revenueCent) }}</strong><small>净成交额</small></div>
        <div class="metric-card glass-card"><span class="eyebrow">BUYERS</span><strong>{{ report.buyers }}</strong><small>成交会员</small></div>
        <div class="metric-card glass-card"><span class="eyebrow">REPURCHASE</span><strong>{{ percent(report.repurchaseRate) }}</strong><small>{{ report.repeatBuyers }} 名复购会员</small></div>
        <div class="metric-card glass-card"><span class="eyebrow">PAY CONVERSION</span><strong>{{ percent(report.viewToPaidRate) }}</strong><small>浏览到支付</small></div>
      </section>

      <div class="analytics-grid">
        <section class="glass-card panel-card">
          <div class="panel-head"><div><p class="eyebrow">FUNNEL</p><h3>转化漏斗</h3></div><span class="online-pill">近 {{ report.days }} 天</span></div>
          <div class="funnel">
            <div v-for="(stage, index) in report.funnel" :key="stage.name" class="funnel-row">
              <div class="funnel-label"><span>0{{ index + 1 }}</span><strong>{{ stage.name }}</strong></div>
              <div class="funnel-track"><i :style="{ width: Math.max(4, stage.count / funnelMax * 100) + '%' }"></i></div>
              <strong>{{ stage.count }}</strong>
            </div>
          </div>
          <div class="rate-grid">
            <div><span>浏览 → 加购</span><strong>{{ percent(report.viewToCartRate) }}</strong></div>
            <div><span>加购 → 下单</span><strong>{{ percent(report.cartToOrderRate) }}</strong></div>
            <div><span>下单 → 支付</span><strong>{{ percent(report.orderToPaidRate) }}</strong></div>
          </div>
        </section>

        <section class="glass-card panel-card">
          <div class="panel-head"><div><p class="eyebrow">RETENTION</p><h3>复购观察</h3></div></div>
          <div class="retention-number">{{ percent(report.repurchaseRate) }}</div>
          <div class="retention-bar"><i :style="{ width: Math.min(100, report.repurchaseRate * 100) + '%' }"></i></div>
          <div class="mini-stats"><div><span>行为复购事件</span><strong>{{ report.repurchaseEvents }}</strong></div><div><span>复购会员</span><strong>{{ report.repeatBuyers }}</strong></div><div><span>支付订单</span><strong>{{ report.paidCount }}</strong></div></div>
          <p class="muted-copy">复购率 = 周期内支付 2 单及以上的会员 / 周期内全部成交会员。</p>
        </section>
      </div>

      <section class="glass-card table-card">
        <div class="panel-head"><div><p class="eyebrow">CAMPAIGN ROI</p><h3>活动效果</h3></div><span class="muted-copy">ROI =（活动成交额 − 活动成本）/ 活动成本</span></div>
        <el-table :data="report.campaignRoi" class="glass-table" empty-text="当前周期暂无活动数据">
          <el-table-column prop="title" label="活动" min-width="180" />
          <el-table-column label="类型" width="120"><template #default="{ row }">{{ campaignType(row.type) }}</template></el-table-column>
          <el-table-column label="成本" width="120"><template #default="{ row }">{{ money(row.costCent) }}</template></el-table-column>
          <el-table-column label="成交额" width="130"><template #default="{ row }">{{ money(row.revenueCent) }}</template></el-table-column>
          <el-table-column label="ROI" width="110"><template #default="{ row }"><span :class="{ negative: row.roi < 0 }">{{ row.costCent ? roi(row.roi) : '-' }}</span></template></el-table-column>
        </el-table>
      </section>
    </template>
  </div>
</template>

<style scoped>
.analytics-metrics { display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 14px; }
.metric-card { padding: 18px; display: grid; gap: 8px; }
.metric-card strong { font-family: Georgia, 'Songti SC', serif; font-size: 29px; }
.metric-card small { color: var(--muted); font-size: 10px; }
.analytics-grid { display: grid; grid-template-columns: 1.5fr 1fr; gap: 16px; }
.panel-card { padding: 22px; }
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 18px; margin-bottom: 18px; }
.panel-head h3 { margin: 0; font-family: Georgia, 'Songti SC', serif; font-size: 24px; font-weight: 400; }
.funnel { display: grid; gap: 14px; }
.funnel-row { display: grid; grid-template-columns: 100px 1fr 52px; align-items: center; gap: 12px; }
.funnel-label { display: flex; align-items: center; gap: 8px; }
.funnel-label span { width: 25px; height: 25px; display: grid; place-items: center; border-radius: 8px; background: rgba(196,91,60,.12); color: var(--accent); font-size: 9px; }
.funnel-label strong { font-size: 12px; }
.funnel-track { height: 24px; overflow: hidden; border-radius: 8px; background: rgba(43,31,26,.05); }
.funnel-track i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, var(--accent), #df8b6d); }
.rate-grid { margin-top: 22px; display: grid; grid-template-columns: repeat(3,1fr); gap: 10px; }
.rate-grid div { padding: 12px; display: grid; gap: 5px; border-radius: 13px; background: rgba(255,255,255,.34); }
.rate-grid span { color: var(--muted); font-size: 9px; }
.rate-grid strong { font-size: 16px; }
.retention-number { margin-top: 20px; font-family: Georgia, 'Songti SC', serif; font-size: 68px; line-height: 1; }
.retention-bar { height: 8px; margin: 20px 0; overflow: hidden; border-radius: 999px; background: rgba(43,31,26,.06); }
.retention-bar i { display: block; height: 100%; border-radius: inherit; background: var(--accent); }
.mini-stats { display: grid; grid-template-columns: repeat(3,1fr); gap: 8px; }
.mini-stats div { display: grid; gap: 4px; }
.mini-stats span { color: var(--muted); font-size: 9px; }
.mini-stats strong { font-size: 20px; }
.negative { color: #9f3f32; }
@media (max-width: 900px) { .analytics-metrics { grid-template-columns: 1fr 1fr; } .analytics-grid { grid-template-columns: 1fr; } }
@media (max-width: 600px) { .analytics-metrics { grid-template-columns: 1fr; } .rate-grid, .mini-stats { grid-template-columns: 1fr; } }
</style>
