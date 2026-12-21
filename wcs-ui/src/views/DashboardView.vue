<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/client'
import type { DashboardData } from '../types'
import { label } from '../utils/labels'

const data = ref<DashboardData | null>(null)
const loading = ref(true)
const error = ref('')
const expanded = ref<string | null>(null)

const metrics = computed(() => {
  if (!data.value) return []
  return [
    { key: 'today', label: '今日成交', value: formatMoney(data.value.todayAmountCent), hint: data.value.todayOrders + ' 笔今日订单', detail: '今日已支付订单金额合计，按照当前账号可见门店范围统计。' },
    { key: 'pending', label: '待处理订单', value: String(data.value.pendingOrders), hint: '等待支付确认', detail: '待支付或待确认到账的订单，优先处理可减少库存占用。' },
    { key: 'members', label: '会员总数', value: String(data.value.memberCount), hint: '已沉淀客户', detail: '当前商户已沉淀的会员总数，用于观察社区复购基础。' },
    { key: 'products', label: '在售商品', value: String(data.value.productCount), hint: '经营中的商品', detail: '当前商户商品数量；库存和上下架情况可进入商品中心查看。' }
  ]
})

const onboardingDone = computed(() => (data.value?.onboarding || []).filter(item => item.completed).length)
const onboardingTotal = computed(() => data.value?.onboarding.length || 0)
const onboardingPercent = computed(() => onboardingTotal.value === 0 ? 100 : Math.round(onboardingDone.value * 100 / onboardingTotal.value))
const onboardingComplete = computed(() => onboardingTotal.value > 0 && onboardingDone.value === onboardingTotal.value)
const pendingOnboarding = computed(() => (data.value?.onboarding || []).filter(item => !item.completed))

function formatMoney(cents: number) {
  return '¥' + (cents / 100).toFixed(2)
}

