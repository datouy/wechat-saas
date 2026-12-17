<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'
import { label } from '../../utils/labels'

const page = ref(null)
const loading = ref(true)
const error = ref('')
let pageSlug = ''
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

async function load() {
  if (!pageSlug) return
  loading.value = true
  error.value = ''
  try {
    page.value = await api.storePage(pageSlug)
  } catch (err) {
    error.value = err.message || '专题页加载失败'
  } finally {
    loading.value = false
  }
}

onLoad(options => {
  pageSlug = options?.slug || ''
  if (!pageSlug) {
    loading.value = false
    error.value = '专题页地址不完整'
    return
  }
  load()
})
</script>

<template>
  <view class="page-pad">
    <view v-if="loading" class="state glass">正在加载专题页…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button v-if="pageSlug" class="retry" @click="load">重新加载</button></view>
    <template v-else-if="page">
      <view class="topic-hero glass"><view class="eyebrow">邻里专题</view><view class="page-title">{{ page.title }}</view><view class="muted">精选内容与社区好物</view></view>
      <view class="blocks">
        <view v-for="(block, index) in blocks" :key="block.id || index" class="block glass" @click="openBlock(block)">
          <image v-if="block.imageUrl" :src="block.imageUrl" mode="widthFix" />
          <view class="block-body"><view class="eyebrow">{{ label('contentBlockType', block.type, '内容区块') }}</view><view class="block-title">{{ block.title || block.name || '社区精选' }}</view><view v-if="block.text || block.content" class="muted">{{ block.text || block.content }}</view><view v-if="block.productId || block.linkUrl" class="link">查看详情 →</view></view>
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
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 20rpx; min-height: 64rpx; padding: 0 24rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 21rpx; }
</style>
