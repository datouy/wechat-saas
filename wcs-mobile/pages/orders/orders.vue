<script setup>
import { onShow } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'
import { label } from '../../utils/labels'

const orders = ref([])
const loading = ref(true)
const error = ref('')
const payingOrderId = ref(0)
const logisticsOrder = ref(null)
const logisticsTracks = ref([])
const pickup = ref(null)
const overlayLoading = ref(false)

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

async function pay(order) {
  if (payingOrderId.value) return
  payingOrderId.value = order.id
  try {
    const payment = await api.payOrder(order.id)
    if (payment.alreadyPaid) {
      uni.showToast({ title: '订单已支付', icon: 'success' })
      await load()
      return
    }
    if (!payment.mock) {
      await requestWechatPayment(payment)
      const synced = await api.syncPayment(order.id)
      if (synced.status !== 'PAID') {
        uni.showToast({ title: '支付结果确认中，请稍后刷新', icon: 'none' })
      } else {
        uni.showToast({ title: '支付成功', icon: 'success' })
      }
    } else {
      uni.showToast({ title: '模拟支付完成', icon: 'success' })
    }
    await load()
  } catch (err) {
    uni.showToast({ title: err && err.message ? err.message : '支付失败', icon: 'none' })
  } finally {
    payingOrderId.value = 0
  }
}

async function showLogistics(order) {
  logisticsOrder.value = order
  pickup.value = null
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
  overlayLoading.value = true
  try {
    pickup.value = { ...(await api.pickupQr(order.id)), order }
  } catch (err) {
    uni.showToast({ title: err.message || '自提码加载失败', icon: 'none' })
  } finally {
    overlayLoading.value = false
  }
}

