<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'
import { label } from '../../utils/labels'
import { payAndConfirm, isCancelledPayment } from '../../utils/payment'

const orders = ref([])
const loading = ref(true)
const error = ref('')
const payingOrderId = ref(0)
const cancellingOrderId = ref(0)
const logisticsOrder = ref(null)
const logisticsTracks = ref([])
const pickup = ref(null)
const overlayLoading = ref(false)
const refundOverlay = ref(null)
const activeFilter = ref('ALL')
const filters = [
  { key: 'ALL', text: '全部' },
  { key: 'PENDING', text: '待付款' },
  { key: 'PAID', text: '待取货/发货' },
  { key: 'DELIVERING', text: '配送中' },
  { key: 'COMPLETED', text: '已完成' },
  { key: 'AFTER_SALE', text: '退款/售后' }
]

const visibleOrders = computed(() => orders.value.filter(order => {
  if (activeFilter.value === 'ALL') return true
  if (activeFilter.value === 'AFTER_SALE') return ['REFUNDED'].includes(order.status) || Number(order.refundedAmountCent || 0) > 0 || Number(order.refundProcessingAmountCent || 0) > 0
  return order.status === activeFilter.value
}))

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value) {
  return formatDateTime(value)
}

function statusText(order) {
  if (order.status === 'PAID' && order.deliveryType === 'PICKUP') return '待自提'
  return label('orderStatus', order.status)
}

function itemsText(order) {
  const list = order.items || []
  if (!list.length) return ''
  const first = list[0]
  return first.productName + (list.length > 1 ? ` 等 ${list.length} 件商品` : ` × ${first.quantity}`)
}

function refundText(order) {
  if (Number(order.refundProcessingAmountCent || 0) > 0) return `退款处理中 ${money(order.refundProcessingAmountCent)}`
  if (Number(order.refundedAmountCent || 0) > 0) return order.status === 'REFUNDED' ? `已全额退款 ${money(order.refundedAmountCent)}` : `已退 ${money(order.refundedAmountCent)}`
  return ''
}

async function pay(order) {
  if (payingOrderId.value) return
  payingOrderId.value = order.id
  try {
    const result = await payAndConfirm(order.id)
    if (result.paid) {
      uni.showToast({ title: result.simulated ? '模拟支付成功' : '支付成功', icon: 'success' })
      if (order.deliveryType === 'PICKUP') {
        await showPickup(order)
      }
    } else if (result.message) {
      uni.showToast({ title: result.message, icon: 'none' })
    }
    await load()
  } catch (err) {
    if (isCancelledPayment(err)) {
      uni.showToast({ title: '已取消支付，订单继续为你保留', icon: 'none' })
    } else {
      uni.showToast({ title: err && err.message ? err.message : '支付未完成，请稍后重试', icon: 'none' })
    }
    await load()
  } finally {
    payingOrderId.value = 0
  }
}

function confirmCancel(order) {
  uni.showModal({
    title: '取消订单',
    content: '取消后锁定的库存和优惠券会立即退回。确认取消这笔待支付订单吗？',
    confirmText: '确认取消',
    confirmColor: '#9f3f32',
    success: async res => {
      if (!res.confirm) return
      cancellingOrderId.value = order.id
      try {
        await api.cancelOrder(order.id, '用户主动取消')
        uni.showToast({ title: '订单已取消', icon: 'success' })
        await load()
      } catch (err) {
        uni.showToast({ title: err.message || '取消失败', icon: 'none' })
      } finally {
        cancellingOrderId.value = 0
      }
    }
  })
}

async function showLogistics(order) {
  logisticsOrder.value = order
  pickup.value = null
  refundOverlay.value = null
  overlayLoading.value = true
  try {
    logisticsTracks.value = await api.logistics(order.id)
  } catch (err) {
    uni.showToast({ title: err.message || '物流加载失败', icon: 'none' })
  } finally {
    overlayLoading.value = false
  }
}

async function showPickup(order) {
  pickup.value = { image: '', code: '', order }
  logisticsOrder.value = null
  refundOverlay.value = null
  overlayLoading.value = true
  try {
    pickup.value = { ...(await api.pickupQr(order.id)), order }
  } catch (err) {
    uni.showToast({ title: err.message || '自提码加载失败', icon: 'none' })
  } finally {
    overlayLoading.value = false
  }
}

