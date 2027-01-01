<script setup>
import { onLoad, onShow } from '@dcloudio/uni-app'
import { computed, reactive, ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'
import { label } from '../../utils/labels'

const orders = ref([])
const rows = ref([])
const form = reactive({ orderId: '', orderItemId: '', type: 'REFUND', reason: '', desiredAmountYuan: '', evidenceAssetIds: [] })
const orderItems = ref([])
const returningId = ref(null)
const returnForm = reactive({ company: '', trackingNo: '' })
const preferredOrderId = ref(null)
const submitting = ref(false)
const uploadingEvidence = ref(false)
const cancellingId = ref(null)
const returnSubmitting = ref(false)
const typeOptions = ['REFUND', 'RETURN_REFUND', 'EXCHANGE', 'COMPLAINT']
const typeNames = ['仅退款', '退货退款', '换货', '投诉建议']

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function refundableCent(order) {
  return Math.max(0, Number(order?.payAmountCent || 0) - Number(order?.refundedAmountCent || 0) - Number(order?.refundProcessingAmountCent || 0))
}

const orderNames = computed(() => orders.value.map(order =>
  `${order.orderNo} · 实付${money(order.payAmountCent)} · 可退${money(refundableCent(order))}`
))
const selectedOrder = computed(() => orders.value.find(order => String(order.id) === String(form.orderId)) || null)
const selectedOrderName = computed(() => selectedOrder.value
  ? `${selectedOrder.value.orderNo} · 可退${money(refundableCent(selectedOrder.value))}`
  : '请选择订单')
const needsAmount = computed(() => ['REFUND', 'RETURN_REFUND'].includes(form.type))
const refundableYuan = computed(() => (refundableCent(selectedOrder.value) / 100).toFixed(2))
const selectedItemAmountYuan = computed(() => {
  const chosen = orderItems.value.find(item => String(item.id) === String(form.orderItemId))
  return chosen ? (Math.min(refundableCent(selectedOrder.value), Number(chosen.subtotalCent || 0)) / 100).toFixed(2) : ''
})
const orderMap = computed(() => Object.fromEntries(orders.value.map(order => [String(order.id), order])))
const itemNames = computed(() => ['整单或未指定商品', ...orderItems.value.map(item =>
  `${item.productName}${item.skuName ? ' · ' + item.skuName : ''} × ${item.quantity}`)])
const selectedItemName = computed(() => orderItems.value.find(item => String(item.id) === String(form.orderItemId))
? `${orderItems.value.find(item => String(item.id) === String(form.orderItemId)).productName} × ${orderItems.value.find(item => String(item.id) === String(form.orderItemId)).quantity}` : '整单或未指定商品')

async function load() {
  try {
    const [orderRows, afterSaleRows] = await Promise.all([api.orders(), api.afterSales()])
    orders.value = (orderRows || []).filter(order => ['PAID', 'DELIVERING', 'COMPLETED'].includes(order.status) && refundableCent(order) > 0)
    rows.value = afterSaleRows || []
    if (preferredOrderId.value) {
      const preferred = orders.value.find(order => String(order.id) === String(preferredOrderId.value))
      if (preferred) selectOrder(preferred)
      preferredOrderId.value = null
    } else if (form.orderId && !selectedOrder.value) {
      form.orderId = ''
      form.desiredAmountYuan = ''
    }
  } catch (err) {
    uni.showToast({ title: err.message || '售后信息加载失败', icon: 'none' })
  }
}

function syncAmount() {
  const maxAvailable = refundableCent(selectedOrder.value)
  if (needsAmount.value && selectedOrder.value && maxAvailable > 0) {
    let itemCap = maxAvailable
    if (form.orderItemId) {
      const chosen = orderItems.value.find(item => String(item.id) === String(form.orderItemId))
      if (chosen) itemCap = Math.min(maxAvailable, Number(chosen.subtotalCent || maxAvailable))
    }
    form.desiredAmountYuan = (itemCap / 100).toFixed(2)
  } else {
    form.desiredAmountYuan = ''
  }
}

function selectOrder(order) {
  form.orderId = order?.id || ''
  form.orderItemId = ''
  orderItems.value = []
  syncAmount()
  if (order?.id) api.order(order.id).then(detail => { orderItems.value = detail.items || [] }).catch(() => undefined)
}

function chooseOrder(event) {
  selectOrder(orders.value[Number(event.detail.value)])
}

function chooseItem(event) {
  const index = Number(event.detail.value)
  form.orderItemId = index > 0 ? orderItems.value[index - 1]?.id || '' : ''
  syncAmount()
}

async function submit() {
  if (!form.orderId || !form.reason.trim()) {
    uni.showToast({ title: '请选择订单并填写原因', icon: 'none' }); return
  }
  let desiredAmountCent = null
  if (needsAmount.value) {
    const rawAmount = String(form.desiredAmountYuan || '').trim()
    if (rawAmount) {
      const amount = Number(rawAmount)
      const available = refundableCent(selectedOrder.value)
      if (!Number.isFinite(amount) || amount <= 0) {
        uni.showToast({ title: '请输入正确的售后金额', icon: 'none' }); return
      }
      desiredAmountCent = Math.round(amount * 100)
      if (desiredAmountCent <= 0 || desiredAmountCent > available) {
        uni.showToast({ title: `售后金额不能超过 ${money(available)}`, icon: 'none' }); return
      }
    }
  }
  submitting.value = true
  try {
    await api.createAfterSale({
      orderId: Number(form.orderId),
      orderItemId: form.orderItemId ? Number(form.orderItemId) : null,
      type: form.type,
      reason: form.reason.trim(),
      desiredAmountCent,
      evidenceAssetIds: form.evidenceAssetIds
    })
    form.reason = ''
    form.evidenceAssetIds = []
    form.orderItemId = ''
    syncAmount()
    uni.showToast({ title: '售后申请已提交', icon: 'success' })
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '售后申请提交失败', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

function chooseEvidence() {
  if (uploadingEvidence.value) return
  uni.chooseImage({
    count: Math.max(0, 6 - form.evidenceAssetIds.length), sizeType: ['compressed'], sourceType: ['album', 'camera'],
    success: async result => {
      uploadingEvidence.value = true
      try {
        for (const path of result.tempFilePaths || []) {
          if (form.evidenceAssetIds.length >= 6) break
          const asset = await api.uploadPrivateAsset(path)
          form.evidenceAssetIds.push(asset.id)
        }
        uni.showToast({ title: `已添加 ${form.evidenceAssetIds.length} 张凭证`, icon: 'success' })
      } catch (err) { uni.showToast({ title: err.message || '凭证上传失败', icon: 'none' }) }
      finally { uploadingEvidence.value = false }
    }
  })
}

function removeEvidence(index) { form.evidenceAssetIds.splice(index, 1) }

function confirmCancel() {
  return new Promise(resolve => {
    uni.showModal({
      title: '取消售后申请',
      content: '确定取消这笔售后申请吗？',
      confirmText: '取消申请',
      confirmColor: '#9f3f32',
      success(result) { resolve(result.confirm) },
      fail() { resolve(false) }
    })
  })
}

async function cancel(item) {
  if (cancellingId.value || !(await confirmCancel())) return
  cancellingId.value = item.id
  try {
    await api.cancelAfterSale(item.id)
    uni.showToast({ title: '申请已取消', icon: 'success' })
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '取消失败，请稍后重试', icon: 'none' })
  } finally {
    cancellingId.value = null
  }
}

function chooseType(event) {
  form.type = typeOptions[Number(event.detail.value)] || 'REFUND'
  syncAmount()
}

function openReturn(item) {
  returningId.value = item.id
  returnForm.company = ''
  returnForm.trackingNo = ''
}

async function submitReturn(item) {
  if (returnSubmitting.value) return
  if (!returnForm.company.trim() || !returnForm.trackingNo.trim()) {
    uni.showToast({ title: '请填写退货物流公司和单号', icon: 'none' }); return
  }
  returnSubmitting.value = true
  try {
    await api.submitAfterSaleReturn(item.id, {
      company: returnForm.company.trim(),
      trackingNo: returnForm.trackingNo.trim()
    })
    returningId.value = null
    uni.showToast({ title: '退货物流已提交', icon: 'success' })
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '提交失败', icon: 'none' })
  } finally {
    returnSubmitting.value = false
  }
}

