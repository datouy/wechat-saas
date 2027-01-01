<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute } from 'vue-router'
import { api } from '../api/client'
import { useAuthStore } from '../store/auth'
import { label } from '../utils/labels'
import type {
  AfterSaleAdminRow, InvoiceRow, LogisticsTrackRow, OrderPageRow, ReviewRow,
  ServiceConversationRow, ShippingTemplateRow
} from '../types'

const loading = ref(true)
const auth = useAuthStore()
const route = useRoute()
const canIssueInvoices = computed(() => auth.user?.role === 'OWNER')
const canManageFulfillment = computed(() => auth.user?.role === 'OWNER' || auth.user?.role === 'MANAGER')
const error = ref('')
const requestedTab = String(route.query.tab || '')
const VALID_TABS = ['shipping', 'pickup', 'fulfillment', 'after-sales', 'reviews', 'service', 'invoices']
const activeTab = ref(VALID_TABS.includes(requestedTab) ? requestedTab : 'shipping')
watch(() => route.query.tab, tab => {
  if (tab && VALID_TABS.includes(String(tab))) activeTab.value = String(tab)
})
const shippingTemplates = ref<ShippingTemplateRow[]>([])
const orders = ref<OrderPageRow[]>([])
const afterSales = ref<AfterSaleAdminRow[]>([])
const reviews = ref<ReviewRow[]>([])
const conversations = ref<ServiceConversationRow[]>([])
const invoices = ref<InvoiceRow[]>([])
const selectedConversationId = ref<number | null>(null)
const selectedConversation = computed(() => conversations.value.find(item => item.id === selectedConversationId.value) || null)

const shippingDialog = ref(false)
const shippingForm = reactive({
  id: null as number | null,
  name: '',
  defaultFeeYuan: 0,
  freeThresholdYuan: 0,
  enabled: true,
  isDefault: false
})
interface ZoneRow { provincePattern: string; cityPattern: string; feeYuan: number; freeThresholdYuan: number | null }
const zoneRows = ref<ZoneRow[]>([])
const shippingSaving = ref(false)

const pickupPoints = ref<Record<string, any>[]>([])
const communities = ref<Record<string, any>[]>([])
const pickupSaving = ref(false)
const pointDialog = ref(false)
const pointForm = reactive({ id: null as number | null, communityId: null as number | null, name: '', address: '', contactName: '', contactPhone: '', enabled: true, newCommunityName: '', newCommunityAddress: '' })

async function loadPickupData() {
  const [points, comms] = await Promise.all([api.pickupPoints(true), api.communities()])
  pickupPoints.value = points
  communities.value = comms
}

function openPointDialog(row?: Record<string, any>) {
  pointForm.id = row ? Number(row.id) : null
  pointForm.communityId = row ? Number(row.communityId) : (communities.value[0] ? Number(communities.value[0].id) : null)
  pointForm.name = row ? String(row.name || '') : ''
  pointForm.address = row ? String(row.address || '') : ''
  pointForm.contactName = row ? String(row.contactName || '') : ''
  pointForm.contactPhone = row ? String(row.contactPhone || '') : ''
  pointForm.enabled = row ? Boolean(row.enabled) : true
  pointForm.newCommunityName = ''
  pointForm.newCommunityAddress = ''
  pointDialog.value = true
}

async function savePoint() {
  if (!pointForm.name.trim() || !pointForm.address.trim()) {
    ElMessage.warning('请填写自提点名称和详细地址')
    return
  }
  pickupSaving.value = true
  try {
    let communityId = pointForm.communityId
    if (!communityId && pointForm.newCommunityName.trim()) {
      const created = await api.createCommunity({ name: pointForm.newCommunityName.trim(), address: pointForm.newCommunityAddress.trim() || pointForm.address.trim(), contactName: pointForm.contactName, contactPhone: pointForm.contactPhone, enabled: true })
      communityId = Number(created.id)
    }
    if (!communityId) {
      ElMessage.warning('请选择所属小区/社区，或在下方填写新社区名称')
      pickupSaving.value = false
      return
    }
    const payload = { communityId, name: pointForm.name.trim(), address: pointForm.address.trim(), contactName: pointForm.contactName, contactPhone: pointForm.contactPhone, enabled: pointForm.enabled }
    if (pointForm.id) await api.updatePickupPoint(pointForm.id, payload)
    else await api.createPickupPoint(payload)
    pointDialog.value = false
    await loadPickupData()
    ElMessage.success('自提点已保存，顾客在小程序下单时即可选择')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存自提点失败')
  } finally {
    pickupSaving.value = false
  }
}

const pickupForm = reactive({ orderId: '', code: '' })
const pickupCodeOnly = ref('')
const logisticsDialog = ref(false)
const logisticsTarget = ref<OrderPageRow | null>(null)
const logisticsTracks = ref<LogisticsTrackRow[]>([])
const logisticsForm = reactive({ description: '', status: 'IN_TRANSIT', company: '', trackingNo: '', nodeTime: '' })
const logisticsStatusOptions = ['CREATED', 'PICKED_UP', 'IN_TRANSIT', 'DELIVERING', 'SIGNED', 'EXCEPTION', 'UPDATE', 'RETURNED']
const waybillDialog = ref(false)
const waybillTarget = ref<OrderPageRow | null>(null)
const waybillForm = reactive({ company: '', prefillTrackingNo: '' })

