<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type {
  CommissionRow, LeaderWithdrawalRow, ReconciliationRow, ReconciliationSummaryRow, PaymentBillSummaryRow
} from '../types'
import { label } from '../utils/labels'

const loading = ref(true)
const days = ref(30)
const summary = ref<ReconciliationSummaryRow | null>(null)
const reconciliation = ref<ReconciliationRow[]>([])
const commissions = ref<CommissionRow[]>([])
const withdrawals = ref<LeaderWithdrawalRow[]>([])
const now = new Date()
const billDate = ref(new Date(now.getTime() - now.getTimezoneOffset() * 60_000).toISOString().slice(0, 10))
const billSummary = ref<PaymentBillSummaryRow | null>(null)
const importingBill = ref(false)

function money(cents: number | null | undefined) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value: string | null | undefined) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-'
}

async function load() {
  loading.value = true
  const results = await Promise.allSettled([
    api.financeSummary(days.value), api.reconciliation(days.value), api.commissions(), api.leaderWithdrawals()
  ])
  if (results[0].status === 'fulfilled') summary.value = results[0].value
  if (results[1].status === 'fulfilled') reconciliation.value = results[1].value
  if (results[2].status === 'fulfilled') commissions.value = results[2].value
  if (results[3].status === 'fulfilled') withdrawals.value = results[3].value
  loading.value = false
}

async function settleCommission(row: CommissionRow) {
  try {
    await ElMessageBox.confirm(`确认结算团长 ${row.leaderId} 的 ${money(row.amountCent)} 佣金？`, '团长结算', { type: 'info' })
    await api.settleCommission(row.id)
    commissions.value = await api.commissions()
    ElMessage.success('佣金已进入团长可提现余额')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '结算失败')
  }
}

async function reviewWithdrawal(row: LeaderWithdrawalRow, approved: boolean) {
  try {
    const prompt = await ElMessageBox.prompt(approved ? '审核通过后等待打款' : '填写驳回原因', approved ? '通过提现' : '驳回提现', {
      inputValue: approved ? '资料核验通过' : '', inputPlaceholder: '审核备注'
    })
    await api.reviewLeaderWithdrawal(row.id, approved, prompt.value || '')
    withdrawals.value = await api.leaderWithdrawals()
    ElMessage.success('提现审核已完成')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '审核失败')
  }
}

