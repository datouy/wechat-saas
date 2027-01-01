<script setup>
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { computed, ref, watch } from 'vue'
import { api, newIdempotencyKey } from '../../api/client'
import { payAndConfirm, isCancelledPayment } from '../../utils/payment'

const lines = ref([])
const pickupPoints = ref([])
const addresses = ref([])
const coupons = ref([])
const deliveryType = ref('PICKUP')
const selectedPickup = ref('')
const selectedAddress = ref('')
const selectedCoupon = ref('')
const remark = ref('')
const fromCart = ref(false)
const groupBuyId = ref('')
const groupBuySessionId = ref('')
const seckillActivityId = ref('')
const submitting = ref(false)
const loading = ref(true)
const loadError = ref('')
const quote = ref(null)
const quoteLoading = ref(false)
const quoteError = ref('')
const idempotencyKey = ref(newIdempotencyKey())
const manualCoupon = ref(false)
const resultState = ref(null)
let quoteSequence = 0
let quoteTimer = null

const unusedCoupons = computed(() => coupons.value.filter(item => item.status === 'UNUSED'))
const goodsBaseCent = computed(() => Number(quote.value?.goodsAmountCent || 0) - Number(quote.value?.priceDiscountCent || 0))
const couponOptions = computed(() => {
  const base = goodsBaseCent.value
  const rows = unusedCoupons.value.map(item => {
    const threshold = Number(item.thresholdCent || 0)
    const eligible = base >= threshold
    const label = threshold > 0
      ? `${item.name}（满${(threshold / 100).toFixed(2)}减${(item.amountCent / 100).toFixed(2)}）${eligible ? '' : ' · 未达门槛'}`
      : `${item.name}（减${(item.amountCent / 100).toFixed(2)}）`
    return { id: String(item.id), label, eligible }
  })
  return [{ id: '', label: '不使用优惠券', eligible: true }, ...rows]
})
const selectedCouponIndex = computed(() => {
  const idx = couponOptions.value.findIndex(opt => opt.id === String(selectedCoupon.value || ''))
  return idx >= 0 ? idx : 0
})
const selectedCouponLabel = computed(() => couponOptions.value[selectedCouponIndex.value]?.label || '不使用优惠券')
const selectedPickupDetail = computed(() => pickupPoints.value.find(item => Number(item.id) === Number(selectedPickup.value)) || null)
const selectedAddressDetail = computed(() => addresses.value.find(item => Number(item.id) === Number(selectedAddress.value)) || null)
const totalQuantity = computed(() => (quote.value?.items || []).reduce((sum, item) => sum + Number(item.quantity || 0), 0))

const canSubmit = computed(() => Boolean(
  !resultState.value
  && quote.value && !quoteLoading.value && !quoteError.value
  && lines.value.length
  && (deliveryType.value === 'PICKUP' ? selectedPickup.value : selectedAddress.value)
))

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function selectCoupon(event) {
  manualCoupon.value = true
  const option = couponOptions.value[Number(event.detail.value)]
  if (!option) return
  if (!option.eligible) {
    uni.showToast({ title: '该优惠券还未达到使用门槛', icon: 'none' })
    return
  }
  selectedCoupon.value = option.id || ''
}

function pickBestCoupon() {
  if (manualCoupon.value) return
  const base = goodsBaseCent.value
  const eligible = unusedCoupons.value.filter(c => base >= Number(c.thresholdCent || 0))
  if (!eligible.length) {
    selectedCoupon.value = ''
    return
  }
  eligible.sort((a, b) => {
    const da = Math.min(base, Number(a.amountCent || 0))
    const db = Math.min(base, Number(b.amountCent || 0))
    if (db !== da) return db - da
    return new Date(a.expireAt || 0) - new Date(b.expireAt || 0)
  })
  selectedCoupon.value = String(eligible[0].id)
}