const invoiceDialog = ref(false)
const invoiceTarget = ref<InvoiceRow | null>(null)
const invoiceForm = reactive({ invoiceNo: '', downloadUrl: '' })
const serviceReply = ref('')

function money(cents: number | null | undefined) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value: string | null | undefined) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '-'
}

async function loadAll() {
  loading.value = true
  error.value = ''
  const results = await Promise.allSettled([
    api.shippingTemplates(), api.orders({ page: 1, size: 100 }), api.afterSales(),
    api.reviews(), api.serviceConversations(), api.invoices(),
    canManageFulfillment.value ? api.pickupPoints(true) : Promise.resolve([]),
    canManageFulfillment.value ? api.communities() : Promise.resolve([])
  ])
  if (results[0].status === 'fulfilled') shippingTemplates.value = results[0].value
  if (results[1].status === 'fulfilled') orders.value = results[1].value.content
  if (results[2].status === 'fulfilled') afterSales.value = results[2].value as unknown as AfterSaleAdminRow[]
  if (results[3].status === 'fulfilled') reviews.value = results[3].value
  if (results[4].status === 'fulfilled') conversations.value = results[4].value
  if (results[5].status === 'fulfilled') invoices.value = results[5].value
  if (results[6].status === 'fulfilled') pickupPoints.value = results[6].value
  if (results[7].status === 'fulfilled') communities.value = results[7].value
  if (results.some(item => item.status === 'rejected')) {
    error.value = '部分模块加载失败，请刷新重试。'
  }
  if (!selectedConversationId.value && conversations.value.length) {
    selectedConversationId.value = conversations.value[0].id
  }
  loading.value = false
}

function openShipping(row?: ShippingTemplateRow) {
  shippingForm.id = row?.id || null
  shippingForm.name = row?.name || ''
  shippingForm.defaultFeeYuan = Number(row?.defaultFeeCent || 0) / 100
  shippingForm.freeThresholdYuan = Number(row?.freeThresholdCent || 0) / 100
  shippingForm.enabled = row?.enabled ?? true
  shippingForm.isDefault = row?.isDefault ?? shippingTemplates.value.length === 0
  zoneRows.value = (row?.zones || []).map(z => ({
    provincePattern: z.provincePattern || '',
    cityPattern: z.cityPattern || '',
    feeYuan: Number(z.feeCent || 0) / 100,
    freeThresholdYuan: z.freeThresholdCent ? Number(z.freeThresholdCent) / 100 : null
  }))
  shippingDialog.value = true
}

async function saveShipping() {
  if (!shippingForm.name.trim()) {
    ElMessage.warning('请输入模板名称')
    return
  }
  const zones = zoneRows.value
    .filter(z => z.provincePattern.trim() || z.cityPattern.trim() || z.feeYuan > 0)
    .map(z => ({
      provincePattern: z.provincePattern.trim(),
      cityPattern: z.cityPattern.trim(),
      feeCent: Math.round(Number(z.feeYuan || 0) * 100),
      freeThresholdCent: z.freeThresholdYuan && z.freeThresholdYuan > 0 ? Math.round(z.freeThresholdYuan * 100) : null
    }))
  const payload = {
    name: shippingForm.name,
    defaultFeeCent: Math.round(shippingForm.defaultFeeYuan * 100),
    freeThresholdCent: shippingForm.freeThresholdYuan > 0 ? Math.round(shippingForm.freeThresholdYuan * 100) : null,
    enabled: shippingForm.enabled,
    isDefault: shippingForm.isDefault,
    zones
  }
  shippingSaving.value = true
  try {
    if (shippingForm.id) await api.updateShippingTemplate(shippingForm.id, payload)
    else await api.createShippingTemplate(payload)
    shippingDialog.value = false
    shippingTemplates.value = await api.shippingTemplates()
    ElMessage.success('运费模板已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    shippingSaving.value = false
  }
}

async function deleteShipping(row: ShippingTemplateRow) {
  if (!row.id) return
  try {
    await ElMessageBox.confirm(`确认删除“${row.name}”？`, '删除运费模板', { type: 'warning' })
    await api.deleteShippingTemplate(row.id)
    shippingTemplates.value = await api.shippingTemplates()
    ElMessage.success('模板已删除')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}

async function verifyPickup() {
  if (!pickupForm.orderId || !pickupForm.code.trim()) {
    ElMessage.warning('请输入订单 ID 和自提码')
    return
  }
  try {
    await api.verifyPickup(Number(pickupForm.orderId), pickupForm.code.trim())
    ElMessage.success('自提核销成功')
    pickupForm.code = ''
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '核销失败')
  }
}

async function verifyPickupByCode() {
  if (!pickupCodeOnly.value.trim()) {
    ElMessage.warning('请输入或扫描自提码')
    return
  }
  try {
    const order = await api.verifyPickupCode(pickupCodeOnly.value.trim())
    ElMessage.success(`订单 ${order.orderNo} 核销成功`)
    pickupCodeOnly.value = ''
    orders.value = (await api.orders({ page: 1, size: 100 })).content
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '核销失败')
  }
}

