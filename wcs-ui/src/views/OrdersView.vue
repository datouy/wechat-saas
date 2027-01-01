<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api/client'
import type { OrderDetailRow, OrderPageRow, RefundRow } from '../types'
import { label } from '../utils/labels'

const route = useRoute()
const router = useRouter()
const orders = ref<OrderPageRow[]>([])
const status = ref('')
const deliveryType = ref('')
const keyword = ref('')
const page = ref(1)
const pageSize = ref(20)
const totalElements = ref(0)
const totalPages = ref(0)
const loading = ref(true)
const error = ref('')
const selectedOrders = ref<OrderPageRow[]>([])
const bulkDialog = ref(false)
const bulkForm = reactive({ company: '顺丰', trackingNos: '' })

const deliverDialog = ref(false)
const deliverTarget = ref<OrderPageRow | null>(null)
const deliverForm = reactive({ company: '顺丰', trackingNo: '' })

const refundDialog = ref(false)
const refundTarget = ref<OrderPageRow | null>(null)
const refundForm = reactive({ amountYuan: 0, reason: '', restoreStock: false })
const refundKey = ref('')

const detailDialog = ref(false)
const detailTarget = ref<OrderDetailRow | null>(null)
const detailLoading = ref(false)
const syncingOrderId = ref(0)
const actingOrderId = ref(0)

const statuses = [
  { value: '', label: '全部' },
  { value: 'PENDING', label: '待支付' },
  { value: 'PAID', label: '待履约' },
  { value: 'DELIVERING', label: '配送中' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'REFUNDED', label: '已退款' },
  { value: 'CANCELLED', label: '已取消' }
]

function money(cents: number | null | undefined) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value: string | null | undefined) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-'
}

function remaining(row: OrderPageRow) {
  return Math.max(0, row.payAmountCent - (row.refundedAmountCent || 0) - (row.refundProcessingAmountCent || 0))
}

function refundBadge(row: OrderPageRow) {
  if (row.refundStatusSummary === '退款失败') return { text: '有退款失败，请处理', tone: 'danger' }
  if (row.refundStatusSummary === '退款中' || row.refundProcessingAmountCent > 0) return { text: '退款处理中', tone: 'warning' }
  return null
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await api.orders({
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      deliveryType: deliveryType.value || undefined,
      page: page.value,
      size: pageSize.value
    })
    orders.value = result.content
    totalElements.value = result.totalElements
    totalPages.value = result.totalPages
  } catch (err) {
    error.value = err instanceof Error ? err.message : '订单加载失败'
  } finally {
    loading.value = false
  }
}

function syncQuery() {
  const query: Record<string, string> = {}
  if (status.value) query.status = status.value
  if (deliveryType.value) query.deliveryType = deliveryType.value
  if (keyword.value.trim()) query.keyword = keyword.value.trim()
  void router.replace({ query })
}

function setStatus(value: string) {
  status.value = value
  page.value = 1
  syncQuery()
  void load()
}

function search() {
  page.value = 1
  syncQuery()
  void load()
}

watch(() => route.query, query => {
  const nextStatus = String(query.status || '')
  const nextKeyword = String(query.keyword || '')
  const nextDelivery = String(query.deliveryType || '')
  if (nextStatus !== status.value || nextKeyword !== keyword.value || nextDelivery !== deliveryType.value) {
    status.value = nextStatus
    keyword.value = nextKeyword
    deliveryType.value = nextDelivery
    page.value = 1
    void load()
  }
})

async function syncPayment(row: OrderPageRow) {
  syncingOrderId.value = row.id
  try {
    const updated = await api.syncOrderPayment(row.id)
    if (updated.status === 'PAID') ElMessage.success('已核对：微信支付成功，订单已更新为待履约')
    else ElMessage.info('微信暂未收到这笔订单的成功付款，请让顾客重新支付或稍后重试')
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '核对支付失败')
  } finally {
    syncingOrderId.value = 0
  }
}

async function pay(row: OrderPageRow) {
  try {
    await api.payOrder(row.id)
    ElMessage.success('演示订单已标记支付')
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '支付失败')
  }
}

