<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'

const product = ref(null)
const quantity = ref(1)
const loading = ref(true)
const error = ref('')

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function addCart() {
  try {
    await api.addToCart(product.value.id, quantity.value)
    uni.showToast({ title: '已加入购物车', icon: 'success' })
  } catch (err) {
    uni.showToast({ title: err.message || '加入失败', icon: 'none' })
  }
}

function buyNow() {
  uni.navigateTo({ url: `/pages/checkout/checkout?productId=${product.value.id}&quantity=${quantity.value}` })
}

onLoad(async options => {
  try {
    product.value = await api.product(options.id)
  } catch (err) {
    error.value = err.message || '加载失败'
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <view class="page-pad detail-page">
    <view v-if="loading" class="state glass">正在加载…</view>
    <view v-else-if="error" class="state glass">{{ error }}</view>
    <template v-else>
      <view class="product-visual glass">
        <image v-if="product.imageUrl" :src="product.imageUrl" mode="aspectFill" class="product-image" />
        <text v-else class="product-mark">{{ product.name.slice(0, 1) }}</text>
      </view>
      <view class="eyebrow">COMMUNITY SELECT</view>
      <view class="title">{{ product.name }}</view>
      <view class="copy">{{ product.description || '社区精选商品' }}</view>
      <view class="price-row">
        <text class="price">{{ money(product.priceCent) }}</text>
        <text class="original">{{ money(product.originalPriceCent) }}</text>
        <text class="pill">库存 {{ product.stock }}</text>
      </view>
      <view class="quantity glass">
        <text>购买数量</text>
        <view class="stepper">
          <button @click="quantity = Math.max(1, quantity - 1)">−</button>
          <text>{{ quantity }}</text>
          <button @click="quantity = Math.min(product.stock, quantity + 1)">+</button>
        </view>
      </view>
      <view class="actions">
        <button class="quiet" @click="addCart">加入购物车</button>
        <button class="primary" :disabled="product.stock <= 0" @click="buyNow">立即结算</button>
      </view>
    </template>
  </view>
</template>

<style>
.detail-page { padding-top: 48rpx; }
.product-visual { height: 420rpx; display: grid; place-items: center; overflow: hidden; margin-bottom: 36rpx; }
.product-image { width: 100%; height: 100%; }
.product-mark { font-family: Georgia, serif; font-size: 150rpx; color: rgba(196,91,60,.6); }
.title { margin-top: 8rpx; font-family: Georgia, "Songti SC", serif; font-size: 54rpx; }
.copy { margin-top: 12rpx; color: #7d685e; line-height: 1.7; }
.price-row { margin-top: 24rpx; display: flex; align-items: baseline; gap: 16rpx; }
.price { font-size: 48rpx; font-weight: 700; }
.original { color: #9b887e; text-decoration: line-through; }
.quantity { margin-top: 30rpx; padding: 24rpx; display: flex; justify-content: space-between; align-items: center; }
.stepper { display: flex; align-items: center; gap: 20rpx; }
.stepper button { width: 60rpx; height: 60rpx; padding: 0; border-radius: 50%; background: rgba(196,91,60,.12); color: #a7462e; }
.actions { margin-top: 30rpx; display: grid; grid-template-columns: 1fr 1.4fr; gap: 16rpx; }
.actions button { min-height: 86rpx; border-radius: 999rpx; font-size: 25rpx; }
.quiet { background: rgba(255,255,255,.52); border: 1rpx solid rgba(255,255,255,.8); }
.primary { background: #c45b3c; color: #fff; }
.state { padding: 50rpx; text-align: center; }
</style>