async function openLogistics(row: OrderPageRow) {
  logisticsTarget.value = row
  logisticsTracks.value = await api.logistics(row.id)
  logisticsForm.description = ''
  logisticsForm.status = 'IN_TRANSIT'
  logisticsForm.company = row.logisticsCompany || ''
  logisticsForm.trackingNo = row.logisticsNo || ''
  logisticsForm.nodeTime = ''
  logisticsDialog.value = true
}

async function addTrack() {
  if (!logisticsTarget.value || !logisticsForm.description.trim()) {
    ElMessage.warning('请输入物流节点描述')
    return
  }
  try {
    await api.addLogistics(logisticsTarget.value.id, {
      description: logisticsForm.description,
      status: logisticsForm.status,
      company: logisticsForm.company || null,
      trackingNo: logisticsForm.trackingNo || null,
      nodeTime: logisticsForm.nodeTime || null
    })
    logisticsTracks.value = await api.logistics(logisticsTarget.value.id)
    logisticsForm.description = ''
    ElMessage.success('物流轨迹已追加')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  }
}

async function syncLogistics() {
  if (!logisticsTarget.value) return
  try {
    logisticsTracks.value = await api.syncLogistics(logisticsTarget.value.id)
    ElMessage.success('已同步物流服务商轨迹')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '物流同步失败')
  }
}

function openWaybill(row: OrderPageRow) {
  waybillTarget.value = row
  waybillForm.company = row.logisticsCompany || 'shunfeng'
  waybillForm.prefillTrackingNo = ''
  waybillDialog.value = true
}

async function createWaybill() {
  if (!waybillTarget.value || !waybillForm.company.trim()) {
    ElMessage.warning('请输入物流公司编码')
    return
  }
  try {
    const waybill = await api.createWaybill(waybillTarget.value.id, waybillForm.company.trim(), waybillForm.prefillTrackingNo.trim())
    ElMessage.success(`电子面单已生成：${waybill.waybillNo}`)
    waybillDialog.value = false
    orders.value = (await api.orders({ page: 1, size: 100 })).content
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '电子面单创建失败')
  }
}

async function handleAfterSale(row: AfterSaleAdminRow, approved: boolean) {
  try {
    const prompt = await ElMessageBox.prompt(approved ? '填写处理说明' : '填写拒绝原因', approved ? '通过售后' : '拒绝售后', {
      inputValue: approved ? '审核通过' : '',
      inputPlaceholder: '处理说明'
    })
    let restoreStock: boolean | undefined
    if (approved && (row.type === 'REFUND' || row.type === 'RETURN_REFUND')) {
      const choice = await ElMessageBox.confirm(
        row.type === 'RETURN_REFUND'
          ? '退货退款完成后，是否需要将退回商品加回可售库存？（已损坏报废的商品请点“不回补”）'
          : '这属于“仅退款”（商品不退回）。是否需要把商品加回可售库存？坏果烂菜请勿回补。',
        '确认库存处理', { confirmButtonText: '商品完好，回补库存', cancelButtonText: '不回补（不退货/已损坏）', distinguishCancelAndClose: true, type: 'info' }
      ).then(() => true).catch(action => action === 'cancel' ? false : null)
      if (choice === null) return
      restoreStock = choice
    }
    const result = await api.handleAfterSale(row.id, approved, prompt.value || '', restoreStock)
    afterSales.value = await api.afterSales() as unknown as AfterSaleAdminRow[]
    if (!approved) ElMessage.success('已拒绝该售后申请')
    else if (result.status === 'REFUNDED') ElMessage.success('退款已到账')
    else if (result.status === 'REFUND_FAILED') ElMessage.error('退款被渠道拒绝，可在列表点击“重试退款”并查看原因')
    else ElMessage.success('售后已处理，退款状态见列表')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '处理失败')
  }
}

