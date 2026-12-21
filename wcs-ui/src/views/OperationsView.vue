<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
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
const error = ref('')
const requestedTab = String(route.query.tab || '')
const activeTab = ref(['shipping', 'fulfillment', 'after-sales', 'reviews', 'service', 'invoices'].includes(requestedTab) ? requestedTab : 'shipping')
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
  isDefault: false,
  zonesText: '[]'
})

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
    api.reviews(), api.serviceConversations(), api.invoices()
  ])
  if (results[0].status === 'fulfilled') shippingTemplates.value = results[0].value
  if (results[1].status === 'fulfilled') orders.value = results[1].value.content
  if (results[2].status === 'fulfilled') afterSales.value = results[2].value as unknown as AfterSaleAdminRow[]
  if (results[3].status === 'fulfilled') reviews.value = results[3].value
  if (results[4].status === 'fulfilled') conversations.value = results[4].value
  if (results[5].status === 'fulfilled') invoices.value = results[5].value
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
  shippingForm.zonesText = JSON.stringify(row?.zones || [], null, 2)
  shippingDialog.value = true
}

async function saveShipping() {
  if (!shippingForm.name.trim()) {
    ElMessage.warning('请输入模板名称')
    return
  }
  let zones: unknown
  try {
    zones = JSON.parse(shippingForm.zonesText || '[]')
    if (!Array.isArray(zones)) throw new Error('not array')
  } catch {
    ElMessage.warning('区域配置必须是 JSON 数组')
    return
  }
  const payload = {
    name: shippingForm.name,
    defaultFeeCent: Math.round(shippingForm.defaultFeeYuan * 100),
    freeThresholdCent: shippingForm.freeThresholdYuan > 0 ? Math.round(shippingForm.freeThresholdYuan * 100) : null,
    enabled: shippingForm.enabled,
    isDefault: shippingForm.isDefault,
    zones
  }
  try {
    if (shippingForm.id) await api.updateShippingTemplate(shippingForm.id, payload)
    else await api.createShippingTemplate(payload)
    shippingDialog.value = false
    shippingTemplates.value = await api.shippingTemplates()
    ElMessage.success('运费模板已保存')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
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
    await api.handleAfterSale(row.id, approved, prompt.value || '')
    afterSales.value = await api.afterSales() as unknown as AfterSaleAdminRow[]
    ElMessage.success('售后状态已更新')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '处理失败')
  }
}

async function receiveReturn(row: AfterSaleAdminRow) {
  try {
    const prompt = await ElMessageBox.prompt('确认收到退货并退款，填写验收备注', '确认退货', { inputValue: '退货验收通过' })
    await api.receiveAfterSaleReturn(row.id, prompt.value || '')
    afterSales.value = await api.afterSales() as unknown as AfterSaleAdminRow[]
    ElMessage.success('已确认收货并发起退款')
  } catch (err) {
    if (err !== 'cancel') ElMessage.error(err instanceof Error ? err.message : '操作失败')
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
            <el-table-column label="订单/会员" min-width="130"><template #default="{ row }">#{{ row.orderId }} · 会员 {{ row.memberId }}</template></el-table-column>
            <el-table-column label="类型" width="115"><template #default="{ row }">{{ label('afterSaleType', row.type) }}</template></el-table-column>
            <el-table-column prop="reason" label="原因" min-width="180" show-overflow-tooltip />
            <el-table-column label="金额" width="100"><template #default="{ row }">{{ money(row.desiredAmountCent) }}</template></el-table-column>
            <el-table-column label="时效" width="150"><template #default="{ row }"><span :class="{ danger: row.overdue }">{{ row.overdue ? '已超时' : time(row.slaDeadline) }}</span></template></el-table-column>
            <el-table-column label="状态" width="115"><template #default="{ row }"><span class="status-pill">{{ label('afterSaleStatus', row.status) }}</span></template></el-table-column>
            <el-table-column label="操作" width="220"><template #default="{ row }"><button v-if="row.status === 'PENDING'" class="text-link" type="button" @click="handleAfterSale(row, true)">通过</button><button v-if="row.status === 'PENDING'" class="text-link danger" type="button" @click="handleAfterSale(row, false)">拒绝</button><button v-if="row.status === 'RETURNING'" class="text-link" type="button" @click="receiveReturn(row)">确认收货</button><button v-if="row.status === 'WAIT_EXCHANGE'" class="text-link" type="button" @click="shipExchange(row)">寄出换货</button></template></el-table-column>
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
        <el-form-item label="区域配置 JSON"><el-input v-model="shippingForm.zonesText" type="textarea" :rows="9" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="shippingForm.enabled" /></el-form-item>
        <el-form-item label="设为默认"><el-switch v-model="shippingForm.isDefault" /></el-form-item>
      </el-form>
      <p class="muted-copy">区域示例：<code>[{"provincePattern":"浙江","cityPattern":"","feeCent":800,"freeThresholdCent":9900}]</code></p>
      <template #footer><button class="button" type="button" @click="shippingDialog = false">取消</button><button class="button primary" type="button" @click="saveShipping">保存模板</button></template>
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
