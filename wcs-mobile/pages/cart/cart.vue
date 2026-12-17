<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'

const items = ref([])
const loading = ref(true)
const error = ref('')
const busyId = ref(null)
const total = computed(() => items.value.reduce((sum, item) => sum + Number(item.subtotalCent || 0), 0))

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function load(showLoading = true) {
  if (showLoading) loading.value = true
  error.value = ''
  try {
    items.value = await api.cart() || []
  } catch (err) {
    if (showLoading) error.value = err.message || '加载失败'
    else throw err
  } finally {
    if (showLoading) loading.value = false
  }
}

async function change(item, delta) {
  if (busyId.value) return
  const stock = Math.max(0, Number(item.stock || 0))
  const quantity = Math.max(1, Number(item.quantity || 0) + delta)
  if (quantity === item.quantity) return
  if (delta > 0 && quantity > stock) {
    uni.showToast({ title: '已达库存上限', icon: 'none' }); return
  }
  busyId.value = item.id
  try {
    await api.updateCartItem(item.id, quantity)
    await load(false)
  } catch (err) {
    uni.showToast({ title: err.message || '更新失败', icon: 'none' })
  } finally {
    busyId.value = null
  }
}

function confirmRemove(item) {
  return new Promise(resolve => {
    uni.showModal({
      title: '删除商品',
      content: `确定从购物车删除「${item.productName}」吗？`,
      confirmText: '删除',
      confirmColor: '#9f3f32',
      success(result) { resolve(result.confirm) },
      fail() { resolve(false) }
    })
  })
}

async function remove(item) {
  if (busyId.value || !(await confirmRemove(item))) return
  busyId.value = item.id
  try {
    await api.removeCartItem(item.id)
    uni.showToast({ title: '已删除', icon: 'success' })
    await load(false)
  } catch (err) {
    uni.showToast({ title: err.message || '删除失败', icon: 'none' })
  } finally {
    busyId.value = null
  }
}

function checkout() {
  if (!items.value.length) {
    uni.showToast({ title: '购物车还是空的', icon: 'none' }); return
  }
  const unavailable = items.value.find(item => Number(item.stock ?? 0) <= 0 || Number(item.quantity || 0) > Number(item.stock ?? 0))
  if (unavailable) {
    uni.showToast({ title: `「${unavailable.productName}」库存不足，请调整数量`, icon: 'none' }); return
  }
  const lines = items.value.map(item => ({ productId: item.productId, skuId: item.skuId, quantity: item.quantity }))
  uni.setStorageSync('checkout_lines', lines)
  uni.setStorageSync('checkout_from_cart', true)
  uni.navigateTo({ url: '/pages/checkout/checkout?fromCart=1' })
}

onShow(load)
</script>

<template>
  <view class="page-pad cart-page">
    <view class="page-title">购物车</view>
    <view v-if="error" class="state glass error">{{ error }}<view><button class="retry" @click="load()">重新加载</button></view></view>
    <view v-else-if="loading" class="state glass">正在加载…</view>
    <view v-else-if="!items.length" class="state glass">购物车还是空的。</view>
    <view v-else class="list">
      <view v-for="item in items" :key="item.id" class="item glass">
        <view>
          <view class="name">{{ item.productName }}</view>
          <view class="muted">{{ item.skuName }} · {{ money(item.unitPriceCent) }} · 库存 {{ item.stock }}</view>
        </view>
        <view class="item-actions">
          <button :disabled="busyId === item.id || item.quantity <= 1" @click="change(item, -1)">−</button><text>{{ item.quantity }}</text><button :disabled="busyId === item.id || item.quantity >= item.stock" @click="change(item, 1)">+</button>
          <text class="remove" @click="remove(item)">删除</text>
        </view>
      </view>
    </view>
    <view v-if="items.length" class="checkout-bar glass">
      <view><text class="muted">合计</text><text class="total">{{ money(total) }}</text></view>
      <button @click="checkout">去结算</button>
    </view>
  </view>
</template>

<style>
.cart-page { padding-bottom: 220rpx; }
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.list { margin-top: 26rpx; display: grid; gap: 16rpx; }
.item { padding: 26rpx; display: flex; justify-content: space-between; align-items: center; gap: 18rpx; }
.name { font-size: 28rpx; font-weight: 700; }
.muted { margin-top: 8rpx; color: #7d685e; font-size: 21rpx; }
.item-actions { display: flex; align-items: center; gap: 12rpx; }
.item-actions button { width: 52rpx; height: 52rpx; padding: 0; border-radius: 50%; background: rgba(196,91,60,.12); color: #a7462e; }
.item-actions button[disabled] { opacity: .4; }
.remove { margin-left: 8rpx; color: #9f3f32; font-size: 20rpx; }
.checkout-bar { position: fixed; left: 28rpx; right: 28rpx; bottom: 28rpx; padding: 20rpx 24rpx; display: flex; justify-content: space-between; align-items: center; }
.total { margin-left: 12rpx; font-size: 34rpx; font-weight: 700; }
.checkout-bar button { min-height: 72rpx; padding: 0 34rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; }
.state { margin-top: 28rpx; padding: 44rpx; text-align: center; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 20rpx; min-height: 64rpx; padding: 0 24rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 21rpx; }
</style>