function openDeliver(row: OrderPageRow) {
  deliverTarget.value = row
  deliverForm.company = row.logisticsCompany || '顺丰'
  deliverForm.trackingNo = row.logisticsNo || ''
  deliverDialog.value = true
}

async function saveDeliver() {
  if (!deliverTarget.value) return
  if (!deliverForm.company.trim() || !deliverForm.trackingNo.trim()) {
    ElMessage.warning('请填写物流公司和单号')
    return
  }
  try {
    await api.deliverOrder(deliverTarget.value.id, { company: deliverForm.company, trackingNo: deliverForm.trackingNo })
    ElMessage.success('订单已发货')
    deliverDialog.value = false
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '发货失败')
  }
}

async function quickVerify(row: OrderPageRow) {
  try {
    const result = await ElMessageBox.prompt(
      `客户 ${row.memberName} · ${goodsSummary(row)} · 实付 ${money(row.payAmountCent)}。请核对自提码后确认：`,
      `自提核销（${row.pickupPointName || '自提点'}）`,
      { inputValue: row.pickupCode || '', inputPlaceholder: '输入或扫码 PK 开头核销码' }
    )
    actingOrderId.value = row.id
    await api.verifyPickup(row.id, result.value || '')
    ElMessage.success('自提核销成功，订单已完成')
    await load()
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '核销失败')
  } finally {
    actingOrderId.value = 0
  }
}

async function complete(row: OrderPageRow) {
  try {
    await ElMessageBox.confirm('确认客户已收货并完成订单？', '完成订单', { type: 'info' })
    await api.completeOrder(row.id)
    ElMessage.success('订单已完成')
    await load()
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

async function cancel(row: OrderPageRow) {
  try {
    const result = await ElMessageBox.prompt('填写取消原因（将自动释放库存与优惠券）', '取消待支付订单', { inputValue: '商家取消' })
    await api.cancelOrder(row.id, result.value || '商家取消')
    ElMessage.success('订单已取消并释放库存')
    await load()
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '取消失败')
  }
}

function openRefund(row: OrderPageRow) {
  refundTarget.value = row
  refundForm.amountYuan = Number((remaining(row) / 100).toFixed(2))
  refundForm.reason = '用户申请退款'
  // Default stock return only for a single full refund on an unshipped order.
  refundForm.restoreStock = row.status === 'PAID' && (row.refundedAmountCent || 0) === 0
  refundKey.value = 'refund-' + row.id + '-' + Date.now() + '-' + Math.random().toString(16).slice(2)
  refundDialog.value = true
}

async function saveRefund() {
  if (!refundTarget.value) return
  const amountCent = Math.round(Number(refundForm.amountYuan || 0) * 100)
  if (amountCent <= 0) {
    ElMessage.warning('退款金额必须大于 0')
    return
  }
  if (amountCent > remaining(refundTarget.value)) {
    ElMessage.warning('退款金额不能超过剩余可退金额 ' + money(remaining(refundTarget.value)))
    return
  }
  try {
    const refund = await api.refundOrder(refundTarget.value.id, amountCent, refundForm.reason || '用户申请退款', refundKey.value, refundForm.restoreStock)
    if (refund.status === 'SUCCESS') ElMessage.success('退款已到账，可刷新订单确认状态')
    else if (refund.status === 'FAILED') ElMessage.error('退款被拒绝，请到“履约与售后 → 售后”或刷新查看失败原因')
    else ElMessage.success('退款已受理，微信正在处理，可在订单详情查看退款进度')
    refundDialog.value = false
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '退款失败')
  }
}

async function retryRefund(refundRow: RefundRow) {
  if (!detailTarget.value) return
  try {
    await ElMessageBox.confirm(
      `重试退款 ${money(refundRow.amountCent)}。系统将沿用原退款单号 ${refundRow.refundNo}，微信侧自动防重复退款。`,
      '重试失败退款', { type: 'warning' }
    )
    const result = await api.retryOrderRefund(detailTarget.value.order.id, refundRow.id)
    if (result.status === 'SUCCESS') ElMessage.success('退款已重试并到账')
    else if (result.status === 'FAILED') ElMessage.error('退款再次被拒绝：' + (result.errorMessage || result.reason || '请检查微信商户号余额'))
    else ElMessage.success('退款已重新提交，正在等待微信确认')
    detailTarget.value = await api.orderDetail(detailTarget.value.order.id)
    await load()
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '重试失败')
  }
}