function closeOverlay() {
  logisticsOrder.value = null
  pickup.value = null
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

function requestWechatPayment(payment) {
  return new Promise((resolve, reject) => {
    if (typeof uni.requestPayment !== 'function') {
      reject(new Error('请在微信小程序中完成支付'))
      return
    }
    uni.requestPayment({
      provider: 'wxpay',
      timeStamp: String(payment.timeStamp),
      nonceStr: payment.nonceStr,
      package: payment.package,
      signType: payment.signType || 'RSA',
      paySign: payment.paySign,
      success: resolve,
      fail: error => reject(new Error(error && error.errMsg ? error.errMsg : '微信支付未完成'))
    })
  })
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
    <view v-if="error" class="error-line">{{ error }}<button class="retry-inline" @click="load">重新加载</button></view>
    <view v-if="loading" class="loading glass">正在加载…</view>
    <view v-else-if="orders.length === 0" class="loading glass">还没有订单，去社区好物看看吧。</view>
    <view v-else class="list">
      <view v-for="order in orders" :key="order.id" class="item glass">
        <view class="item-top"><text class="order-no">{{ order.orderNo }}</text><text class="pill">{{ label('orderStatus', order.status) }}</text></view>
        <view class="item-mid"><text class="amount">{{ money(order.payAmountCent) }}</text><text class="muted">{{ order.pickupPointName || label('deliveryType', order.deliveryType, '待确认') }}</text></view>
        <view class="discount-line"><text v-if="order.couponAmountCent">券 {{ money(order.couponAmountCent) }}</text><text v-if="order.marketingDiscountCent">活动 {{ money(order.marketingDiscountCent) }}</text><text v-if="order.memberDiscountCent">{{ order.memberLevelName || '会员' }}优惠 {{ money(order.memberDiscountCent) }}</text></view>
        <view class="item-bottom"><text>{{ time(order.createdAt) }}</text><text>{{ label('paymentMode', order.paymentMode, '待支付') }}</text></view>
        <view class="order-actions">
          <button v-if="order.status === 'PENDING'" class="pay-button" :disabled="payingOrderId === order.id" @click.stop="pay(order)">{{ payingOrderId === order.id ? '处理中…' : '去支付' }}</button>
          <button v-if="order.deliveryType === 'PICKUP' && ['PAID','DELIVERING'].includes(order.status)" class="mini-action" @click.stop="showPickup(order)">自提码</button>
          <button v-if="order.logisticsNo || order.logisticsCompany" class="mini-action" @click.stop="showLogistics(order)">物流</button>
          <button v-if="['PAID','DELIVERING','COMPLETED'].includes(order.status)" class="mini-action" @click.stop="openAfterSale(order)">售后</button>
          <button v-if="order.status === 'COMPLETED'" class="mini-action" @click.stop="openReview(order)">评价</button>
          <button v-if="['PAID','DELIVERING','COMPLETED'].includes(order.status)" class="mini-action" @click.stop="openInvoice(order)">发票</button>
        </view>
      </view>
    </view>
    <view v-if="logisticsOrder || pickup" class="overlay" @click.self="closeOverlay">
      <view class="overlay-card glass">
        <view class="overlay-head"><view><view class="eyebrow">{{ pickup ? '自提凭证' : '物流进度' }}</view><view class="overlay-title">{{ pickup ? '自提核销码' : '物流轨迹' }}</view></view><text class="close" @click="closeOverlay">×</text></view>
        <view v-if="overlayLoading" class="muted">加载中…</view>
        <template v-else-if="pickup">
          <image v-if="pickup.image" :src="pickup.image" mode="widthFix" class="qr-image" />
          <view class="pickup-code">{{ pickup.code }}</view>
          <view class="muted">{{ pickup.order.pickupPointName }} · {{ pickup.order.pickupAddress }}</view>
          <view class="muted">请向自提点出示二维码或核销码。</view>
        </template>
        <view v-else-if="logisticsOrder" class="track-list">
          <view v-for="track in logisticsTracks" :key="track.id" class="track-row"><view class="track-dot"></view><view><view>{{ track.description }}</view><text>{{ time(track.nodeTime) }} · {{ label('logisticsStatus', track.status, '物流更新') }}</text></view></view>
          <view v-if="logisticsTracks.length === 0" class="muted">暂无物流节点</view>
        </view>
      </view>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; margin-top: 4rpx; }
.list { margin-top: 28rpx; display: grid; gap: 16rpx; }
.item { padding: 26rpx; display: grid; gap: 16rpx; }
.item-top, .item-mid, .item-bottom { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; }
.order-no { font-size: 21rpx; color: #7d685e; }
.amount { font-family: Georgia, "Songti SC", serif; font-size: 38rpx; }
.item-bottom { color: #7d685e; font-size: 19rpx; }
.loading, .error-line { margin-top: 22rpx; padding: 30rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.error-line { border-radius: 22rpx; background: rgba(163,59,47,.12); color: #9f3f32; }
.retry-inline { min-height: 56rpx; margin-left: 16rpx; padding: 0 20rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 20rpx; }
.order-actions { display: flex; align-items: center; gap: 14rpx; }
.pay-button { min-height: 56rpx; padding: 0 20rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 20rpx; }
.discount-line { display: flex; flex-wrap: wrap; gap: 12rpx; color: #a7462e; font-size: 19rpx; }
.order-actions { flex-wrap: wrap; justify-content: flex-end; }
.mini-action { min-height: 52rpx; padding: 0 18rpx; border-radius: 999rpx; background: rgba(255,255,255,.54); color: #a7462e; font-size: 19rpx; }
.overlay { position: fixed; inset: 0; z-index: 80; padding: 40rpx; display: grid; place-items: center; background: rgba(35,24,19,.42); }
.overlay-card { width: 100%; max-height: 78vh; overflow: auto; padding: 28rpx; }
.overlay-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 18rpx; }
.overlay-title { font-family: Georgia, "Songti SC", serif; font-size: 38rpx; }
.close { font-size: 42rpx; color: #7d685e; }
.qr-image { width: 80%; margin: 24rpx auto; display: block; border-radius: 20rpx; background: #fff; }
.pickup-code { margin: 20rpx 0; text-align: center; font-size: 38rpx; font-weight: 700; letter-spacing: 4rpx; }
.track-list { margin-top: 22rpx; display: grid; gap: 18rpx; }
.track-row { display: flex; gap: 14rpx; }
.track-dot { width: 12rpx; height: 12rpx; margin-top: 8rpx; border-radius: 50%; background: #c45b3c; }
.track-row text { margin-top: 5rpx; display: block; color: #7d685e; font-size: 19rpx; }
</style>