function orderPayload() {
  return {
    items: lines.value,
    remark: remark.value,
    couponId: selectedCoupon.value ? Number(selectedCoupon.value) : null,
    groupBuyId: groupBuyId.value ? Number(groupBuyId.value) : null,
    groupBuySessionId: groupBuySessionId.value ? Number(groupBuySessionId.value) : null,
    deliveryType: deliveryType.value,
    pickupPointId: deliveryType.value === 'PICKUP' ? Number(selectedPickup.value) : null,
    addressId: deliveryType.value === 'HOME' ? Number(selectedAddress.value) : null
  }
}

async function loadQuote() {
  const sequence = ++quoteSequence
  if (!lines.value.length || (deliveryType.value === 'PICKUP' && !selectedPickup.value)
      || (deliveryType.value === 'HOME' && !selectedAddress.value)) {
    quote.value = null
    quoteError.value = ''
    quoteLoading.value = false
    return
  }
  quoteLoading.value = true
  quoteError.value = ''
  try {
    const result = await api.quoteOrder(orderPayload(), Boolean(seckillActivityId.value))
    if (sequence !== quoteSequence) return
    quote.value = result
  } catch (err) {
    if (sequence !== quoteSequence) return
    quote.value = null
    quoteError.value = err.message || '订单金额试算失败'
  } finally {
    if (sequence === quoteSequence) quoteLoading.value = false
  }
}

function scheduleQuote() {
  clearTimeout(quoteTimer)
  quoteSequence += 1
  quote.value = null
  quoteError.value = ''
  quoteLoading.value = false
  quoteTimer = setTimeout(() => { quoteTimer = null; void loadQuote() }, 120)
}

watch([deliveryType, selectedPickup, selectedAddress, selectedCoupon], () => {
  if (!loading.value && !resultState.value) scheduleQuote()
})

async function load() {
  loading.value = true
  loadError.value = ''
  quoteSequence += 1
  quoteLoading.value = false
  quote.value = null
  quoteError.value = ''
  try {
    const [points, addressRows, couponRows] = await Promise.all([api.pickupPoints(), api.addresses(), api.coupons()])
    pickupPoints.value = points || []
    addresses.value = addressRows || []
    coupons.value = couponRows || []
    selectedPickup.value = pickupPoints.value[0]?.id || ''
    selectedAddress.value = addresses.value[0]?.id || ''
    if (pickupPoints.value.length === 0 && addresses.value.length > 0) {
      deliveryType.value = 'HOME'
    } else if (pickupPoints.value.length === 0) {
      deliveryType.value = 'PICKUP'
    }
    if (!pickupPoints.value.length && !addresses.value.length) {
      loadError.value = '门店暂未设置自提点。你可以选择「送货上门」填写收货地址，或联系商家确认自提点。'
      deliveryType.value = 'HOME'
      loading.value = false
      return
    }
  } catch (err) {
    loadError.value = err.message || '结算信息加载失败'
  } finally {
    loading.value = false
  }
}

async function reload() {
  await load()
  if (!resultState.value) await loadQuote()
}

async function payOrderNow(orderId) {
  try {
    const outcome = await payAndConfirm(orderId)
    if (outcome.paid) {
      resultState.value = { status: outcome.simulated ? 'MOCK_PAID' : 'PAID', orderId, orderNo: resultOrderNo.value }
      await loadPickupForResult()
      return
    }
    resultState.value = { status: outcome.pending ? 'PENDING_CONFIRM' : 'UNPAID', orderId, orderNo: resultOrderNo.value, message: outcome.message }
    uni.showToast({ title: outcome.message || '订单已创建，可稍后支付', icon: 'none' })
  } catch (err) {
    if (isCancelledPayment(err)) {
      resultState.value = { status: 'UNPAID', orderId, orderNo: resultOrderNo.value, message: '已取消本次支付，订单已为你保留 30 分钟，库存和优惠券仍为你锁定' }
    } else {
      resultState.value = { status: 'UNPAID', orderId, orderNo: resultOrderNo.value, message: '订单已创建，支付未完成：' + (err.message || '可点击下方「立即支付」重试') }
    }
  }
}

