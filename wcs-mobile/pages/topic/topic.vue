<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'

const page = ref(null)
const loading = ref(true)
const blocks = computed(() => {
  try {
    const value = JSON.parse(page.value?.blocksJson || '[]')
    return Array.isArray(value) ? value : []
  } catch {
    return []
  }
})

function openBlock(block) {
  if (block.productId) uni.navigateTo({ url: '/pages/product-detail/product-detail?id=' + block.productId })
  else if (block.linkUrl && String(block.linkUrl).startsWith('/pages/')) uni.navigateTo({ url: block.linkUrl })
}

onLoad(async options => {
  try {
    page.value = await api.storePage(options.slug)
  } catch (err) {
    uni.showToast({ title: err.message || '专题页加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <view class="page-pad">
    <view v-if="loading" class="state glass">正在加载专题页…</view>
    <template v-else-if="page">
      <view class="topic-hero glass"><view class="eyebrow">NEIGHBORHOOD EDIT</view><view class="page-title">{{ page.title }}</view><view class="muted">{{ page.slug }}</view></view>
      <view class="blocks">
        <view v-for="(block, index) in blocks" :key="block.id || index" class="block glass" @click="openBlock(block)">
          <image v-if="block.imageUrl" :src="block.imageUrl" mode="widthFix" />
          <view class="block-body"><view class="eyebrow">{{ block.type || 'CONTENT' }}</view><view class="block-title">{{ block.title || block.name || '社区精选' }}</view><view v-if="block.text || block.content" class="muted">{{ block.text || block.content }}</view><view v-if="block.productId || block.linkUrl" class="link">查看详情 →</view></view>
        </view>
        <view v-if="!blocks.length" class="state glass">专题页正在布置中。</view>
      </view>
    </template>
  </view>
</template>

<style>
.topic-hero { padding: 32rpx; }
.page-title { margin-top: 8rpx; font-family: Georgia, "Songti SC", serif; font-size: 54rpx; }
.blocks { margin-top: 20rpx; display: grid; gap: 16rpx; }
.block { overflow: hidden; }
.block image { width: 100%; display: block; }
.block-body { padding: 24rpx; }
.block-title { margin-top: 8rpx; font-family: Georgia, "Songti SC", serif; font-size: 34rpx; }
.muted { margin-top: 8rpx; color: #7d685e; font-size: 21rpx; line-height: 1.6; }
.link { margin-top: 14rpx; color: #a7462e; font-size: 21rpx; }
.state { margin-top: 22rpx; padding: 42rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
</style>