async function receiveReturn(row: AfterSaleAdminRow) {
  try {
    const prompt = await ElMessageBox.prompt('确认收到退货并退款，填写验收备注', '确认退货', { inputValue: '退货验收通过' })
    await api.receiveAfterSaleReturn(row.id, prompt.value || '', true)
    afterSales.value = await api.afterSales() as unknown as AfterSaleAdminRow[]
    ElMessage.success('已确认收货，退款结果请查看列表状态')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

async function retryAfterSaleRefund(row: AfterSaleAdminRow) {
  try {
    await ElMessageBox.confirm('将沿用原退款单号重新提交微信（微信自动防重复扣款）。确认重试？', '重试退款', { type: 'warning' })
    const result = await api.retryAfterSaleRefund(row.id)
    afterSales.value = await api.afterSales() as unknown as AfterSaleAdminRow[]
    if (result.status === 'REFUNDED') ElMessage.success('退款已成功到账')
    else if (result.status === 'REFUND_FAILED') ElMessage.error('退款仍被拒绝：' + (result.refundError || '请检查微信商户号余额或配置'))
    else ElMessage.success('退款已提交，正在等待微信处理')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '重试失败')
  }
}

async function shipExchange(row: AfterSaleAdminRow) {
  try {
    const company = await ElMessageBox.prompt('输入换货物流公司', '寄出换货商品', { inputPlaceholder: '例如 顺丰' })
    const trackingNo = await ElMessageBox.prompt('输入换货物流单号', '寄出换货商品', { inputPlaceholder: '物流单号' })
    await api.shipAfterSaleExchange(row.id, company.value, trackingNo.value)
    afterSales.value = await api.afterSales() as unknown as AfterSaleAdminRow[]
    ElMessage.success('换货商品已寄出')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

async function openEvidence(assetId: number) {
  try {
    const blob = await api.privateAssetBlob(assetId)
    const url = URL.createObjectURL(blob)
    window.open(url, '_blank', 'noopener,noreferrer')
    window.setTimeout(() => URL.revokeObjectURL(url), 60000)
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '凭证加载失败')
  }
}

async function moderateReview(row: ReviewRow, status: string) {
  try {
    await api.moderateReview(row.id, status)
    reviews.value = await api.reviews()
    ElMessage.success(status === 'APPROVED' ? '评价已通过' : '评价已处理')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '处理失败')
  }
}

async function replyReview(row: ReviewRow) {
  try {
    const prompt = await ElMessageBox.prompt('输入商家回复', '回复评价', {
      inputValue: row.merchantReply || '',
      inputPlaceholder: '感谢您的反馈…'
    })
    await api.replyReview(row.id, prompt.value)
    reviews.value = await api.reviews()
    ElMessage.success('回复已发布')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '回复失败')
  }
}

async function refreshService() {
  conversations.value = await api.serviceConversations()
  if (!selectedConversation.value && conversations.value.length) selectedConversationId.value = conversations.value[0].id
}

async function sendServiceReply() {
  if (!selectedConversation.value || !serviceReply.value.trim()) return
  try {
    await api.replyServiceConversation(selectedConversation.value.id, serviceReply.value.trim())
    serviceReply.value = ''
    await refreshService()
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '发送失败')
  }
}

async function claimConversation() {
  if (!selectedConversation.value) return
  try {
    await api.claimServiceConversation(selectedConversation.value.id)
    await refreshService()
    ElMessage.success('已由你接待该会话')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '接待失败') }
}

async function closeConversation() {
  if (!selectedConversation.value) return
  try {
    await api.closeServiceConversation(selectedConversation.value.id)
    await refreshService()
    ElMessage.success('会话已关闭，会员再次来信时会自动重新打开')
  } catch (err) { ElMessage.error(err instanceof Error ? err.message : '关闭失败') }
}

function openInvoice(row: InvoiceRow) {
  invoiceTarget.value = row
  invoiceForm.invoiceNo = row.invoiceNo || ''
  invoiceForm.downloadUrl = row.downloadUrl || ''
  invoiceDialog.value = true
}