function orderTitle(item) {
  return orderMap.value[String(item.orderId)]?.orderNo || `订单 #${item.orderId}`
}

onLoad(options => {
  preferredOrderId.value = options?.orderId || null
})
onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="page-title">售后</view>
    <view class="glass form">
      <picker :range="orderNames" @change="chooseOrder">
        <view class="picker-row">选择订单：{{ selectedOrderName }}</view>
      </picker>
      <picker v-if="orderItems.length > 1" :range="itemNames" @change="chooseItem">
        <view class="picker-row">涉及商品：{{ selectedItemName }}</view>
      </picker>
      <picker :range="typeNames" @change="chooseType"><view class="picker-row">售后类型：{{ label('afterSaleType', form.type) }}</view></picker>
      <input v-model="form.reason" placeholder="说明售后原因" maxlength="300" />
      <view v-if="needsAmount && selectedOrder" class="amount-tip">本单最多可退 {{ money(refundableCent(selectedOrder)) }}<text v-if="form.orderItemId">，当前选中商品参考金额 {{ selectedItemAmountYuan }} 元</text>。坏果等仅退款一般无需退货，提交后由商家核实。</view>
      <input v-if="needsAmount" v-model="form.desiredAmountYuan" type="digit" maxlength="12" placeholder="售后金额（元）" />
      <view class="evidence-row"><button class="evidence-button" :disabled="uploadingEvidence || form.evidenceAssetIds.length >= 6" @click="chooseEvidence">{{ uploadingEvidence ? '上传中…' : '添加图片凭证' }}</button><text class="evidence-count">已添加 {{ form.evidenceAssetIds.length }}/6 张，仅本人和店铺处理人员可访问</text></view>
      <view v-if="form.evidenceAssetIds.length" class="evidence-list"><text v-for="(assetId, index) in form.evidenceAssetIds" :key="assetId" class="evidence-chip" @click="removeEvidence(index)">凭证 {{ index + 1 }} ×</text></view>
      <button :disabled="submitting" @click="submit">{{ submitting ? '正在提交…' : '提交申请' }}</button>
    </view>
    <view class="list">
      <view v-for="item in rows" :key="item.id" class="item glass">
        <view class="row"><text>{{ orderTitle(item) }} · {{ label('afterSaleType', item.type) }}</text><text class="pill">{{ label('afterSaleStatus', item.status) }}</text></view>
        <view v-if="item.desiredAmountCent" class="muted">{{ item.status === 'REFUNDED' ? '已退回金额' : '申请金额' }}：{{ money(item.refundAmountCent || item.desiredAmountCent) }}</view>
        <view v-if="item.status === 'REFUNDING'" class="refund-info">退款已受理，微信正在原路退回你的支付账户，通常 1-3 分钟内到账</view>
        <view v-else-if="item.status === 'REFUND_FAILED'" class="refund-fail">本次退款未完成：{{ item.refundError || '请联系商家核对退款账户' }}（可联系商家重新发起）</view>
        <view v-else-if="item.status === 'REFUNDED'" class="refund-ok">钱已原路退回微信零钱/银行卡，可在微信「账单」中查看</view>
        <view class="muted">{{ item.reason }}</view>
        <view v-if="item.handleNote" class="muted">商家说明：{{ item.handleNote }}</view>
        <view v-if="item.evidenceAssetIds?.length" class="muted">已提交 {{ item.evidenceAssetIds.length }} 张图片凭证</view>
        <view v-if="item.overdue" class="overdue">已超过商家处理时效，请通过在线客服催促</view>
        <view v-if="item.slaDeadline && !item.overdue" class="muted">预计 {{ formatDateTime(item.slaDeadline) }} 前处理</view>
        <view v-if="item.returnCompany" class="muted">退货物流：{{ item.returnCompany }} {{ item.returnTrackingNo }}</view>
        <view v-if="item.status === 'WAIT_EXCHANGE'" class="muted">商家已收货，正在准备换货寄出。</view>
        <view v-if="item.exchangeCompany" class="muted">换货物流：{{ item.exchangeCompany }} {{ item.exchangeTrackingNo }}</view>
        <text v-if="item.status === 'PENDING' && cancellingId !== item.id" class="cancel" @click="cancel(item)">取消申请</text>
        <text v-else-if="cancellingId === item.id" class="cancel">正在取消…</text>
        <button v-if="item.status === 'WAIT_RETURN'" class="return-button" @click="openReturn(item)">填写退货物流</button>
        <view v-if="returningId === item.id" class="return-form"><input v-model="returnForm.company" maxlength="50" placeholder="退货物流公司" /><input v-model="returnForm.trackingNo" maxlength="64" placeholder="退货物流单号" /><button :disabled="returnSubmitting" @click="submitReturn(item)">{{ returnSubmitting ? '正在提交…' : '提交退货物流' }}</button></view>
      </view>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.refund-info, .refund-ok, .refund-fail { margin-top: 10rpx; padding: 14rpx 18rpx; border-radius: 14rpx; font-size: 21rpx; line-height: 1.5; }