const resultOrderNo = ref('')
const resultDetail = ref(null)

async function loadPickupForResult() {
  if (!resultState.value?.orderId) return
  try {
    resultDetail.value = await api.order(resultState.value.orderId)
    if (resultDetail.value?.order?.status === 'PAID' && resultDetail.value.order.deliveryType === 'PICKUP') {
      resultDetail.value.pickupQr = await api.pickupQr(resultDetail.value.order.id)
    }
  } catch { /* non-blocking */ }
}

async function refreshResultPayment() {
  if (!resultState.value?.orderId) return
  submitting.value = true
  try {
    await payOrderNow(resultState.value.orderId)
  } finally {
    submitting.value = false
  }
}

function goOrders() {
  uni.switchTab({ url: '/pages/orders/orders' })
}

function continueShopping() {
  uni.switchTab({ url: '/pages/products/products' })
}

async function submit() {
  if (!lines.value.length) {
    uni.showToast({ title: '订单商品为空，请返回重新选择', icon: 'none' }); return
  }
  if (deliveryType.value === 'PICKUP' && !selectedPickup.value) {
    uni.showToast({ title: '门店暂未开通自提点，请选择送货上门', icon: 'none' }); return
  }
  if (deliveryType.value === 'HOME' && !selectedAddress.value) {
    uni.showToast({ title: '请先添加收货地址', icon: 'none' }); return
  }
  if (!quote.value || quoteLoading.value || quoteError.value) {
    uni.showToast({ title: quoteError.value || '正在核对订单金额，请稍候', icon: 'none' }); return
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
        couponId: selectedCoupon.value ? Number(selectedCoupon.value) : null,
        remark: remark.value
      }, idempotencyKey.value)
      uni.showLoading({ title: '排队抢购中', mask: true })
      seckillLoading = true
      const completed = await pollSeckill(request.requestNo)
      uni.hideLoading()
      seckillLoading = false
      if (completed.status !== 'COMPLETED' || !completed.orderId) {
        throw new Error(completed.errorMessage || '秒杀排队中，稍后可在「我的订单」查看抢购结果')
      }
      uni.removeStorageSync('checkout_lines')
      uni.removeStorageSync('checkout_from_cart')
      resultOrderNo.value = completed.orderNo || ''
      await payOrderNow(completed.orderId)
      return
    }
    const order = await api.createOrder(orderPayload(), idempotencyKey.value)
    resultOrderNo.value = order.orderNo || ''
    if (fromCart.value) {
      try { await api.clearCart() } catch { /* 订单已创建，购物车刷新失败不影响下单结果 */ }
    }
    uni.removeStorageSync('checkout_lines')
    uni.removeStorageSync('checkout_from_cart')
    // Try subscription authorization once for payment/shipping updates (best-effort, non-blocking).
    requestSubscribeOnce()
    await payOrderNow(order.id)
  } catch (err) {
    uni.showToast({ title: err.message || '下单失败', icon: 'none' })
  } finally {
    if (seckillLoading) uni.hideLoading()
    submitting.value = false
  }
}

async function requestSubscribeOnce() {
  try {
    // #ifdef MP-WEIXIN
    const subs = await api.subscriptions()
    const ids = (subs?.events || []).filter(item => item.configured).map(item => item.templateId).slice(0, 2)
    if (ids.length && uni.requestSubscribeMessage) {
      uni.requestSubscribeMessage({ tmplIds: ids, success() {}, fail() {} })
    }
    // #endif
  } catch { /* optional */ }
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
  await reload()
  if (!resultState.value) pickBestCoupon()
  await loadQuote()
})

onUnload(() => clearTimeout(quoteTimer))
</script>