async function openDetail(row: OrderPageRow) {
  detailDialog.value = true
  detailLoading.value = true
  try {
    detailTarget.value = await api.orderDetail(row.id)
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '加载订单详情失败')
  } finally {
    detailLoading.value = false
  }
}

function goodsSummary(row: OrderPageRow) {
  const items = row.items || []
  if (!items.length) return '查看商品明细'
  const first = items[0]
  const firstText = first.productName + (first.skuName && first.skuName !== '默认规格' ? '（' + first.skuName + '）' : '') + ' ×' + first.quantity
  return items.length > 1 ? `${firstText} 等 ${items.length} 种商品` : firstText
}

function selectOrders(rows: OrderPageRow[]) {
  selectedOrders.value = rows
}

function openBulkDeliver() {
  const delivering = selectedOrders.value.filter(row => row.status === 'PAID' && row.deliveryType !== 'PICKUP')
  if (!delivering.length) {
    ElMessage.warning('请先勾选“送货上门”的待履约订单（自提订单请直接点“核销”）')
    return
  }
  bulkForm.company = '顺丰'
  bulkForm.trackingNos = ''
  bulkDialog.value = true
}

async function saveBulkDeliver() {
  const rows = selectedOrders.value.filter(row => row.status === 'PAID' && row.deliveryType !== 'PICKUP')
  const trackingNos = bulkForm.trackingNos.split(/\r?\n/).map(item => item.trim()).filter(Boolean)
  if (!bulkForm.company.trim() || trackingNos.length !== rows.length) {
    ElMessage.warning(`请为 ${rows.length} 个订单逐行填写物流单号`)
    return
  }
  try {
    await api.bulkDeliver(rows.map((row, index) => ({
      orderId: row.id,
      company: bulkForm.company,
      trackingNo: trackingNos[index]
    })))
    selectedOrders.value = []
    bulkDialog.value = false
    ElMessage.success(`已批量发货 ${rows.length} 单`)
    await load()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '批量发货失败')
  }
}