function formatTime(value: string) {
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

function toggleMetric(key: string) {
  expanded.value = expanded.value === key ? null : key
}

async function loadDashboard() {
  loading.value = true
  error.value = ''
  try {
    data.value = await api.dashboard()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '看板加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(loadDashboard)
</script>

<template>
  <div class="view-stack dashboard-page">
    <section class="hero-strip glass-card" v-tilt>
      <div>
        <p class="eyebrow">今日经营概览</p>
        <h2>今天的社区，正在发生。</h2>
        <p>把订单、履约和待办事项收在同一张工作台里，先处理最影响顾客体验的事情。</p>
      </div>
      <div class="hero-badge">
        <span>实时经营</span>
        <strong>{{ data?.todayOrders ?? 0 }}</strong>
        <small>今日订单</small>
      </div>
    </section>

    <div v-if="error" class="form-error dashboard-error">
      <span>{{ error }}</span><button type="button" class="text-link" @click="loadDashboard">重新加载</button>
    </div>
    <el-skeleton v-if="loading" :rows="6" animated />
    <template v-else-if="data">
      <section class="metric-grid">
        <button
          v-for="metric in metrics"
          :key="metric.key"
          type="button"
          class="metric-card glass-card"
          :class="{ active: expanded === metric.key, dimmed: expanded && expanded !== metric.key }"
          v-tilt
          @click="toggleMetric(metric.key)"
        >
          <span class="metric-label">{{ metric.label }}</span>
          <strong>{{ metric.value }}</strong>
          <small>{{ metric.hint }}</small>
          <span class="metric-arrow">↗</span>
        </button>
      </section>

      <Transition name="expand">
        <div v-if="expanded" class="metric-detail glass-card">
          <p class="eyebrow">指标说明</p>
          <h3>{{ metrics.find(item => item.key === expanded)?.label }}</h3>
          <p>{{ metrics.find(item => item.key === expanded)?.detail }}</p>
          <button type="button" class="button ghost small" @click="expanded = null">收起</button>
        </div>
      </Transition>

      <section v-if="onboardingTotal && !onboardingComplete" class="glass-card onboarding-card">
        <div class="onboarding-head">
          <div>
            <p class="eyebrow">开店清单</p>
            <h3>还差 {{ onboardingTotal - onboardingDone }} 步完成基础配置</h3>
            <p>按顺序完成关键设置，让顾客能顺利找到商品并完成下单。</p>
          </div>
          <div class="onboarding-progress">
            <strong>{{ onboardingDone }} / {{ onboardingTotal }}</strong>
            <span>已完成</span>
          </div>
        </div>
        <div class="progress-track" role="progressbar" :aria-valuenow="onboardingPercent" aria-valuemin="0" aria-valuemax="100">
          <i :style="{ width: onboardingPercent + '%' }"></i>
        </div>
        <div class="onboarding-grid">
          <router-link
            v-for="(item, index) in pendingOnboarding"
            :key="item.key"
            :to="item.route"
            class="onboarding-task"
          >
            <span class="task-index">{{ String(index + 1).padStart(2, '0') }}</span>
            <div><strong>{{ item.title }}</strong><small>{{ item.detail }}</small></div>
            <span class="task-link">{{ item.action }} →</span>
          </router-link>
        </div>
      </section>

      <section v-else-if="onboardingComplete" class="glass-card setup-complete">
        <span>✓</span>
        <div><strong>开店基础配置已完成</strong><small>商品、履约、营销和微信能力都已就绪，可以专注日常经营。</small></div>
      </section>

      <section class="panel-grid workbench-grid">
        <article class="glass-card panel-card" v-tilt>
          <div class="panel-heading">
            <div><p class="eyebrow">最新动态</p><h3>最近订单</h3></div>
            <router-link class="text-link" to="/orders">查看全部</router-link>
          </div>
          <el-table :data="data.recentOrders" class="glass-table" empty-text="暂无订单">
            <el-table-column prop="orderNo" label="订单号" min-width="170" />
            <el-table-column prop="memberName" label="客户" width="110" />
            <el-table-column label="金额" width="120">
              <template #default="{ row }">{{ formatMoney(row.payAmountCent) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="110">
              <template #default="{ row }"><span class="status-pill">{{ label('orderStatus', row.status) }}</span></template>
            </el-table-column>
            <el-table-column label="时间" min-width="160">
              <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
            </el-table-column>
          </el-table>
        </article>

        <aside class="glass-card panel-card todo-panel">
          <div class="panel-heading">
            <div><p class="eyebrow">实时待办</p><h3>今天先处理这些</h3></div>
            <span v-if="data.todos.length" class="todo-total">{{ data.todos.length }} 项</span>
          </div>
          <div v-if="data.todos.length" class="todo-list">
            <router-link v-for="item in data.todos" :key="item.key" :to="item.route" class="todo-item" :class="item.tone">
              <span class="todo-count">{{ item.count }}</span>
              <div><strong>{{ item.title }}</strong><small>{{ item.detail }}</small></div>
              <span class="todo-arrow">→</span>
            </router-link>
          </div>
          <div v-else class="todo-clear">
            <span>✓</span>
            <strong>当前没有需要立即处理的待办</strong>
            <small>新的订单、售后、客服和投递异常会自动出现在这里。</small>
          </div>
          <div class="soft-note">待办数量按当前账号的数据权限实时计算，点击即可进入对应处理页面。</div>
        </aside>
      </section>
    </template>
  </div>
</template>

<style scoped>
.dashboard-error { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.onboarding-card { padding: 22px; }
.onboarding-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; }
.onboarding-head h3 { margin: 0 0 6px; font-size: 19px; }
.onboarding-head p:last-child { margin: 0; color: var(--muted); font-size: 12px; }
.onboarding-progress { text-align: right; white-space: nowrap; }
.onboarding-progress strong { display: block; font-size: 22px; color: var(--accent-deep); }
.onboarding-progress span { color: var(--muted); font-size: 11px; }
.progress-track { height: 7px; margin: 18px 0; overflow: hidden; border-radius: 99px; background: rgba(116, 76, 53, .1); }
.progress-track i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #d87550, #c45b3c); transition: width .35s ease; }
.onboarding-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.onboarding-task { display: grid; grid-template-columns: 34px minmax(0, 1fr) auto; align-items: center; gap: 11px; padding: 13px 14px; border: 1px solid rgba(124, 85, 62, .12); border-radius: 16px; background: rgba(255, 255, 255, .34); transition: transform .2s ease, background .2s ease; }
.onboarding-task:hover { transform: translateY(-2px); background: rgba(255, 255, 255, .58); }
.task-index { width: 34px; height: 34px; display: grid; place-items: center; border-radius: 12px; background: rgba(196, 91, 60, .12); color: var(--accent-deep); font-size: 11px; font-weight: 800; }
.onboarding-task strong, .todo-item strong { display: block; font-size: 13px; }
.onboarding-task small, .todo-item small { display: block; margin-top: 3px; color: var(--muted); font-size: 11px; line-height: 1.5; }
.task-link { color: var(--accent-deep); font-size: 11px; font-weight: 700; white-space: nowrap; }
.setup-complete { display: flex; align-items: center; gap: 14px; padding: 16px 20px; }
.setup-complete > span { width: 38px; height: 38px; display: grid; place-items: center; border-radius: 50%; background: rgba(61, 139, 105, .14); color: #2d7657; font-weight: 800; }
.setup-complete strong { display: block; }
.setup-complete small { color: var(--muted); }
.workbench-grid { grid-template-columns: minmax(0, 1.25fr) minmax(330px, .75fr); }
.todo-total { padding: 3px 9px; border-radius: 99px; background: rgba(196, 91, 60, .11); color: var(--accent-deep); font-size: 11px; font-weight: 700; }
.todo-list { display: grid; gap: 9px; }
.todo-item { display: grid; grid-template-columns: 42px minmax(0, 1fr) auto; align-items: center; gap: 11px; padding: 12px; border: 1px solid rgba(124, 85, 62, .1); border-radius: 16px; background: rgba(255, 255, 255, .36); transition: transform .2s ease, background .2s ease; }
.todo-item:hover { transform: translateX(2px); background: rgba(255, 255, 255, .58); }
.todo-count { width: 42px; height: 42px; display: grid; place-items: center; border-radius: 14px; background: rgba(196, 91, 60, .11); color: var(--accent-deep); font-size: 17px; font-weight: 800; }
.todo-item.urgent .todo-count { background: rgba(176, 63, 48, .14); color: #96392e; }
.todo-item.attention .todo-count { background: rgba(210, 137, 45, .15); color: #98601f; }
.todo-arrow { color: var(--muted); }
.todo-clear { display: grid; justify-items: center; gap: 7px; padding: 28px 16px 20px; text-align: center; }
.todo-clear span { width: 44px; height: 44px; display: grid; place-items: center; border-radius: 50%; background: rgba(61, 139, 105, .14); color: #2d7657; font-size: 20px; font-weight: 800; }
.todo-clear small { color: var(--muted); line-height: 1.6; }
@media (max-width: 1100px) {
  .workbench-grid { grid-template-columns: 1fr; }
}
@media (max-width: 760px) {
  .onboarding-head { flex-direction: column; }
  .onboarding-progress { text-align: left; }
  .onboarding-grid { grid-template-columns: 1fr; }
  .onboarding-task { grid-template-columns: 34px minmax(0, 1fr); }
  .task-link { grid-column: 2; }
}
</style>
