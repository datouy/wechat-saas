<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { label } from '../utils/labels'

type Row = Record<string, any>

const communities = ref<Row[]>([])
const pickupPoints = ref<Row[]>([])
const leaders = ref<Row[]>([])
const batches = ref<Row[]>([])
const commissions = ref<Row[]>([])
const afterSales = ref<Row[]>([])
const active = ref<'network' | 'delivery' | 'commission' | 'after-sale'>('network')

const communityForm = reactive({ name: '', address: '', contactName: '', contactPhone: '', enabled: true })
const pickupForm = reactive({ communityId: '', name: '', address: '', contactName: '', contactPhone: '', enabled: true })
const leaderForm = reactive({ memberId: '', pickupPointId: '', commissionRateBps: 500, status: 'ACTIVE' })
const batchForm = reactive({ pickupPointId: '', batchDate: '', cutoffAt: '', status: 'OPEN', note: '' })

function money(cents: number) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function load() {
  const [communityRows, pointRows, leaderRows, batchRows, commissionRows, afterSaleRows] = await Promise.all([
    api.communities(), api.pickupPoints(), api.leaders(), api.deliveryBatches(), api.commissions(), api.afterSales()
  ])
  communities.value = communityRows
  pickupPoints.value = pointRows
  leaders.value = leaderRows
  batches.value = batchRows
  commissions.value = commissionRows
  afterSales.value = afterSaleRows
  pickupForm.communityId ||= String(communities.value[0]?.id || '')
  leaderForm.pickupPointId ||= String(pickupPoints.value[0]?.id || '')
  batchForm.pickupPointId ||= String(pickupPoints.value[0]?.id || '')
}

async function createCommunity() {
  try {
    await api.createCommunity({ ...communityForm })
    ElMessage.success('社区已创建')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '创建失败')
  }
}

async function createPickup() {
  try {
    await api.createPickupPoint({ ...pickupForm, communityId: Number(pickupForm.communityId) })
    ElMessage.success('自提点已创建')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '创建失败')
  }
}

async function createLeader() {
  try {
    await api.createLeader({
      ...leaderForm,
      memberId: Number(leaderForm.memberId),
      pickupPointId: Number(leaderForm.pickupPointId)
    })
    ElMessage.success('团长已绑定')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '绑定失败')
  }
}

async function createBatch() {
  try {
    await api.createDeliveryBatch({
      ...batchForm,
      pickupPointId: Number(batchForm.pickupPointId),
      cutoffAt: new Date(batchForm.cutoffAt).toISOString()
    })
    ElMessage.success('配送批次已创建')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '创建失败')
  }
}

async function settle(id: number) {
  await api.settleCommission(id)
  ElMessage.success('佣金已结算')
  await load()
}