async function showRefundProgress(order) {
  logisticsOrder.value = null
  pickup.value = null
  overlayLoading.value = true
  try {
    const detail = await api.order(order.id)
    refundOverlay.value = { order: detail.order || order, refunds: detail.refunds || [] }
  } catch (err) {
    refundOverlay.value = { order, refunds: [] }
  } finally {
    overlayLoading.value = false
  }
}

function refundStatusLabel(status) {
  return { REQUESTED: '待提交', SUBMITTING: '提交中', PROCESSING: '微信退款处理中（通常几分钟内到账）', SUCCESS: '已退回到微信支付账户', FAILED: '退款未成功，请联系商家处理' }[status] || status
}

function closeOverlay() {
  logisticsOrder.value = null
  pickup.value = null
  refundOverlay.value = null
  logisticsTracks.value = []
}

function openReview(order) {
  uni.navigateTo({ url: `/pages/reviews/reviews?orderId=${order.id}` })
}

function openInvoice(order) {
  uni.navigateTo({ url: `/pages/invoices/invoices?orderId=${order.id}` })
}

function openAfterSale(order) {
  uni.navigateTo({ url: `/pages/after-sales/after-sales?orderId=${order.id}` })
}

async function load() {
  if (!uni.getStorageSync('wechat_saas_token')) {
    loading.value = false
    uni.navigateTo({ url: '/pages/login/login' })
    return
  }
  loading.value = true
  error.value = ''
  try {
    const result = await api.orders()
    orders.value = result || []
  } catch (err) {
    error.value = err && err.message ? err.message : '加载失败'
  } finally {
    loading.value = false
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">订单中心</view>
    <view class="page-title">我的订单</view>
    <scroll-view scroll-x class="filter-scroll" :show-scrollbar="false">
      <view class="filter-row">
        <button v-for="f in filters" :key="f.key" :class="['filter-chip', { active: activeFilter === f.key }]" @click="activeFilter = f.key">{{ f.text }}</button>
      </view>
    </scroll-view>
    <view v-if="error" class="error-line">{{ error }}<button class="retry-inline" @click="load">重新加载</button></view>
    <view v-if="loading" class="loading glass">正在加载…</view>
    <view v-else-if="visibleOrders.length === 0" class="loading glass">这里还没有订单，去社区好物看看吧。</view>
    <view v-else class="list">
      <view v-for="order in visibleOrders" :key="order.id" class="item glass">
        <view class="item-top">
          <text class="status-strong" :class="{ warn: order.status === 'PENDING' }">{{ statusText(order) }}</text>
          <text class="muted">{{ time(order.createdAt) }}</text>
        </view>
        <view class="goods-line" v-if="itemsText(order)">{{ itemsText(order) }}</view>
        <view class="item-mid">
          <text class="amount">{{ money(order.payAmountCent) }}</text>
          <text class="muted">{{ order.pickupPointName || label('deliveryType', order.deliveryType, '待确认') }}</text>
        </view>
        <view v-if="order.deliveryType === 'PICKUP' && order.pickupAddress" class="address-line">取货地址：{{ order.pickupAddress }}</view>
        <view v-else-if="order.deliveryAddress" class="address-line">收货地址：{{ order.deliveryAddress }}</view>
        <view class="discount-line">
          <text v-if="order.couponAmountCent">券已省 {{ money(order.couponAmountCent) }}</text>
          <text v-if="order.marketingDiscountCent">活动优惠 {{ money(order.marketingDiscountCent) }}</text>
          <text v-if="order.memberDiscountCent">会员优惠 {{ money(order.memberDiscountCent) }}</text>
          <text class="pay-channel">{{ label('paymentMode', order.paymentMode, '待支付') }}</text>
        </view>
        <view v-if="refundText(order)" class="refund-banner" @click.stop="showRefundProgress(order)">{{ refundText(order) }} · 查看退款进度 →</view>
        <view class="order-no-line">订单号 {{ order.orderNo }}</view>
        <view class="order-actions">
          <button v-if="order.status === 'PENDING'" class="pay-button" :disabled="payingOrderId === order.id" @click.stop="pay(order)">{{ payingOrderId === order.id ? '处理中…' : '立即支付' }}</button>
          <button v-if="order.status === 'PENDING'" class="mini-action quiet-danger" :disabled="cancellingOrderId === order.id" @click.stop="confirmCancel(order)">取消订单</button>
          <button v-if="order.deliveryType === 'PICKUP' && ['PAID','DELIVERING'].includes(order.status)" class="mini-action highlight" @click.stop="showPickup(order)">出示自提码</button>
          <button v-if="order.logisticsNo || order.logisticsCompany" class="mini-action" @click.stop="showLogistics(order)">查看物流</button>
          <button v-if="['PAID','DELIVERING','COMPLETED'].includes(order.status) && Number(order.payAmountCent) - Number(order.refundedAmountCent || 0) - Number(order.refundProcessingAmountCent || 0) > 0" class="mini-action" @click.stop="openAfterSale(order)">申请售后</button>
          <button v-if="Number(order.refundedAmountCent || 0) > 0 || Number(order.refundProcessingAmountCent || 0) > 0" class="mini-action" @click.stop="showRefundProgress(order)">退款进度</button>
          <button v-if="order.status === 'COMPLETED'" class="mini-action" @click.stop="openReview(order)">评价</button>
          <button v-if="['PAID','DELIVERING','COMPLETED'].includes(order.status)" class="mini-action" @click.stop="openInvoice(order)">发票</button>
        </view>
      </view>
    </view>

    <view v-if="logisticsOrder || pickup || refundOverlay" class="overlay" @click.self="closeOverlay">
      <view class="overlay-card glass">
        <view class="overlay-head">
          <view><view class="eyebrow">{{ pickup ? '自提凭证' : (refundOverlay ? '退款进度' : '物流进度') }}</view><view class="overlay-title">{{ pickup ? '自提核销码' : (refundOverlay ? '钱退到哪了' : '物流轨迹') }}</view></view>
          <text class="close" @click="closeOverlay">×</text>
        </view>
        <view v-if="overlayLoading" class="muted">加载中…</view>
        <template v-else-if="pickup">
          <image v-if="pickup.image" :src="pickup.image" mode="widthFix" class="qr-image" />
          <view class="pickup-code">{{ pickup.code }}</view>
          <view class="muted center">{{ pickup.order.pickupPointName }} · {{ pickup.order.pickupAddress }}</view>
          <view class="muted center">请向店员出示二维码或报出上方核销码</view>
        </template>
        <template v-else-if="refundOverlay">
          <view class="refund-summary">
            <view>原支付 {{ money(refundOverlay.order.payAmountCent) }}</view>
            <view v-if="refundOverlay.order.refundedAmountCent" class="refund-ok">已退回 {{ money(refundOverlay.order.refundedAmountCent) }}</view>
            <view v-if="refundOverlay.order.refundProcessingAmountCent" class="refund-pending">处理中 {{ money(refundOverlay.order.refundProcessingAmountCent) }}（微信原路退回，一般 1-3 分钟内到账）</view>
          </view>
          <view class="track-list">
            <view v-for="r in refundOverlay.refunds" :key="r.id" class="track-row">
              <view class="track-dot"></view>
              <view>
                <view>{{ money(r.amountCent) }} · {{ refundStatusLabel(r.status) }}</view>
                <text>{{ time(r.createdAt) }} · {{ r.reason }}</text>
                <text v-if="r.errorMessage" class="error-text">{{ r.errorMessage }}</text>
              </view>
            </view>
            <view v-if="!refundOverlay.refunds.length" class="muted">暂无退款申请记录。若订单被商家拒绝售后，可在售后页查看原因或联系在线客服。</view>
          </view>
          <button class="contact-btn" @click="uni.navigateTo({ url: '/pages/customer-service/customer-service' })">联系在线客服</button>
        </template>
        <view v-else-if="logisticsOrder" class="track-list">
          <view v-for="track in logisticsTracks" :key="track.id" class="track-row">
            <view class="track-dot"></view>
            <view><view>{{ track.description }}</view><text>{{ time(track.nodeTime) }} · {{ label('logisticsStatus', track.status, '物流更新') }}</text></view>
          </view>
          <view v-if="logisticsTracks.length === 0" class="muted">暂无物流节点</view>
        </view>
      </view>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; margin-top: 4rpx; }
.filter-scroll { margin-top: 22rpx; white-space: nowrap; }
.filter-row { display: inline-flex; gap: 12rpx; padding-bottom: 6rpx; }
.filter-chip { min-height: 62rpx; padding: 0 24rpx; border-radius: 999rpx; background: rgba(255,255,255,.55); color: #7d685e; font-size: 22rpx; }
.filter-chip.active { background: #c45b3c; color: #fff; }
.list { margin-top: 22rpx; display: grid; gap: 18rpx; }
.item { padding: 26rpx; display: grid; gap: 14rpx; }
.item-top, .item-mid { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; }
.status-strong { font-size: 26rpx; font-weight: 700; color: #397a4c; }
.status-strong.warn { color: #a7462e; }
.goods-line { font-size: 25rpx; color: #2b1f1a; font-weight: 600; }
.amount { font-family: Georgia, "Songti SC", serif; font-size: 38rpx; font-weight: 700; }
.address-line { font-size: 21rpx; color: #7d685e; line-height: 1.5; }
.order-no-line { font-size: 19rpx; color: #aa988d; }
.item-bottom { color: #7d685e; font-size: 19rpx; }
.loading, .error-line { margin-top: 22rpx; padding: 30rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.error-line { border-radius: 22rpx; background: rgba(163,59,47,.12); color: #9f3f32; }
.retry-inline { min-height: 56rpx; margin-left: 16rpx; padding: 0 20rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 20rpx; }
.order-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 12rpx; justify-content: flex-end; }
.pay-button { min-height: 62rpx; padding: 0 28rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 22rpx; font-weight: 600; }
.discount-line { display: flex; flex-wrap: wrap; gap: 12rpx; color: #a7462e; font-size: 19rpx; }
.pay-channel { color: #9b887e; margin-left: auto; }
.refund-banner { padding: 14rpx 18rpx; border-radius: 14rpx; background: rgba(196,145,60,.13); color: #8a641f; font-size: 21rpx; }
.mini-action { min-height: 56rpx; padding: 0 20rpx; border-radius: 999rpx; background: rgba(255,255,255,.58); color: #a7462e; font-size: 20rpx; }
.mini-action.highlight { background: #c45b3c; color: #fff; }
.mini-action.quiet-danger { color: #8b7469; }
.overlay { position: fixed; inset: 0; z-index: 80; padding: 40rpx; display: grid; place-items: center; background: rgba(35,24,19,.42); }
.overlay-card { width: 100%; max-height: 78vh; overflow: auto; padding: 28rpx; }
.overlay-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 18rpx; }
.overlay-title { font-family: Georgia, "Songti SC", serif; font-size: 38rpx; }
.close { font-size: 42rpx; color: #7d685e; }
.qr-image { width: 80%; margin: 24rpx auto; display: block; border-radius: 20rpx; background: #fff; }
.pickup-code { margin: 20rpx 0; text-align: center; font-size: 38rpx; font-weight: 700; letter-spacing: 4rpx; }
.center { text-align: center; margin-top: 8rpx; }
.muted { color: #7d685e; font-size: 21rpx; }
.track-list { margin-top: 22rpx; display: grid; gap: 18rpx; }
.track-row { display: flex; gap: 14rpx; }
.track-dot { width: 12rpx; height: 12rpx; margin-top: 8rpx; border-radius: 50%; background: #c45b3c; flex: 0 0 auto; }
.track-row text { margin-top: 5rpx; display: block; color: #7d685e; font-size: 19rpx; }
.refund-summary { margin-top: 20rpx; padding: 20rpx; border-radius: 18rpx; background: rgba(255,255,255,.5); font-size: 23rpx; display: grid; gap: 10rpx; }
.refund-ok { color: #397a4c; font-weight: 700; }
.refund-pending { color: #8a641f; font-size: 21rpx; line-height: 1.5; }
.error-text { color: #b33d2e !important; }
.contact-btn { margin-top: 24rpx; min-height: 72rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 23rpx; }
</style>

