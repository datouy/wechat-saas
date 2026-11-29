<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'

const items = ref([])
const loading = ref(true)
const error = ref('')
const total = computed(() => items.value.reduce((sum, item) => sum + Number(item.subtotalCent || 0), 0))

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    items.value = await api.cart()
  } catch (err) {
    error.value = err.message || '加载失败'
  } finally {
    loading.value = false
  }
}

async function change(item, delta) {
  const quantity = Math.max(1, item.quantity + delta)
  try {
    await api.updateCartItem(item.id, quantity)
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '更新失败', icon: 'none' })
  }
}

async function remove(item) {
  await api.removeCartItem(item.id)
  await load()
}

function checkout() {
  if (!items.value.length) return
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
    <view v-if="error" class="state glass">{{ error }}</view>
    <view v-else-if="loading" class="state glass">正在加载…</view>
    <view v-else-if="!items.length" class="state glass">购物车还是空的。</view>
    <view v-else class="list">
      <view v-for="item in items" :key="item.id" class="item glass">
        <view>
          <view class="name">{{ item.productName }}</view>
          <view class="muted">{{ item.skuName }} · {{ money(item.unitPriceCent) }} · 库存 {{ item.stock }}</view>
        </view>
        <view class="item-actions">
          <button @click="change(item, -1)">−</button><text>{{ item.quantity }}</text><button @click="change(item, 1)">+</button>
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
.remove { margin-left: 8rpx; color: #9f3f32; font-size: 20rpx; }
.checkout-bar { position: fixed; left: 28rpx; right: 28rpx; bottom: 28rpx; padding: 20rpx 24rpx; display: flex; justify-content: space-between; align-items: center; }
.total { margin-left: 12rpx; font-size: 34rpx; font-weight: 700; }
.checkout-bar button { min-height: 72rpx; padding: 0 34rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; }
.state { margin-top: 28rpx; padding: 44rpx; text-align: center; }
</style>