<template>
  <view class="page-pad checkout-page">
    <!-- Success / payment status card replaces form so the user never gets lost -->
    <template v-if="resultState">
      <view class="result-card glass">
        <view class="result-icon" :class="{ ok: resultState.status === 'PAID' || resultState.status === 'MOCK_PAID' }">
          {{ resultState.status === 'PAID' || resultState.status === 'MOCK_PAID' ? '✓' : '待' }}
        </view>
        <view class="result-title">{{ resultState.status === 'PAID' ? '支付成功' : (resultState.status === 'MOCK_PAID' ? '下单成功（模拟支付）' : '订单已提交，待付款') }}</view>
        <view class="result-sub">{{ resultOrderNo }}</view>

        <template v-if="resultState.status === 'PAID' || resultState.status === 'MOCK_PAID'">
          <view v-if="resultDetail?.order?.deliveryType === 'PICKUP'" class="pickup-box">
            <image v-if="resultDetail.pickupQr?.image" :src="resultDetail.pickupQr.image" mode="aspectFit" class="qr-img" />
            <view class="pickup-code">{{ resultDetail.pickupQr?.code || resultDetail.order.pickupCode }}</view>
            <view class="pickup-tip">到店出示二维码或核销码取货</view>
            <view class="pickup-point">{{ resultDetail.order.pickupPointName }}</view>
            <view class="pickup-addr">{{ resultDetail.order.pickupAddress }}</view>
            <view v-if="resultDetail.order.receiverPhone" class="pickup-addr">自提点电话：{{ resultDetail.order.receiverPhone }}</view>
          </view>
          <view v-else class="pickup-box">
            <view class="pickup-point">送货上门</view>
            <view class="pickup-addr">{{ resultDetail?.order?.deliveryAddress || '商家将尽快为您备货配送' }}</view>
            <view class="pickup-tip">可在「我的订单」随时查看配送进度</view>
          </view>
          <view class="trust-line">成团规则提醒：如参与的是拼团且未成团，已付款金额将自动原路退回微信钱包。</view>
        </template>

        <template v-else>
          <view class="unpaid-tip">{{ resultState.message || '订单已保留，请在 30 分钟内完成支付' }}</view>
          <button class="pay-again" :disabled="submitting" @click="refreshResultPayment">{{ submitting ? '正在拉起支付…' : '立即支付' }}</button>
        </template>

        <view class="result-btns">
          <button class="result-btn primary" @click="goOrders">查看我的订单</button>
          <button class="result-btn" @click="continueShopping">继续逛好物</button>
        </view>
      </view>
    </template>

    <template v-else>
      <view class="page-title">确认订单</view>
      <view v-if="loading" class="state glass">正在加载结算信息…</view>
      <template v-else>
        <view v-if="loadError" class="soft-error glass">{{ loadError }}</view>

        <view class="glass card">
          <view class="section-label">怎么拿货？</view>
          <view class="switch-row">
            <button :class="{ active: deliveryType === 'PICKUP', disabled: !pickupPoints.length }" @click="pickupPoints.length ? deliveryType = 'PICKUP' : uni.showToast({ title: '商家暂未开通自提点', icon: 'none' })">社区自提（免运费）</button>
            <button :class="{ active: deliveryType === 'HOME' }" @click="deliveryType = 'HOME'">送货上门</button>
          </view>

          <template v-if="deliveryType === 'PICKUP'">
            <view v-if="!pickupPoints.length" class="empty-box">商家暂未开通自提点，请选择「送货上门」。</view>
            <picker v-else :range="pickupPoints" range-key="name" @change="selectedPickup = pickupPoints[$event.detail.value].id">
              <view class="picker-box">
                <view class="picker-title">自提点：{{ selectedPickupDetail?.name || '请选择' }} ▾</view>
                <view class="picker-sub">{{ selectedPickupDetail?.address || '' }}</view>
                <view v-if="selectedPickupDetail?.contactPhone" class="picker-sub">联系电话：{{ selectedPickupDetail.contactPhone }}</view>
              </view>
            </picker>
          </template>

          <template v-else>
            <view v-if="!addresses.length" class="empty-box">
              还没有收货地址
              <button class="mini-btn" @click="uni.navigateTo({ url: '/pages/addresses/addresses' })">去添加地址</button>
            </view>
            <picker v-else :range="addresses" range-key="detail" @change="selectedAddress = addresses[$event.detail.value].id">
              <view class="picker-box">
                <view class="picker-title">{{ selectedAddressDetail?.receiverName }} {{ selectedAddressDetail?.phone }} ▾</view>
                <view class="picker-sub">{{ selectedAddressDetail?.province }}{{ selectedAddressDetail?.city }}{{ selectedAddressDetail?.district }}{{ selectedAddressDetail?.detail }}</view>
              </view>
            </picker>
            <view class="link" @click="uni.navigateTo({ url: '/pages/addresses/addresses' })">{{ addresses.length ? '管理收货地址' : '新增收货地址' }}</view>
          </template>
        </view>

        <view class="glass card summary-card">
          <view class="summary-head"><view class="section-label">商品清单</view><text v-if="quote" class="summary-count">共 {{ totalQuantity }} 件</text></view>
          <view v-if="quoteLoading && !quote" class="summary-state">正在核对商品和优惠…</view>
          <view v-else-if="quoteError" class="summary-state error">
            <text>{{ quoteError }}</text><button class="quote-retry" @click="loadQuote">重新试算</button>
          </view>
          <view v-else-if="!quote" class="summary-state">{{ deliveryType === 'PICKUP' && !selectedPickup ? '请选择自提点后计算金额' : '请选择完整收货信息后计算金额' }}</view>
          <template v-else>
            <view v-for="item in quote.items" :key="item.productId + '-' + (item.skuId || 0)" class="goods-row">
              <image v-if="item.imageUrl" class="goods-image" :src="item.imageUrl" mode="aspectFill" />
              <view v-else class="goods-image goods-placeholder">商</view>
              <view class="goods-copy">
                <view class="goods-name">{{ item.productName }}</view>
                <view class="goods-spec">{{ item.skuName || '默认规格' }} · {{ money(item.unitPriceCent) }} × {{ item.quantity }}</view>
              </view>
              <view class="goods-amount">
                <text>{{ money(item.subtotalCent) }}</text>
                <text v-if="Number(item.originalUnitPriceCent) > Number(item.unitPriceCent)" class="original-price">{{ money(item.originalUnitPriceCent * item.quantity) }}</text>
              </view>
            </view>
            <view class="amount-lines">
              <view class="amount-row"><text>商品金额</text><text>{{ money(quote.goodsAmountCent) }}</text></view>
              <view v-if="quote.priceDiscountCent" class="amount-row discount"><text>活动特价</text><text>-{{ money(quote.priceDiscountCent) }}</text></view>
              <view v-if="quote.couponAmountCent" class="amount-row discount"><text>优惠券</text><text>-{{ money(quote.couponAmountCent) }}</text></view>
              <view v-if="quote.fullReductionDiscountCent" class="amount-row discount"><text>满减活动</text><text>-{{ money(quote.fullReductionDiscountCent) }}</text></view>
              <view v-if="quote.memberDiscountCent" class="amount-row discount"><text>{{ quote.memberLevelName || '会员' }}折扣</text><text>-{{ money(quote.memberDiscountCent) }}</text></view>
              <view class="amount-row"><text>运费</text><text>{{ quote.shippingFeeCent ? money(quote.shippingFeeCent) : '免运费' }}</text></view>
              <view class="payable-row"><text>应付合计</text><text>{{ money(quote.payAmountCent) }}</text></view>
              <view v-if="quote.discountAmountCent || quote.priceDiscountCent" class="saved-row">本单共省 {{ money((quote.discountAmountCent || 0) + (quote.priceDiscountCent || 0)) }}</view>
            </view>
          </template>
        </view>

        <view class="glass card">
          <view class="section-label">优惠券</view>
          <picker v-if="unusedCoupons.length" :range="couponOptions" range-key="label" @change="selectCoupon">
            <view class="picker-row">{{ selectedCouponLabel }} <text class="arrow">▾</text></view>
          </picker>
          <view v-else class="muted-line">暂无可用优惠券</view>
        </view>

        <view class="glass card">
          <view class="section-label">订单备注</view>
          <input v-model="remark" class="remark" placeholder="选填，例如「放门口即可」「挑熟一点的」" maxlength="200" />
        </view>
      </template>
    </template>
  </view>

  <view v-if="!resultState" class="bottom-bar">
    <view class="bar-amount"><text class="bar-label">应付</text><text class="bar-price">{{ quote ? money(quote.payAmountCent) : '—' }}</text></view>
    <button class="submit-bar-btn" :disabled="submitting || !canSubmit" @click="submit">{{ submitting ? '正在提交…' : '提交订单并支付' }}</button>
  </view>
