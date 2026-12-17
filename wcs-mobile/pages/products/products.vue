<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../../api/client'

const products = ref([])
const categories = ref([])
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')
const keyword = ref('')
const categoryId = ref(null)
const sort = ref('sales_desc')
const page = ref(1)
const totalPages = ref(1)
let loadSequence = 0

const flatCategories = computed(() => {
  const rows = []
  const walk = (items, prefix = '') => items.forEach(item => {
    rows.push({ ...item, label: prefix + item.name })
    walk(item.children || [], prefix + item.name + ' / ')
  })
  walk(categories.value)
  return rows
})

function money(cents) { return '¥' + (Number(cents || 0) / 100).toFixed(2) }
function openProduct(product) { uni.navigateTo({ url: '/pages/product-detail/product-detail?id=' + product.id }) }

async function load(reset = false, targetPage = reset ? 1 : page.value) {
  if (!uni.getStorageSync('wechat_saas_token')) { uni.navigateTo({ url: '/pages/login/login' }); return }
  const sequence = ++loadSequence
  if (reset) {
    page.value = 1
    totalPages.value = 1
    products.value = []
    loading.value = true
    loadingMore.value = false
  }
  error.value = ''
  try {
    const result = await api.products({ page: targetPage, size: 20, keyword: keyword.value.trim(), categoryId: categoryId.value, sort: sort.value })
    if (sequence !== loadSequence) return
    const rows = result.content || []
    products.value = reset ? rows : [...products.value, ...rows]
    page.value = targetPage
    totalPages.value = Math.max(1, Number(result.totalPages || 1))
  } catch (err) {
    if (sequence === loadSequence) error.value = err.message || '加载失败'
  } finally {
    if (sequence === loadSequence) { loading.value = false; loadingMore.value = false }
  }
}

function chooseCategory(id) { categoryId.value = id; load(true) }
function chooseSort(value) { sort.value = value; load(true) }
function loadMore() {
  if (page.value >= totalPages.value || loadingMore.value || loading.value) return
  loadingMore.value = true
  load(false, page.value + 1)
}

onMounted(async () => {
  try { categories.value = await api.productCategories() }
  catch { categories.value = [] }
  await load(true)
})
</script>

<template>
  <view class="page-pad catalog-page">
    <view class="eyebrow">社区商品</view>
    <view class="page-title">社区好物</view>
    <view class="page-note">按分类、关键词和销量快速找到今天需要的东西。</view>
    <view class="search-box glass"><input v-model="keyword" maxlength="60" placeholder="搜索商品、描述和规格" confirm-type="search" @confirm="load(true)" /><button @click="load(true)">搜索</button></view>
    <scroll-view scroll-x class="category-scroll"><view class="category-row"><button :class="{ active: !categoryId }" @click="chooseCategory(null)">全部</button><button v-for="item in flatCategories" :key="item.id" :class="{ active: categoryId === item.id }" @click="chooseCategory(item.id)">{{ item.label }}</button></view></scroll-view>
    <view class="sort-row"><button :class="{ active: sort === 'sales_desc' }" @click="chooseSort('sales_desc')">销量</button><button :class="{ active: sort === 'price_asc' }" @click="chooseSort('price_asc')">价格↑</button><button :class="{ active: sort === 'price_desc' }" @click="chooseSort('price_desc')">价格↓</button><button :class="{ active: sort === 'newest' }" @click="chooseSort('newest')">最新</button></view>
    <view v-if="error" class="error-line">{{ error }}<button class="retry-inline" @click="load(true)">重新加载</button></view>
    <view v-if="loading" class="loading glass">正在加载…</view>
    <view v-else-if="!products.length && !error" class="loading glass">没有找到匹配商品</view>
    <view v-else class="list">
      <view v-for="product in products" :key="product.id" class="item glass" @click="openProduct(product)">
        <image v-if="product.imageUrl" :src="product.imageUrl" mode="aspectFill" class="item-image" />
        <view v-else class="item-mark">{{ product.name.slice(0, 1) }}</view>
        <view class="item-main"><view class="item-title">{{ product.name }}</view><view class="item-desc">{{ product.description || '社区精选商品' }}</view><view class="item-meta"><text class="price">{{ money(product.priceCent) }}</text><text>库存 {{ product.stock }}</text><text>销量 {{ product.sales }}</text></view></view>
      </view>
    </view>
    <button v-if="page < totalPages" class="load-more glass" :disabled="loadingMore" @click="loadMore">{{ loadingMore ? '加载中…' : '加载更多' }}</button>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; margin-top: 4rpx; }
.page-note { margin-top: 8rpx; color: #7d685e; font-size: 22rpx; }
.search-box { margin-top: 22rpx; padding: 10rpx; display: flex; gap: 10rpx; }
.search-box input { flex: 1; min-height: 68rpx; padding: 0 20rpx; background: transparent; font-size: 23rpx; }
.search-box button { min-height: 68rpx; padding: 0 26rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 22rpx; }
.category-scroll { margin-top: 18rpx; width: 100%; white-space: nowrap; }
.category-row, .sort-row { display: flex; gap: 10rpx; }
.category-row button, .sort-row button { flex: 0 0 auto; min-height: 58rpx; padding: 0 20rpx; border-radius: 999rpx; background: rgba(255,255,255,.42); color: #7d685e; font-size: 20rpx; }
.category-row button.active, .sort-row button.active { background: #c45b3c; color: #fff; }
.sort-row { margin-top: 14rpx; }
.list { margin-top: 22rpx; display: grid; gap: 16rpx; }
.item { padding: 22rpx; display: grid; grid-template-columns: 92rpx 1fr; gap: 18rpx; }
.item-image, .item-mark { width: 92rpx; height: 92rpx; border-radius: 24rpx; }
.item-mark { display: grid; place-items: center; background: rgba(196,91,60,.16); color: #a7462e; font-family: Georgia, serif; font-size: 34rpx; }
.item-title { font-size: 27rpx; font-weight: 700; }
.item-desc { margin-top: 6rpx; color: #7d685e; font-size: 20rpx; }
.item-meta { margin-top: 14rpx; display: flex; flex-wrap: wrap; gap: 16rpx; color: #7d685e; font-size: 19rpx; }
.price { color: #2b1f1a; font-size: 29rpx; font-weight: 700; }
.loading, .error-line { margin-top: 22rpx; padding: 30rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.error-line { border-radius: 22rpx; background: rgba(163,59,47,.12); color: #9f3f32; }
.retry-inline { min-height: 56rpx; margin-left: 14rpx; padding: 0 20rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 20rpx; }
.load-more { margin-top: 22rpx; min-height: 72rpx; border-radius: 999rpx; color: #7d685e; font-size: 22rpx; }
</style>