async function handleAfterSale(row: Row, approved: boolean) {
  try {
    await api.handleAfterSale(row.id, approved, approved ? '审核通过' : '不符合售后条件')
    ElMessage.success(approved ? '售后已通过并发起 Mock 退款' : '售后已驳回')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '处理失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="community-page">
    <div class="tabs">
      <button :class="{ active: active === 'network' }" @click="active = 'network'">社区与自提</button>
      <button :class="{ active: active === 'delivery' }" @click="active = 'delivery'">配送批次</button>
      <button :class="{ active: active === 'commission' }" @click="active = 'commission'">团长佣金</button>
      <button :class="{ active: active === 'after-sale' }" @click="active = 'after-sale'">售后工单</button>
    </div>

    <template v-if="active === 'network'">
      <div class="grid two">
        <section class="panel">
          <h2>社区</h2>
          <div class="form-grid">
            <label>名称<input v-model="communityForm.name" /></label>
            <label>地址<input v-model="communityForm.address" /></label>
            <label>联系人<input v-model="communityForm.contactName" /></label>
            <label>电话<input v-model="communityForm.contactPhone" /></label>
          </div>
          <button class="button primary" @click="createCommunity">新增社区</button>
          <div class="mini-list"><div v-for="item in communities" :key="item.id"><strong>{{ item.name }}</strong><span>{{ item.address }}</span></div></div>
        </section>
        <section class="panel">
          <h2>自提点</h2>
          <div class="form-grid">
            <label>社区<select v-model="pickupForm.communityId"><option v-for="item in communities" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select></label>
            <label>名称<input v-model="pickupForm.name" /></label>
            <label>地址<input v-model="pickupForm.address" /></label>
            <label>联系人<input v-model="pickupForm.contactName" /></label>
          </div>
          <button class="button primary" @click="createPickup">新增自提点</button>
          <div class="mini-list"><div v-for="item in pickupPoints" :key="item.id"><strong>{{ item.name }}</strong><span>{{ item.communityName }} · {{ item.address }}</span></div></div>
        </section>
      </div>
      <section class="panel leader-panel">
        <h2>团长绑定</h2>
        <div class="inline-form">
          <input v-model="leaderForm.memberId" placeholder="会员 ID" />
          <select v-model="leaderForm.pickupPointId"><option v-for="item in pickupPoints" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select>
          <input v-model.number="leaderForm.commissionRateBps" type="number" placeholder="佣金基点" />
          <button class="button primary" @click="createLeader">绑定</button>
        </div>
        <div class="mini-list"><div v-for="item in leaders" :key="item.id"><strong>{{ item.memberName }}</strong><span>{{ item.pickupPointName }} · {{ (item.commissionRateBps / 100).toFixed(2) }}%</span></div></div>
      </section>
    </template>

    <section v-else-if="active === 'delivery'" class="panel">
      <h2>配送批次</h2>
      <div class="inline-form wide">
        <select v-model="batchForm.pickupPointId"><option v-for="item in pickupPoints" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select>
        <input v-model="batchForm.batchDate" type="date" />
        <input v-model="batchForm.cutoffAt" type="datetime-local" />
        <input v-model="batchForm.note" placeholder="备注" />
        <button class="button primary" @click="createBatch">新增批次</button>
      </div>
      <div class="mini-list"><div v-for="item in batches" :key="item.id"><strong>{{ item.batchDate }} · {{ item.pickupPointName }}</strong><span>{{ label('deliveryBatchStatus', item.status) }} · 截单 {{ item.cutoffAt }}</span></div></div>
    </section>

    <section v-else-if="active === 'commission'" class="panel">
      <h2>团长佣金</h2>
      <div class="mini-list"><div v-for="item in commissions" :key="item.id"><strong>{{ item.orderNo }} · {{ money(item.amountCent) }}</strong><span>{{ label('commissionStatus', item.status) }}</span><button v-if="item.status === 'PENDING'" class="text-link" @click="settle(item.id)">结算</button></div></div>
    </section>

    <section v-else class="panel">
      <h2>售后工单</h2>
      <div class="mini-list">
        <div v-for="item in afterSales" :key="item.id">
          <strong>订单 #{{ item.orderId }} · {{ money(item.desiredAmountCent) }}</strong>
          <span>{{ label('afterSaleType', item.type) }} · {{ item.reason }} · {{ label('afterSaleStatus', item.status) }}</span>
          <div v-if="item.status === 'PENDING'" class="row-actions"><button class="button primary" @click="handleAfterSale(item, true)">通过</button><button class="button" @click="handleAfterSale(item, false)">驳回</button></div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.community-page { display: grid; gap: 18px; }
.tabs { display: flex; flex-wrap: wrap; gap: 10px; }
.tabs button { padding: 10px 16px; border-radius: 999px; background: rgba(255,255,255,.55); }
.tabs button.active { background: #c45b3c; color: #fff; }
.grid.two { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; }
.panel { padding: 24px; border-radius: 24px; background: rgba(255,255,255,.6); border: 1px solid rgba(255,255,255,.8); }
.panel h2 { margin: 0 0 18px; font-family: Georgia, serif; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-bottom: 14px; }
.form-grid label { display: grid; gap: 6px; color: #6f5b51; font-size: 13px; }
input, select { min-height: 40px; border: 0; border-radius: 12px; padding: 0 12px; background: rgba(255,255,255,.72); }
.inline-form { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)) auto; gap: 10px; }
.inline-form.wide { grid-template-columns: repeat(5, minmax(0, 1fr)) auto; }
.mini-list { display: grid; gap: 8px; margin-top: 16px; }
.mini-list > div { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; padding: 12px; border-radius: 14px; background: rgba(255,255,255,.45); }
.mini-list span { color: #7d685e; font-size: 13px; }
.leader-panel { margin-top: 18px; }
.row-actions { display: flex; gap: 8px; }
@media (max-width: 900px) { .grid.two, .form-grid, .inline-form, .inline-form.wide { grid-template-columns: 1fr; } }
</style>
