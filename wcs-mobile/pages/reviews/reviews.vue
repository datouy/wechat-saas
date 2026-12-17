<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { computed, reactive, ref } from 'vue'
import { api } from '../../api/client'

const orders = ref([])
const items = ref([])
const selectedOrderId = ref('')
const loading = ref(true)
const error = ref('')
const form = reactive({ orderItemId: '', rating: 5, content: '' })
const selectedOrderNo = computed(() => orders.value.find(order => String(order.id) === String(selectedOrderId.value))?.orderNo || '请选择订单')

function starText(value) {
  return '★★★★★'.slice(0, value) + '☆☆☆☆☆'.slice(0, 5 - value)
}

async function loadOrders(preferredId) {
  loading.value = true
  error.value = ''
  try {
    const rows = await api.orders()
    orders.value = (rows || []).filter(order => order.status === 'COMPLETED')
    const preferred = orders.value.find(order => String(order.id) === String(preferredId))
    if (preferred) await chooseOrder(String(preferred.id))
    else if (orders.value[0]) await chooseOrder(String(orders.value[0].id))
    else { selectedOrderId.value = ''; items.value = []; form.orderItemId = '' }
  } catch (err) {
    error.value = err.message || '订单加载失败'
  } finally {
    loading.value = false
  }
}

async function chooseOrder(orderId) {
  const detail = await api.order(orderId)
  selectedOrderId.value = orderId
  items.value = detail.items || []
  form.orderItemId = items.value[0] ? String(items.value[0].id || '') : ''
}

async function selectOrder(event) {
  const order = orders.value[Number(event.detail.value)]
  if (!order) return
  try {
    await chooseOrder(String(order.id))
  } catch (err) {
    uni.showToast({ title: err.message || '订单明细加载失败', icon: 'none' })
  }
}

async function selectItem(event) {
  form.orderItemId = String(items.value[Number(event.detail.value)].id || '')
}

async function submit() {
  const item = items.value.find(row => String(row.id) === form.orderItemId)
  if (!item) {
    uni.showToast({ title: '请选择要评价的商品', icon: 'none' }); return
  }
  if (!form.content.trim()) {
    uni.showToast({ title: '请填写评价内容', icon: 'none' }); return
  }
  try {
    await api.createReview({ orderItemId: item.id, rating: form.rating, content: form.content, images: [] })
    uni.showToast({ title: '评价已提交，审核后展示', icon: 'success' })
    form.content = ''
  } catch (err) {
    uni.showToast({ title: err.message || '评价失败', icon: 'none' })
  }
}

onLoad(options => loadOrders(options?.orderId))
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">真实评价</view>
    <view class="page-title">商品评价</view>
    <view class="glass form">
      <view v-if="loading" class="muted">加载已完成订单…</view>
      <view v-else-if="error" class="error-line">{{ error }}</view>
      <view v-else-if="!orders.length" class="empty">还没有已完成订单，收货后即可评价。</view>
      <template v-else>
        <picker :range="orders.map(order => order.orderNo)" @change="selectOrder"><view class="field">订单：{{ selectedOrderNo }}</view></picker>
        <picker :range="items.map(item => item.productName + ' · ' + (item.skuName || '默认规格'))" @change="selectItem"><view class="field">商品：{{ items.find(item => String(item.id) === form.orderItemId)?.productName || '请选择' }}</view></picker>
        <view class="rating-row"><text>评分</text><view class="stars"><text v-for="star in 5" :key="star" @click="form.rating = star">{{ star <= form.rating ? '★' : '☆' }}</text></view></view>
        <textarea v-model="form.content" class="textarea" maxlength="1000" placeholder="商品品质、配送和自提体验如何？" />
        <button class="primary-button" @click="submit">提交评价</button>
      </template>
    </view>
    <view class="note glass">评价提交后进入商家审核，通过后会展示在商品详情页；每家订单商品只能评价一次。</view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.form { margin-top: 24rpx; padding: 26rpx; display: grid; gap: 16rpx; }
.field, .textarea { min-height: 78rpx; padding: 20rpx; border-radius: 20rpx; background: rgba(255,255,255,.46); font-size: 23rpx; }
.textarea { height: 220rpx; width: auto; }
.rating-row { display: flex; align-items: center; justify-content: space-between; }
.stars { display: flex; gap: 8rpx; color: #c45b3c; font-size: 42rpx; }
.primary-button { min-height: 82rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 24rpx; }
.note { margin-top: 22rpx; padding: 22rpx; color: #7d685e; font-size: 21rpx; line-height: 1.7; }
.empty, .muted { padding: 28rpx; color: #7d685e; text-align: center; font-size: 22rpx; }
.error-line { padding: 24rpx; border-radius: 20rpx; background: rgba(163,59,47,.12); color: #9f3f32; text-align: center; font-size: 22rpx; }
</style>