async function issueInvoice() {
  if (!invoiceTarget.value || !invoiceForm.invoiceNo.trim() || !invoiceForm.downloadUrl.trim()) {
    ElMessage.warning('请填写发票号码和下载地址')
    return
  }
  try {
    await api.issueInvoice(invoiceTarget.value.id, invoiceForm.invoiceNo.trim(), invoiceForm.downloadUrl.trim())
    invoices.value = await api.invoices()
    invoiceDialog.value = false
    ElMessage.success('电子发票已开具')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '开票失败')
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="view-stack">
    <section class="view-head glass-card">
      <div><p class="eyebrow">履约中心</p><h2>履约与售后</h2><p>运费、轨迹、核销、客服、评价和电子发票在同一张工作台上完成。</p></div>
      <button type="button" class="button" :disabled="loading" @click="loadAll">{{ loading ? '加载中' : '刷新全部' }}</button>
    </section>
    <div v-if="error" class="form-error">{{ error }}</div>

    <section class="glass-card operations-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="自提点设置" name="pickup">
          <div class="tab-head">
            <div><strong>社区自提点</strong><p>顾客在小程序选“社区自提”时看到的就是这里启用的自提点。没有自提点时，顾客无法提交自提订单。</p></div>
            <button v-if="canManageFulfillment" class="button primary" type="button" @click="openPointDialog()">新增自提点</button>
          </div>
          <el-table :data="pickupPoints" class="glass-table" empty-text="还没有自提点，点击右上角“新增自提点”30 秒建好">
            <el-table-column prop="communityName" label="所属社区" min-width="140" />
            <el-table-column prop="name" label="自提点名称" min-width="150" />
            <el-table-column prop="address" label="详细地址" min-width="220" />
            <el-table-column label="联系人" min-width="140"><template #default="{ row }">{{ row.contactName || '-' }} {{ row.contactPhone || '' }}</template></el-table-column>
            <el-table-column label="顾客可见" width="100"><template #default="{ row }">{{ row.enabled ? '启用中' : '已停用' }}</template></el-table-column>
            <el-table-column v-if="canManageFulfillment" label="操作" width="90"><template #default="{ row }"><button class="text-link" type="button" @click="openPointDialog(row)">编辑</button></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="运费模板" name="shipping">
          <div class="tab-head"><div><strong>配送计费</strong><p>默认模板用于送货上门，区域可按省/市覆盖价格。</p></div><button class="button primary" type="button" @click="openShipping()">新建模板</button></div>
          <el-table :data="shippingTemplates" class="glass-table" empty-text="暂无运费模板">
            <el-table-column prop="name" label="模板" min-width="140" />
            <el-table-column label="默认运费" width="110"><template #default="{ row }">{{ money(row.defaultFeeCent) }}</template></el-table-column>
            <el-table-column label="包邮门槛" width="120"><template #default="{ row }">{{ row.freeThresholdCent ? money(row.freeThresholdCent) : '不包邮' }}</template></el-table-column>
            <el-table-column label="区域" width="90"><template #default="{ row }">{{ row.zones.length }} 个</template></el-table-column>
            <el-table-column label="状态" width="130"><template #default="{ row }"><span class="status-pill">{{ row.isDefault ? '默认 · ' : '' }}{{ row.enabled ? '启用' : '停用' }}</span></template></el-table-column>
            <el-table-column label="操作" width="140"><template #default="{ row }"><button class="text-link" type="button" @click="openShipping(row)">编辑</button><button class="text-link danger" type="button" @click="deleteShipping(row)">删除</button></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="轨迹与核销" name="fulfillment">
          <div class="split-grid">
            <div class="inset-card"><strong>自提码核销</strong><p>支持直接扫描二维码中的自提码，也保留订单 ID + 自提码的兜底方式。</p><div class="scan-row"><el-input v-model="pickupCodeOnly" placeholder="扫码或输入 PK…" @keyup.enter="verifyPickupByCode" /><button class="button primary" type="button" @click="verifyPickupByCode">扫码核销</button></div><el-input v-model="pickupForm.orderId" placeholder="兜底：订单 ID" /><el-input v-model="pickupForm.code" placeholder="兜底：自提码" /><button class="button full" type="button" @click="verifyPickup">按订单核销</button></div>
            <div class="inset-card"><strong>物流轨迹维护</strong><p>支持手工补录快递节点；发货时系统也会自动写入首条轨迹。</p><span class="big-number">{{ orders.filter(order => order.logisticsNo).length }}</span><span class="muted-copy"> 个订单已有物流单号</span></div>
          </div>
          <el-table :data="orders.filter(order => order.logisticsNo || order.deliveryType === 'PICKUP')" class="glass-table" empty-text="暂无履约订单" max-height="460">
            <el-table-column prop="orderNo" label="订单号" min-width="180" />
            <el-table-column label="状态" width="105"><template #default="{ row }">{{ label('orderStatus', row.status) }}</template></el-table-column>
            <el-table-column label="方式" width="100"><template #default="{ row }">{{ label('deliveryType', row.deliveryType) }}</template></el-table-column>
            <el-table-column label="物流" min-width="170"><template #default="{ row }">{{ row.logisticsCompany || '-' }} {{ row.logisticsNo || '' }}</template></el-table-column>
            <el-table-column label="操作" width="150"><template #default="{ row }"><button class="text-link" type="button" @click="openLogistics(row)">轨迹</button><button v-if="row.status === 'PAID' && row.deliveryType === 'HOME'" class="text-link" type="button" @click="openWaybill(row)">电子面单</button></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="售后" name="after-sales">
          <el-table :data="afterSales" class="glass-table" empty-text="暂无售后申请" max-height="520">
            <el-table-column label="会员/订单" min-width="180"><template #default="{ row }"><strong>{{ row.memberName || '未命名会员' }}</strong><br /><small>{{ row.orderNo || '订单 #' + row.orderId }}</small></template></el-table-column>
            <el-table-column label="类型" width="115"><template #default="{ row }">{{ label('afterSaleType', row.type) }}</template></el-table-column>
            <el-table-column prop="reason" label="原因" min-width="180" show-overflow-tooltip />
            <el-table-column label="金额" width="100"><template #default="{ row }">{{ money(row.desiredAmountCent) }}</template></el-table-column>
            <el-table-column label="时效" width="150"><template #default="{ row }"><span :class="{ danger: row.overdue }">{{ row.overdue ? '已超时' : time(row.slaDeadline) }}</span></template></el-table-column>
            <el-table-column label="状态与退款结果" min-width="210">
              <template #default="{ row }">
                <span class="status-pill" :class="{ danger: row.status === 'REFUND_FAILED' || row.overdue }">{{ label('afterSaleStatus', row.status) }}</span>
                <div v-if="row.refundError && row.status === 'REFUND_FAILED'" class="error-reason">{{ row.refundError }}</div>
              </template>
            </el-table-column>
            <el-table-column label="凭证" width="120"><template #default="{ row }"><button v-for="assetId in row.evidenceAssetIds || []" :key="assetId" class="text-link" type="button" @click="openEvidence(assetId)">图片 {{ assetId }}</button><span v-if="!row.evidenceAssetIds?.length" class="muted-copy">无</span></template></el-table-column>
            <el-table-column label="操作" width="230">
              <template #default="{ row }">
                <button v-if="row.status === 'PENDING'" class="text-link" type="button" @click="handleAfterSale(row, true)">同意并退款</button>
                <button v-if="row.status === 'PENDING'" class="text-link danger" type="button" @click="handleAfterSale(row, false)">拒绝</button>
                <button v-if="row.status === 'REFUND_FAILED' || (row.status === 'APPROVED' && row.type === 'REFUND')" class="text-link" type="button" @click="retryAfterSaleRefund(row)">重试退款</button>
                <button v-if="row.status === 'RETURNING'" class="text-link" type="button" @click="receiveReturn(row)">确认收货退款</button>
                <button v-if="row.status === 'WAIT_EXCHANGE'" class="text-link" type="button" @click="shipExchange(row)">寄出换货</button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="评价" name="reviews">
          <el-table :data="reviews" class="glass-table" empty-text="暂无商品评价" max-height="520">
            <el-table-column label="商品/订单" min-width="140"><template #default="{ row }">商品 {{ row.productId }}<br /><small>订单 {{ row.orderId }}</small></template></el-table-column>
            <el-table-column label="评分" width="90"><template #default="{ row }">{{ '★'.repeat(row.rating) }}</template></el-table-column>
            <el-table-column prop="content" label="评价" min-width="240" show-overflow-tooltip />
            <el-table-column label="状态" width="105"><template #default="{ row }">{{ label('reviewStatus', row.status) }}</template></el-table-column>
            <el-table-column label="操作" width="190"><template #default="{ row }"><button v-if="row.status !== 'APPROVED'" class="text-link" type="button" @click="moderateReview(row, 'APPROVED')">通过</button><button v-if="row.status !== 'REJECTED'" class="text-link danger" type="button" @click="moderateReview(row, 'REJECTED')">隐藏</button><button class="text-link" type="button" @click="replyReview(row)">回复</button></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="客服" name="service">
          <div class="chat-layout">
            <div class="conversation-list">
              <button v-for="item in conversations" :key="item.id" type="button" :class="['conversation-row', { active: selectedConversationId === item.id }]" @click="selectedConversationId = item.id"><span>{{ item.memberName }}</span><small>{{ time(item.lastMessageAt) }}</small></button>
              <button class="button small" type="button" @click="refreshService">刷新会话</button>
            </div>
            <div class="chat-panel">
              <template v-if="selectedConversation">
                <div class="chat-toolbar"><span>{{ selectedConversation.status === 'CLOSED' ? '已关闭' : selectedConversation.assignedUserId ? '处理中' : '待接待' }}</span><button class="text-link" type="button" @click="claimConversation">我来接待</button><button v-if="selectedConversation.status !== 'CLOSED'" class="text-link danger" type="button" @click="closeConversation">关闭会话</button></div>
                <div class="chat-messages"><div v-for="message in selectedConversation.messages" :key="message.id" :class="['bubble', message.senderType === 'ADMIN' ? 'mine' : '']">{{ message.content }}<small>{{ time(message.createdAt) }}</small></div><p v-if="!selectedConversation.messages.length" class="muted-copy">尚无消息</p></div>
                <div class="chat-input"><el-input v-model="serviceReply" type="textarea" :rows="2" maxlength="2000" placeholder="回复会员…" @keyup.ctrl.enter="sendServiceReply" /><button class="button primary" type="button" @click="sendServiceReply">发送</button></div>
              </template>
              <p v-else class="muted-copy">选择一条会话开始回复。</p>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="电子发票" name="invoices">
          <el-table :data="invoices" class="glass-table" empty-text="暂无开票申请" max-height="520">
            <el-table-column prop="orderId" label="订单 ID" width="100" />
            <el-table-column prop="title" label="抬头" min-width="160" />
            <el-table-column label="类型" width="120"><template #default="{ row }">{{ label('invoiceType', row.invoiceType) }}</template></el-table-column>
            <el-table-column prop="email" label="邮箱" min-width="170" />
            <el-table-column label="状态" width="105"><template #default="{ row }">{{ label('invoiceStatus', row.status) }}</template></el-table-column>
            <el-table-column label="操作" width="110"><template #default="{ row }"><a v-if="row.downloadUrl" :href="row.downloadUrl" target="_blank" class="text-link">下载</a><button v-else-if="row.status === 'REQUESTED' && canIssueInvoices" class="text-link" type="button" @click="openInvoice(row)">开票</button><span v-else-if="row.status === 'REQUESTED'" class="muted-copy">仅负责人</span></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="shippingDialog" :title="shippingForm.id ? '编辑运费模板' : '新建运费模板'" width="680px">
      <el-form label-position="top" class="dialog-grid">
        <el-form-item label="模板名称"><el-input v-model="shippingForm.name" maxlength="80" /></el-form-item>
        <el-form-item label="默认运费（元）"><el-input-number v-model="shippingForm.defaultFeeYuan" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="包邮门槛（元，0 为不包邮）"><el-input-number v-model="shippingForm.freeThresholdYuan" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="shippingForm.enabled" /></el-form-item>
        <el-form-item label="设为默认"><el-switch v-model="shippingForm.isDefault" /></el-form-item>
      </el-form>
      <div class="zone-editor">
        <div class="zone-head">
          <strong>指定区域运费（可选）</strong>
          <button type="button" class="button small" @click="zoneRows.push({ provincePattern: '', cityPattern: '', feeYuan: shippingForm.defaultFeeYuan, freeThresholdYuan: null })">+ 添加一行区域</button>
        </div>
        <p class="muted-copy">例如省份填“浙江”、城市留空表示整个浙江省；城市填“杭州”则优先匹配杭州市。</p>
        <div v-for="(row, idx) in zoneRows" :key="idx" class="zone-row">
          <el-input v-model="row.provincePattern" placeholder="省份（如 浙江）" />
          <el-input v-model="row.cityPattern" placeholder="城市（可留空）" />
          <el-input-number v-model="row.feeYuan" :min="0" :precision="2" placeholder="运费元" />
          <el-input-number v-model="row.freeThresholdYuan" :min="0" :precision="2" placeholder="包邮门槛(元)" />
          <button type="button" class="text-link danger" @click="zoneRows.splice(idx, 1)">删除</button>
        </div>
      </div>
      <template #footer><button class="button" type="button" @click="shippingDialog = false">取消</button><button class="button primary" type="button" :disabled="shippingSaving" @click="saveShipping">{{ shippingSaving ? '保存中…' : '保存模板' }}</button></template>
    </el-dialog>

    <el-dialog v-model="pointDialog" :title="pointForm.id ? '编辑自提点' : '快速新增自提点'" width="520px">
      <el-form label-position="top">
        <el-form-item label="所属小区 / 社区">
          <el-select v-model="pointForm.communityId" filterable style="width:100%" placeholder="选择已有社区，或留空在下方新建">
            <el-option v-for="c in communities" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!pointForm.communityId" label="新社区名称（还没建过社区时直接填这里）">
          <el-input v-model="pointForm.newCommunityName" placeholder="例如：幸福里小区" maxlength="80" />
        </el-form-item>
        <el-form-item label="自提点名称"><el-input v-model="pointForm.name" placeholder="例如：南门便利店 / 3栋物业中心" maxlength="80" /></el-form-item>
        <el-form-item label="自提点详细地址（顾客取货时照着找）"><el-input v-model="pointForm.address" placeholder="例如：幸福里南门西侧 20 米红色招牌便利店" maxlength="255" /></el-form-item>
        <div class="dialog-grid">
          <el-form-item label="自提联系人"><el-input v-model="pointForm.contactName" placeholder="团长/店员姓名" maxlength="80" /></el-form-item>
          <el-form-item label="联系电话"><el-input v-model="pointForm.contactPhone" placeholder="方便顾客联系的电话" maxlength="32" /></el-form-item>
        </div>
        <el-form-item label="立即开放给顾客"><el-switch v-model="pointForm.enabled" active-text="启用中（小程序立即可选）" /></el-form-item>
      </el-form>
      <template #footer><button class="button" type="button" @click="pointDialog = false">取消</button><button class="button primary" type="button" :disabled="pickupSaving" @click="savePoint">{{ pickupSaving ? '保存中…' : '保存自提点' }}</button></template>
    </el-dialog>

    <el-dialog v-model="logisticsDialog" title="物流轨迹" width="600px">
      <p class="dialog-hint">{{ logisticsTarget?.orderNo }} · {{ logisticsTarget?.logisticsCompany }} {{ logisticsTarget?.logisticsNo }}</p>
      <div class="track-actions"><button class="button small" type="button" @click="syncLogistics">同步服务商轨迹</button></div>
      <div class="track-list"><div v-for="track in logisticsTracks" :key="track.id" class="track-row"><i></i><div><strong>{{ track.description }}</strong><small>{{ time(track.nodeTime) }} · {{ label('logisticsStatus', track.status || 'UPDATE') }}</small></div></div><p v-if="!logisticsTracks.length" class="muted-copy">暂无轨迹</p></div>
      <el-form label-position="top">
        <el-form-item label="节点描述"><el-input v-model="logisticsForm.description" maxlength="300" /></el-form-item>
        <div class="dialog-grid"><el-form-item label="节点状态"><el-select v-model="logisticsForm.status" style="width:100%"><el-option v-for="item in logisticsStatusOptions" :key="item" :label="label('logisticsStatus', item)" :value="item" /></el-select></el-form-item><el-form-item label="发生时间"><el-input v-model="logisticsForm.nodeTime" placeholder="留空为当前时间" /></el-form-item></div>
        <button class="button primary" type="button" @click="addTrack">追加轨迹</button>
      </el-form>
    </el-dialog>

    <el-dialog v-model="invoiceDialog" title="开具电子发票" width="480px">
      <p class="dialog-hint">订单 {{ invoiceTarget?.orderId }} · {{ invoiceTarget?.title }}</p>
      <el-form label-position="top"><el-form-item label="发票号码"><el-input v-model="invoiceForm.invoiceNo" /></el-form-item><el-form-item label="电子发票下载地址"><el-input v-model="invoiceForm.downloadUrl" /></el-form-item></el-form>
      <template #footer><button class="button" type="button" @click="invoiceDialog = false">取消</button><button class="button primary" type="button" @click="issueInvoice">确认开票</button></template>
    </el-dialog>

    <el-dialog v-model="waybillDialog" title="生成电子面单" width="500px">
      <p class="dialog-hint">{{ waybillTarget?.orderNo }} · {{ waybillTarget?.receiverName || '收件人' }}</p>
      <el-form label-position="top"><el-form-item label="物流公司编码"><el-input v-model="waybillForm.company" placeholder="例如 shunfeng / yuantong" /></el-form-item><el-form-item label="预分配运单号（可选）"><el-input v-model="waybillForm.prefillTrackingNo" /></el-form-item></el-form>
      <template #footer><button class="button" type="button" @click="waybillDialog = false">取消</button><button class="button primary" type="button" @click="createWaybill">生成并发货</button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.operations-card { padding: 20px 24px; }
.zone-editor { margin-top: 6px; }
.zone-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 6px; }
.zone-row { display: grid; grid-template-columns: 1fr 1fr 1fr 1.3fr auto; gap: 8px; align-items: center; margin-top: 8px; }
.error-reason { margin-top: 4px; color: #b33d2e; font-size: 11px; line-height: 1.5; max-width: 200px; }
.status-pill.danger { color: #b33d2e; background: rgba(196,91,60,.14); }
.tab-head { margin-bottom: 16px; display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.tab-head p { margin: 4px 0 0; color: var(--muted); font-size: 12px; }
.split-grid { margin-bottom: 18px; display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.inset-card { padding: 18px; display: grid; gap: 10px; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.28); }
.inset-card p { margin: 0; color: var(--muted); font-size: 12px; line-height: 1.7; }
.big-number { font-family: Georgia, 'Songti SC', serif; font-size: 38px; }
.danger { color: #9f3f32; }
.chat-layout { min-height: 420px; display: grid; grid-template-columns: 230px 1fr; gap: 16px; }
.conversation-list { padding: 10px; display: flex; flex-direction: column; gap: 6px; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.24); }
.conversation-row { padding: 12px; display: flex; align-items: center; justify-content: space-between; gap: 8px; border: 0; border-radius: 12px; background: transparent; text-align: left; }
.conversation-row.active { background: rgba(196,91,60,.12); color: var(--accent); }
.conversation-row small { color: var(--muted); font-size: 9px; }
.chat-toolbar { display: flex; align-items: center; justify-content: flex-end; gap: 12px; padding: 10px 12px; border-bottom: 1px solid rgba(124,85,62,.12); color: var(--muted); font-size: 12px; }.chat-toolbar span { margin-right: auto; }
.chat-panel { min-width: 0; padding: 16px; display: flex; flex-direction: column; border: 1px solid rgba(255,255,255,.45); border-radius: 18px; background: rgba(255,255,255,.24); }
.chat-messages { height: 330px; overflow: auto; display: flex; flex-direction: column; gap: 10px; }
.bubble { max-width: 78%; padding: 10px 12px; align-self: flex-start; border-radius: 4px 14px 14px 14px; background: rgba(255,255,255,.64); font-size: 13px; line-height: 1.6; }
.bubble.mine { align-self: flex-end; border-radius: 14px 4px 14px 14px; background: rgba(196,91,60,.14); }
.bubble small { margin-left: 8px; color: var(--muted); font-size: 9px; }
.chat-input { margin-top: 12px; display: grid; grid-template-columns: 1fr auto; align-items: end; gap: 10px; }
.track-list { margin-bottom: 16px; display: grid; gap: 12px; }
.track-row { display: flex; gap: 12px; }
.track-row i { width: 9px; height: 9px; margin-top: 5px; border-radius: 50%; background: var(--accent); }
.track-row div { display: grid; gap: 3px; }
.track-row small { color: var(--muted); font-size: 10px; }
.dialog-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.dialog-hint { margin: 0 0 14px; color: var(--muted); font-size: 11px; }
.scan-row { display: grid; grid-template-columns: 1fr auto; gap: 8px; }
.track-actions { margin-bottom: 12px; }
@media (max-width: 760px) { .split-grid, .chat-layout, .dialog-grid { grid-template-columns: 1fr; } }
</style>
