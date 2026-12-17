<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api, newIdempotencyKey } from '../../api/client'

const lines = ref([])
const pickupPoints = ref([])
const addresses = ref([])
const coupons = ref([])
const deliveryType = ref('PICKUP')
const selectedPickup = ref('')
const selectedAddress = ref('')
const selectedCoupon = ref('')
const selectedCouponLabel = ref('不使用优惠券')
const remark = ref('')
const fromCart = ref(false)
const groupBuyId = ref('')
const groupBuySessionId = ref('')
const seckillActivityId = ref('')
const submitting = ref(false)
const loading = ref(true)
const loadError = ref('')
const idempotencyKey = ref(newIdempotencyKey())
const couponOptions = computed(() => ['不使用优惠券', ...coupons.value.filter(item => item.status === 'UNUSED').map(item => `${item.name}（减${money(item.amountCent)}）`)])

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function selectCoupon(event) {
  const index = Number(event.detail.value)
  selectedCouponLabel.value = couponOptions.value[index]
  if (index === 0) { selectedCoupon.value = ''; return }
  selectedCoupon.value = coupons.value.filter(item => item.status === 'UNUSED')[index - 1]?.id || ''
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [points, addressRows, couponRows] = await Promise.all([api.pickupPoints(), api.addresses(), api.coupons()])
    pickupPoints.value = points || []
    addresses.value = addressRows || []
    coupons.value = couponRows || []
    selectedPickup.value = pickupPoints.value[0]?.id || ''
    selectedAddress.value = addresses.value[0]?.id || ''
  } catch (err) {
    loadError.value = err.message || '结算信息加载失败'
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!lines.value.length) {
    uni.showToast({ title: '订单商品为空，请返回重新选择', icon: 'none' }); return
  }
  if (deliveryType.value === 'PICKUP' && !selectedPickup.value) {
    uni.showToast({ title: '请选择自提点', icon: 'none' }); return
  }
  if (deliveryType.value === 'HOME' && !selectedAddress.value) {
    uni.showToast({ title: '请选择收货地址', icon: 'none' }); return
  }
  submitting.value = true
  let seckillLoading = false
  try {
    if (seckillActivityId.value) {
      const request = await api.startSeckill(Number(seckillActivityId.value), {
        quantity: lines.value[0].quantity,
        deliveryType: deliveryType.value,
        pickupPointId: deliveryType.value === 'PICKUP' ? Number(selectedPickup.value) : null,
        addressId: deliveryType.value === 'HOME' ? Number(selectedAddress.value) : null,
        couponId: selectedCoupon.value || null,
        remark: remark.value
      }, idempotencyKey.value)
      uni.showLoading({ title: '排队抢购中', mask: true })
      seckillLoading = true
      const completed = await pollSeckill(request.requestNo)
      if (completed.status === 'REQUESTED') {
        uni.showToast({ title: '请求仍在排队，稍后可在订单中查看', icon: 'none' })
        setTimeout(() => uni.switchTab({ url: '/pages/orders/orders' }), 500)
        return
      }
      if (completed.status !== 'COMPLETED' || !completed.orderId) {
        throw new Error(completed.errorMessage || '秒杀失败，请稍后重试')
      }
      uni.removeStorageSync('checkout_lines')
      uni.removeStorageSync('checkout_from_cart')
      uni.showToast({ title: '抢购成功，请支付', icon: 'success' })
      setTimeout(() => uni.switchTab({ url: '/pages/orders/orders' }), 500)
      return
    }
    const order = await api.createOrder({
      items: lines.value,
      remark: remark.value,
      couponId: selectedCoupon.value || null,
      groupBuyId: groupBuyId.value || null,
      groupBuySessionId: groupBuySessionId.value || null,
      deliveryType: deliveryType.value,
      pickupPointId: deliveryType.value === 'PICKUP' ? Number(selectedPickup.value) : null,
      addressId: deliveryType.value === 'HOME' ? Number(selectedAddress.value) : null
    }, idempotencyKey.value)
    if (fromCart.value) {
      try { await api.clearCart() } catch { /* 订单已创建，购物车刷新失败不影响下单结果 */ }
    }
    uni.removeStorageSync('checkout_lines')
    uni.removeStorageSync('checkout_from_cart')
    uni.showToast({ title: `订单 ${order.orderNo} 已创建`, icon: 'none' })
    setTimeout(() => uni.switchTab({ url: '/pages/orders/orders' }), 500)
  } catch (err) {
    uni.showToast({ title: err.message || '下单失败', icon: 'none' })
  } finally {
    if (seckillLoading) uni.hideLoading()
    submitting.value = false
  }
}

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms))
}