.refund-info { background: rgba(196,145,60,.13); color: #8a641f; }
.refund-ok { background: rgba(78,159,100,.12); color: #397a4c; }
.refund-fail { background: rgba(163,59,47,.1); color: #9f3f32; }
.form { margin-top: 24rpx; padding: 24rpx; display: grid; gap: 14rpx; }
.picker-row, .form input { min-height: 72rpx; padding: 20rpx; border-radius: 18rpx; background: rgba(255,255,255,.46); }
.amount-tip { color: #7d685e; font-size: 21rpx; line-height: 1.5; }
.form button { min-height: 76rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; }
.form button[disabled] { opacity: .65; }
.evidence-row { display: flex; align-items: center; gap: 12rpx; }.evidence-button { margin: 0 !important; padding: 0 22rpx; min-height: 64rpx; border-radius: 999rpx; background: rgba(196,91,60,.12) !important; color: #a7462e !important; font-size: 20rpx; }.evidence-count { color: #7d685e; font-size: 19rpx; line-height: 1.5; }.evidence-list { display: flex; flex-wrap: wrap; gap: 8rpx; }.evidence-chip { padding: 7rpx 13rpx; border-radius: 999rpx; background: rgba(196,91,60,.1); color: #a7462e; font-size: 19rpx; }
.list { margin-top: 24rpx; display: grid; gap: 14rpx; }
.item { padding: 24rpx; }
.row { display: flex; justify-content: space-between; gap: 14rpx; }
.muted { margin-top: 10rpx; color: #7d685e; font-size: 22rpx; }
.cancel { display: block; margin-top: 14rpx; color: #9f3f32; font-size: 21rpx; }
.overdue { margin-top: 10rpx; padding: 10rpx 14rpx; border-radius: 12rpx; background: rgba(159,63,50,.1); color: #9f3f32; font-size: 19rpx; }
.return-button { margin-top: 14rpx; min-height: 62rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 20rpx; }
.return-form { margin-top: 14rpx; display: grid; gap: 10rpx; }
.return-form input { min-height: 66rpx; padding: 16rpx; border-radius: 16rpx; background: rgba(255,255,255,.48); font-size: 21rpx; }
.return-form button { min-height: 64rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 20rpx; }
.return-form button[disabled] { opacity: .45; }
</style>
