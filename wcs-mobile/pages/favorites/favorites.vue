<script setup>
import { onShow } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'

const products = ref([])
const loading = ref(true)
const error = ref('')

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    products.value = await api.favorites()
  } catch (err) {
    error.value = err.message || '收藏加载失败'
  } finally {
    loading.value = false
  }
}

function open(product) {
  uni.navigateTo({ url: '/pages/product-detail/product-detail?id=' + product.id })
}

async function remove(product) {
  try {
    await api.removeFavorite(product.id)
    products.value = products.value.filter(item => item.id !== product.id)
    uni.showToast({ title: '已取消收藏', icon: 'success' })
  } catch (err) {
    uni.showToast({ title: err.message || '操作失败', icon: 'none' })
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">收藏好物</view>
    <view class="page-title">我的收藏</view>
    <view v-if="loading" class="state glass">正在读取收藏…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button class="retry" @click="load">重新加载</button></view>
    <view v-else-if="products.length === 0" class="state glass">还没有收藏，去社区好物逛逛吧。</view>
    <view v-else class="grid">
      <view v-for="product in products" :key="product.id" class="card glass" @click="open(product)">
        <image v-if="product.imageUrl" :src="product.imageUrl" mode="aspectFill" />
        <view v-else class="cover">{{ product.name.slice(0, 1) }}</view>
        <view class="name">{{ product.name }}</view>
        <view class="foot"><text>{{ money(product.priceCent) }}</text><text class="remove" @click.stop="remove(product)">移除</text></view>
      </view>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.grid { margin-top: 24rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 16rpx; }
.card { padding: 16rpx; }
.card image, .cover { width: 100%; height: 220rpx; border-radius: 20rpx; object-fit: cover; }
.cover { display: grid; place-items: center; background: rgba(196,91,60,.12); color: #a7462e; font-family: Georgia, serif; font-size: 60rpx; }
.name { margin-top: 14rpx; font-size: 24rpx; font-weight: 700; }
.foot { margin-top: 10rpx; display: flex; align-items: center; justify-content: space-between; font-size: 22rpx; }
.remove { color: #9f3f32; font-size: 19rpx; }
.state { margin-top: 24rpx; padding: 46rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 18rpx; min-height: 62rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
</style>