async function pollSeckill(requestNo) {
  let lastError = null
  for (let index = 0; index < 20; index += 1) {
    try {
      const current = await api.seckillRequest(requestNo)
      if (current.status === 'COMPLETED' || current.status === 'FAILED') return current
    } catch (err) {
      lastError = err
    }
    await sleep(600)
  }
  return { status: 'REQUESTED', errorMessage: lastError?.message || '请求仍在排队，请稍后在订单中查看' }
}

onLoad(async options => {
  fromCart.value = options?.fromCart === '1'
  groupBuyId.value = options?.groupBuyId || ''
  groupBuySessionId.value = options?.groupBuySessionId || ''
  seckillActivityId.value = options?.seckillActivityId || ''
  if (fromCart.value) {
    lines.value = uni.getStorageSync('checkout_lines') || []
  } else if (options?.productId) {
    lines.value = [{ productId: Number(options.productId), skuId: options.skuId ? Number(options.skuId) : null, quantity: Number(options.quantity || 1) }]
  }
  await load()
})
</script>

<template>
  <view class="page-pad checkout-page">
    <view class="page-title">确认订单</view>
    <view v-if="loading" class="state glass">正在加载结算信息…</view>
    <view v-else-if="loadError" class="state glass error">{{ loadError }}<button class="retry" @click="load">重新加载</button></view>
    <template v-else>
      <view class="glass card">
        <view class="section-label">收货方式</view>
        <view class="switch-row">
          <button :class="{ active: deliveryType === 'PICKUP' }" @click="deliveryType = 'PICKUP'">社区自提</button>
          <button :class="{ active: deliveryType === 'HOME' }" @click="deliveryType = 'HOME'">送货上门</button>
        </view>
        <picker v-if="deliveryType === 'PICKUP'" :range="pickupPoints" range-key="name" @change="selectedPickup = pickupPoints[$event.detail.value].id">
          <view class="picker-row">自提点：{{ pickupPoints.find(item => item.id === selectedPickup)?.name || '请选择' }}</view>
        </picker>
        <picker v-else :range="addresses" range-key="detail" @change="selectedAddress = addresses[$event.detail.value].id">
          <view class="picker-row">地址：{{ addresses.find(item => item.id === selectedAddress)?.detail || '请选择' }}</view>
        </picker>
        <view class="link" @click="uni.navigateTo({ url: '/pages/addresses/addresses' })">管理收货地址</view>
      </view>
      <view class="glass card">
        <view class="section-label">优惠券</view>
        <picker :range="couponOptions" @change="selectCoupon">
          <view class="picker-row">{{ selectedCouponLabel }}</view>
        </picker>
      </view>
      <view class="glass card">
        <view class="section-label">订单备注</view>
        <input v-model="remark" class="remark" placeholder="选填，给团长留言" maxlength="200" />
      </view>
      <button class="submit" :disabled="submitting || loading || !!loadError" @click="submit">{{ submitting ? '正在创建订单…' : '提交订单' }}</button>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.card { margin-top: 20rpx; padding: 26rpx; }
.section-label { margin-bottom: 18rpx; font-weight: 700; }
.switch-row { display: grid; grid-template-columns: 1fr 1fr; gap: 12rpx; }
.switch-row button { min-height: 68rpx; border-radius: 999rpx; background: rgba(255,255,255,.48); color: #7d685e; font-size: 22rpx; }
.switch-row button.active { background: #c45b3c; color: #fff; }
.picker-row { margin-top: 18rpx; padding: 22rpx; border-radius: 20rpx; background: rgba(255,255,255,.42); font-size: 23rpx; }
.link { margin-top: 14rpx; color: #a7462e; font-size: 21rpx; }
.remark { min-height: 76rpx; padding: 0 18rpx; border-radius: 20rpx; background: rgba(255,255,255,.45); }
.submit { margin-top: 28rpx; min-height: 86rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 25rpx; }
.submit[disabled] { opacity: .5; }
.state { margin-top: 24rpx; padding: 42rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 20rpx; min-height: 64rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
</style>