async function markPaid(row: LeaderWithdrawalRow) {
  try {
    await ElMessageBox.confirm(`确认已向 ${row.accountName} 打款 ${money(row.amountCent)}？`, '确认提现打款', { type: 'warning' })
    await api.markLeaderWithdrawalPaid(row.id)
    withdrawals.value = await api.leaderWithdrawals()
    ElMessage.success('提现已标记为打款成功')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

async function importBill() {
  importingBill.value = true
  try {
    billSummary.value = await api.importWechatBill(billDate.value)
    ElMessage.success(billSummary.value.balanced ? '官方账单导入成功，账实一致' : '官方账单已导入，存在差异')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '账单导入失败') }
  finally { importingBill.value = false }
}

async function loadBillSummary() {
  try { billSummary.value = await api.wechatBillSummary(billDate.value) }
  catch { billSummary.value = null }
}

onMounted(async () => { await load(); await loadBillSummary() })
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">财务结算</p><h2>财务结算</h2><p>对比订单应计与支付流水，处理团长佣金和提现。</p></div>
      <div class="search-row"><el-select v-model="days" style="width:110px" @change="load"><el-option label="近 7 天" :value="7" /><el-option label="近 30 天" :value="30" /><el-option label="近 90 天" :value="90" /></el-select><button class="button" type="button" :disabled="loading" @click="load">刷新</button></div>
    </section>

    <section v-if="summary" class="finance-metrics">
      <div class="metric-card glass-card"><span class="eyebrow">订单应计</span><strong>{{ money(summary.expectedInflowCent) }}</strong><small>订单应计收款</small></div>
      <div class="metric-card glass-card"><span class="eyebrow">流水入账</span><strong>{{ money(summary.actualInflowCent) }}</strong><small>支付流水入账</small></div>
      <div class="metric-card glass-card"><span class="eyebrow">退款支出</span><strong>{{ money(summary.actualOutflowCent) }}</strong><small>退款出账</small></div>
      <div class="metric-card glass-card" :class="{ warning: !summary.balanced }"><span class="eyebrow">账实差额</span><strong>{{ money(summary.differenceCent) }}</strong><small>{{ summary.balanced ? '账实一致' : '存在待核对差异' }}</small></div>
    </section>

    <section class="glass-card finance-card">
      <el-tabs>
        <el-tab-pane label="微信官方账单">
          <div class="bill-toolbar"><div><strong>商户平台交易账单</strong><p>下载并解析微信支付官方 CSV，与本地支付时间和金额逐单核对。</p></div><div class="search-row"><el-date-picker v-model="billDate" type="date" value-format="YYYY-MM-DD" style="width:150px" @change="loadBillSummary" /><button class="button primary" type="button" :disabled="importingBill" @click="importBill">{{ importingBill ? '导入中' : '导入官方账单' }}</button></div></div>
          <template v-if="billSummary"><div class="bill-metrics"><div><span>本地订单</span><strong>{{ billSummary.localCount }}</strong></div><div><span>官方记录</span><strong>{{ billSummary.billCount }}</strong></div><div><span>本地金额</span><strong>{{ money(billSummary.localAmountCent) }}</strong></div><div><span>官方金额</span><strong>{{ money(billSummary.billAmountCent) }}</strong></div><div :class="{ danger: !billSummary.balanced }"><span>差异</span><strong>{{ money(billSummary.differenceCent) }}</strong></div></div><el-table :data="billSummary.mismatches" class="glass-table" empty-text="官方账单与本地订单一致"><el-table-column label="差异类型" width="150"><template #default="{ row }">{{ label('billMismatchType', row.type) }}</template></el-table-column><el-table-column prop="orderNo" label="订单号" min-width="190" /><el-table-column label="本地金额" width="120"><template #default="{ row }">{{ money(row.localAmountCent) }}</template></el-table-column><el-table-column label="官方金额" width="120"><template #default="{ row }">{{ money(row.billAmountCent) }}</template></el-table-column><el-table-column prop="message" label="说明" min-width="220" /></el-table></template>
          <p v-else class="muted-copy">选择日期后导入官方账单，或查询当日已导入结果。</p>
        </el-tab-pane>
        <el-tab-pane label="支付对账">
          <el-table :data="reconciliation" class="glass-table" empty-text="所选周期暂无流水">
            <el-table-column prop="date" label="日期" width="130" />
            <el-table-column label="渠道" width="160"><template #default="{ row }">{{ label('channelFlow', row.channel) }}</template></el-table-column>
            <el-table-column label="收款" width="130"><template #default="{ row }">{{ money(row.inflowCent) }}</template></el-table-column>
            <el-table-column label="支出" width="130"><template #default="{ row }">{{ money(row.outflowCent) }}</template></el-table-column>
            <el-table-column label="净入账" width="130"><template #default="{ row }">{{ money(row.netCent) }}</template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="团长佣金">
          <el-table :data="commissions" class="glass-table" empty-text="暂无佣金记录">
            <el-table-column prop="orderNo" label="订单号" min-width="180" />
            <el-table-column prop="leaderId" label="团长 ID" width="100" />
            <el-table-column label="佣金" width="110"><template #default="{ row }">{{ money(row.amountCent) }}</template></el-table-column>
            <el-table-column label="状态" width="130"><template #default="{ row }">{{ label('commissionStatus', row.status) }}</template></el-table-column>
            <el-table-column label="创建时间" width="170"><template #default="{ row }">{{ time(row.createdAt) }}</template></el-table-column>
            <el-table-column label="操作" width="100"><template #default="{ row }"><button v-if="row.status === 'PENDING'" class="text-link" type="button" @click="settleCommission(row)">结算</button><span v-else class="muted-copy">已处理</span></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="提现审核">
          <el-table :data="withdrawals" class="glass-table" empty-text="暂无提现申请">
            <el-table-column label="团长/账户" min-width="180"><template #default="{ row }">{{ row.leaderId }} · {{ row.accountName }}<br /><small>{{ row.bankName || '' }} {{ row.accountNo }}</small></template></el-table-column>
            <el-table-column label="金额" width="110"><template #default="{ row }">{{ money(row.amountCent) }}</template></el-table-column>
            <el-table-column label="状态" width="110"><template #default="{ row }">{{ label('withdrawalStatus', row.status) }}</template></el-table-column>
            <el-table-column label="申请时间" width="170"><template #default="{ row }">{{ time(row.createdAt) }}</template></el-table-column>
            <el-table-column label="操作" width="170"><template #default="{ row }"><button v-if="row.status === 'REQUESTED'" class="text-link" type="button" @click="reviewWithdrawal(row, true)">通过</button><button v-if="row.status === 'REQUESTED'" class="text-link danger" type="button" @click="reviewWithdrawal(row, false)">驳回</button><button v-if="row.status === 'APPROVED'" class="text-link" type="button" @click="markPaid(row)">标记打款</button></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>
  </div>
</template>

<style scoped>
.finance-metrics { display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 14px; }
.metric-card { padding: 18px; display: grid; gap: 7px; }
.metric-card strong { font-family: Georgia, 'Songti SC', serif; font-size: 27px; }
.metric-card small { color: var(--muted); font-size: 10px; }
.metric-card.warning { border-color: rgba(159,63,50,.28); background: rgba(159,63,50,.07); }
.finance-card { padding: 20px 24px; }
.danger { color: #9f3f32; }
.bill-toolbar { margin-bottom: 16px; display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; }.bill-toolbar p { margin: 4px 0 0; color: var(--muted); font-size: 11px; }.bill-metrics { margin-bottom: 14px; display: grid; grid-template-columns: repeat(5,minmax(0,1fr)); gap: 10px; }.bill-metrics div { padding: 12px; display: grid; gap: 4px; border-radius: 13px; background: rgba(255,255,255,.32); }.bill-metrics span { color: var(--muted); font-size: 9px; }.bill-metrics strong { font-size: 16px; }
@media (max-width: 800px) { .finance-metrics { grid-template-columns: 1fr 1fr; } }
</style>