async function exportOrders() {
  try {
    const blob = await api.exportOrders(status.value || undefined, keyword.value.trim() || undefined, deliveryType.value || undefined)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    const now = new Date()
    link.download = `订单导出-${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}.csv`
    link.click()
    URL.revokeObjectURL(url)
    ElMessage.success('已导出中文 CSV（金额单位：元，时间为北京时间），可直接用 Excel 打开')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '导出失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">订单履约工作台</p><h2>订单履约</h2><p>自提单直接核销、快递单批量发货，商品、自提点、备注和退款进度一屏看全。</p></div>
      <span class="online-pill"><i></i> 共 {{ totalElements }} 笔订单</span>
    </section>
    <div class="orders-toolbar glass-card toolbar-card">
      <div class="filter-capsules">
        <button v-for="item in statuses" :key="item.value" type="button" :class="{ active: status === item.value }" @click="setStatus(item.value)">{{ item.label }}</button>
      </div>
      <div class="search-bar">
        <el-select v-model="deliveryType" placeholder="全部配送方式" clearable style="width:140px" @change="search">
          <el-option label="社区自提" value="PICKUP" /><el-option label="送货上门" value="HOME" />
        </el-select>
        <el-input v-model="keyword" placeholder="搜索订单号 / 自提码 / 客户昵称 / 手机号" clearable style="width:300px" @keyup.enter="search" @clear="search" />
        <button class="button" type="button" @click="search">搜索</button>
        <button class="button" type="button" @click="exportOrders">导出 Excel 可用 CSV</button>
        <button class="button primary" type="button" @click="openBulkDeliver">批量发货{{ selectedOrders.length ? ` (${selectedOrders.filter(row => row.status === 'PAID').length})` : '' }}</button>
      </div>
    </div>
    <div v-if="error" class="form-error">{{ error }}</div>
    <el-skeleton v-if="loading" :rows="5" animated />
    <section v-else class="glass-card table-card" v-tilt>
      <el-table :data="orders" class="glass-table" empty-text="没有符合条件的订单">
        <el-table-column type="selection" width="42" @selection-change="selectOrders" />
        <el-table-column label="商品与订单" min-width="280">
          <template #default="{ row }">
            <div class="goods-cell">
              <div class="goods-title" @click="openDetail(row)">{{ goodsSummary(row) }}</div>
              <small class="order-meta">{{ row.orderNo }} · {{ time(row.createdAt) }}</small>
              <small v-if="row.remark" class="remark-tag">备注：{{ row.remark }}</small>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="客户与履约方式" min-width="190">
          <template #default="{ row }">
            <strong>{{ row.memberName }}</strong> <span class="pill-small">{{ row.deliveryType === 'PICKUP' ? '自提' : '配送' }}</span>
            <div class="cell-sub">
              <span v-if="row.deliveryType === 'PICKUP'">{{ row.pickupPointName || '未指定自提点' }}<br />自提码：<b>{{ row.pickupCode || '-' }}</b></span>
              <span v-else>{{ row.receiverName || '' }} {{ row.receiverPhone || '' }}<br />{{ row.deliveryAddress || '-' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="135">
          <template #default="{ row }">
            <strong>{{ money(row.payAmountCent) }}</strong>
            <div class="cell-sub" v-if="row.couponAmountCent || row.marketingDiscountCent || row.memberDiscountCent">
              优惠 {{ money((row.couponAmountCent || 0) + (row.marketingDiscountCent || 0) + (row.memberDiscountCent || 0)) }}
            </div>
            <div class="cell-sub" v-if="row.refundedAmountCent">已退 {{ money(row.refundedAmountCent) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="135">
          <template #default="{ row }">
            <span class="status-pill">{{ row.deliveryType === 'PICKUP' && row.status === 'PAID' ? '待自提' : label('orderStatus', row.status) }}</span>
            <div v-if="refundBadge(row)" class="refund-warn" :class="refundBadge(row)?.tone">{{ refundBadge(row)?.text }}</div>
            <div v-if="row.logisticsNo" class="cell-sub">{{ row.logisticsCompany }} {{ row.logisticsNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230">
          <template #default="{ row }">
            <div class="order-actions">
              <button v-if="row.status === 'PENDING' && row.paymentMode === 'WECHAT'" type="button" class="text-link" :disabled="syncingOrderId === row.id" @click="syncPayment(row)">核对支付状态</button>
              <button v-if="row.status === 'PENDING' && row.paymentMode !== 'WECHAT'" type="button" class="text-link" @click="pay(row)">模拟收款</button>
              <button v-if="row.status === 'PENDING'" type="button" class="text-link danger" @click="cancel(row)">取消</button>
              <button v-if="row.status === 'PAID' && row.deliveryType === 'PICKUP'" type="button" class="text-link strong" :disabled="actingOrderId === row.id" @click="quickVerify(row)">自提核销</button>
              <button v-if="row.status === 'PAID' && row.deliveryType !== 'PICKUP'" type="button" class="text-link strong" @click="openDeliver(row)">发货</button>
              <button v-if="row.status === 'DELIVERING'" type="button" class="text-link" @click="complete(row)">确认完成</button>
              <button type="button" class="text-link" @click="openDetail(row)">详情</button>
              <button v-if="['PAID','DELIVERING','COMPLETED'].includes(row.status) && remaining(row) > 0" type="button" class="text-link danger" @click="openRefund(row)">退款</button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination-row">
        <el-pagination background layout="total, sizes, prev, pager, next, jumper" :current-page="page" :page-size="pageSize" :page-sizes="[10, 20, 50, 100]" :total="totalElements"
          @current-change="(p: number) => { page = p; load() }" @size-change="(s: number) => { pageSize = s; page = 1; load() }" />
      </div>
    </section>

    <el-dialog v-model="detailDialog" title="订单详情与退款记录" width="680px">
      <el-skeleton v-if="detailLoading" :rows="4" animated />
      <template v-else-if="detailTarget">
        <div class="detail-summary">
          <div><span>订单号</span><strong>{{ detailTarget.order.orderNo }}</strong></div>
          <div><span>客户</span><strong>{{ detailTarget.order.memberName }}</strong></div>
          <div><span>履约</span><strong>{{ detailTarget.order.deliveryType === 'PICKUP' ? '社区自提 · ' + (detailTarget.order.pickupPointName || '') + ' · ' + (detailTarget.order.pickupAddress || '') : '送货上门 · ' + (detailTarget.order.deliveryAddress || '') }}</strong></div>
          <div><span>联系方式</span><strong>{{ detailTarget.order.receiverPhone || '-' }}</strong></div>
          <div v-if="detailTarget.order.remark" class="full-line"><span>客户备注</span><strong class="remark-text">{{ detailTarget.order.remark }}</strong></div>
        </div>
        <el-table :data="detailTarget.items" class="glass-table" size="small">
          <el-table-column prop="productName" label="商品" min-width="160" />
          <el-table-column prop="skuName" label="规格" min-width="100" />
          <el-table-column label="单价" width="90"><template #default="{ row }">{{ money(row.unitPriceCent) }}</template></el-table-column>
          <el-table-column prop="quantity" label="数量" width="70" />
          <el-table-column label="小计" width="100"><template #default="{ row }">{{ money(row.subtotalCent) }}</template></el-table-column>
        </el-table>
        <h4 class="sub-title">退款记录（{{ detailTarget.refunds.length }}）</h4>
        <el-table v-if="detailTarget.refunds.length" :data="detailTarget.refunds" class="glass-table" size="small">
          <el-table-column prop="refundNo" label="退款单号" min-width="150" />
          <el-table-column label="金额" width="90"><template #default="{ row }">{{ money(row.amountCent) }}</template></el-table-column>
          <el-table-column label="状态与原因" min-width="180">
            <template #default="{ row }">
              <span>{{ label('refundStatus', row.status, row.status) }}</span>
              <div v-if="row.errorMessage" class="error-hint">{{ row.errorMessage }}</div>
              <div v-else class="cell-sub">{{ row.reason }}</div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <button v-if="row.status === 'FAILED'" type="button" class="text-link" @click="retryRefund(row)">重试退款</button>
            </template>
          </el-table-column>
        </el-table>
        <p v-else class="muted">暂无退款记录</p>
      </template>
    </el-dialog>

    <el-dialog v-model="deliverDialog" title="订单发货" width="420px">
      <p class="dialog-hint">{{ deliverTarget?.orderNo }} · {{ deliverTarget?.memberName }}<br />{{ deliverTarget?.deliveryAddress }}</p>
      <el-form label-position="top">
        <el-form-item label="物流公司"><el-select v-model="deliverForm.company" filterable allow-create style="width:100%"><el-option label="顺丰速运" value="顺丰" /><el-option label="京东物流" value="京东" /><el-option label="中通快递" value="中通" /><el-option label="圆通速递" value="圆通" /><el-option label="韵达快递" value="韵达" /><el-option label="极兔速递" value="极兔" /><el-option label="邮政快递" value="邮政" /></el-select></el-form-item>
        <el-form-item label="物流单号"><el-input v-model="deliverForm.trackingNo" maxlength="64" placeholder="扫描或输入快递单号" /></el-form-item>
      </el-form>
      <template #footer><button class="button" type="button" @click="deliverDialog = false">取消</button><button class="button primary" type="button" @click="saveDeliver">确认发货</button></template>
    </el-dialog>

    <el-dialog v-model="refundDialog" title="订单退款" width="480px">
      <div class="refund-target">
        <strong>{{ refundTarget?.memberName }} · {{ refundTarget ? money(remaining(refundTarget)) : '' }} 可退</strong>
        <p v-for="item in refundTarget?.items || []" :key="item.id">{{ item.productName }} {{ item.skuName }} × {{ item.quantity }}（{{ money(item.subtotalCent) }}）</p>
      </div>
      <el-form label-position="top">
        <el-form-item label="退款金额（元）"><el-input-number v-model="refundForm.amountYuan" :min="0.01" :max="refundTarget ? Number((remaining(refundTarget) / 100).toFixed(2)) : 0" :precision="2" style="width:100%" /></el-form-item>
        <el-form-item label="退款原因（微信用户可见，最多 80 字）"><el-input v-model="refundForm.reason" maxlength="80" show-word-limit /></el-form-item>
        <el-form-item label="库存处理">
          <el-checkbox v-model="refundForm.restoreStock">商品已收回仓库/自提点，退款后将库存回补上架</el-checkbox>
          <small class="muted">提示：坏果仅退款、顾客已提走商品时请勿勾选，避免仓库账实不符。</small>
        </el-form-item>
      </el-form>
      <template #footer><button class="button" type="button" @click="refundDialog = false">取消</button><button class="button primary" type="button" @click="saveRefund">确认退款</button></template>
    </el-dialog>

    <el-dialog v-model="bulkDialog" title="批量发货（仅送货上门订单）" width="520px">
      <p class="dialog-hint">已选择 {{ selectedOrders.filter(row => row.status === 'PAID' && row.deliveryType !== 'PICKUP').length }} 个待发货订单，请按下方订单顺序逐行填写物流单号。</p>
      <el-form label-position="top"><el-form-item label="物流公司"><el-input v-model="bulkForm.company" /></el-form-item><el-form-item label="物流单号（每行一个）"><el-input v-model="bulkForm.trackingNos" type="textarea" :rows="7" /></el-form-item></el-form>
      <div class="bulk-orders"><span v-for="row in selectedOrders.filter(item => item.status === 'PAID' && item.deliveryType !== 'PICKUP')" :key="row.id">{{ row.orderNo }}</span></div>
      <template #footer><button class="button" type="button" @click="bulkDialog = false">取消</button><button class="button primary" type="button" @click="saveBulkDeliver">确认批量发货</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.order-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.order-actions .danger, .text-link.danger { color: #9f3f32; }
.text-link.strong { font-weight: 700; }
.dialog-hint { margin: 0 0 14px; color: var(--muted); font-size: 12px; }
.muted, .cell-sub { color: var(--muted); }
.cell-sub { font-size: 11px; line-height: 1.6; margin-top: 3px; }
.orders-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap; }
.toolbar-card { padding: 16px 20px; }
.search-bar { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.bulk-orders { max-height: 100px; overflow: auto; display: flex; flex-wrap: wrap; gap: 6px; }
.bulk-orders span { padding: 4px 7px; border-radius: 8px; background: rgba(196,91,60,.08); color: var(--muted); font-size: 10px; }
.goods-cell { display: grid; gap: 3px; }
.goods-title { font-weight: 650; color: var(--ink); cursor: pointer; }
.goods-title:hover { color: var(--accent-deep); }
.order-meta { color: var(--muted); font-size: 11px; }
.remark-tag { display: inline-block; padding: 2px 6px; border-radius: 6px; background: rgba(196,145,60,.14); color: #8a641f; font-size: 11px; width: fit-content; }
.pill-small { display: inline-block; margin-left: 6px; padding: 2px 6px; border-radius: 6px; background: rgba(196,91,60,.1); color: var(--accent-deep); font-size: 10px; }
.refund-warn { margin-top: 4px; font-size: 11px; font-weight: 600; }
.refund-warn.danger { color: #b33d2e; }
.refund-warn.warning { color: #94651d; }
.pagination-row { display: flex; justify-content: flex-end; margin-top: 16px; }
.detail-summary { display: grid; gap: 8px; margin-bottom: 16px; padding: 14px; border-radius: 12px; background: rgba(255,255,255,.45); font-size: 12px; }
.detail-summary div { display: flex; gap: 12px; }
.detail-summary span { color: var(--muted); min-width: 62px; }
.sub-title { margin: 18px 0 10px; font-size: 14px; }
.refund-target { margin-bottom: 12px; padding: 12px; border-radius: 12px; background: rgba(196,91,60,.07); font-size: 12px; }
.refund-target p { margin: 4px 0 0; color: var(--muted); }
.error-hint { color: #b33d2e; font-size: 11px; margin-top: 2px; }
@media (max-width: 820px) { .orders-toolbar { align-items: stretch; flex-direction: column; } }
</style>

