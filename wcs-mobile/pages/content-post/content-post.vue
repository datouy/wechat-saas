<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'

const post = ref(null)
const products = ref([])
const loading = ref(true)
const error = ref('')
let postId = null

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function openProduct(product) {
  uni.navigateTo({ url: '/pages/product-detail/product-detail?id=' + product.id })
}

async function load() {
  if (!postId) return
  loading.value = true
  error.value = ''
  try {
    post.value = await api.contentPost(postId)
    let ids = []
    try { ids = JSON.parse(post.value.productIdsJson || '[]') } catch { ids = [] }
    products.value = (await Promise.all(ids.slice(0, 8).map(id => api.product(id).catch(() => null)))).filter(Boolean)
  } catch (err) {
    error.value = err.message || '内容加载失败'
  } finally {
    loading.value = false
  }
}

onLoad(options => {
  postId = options?.id || null
  if (!postId) {
    loading.value = false
    error.value = '内容编号不完整'
    return
  }
  load()
})
</script>

<template>
  <view class="page-pad">
    <view v-if="loading" class="state glass">正在打开内容…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button v-if="postId" class="retry" @click="load">重新加载</button></view>
    <template v-else-if="post">
      <image v-if="post.coverUrl" :src="post.coverUrl" mode="widthFix" class="cover" />
      <view class="eyebrow">邻里生活</view>
      <view class="page-title">{{ post.title }}</view>
      <view class="summary">{{ post.summary }}</view>
      <view v-if="post.contentHtml" class="rich glass"><rich-text :nodes="post.contentHtml" /></view>
      <view v-if="products.length" class="section-head"><view class="section-title">文中好物</view></view>
      <view class="product-list"><view v-for="product in products" :key="product.id" class="product glass" @click="openProduct(product)"><view><view class="product-name">{{ product.name }}</view><view class="muted">{{ product.description || '社区精选' }}</view></view><text>{{ money(product.priceCent) }}</text></view></view>
    </template>
  </view>
</template>

<style>
.cover { width: 100%; max-height: 520rpx; margin-bottom: 28rpx; border-radius: 28rpx; }
.page-title { margin-top: 8rpx; font-family: Georgia, "Songti SC", serif; font-size: 50rpx; line-height: 1.2; }
.summary { margin-top: 14rpx; color: #7d685e; font-size: 23rpx; line-height: 1.7; }
.rich { margin-top: 22rpx; padding: 26rpx; font-size: 24rpx; line-height: 1.8; }
.section-head { margin-top: 30rpx; }
.section-title { font-family: Georgia, "Songti SC", serif; font-size: 36rpx; }
.product-list { margin-top: 16rpx; display: grid; gap: 12rpx; }
.product { padding: 22rpx; display: flex; align-items: center; justify-content: space-between; gap: 18rpx; }
.product-name { font-weight: 700; }
.muted { margin-top: 5rpx; color: #7d685e; font-size: 19rpx; }
.state { margin-top: 22rpx; padding: 42rpx; text-align: center; color: #7d685e; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 20rpx; min-height: 64rpx; padding: 0 24rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 21rpx; }
</style>