</template>


<style>
.checkout-page { padding-bottom: 170rpx; }
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.card { margin-top: 20rpx; padding: 26rpx; }
.section-label { margin-bottom: 18rpx; font-weight: 700; font-size: 27rpx; }
.summary-head { display: flex; align-items: center; justify-content: space-between; }
.summary-head .section-label { margin-bottom: 18rpx; }
.summary-count { margin-bottom: 18rpx; color: #9b887e; font-size: 20rpx; }
.summary-state { padding: 26rpx 0 8rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.summary-state.error { display: grid; justify-items: center; gap: 16rpx; color: #9f3f32; }
.quote-retry { min-height: 58rpx; padding: 0 24rpx; border-radius: 999rpx; background: rgba(196,91,60,.12); color: #a7462e; font-size: 20rpx; }
.goods-row { display: flex; align-items: center; gap: 16rpx; padding: 18rpx 0; border-top: 1px solid rgba(91,65,52,.08); }
.goods-image { width: 92rpx; height: 92rpx; flex: 0 0 auto; border-radius: 18rpx; background: rgba(196,91,60,.08); }
.goods-placeholder { display: grid; place-items: center; color: #b36a52; font-family: Georgia, "Songti SC", serif; font-size: 34rpx; }
.goods-copy { min-width: 0; flex: 1; }
.goods-name { color: #2b1f1a; font-size: 24rpx; font-weight: 650; }
.goods-spec { margin-top: 8rpx; color: #9b887e; font-size: 19rpx; line-height: 1.45; }
.goods-amount { flex: 0 0 auto; display: grid; justify-items: end; gap: 6rpx; color: #2b1f1a; font-size: 23rpx; font-weight: 650; }
.original-price { color: #aa988d; font-size: 18rpx; font-weight: 400; text-decoration: line-through; }
.amount-lines { margin-top: 10rpx; padding-top: 18rpx; border-top: 1px solid rgba(91,65,52,.1); display: grid; gap: 14rpx; }
.amount-row { display: flex; justify-content: space-between; color: #6f5d54; font-size: 22rpx; }
.amount-row.discount { color: #a7462e; }
.payable-row { margin-top: 4rpx; padding-top: 18rpx; border-top: 1px dashed rgba(91,65,52,.18); display: flex; align-items: baseline; justify-content: space-between; color: #2b1f1a; font-weight: 700; }
.payable-row text:first-child { font-size: 25rpx; }
.payable-row text:last-child { color: #b34e33; font-family: Georgia, "Songti SC", serif; font-size: 40rpx; }
.saved-row { text-align: right; color: #9b887e; font-size: 19rpx; }
.switch-row { display: grid; grid-template-columns: 1fr 1fr; gap: 12rpx; }
.switch-row button { min-height: 74rpx; border-radius: 999rpx; background: rgba(255,255,255,.48); color: #7d685e; font-size: 23rpx; }
.switch-row button.active { background: #c45b3c; color: #fff; }
.switch-row button.disabled { opacity: .5; }
.picker-box { margin-top: 18rpx; padding: 22rpx; border-radius: 20rpx; background: rgba(255,255,255,.48); }
.picker-title { font-size: 26rpx; font-weight: 700; color: #2b1f1a; }
.picker-sub { margin-top: 8rpx; font-size: 21rpx; color: #7d685e; line-height: 1.5; }
.picker-row { margin-top: 8rpx; padding: 22rpx; border-radius: 20rpx; background: rgba(255,255,255,.48); font-size: 23rpx; display: flex; justify-content: space-between; align-items: center; }
.arrow { color: #9b887e; }
.muted-line { color: #9b887e; font-size: 22rpx; padding: 12rpx 0; }
.empty-box { margin-top: 16rpx; padding: 22rpx; border-radius: 20rpx; background: rgba(255,255,255,.4); color: #7d685e; font-size: 22rpx; }
.mini-btn { margin-top: 14rpx; min-height: 60rpx; padding: 0 22rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 21rpx; }
.soft-error { margin-top: 20rpx; padding: 20rpx 24rpx; border-radius: 20rpx; color: #9f3f32; font-size: 22rpx; line-height: 1.6; }
.link { margin-top: 14rpx; color: #a7462e; font-size: 22rpx; }
.remark { min-height: 76rpx; padding: 0 18rpx; border-radius: 20rpx; background: rgba(255,255,255,.45); font-size: 24rpx; }
.bottom-bar { position: fixed; left: 0; right: 0; bottom: 0; z-index: 50; padding: 18rpx 26rpx calc(18rpx + env(safe-area-inset-bottom)); background: rgba(255,250,244,.97); border-top: 1rpx solid rgba(91,65,52,.1); display: flex; align-items: center; justify-content: space-between; gap: 20rpx; }
.bar-amount { display: flex; align-items: baseline; gap: 10rpx; }
.bar-label { font-size: 22rpx; color: #7d685e; }
.bar-price { font-size: 40rpx; font-weight: 700; color: #b34e33; }
.submit-bar-btn { min-width: 310rpx; min-height: 88rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 27rpx; font-weight: 600; }
.submit-bar-btn[disabled] { opacity: .5; }
.result-card { margin-top: 40rpx; padding: 44rpx 32rpx; display: grid; justify-items: center; text-align: center; }
.result-icon { width: 110rpx; height: 110rpx; border-radius: 50%; display: grid; place-items: center; background: rgba(196,145,60,.2); color: #8a641f; font-size: 52rpx; font-weight: 700; }
.result-icon.ok { background: rgba(78,159,100,.18); color: #397a4c; }
.result-title { margin-top: 22rpx; font-size: 38rpx; font-weight: 700; color: #2b1f1a; }
.result-sub { margin-top: 8rpx; font-size: 20rpx; color: #9b887e; }
.pickup-box { margin-top: 28rpx; width: 100%; padding: 28rpx 20rpx; border-radius: 24rpx; background: rgba(255,255,255,.55); display: grid; justify-items: center; gap: 10rpx; }
.qr-img { width: 360rpx; height: 360rpx; background: #fff; border-radius: 16rpx; }
.pickup-code { font-size: 42rpx; font-weight: 700; letter-spacing: 4rpx; color: #2b1f1a; }
.pickup-tip { font-size: 22rpx; color: #397a4c; }
.pickup-point { margin-top: 8rpx; font-size: 28rpx; font-weight: 700; }
.pickup-addr { font-size: 23rpx; color: #6f5d54; line-height: 1.5; }
.trust-line { margin-top: 22rpx; font-size: 20rpx; color: #7d685e; line-height: 1.6; }
.unpaid-tip { margin-top: 24rpx; font-size: 23rpx; color: #7d685e; line-height: 1.6; }
.pay-again { margin-top: 26rpx; min-height: 86rpx; padding: 0 60rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 26rpx; }
.result-btns { margin-top: 34rpx; width: 100%; display: grid; grid-template-columns: 1fr 1fr; gap: 16rpx; }
.result-btn { min-height: 80rpx; border-radius: 999rpx; background: rgba(255,255,255,.6); color: #2b1f1a; font-size: 24rpx; }
.result-btn.primary { background: #c45b3c; color: #fff; }
</style>
