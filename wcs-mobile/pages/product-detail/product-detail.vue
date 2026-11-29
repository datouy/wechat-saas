<script setup>
import { onLoad, onShareAppMessage } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'

const product = ref(null)
const quantity = ref(1)
const loading = ref(true)
const error = ref('')
const selectedSkuId = ref(null)
const favorited = ref(false)
const reviews = ref([])
const activeSku = computed(() => (product.value?.skus || []).find(sku => sku.id === selectedSkuId.value) || (product.value?.skus || [])[0] || null)
const displayPrice = computed(() => activeSku.value?.priceCent || product.value?.priceCent || 0)
const displayOriginal = computed(() => activeSku.value?.originalPriceCent || product.value?.originalPriceCent || 0)
const displayStock = computed(() => activeSku.value?.stock ?? product.value?.stock ?? 0)

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function addCart() {
  try {
    await api.addToCart(product.value.id, activeSku.value?.id || null, quantity.value)
    uni.showToast({ title: '已加入购物车', icon: 'success' })
  } catch (err) {
    uni.showToast({ title: err.message || '加入失败', icon: 'none' })
  }
}

async function toggleFavorite() {
  try {
    if (favorited.value) await api.removeFavorite(product.value.id)
    else await api.addFavorite(product.value.id)
    favorited.value = !favorited.value
    uni.showToast({ title: favorited.value ? '已收藏' : '已取消收藏', icon: 'success' })
  } catch (err) {
    uni.showToast({ title: err.message || '操作失败', icon: 'none' })
  }
}

function openPoster() {
  uni.navigateTo({ url: `/pages/share-poster/share-poster?id=${product.value.id}` })
}

function buyNow() {
  uni.navigateTo({ url: `/pages/checkout/checkout?productId=${product.value.id}&skuId=${activeSku.value?.id || ''}&quantity=${quantity.value}` })
}

onLoad(async options => {
  try {
    const [product, favorites, reviewRows] = await Promise.all([
      api.product(options.id), api.favorites(), api.reviews(options.id)
    ])
    product.value = product
    favorited.value = (favorites || []).some(item => item.id === product.id)
    reviews.value = reviewRows || []
    selectedSkuId.value = product.value.skus?.find(sku => sku.enabled)?.id || product.value.skus?.[0]?.id || null
  } catch (err) {
    error.value = err.message || '加载失败'
  } finally {
    loading.value = false
  }
})

onShareAppMessage(() => ({
  title: product.value ? `推荐「${product.value.name}」` : '邻里团社区好物',
  path: product.value ? `/pages/product-detail/product-detail?id=${product.value.id}` : '/pages/index/index'
}))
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
        <text class="price">{{ money(displayPrice) }}</text>
        <text class="original">{{ money(displayOriginal) }}</text>
        <text class="pill">库存 {{ displayStock }}</text>
      </view>
      <view v-if="product.skus?.length" class="sku-panel glass">
        <view class="sku-title">选择规格</view>
        <view class="sku-options">
          <button v-for="sku in product.skus.filter(item => item.enabled)" :key="sku.id" :class="{ active: selectedSkuId === sku.id }" @click="selectedSkuId = sku.id">{{ sku.specName || sku.skuCode }}</button>
        </view>
      </view>
      <view v-if="product.galleryImages?.length" class="gallery glass">
        <image v-for="image in product.galleryImages" :key="image" :src="image" mode="widthFix" />
      </view>
      <view v-if="product.detailHtml" class="detail-rich glass">
        <rich-text :nodes="product.detailHtml" />
      </view>
      <view class="quantity glass">
        <text>购买数量</text>
        <view class="stepper">
          <button @click="quantity = Math.max(1, quantity - 1)">−</button>
          <text>{{ quantity }}</text>
          <button @click="quantity = Math.min(displayStock, quantity + 1)">+</button>
        </view>
      </view>
      <view class="actions">
        <button class="quiet" @click="toggleFavorite">{{ favorited ? '已收藏' : '收藏' }}</button>
        <button class="quiet" @click="openPoster">分享海报</button>
        <button class="quiet" @click="addCart">加入购物车</button>
        <button class="primary" :disabled="displayStock <= 0" @click="buyNow">立即结算</button>
      </view>
      <view class="reviews glass">
        <view class="section-row"><text class="reviews-title">商品评价</text><text class="muted">{{ reviews.length }} 条</text></view>
        <view v-if="reviews.length === 0" class="review-empty">暂时还没有评价，完成订单后来说说体验吧。</view>
        <view v-for="review in reviews" :key="review.id" class="review-row">
          <view class="review-head"><text>{{ '★'.repeat(review.rating) }}</text><text class="muted">{{ String(review.createdAt || '').slice(0, 10) }}</text></view>
          <view>{{ review.content }}</view>
          <view v-if="review.merchantReply" class="merchant-reply">商家回复：{{ review.merchantReply }}</view>
        </view>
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
.sku-panel, .gallery, .detail-rich { margin-top: 24rpx; padding: 24rpx; }
.sku-title { margin-bottom: 16rpx; font-size: 23rpx; font-weight: 700; }
.sku-options { display: flex; flex-wrap: wrap; gap: 12rpx; }
.sku-options button { min-height: 64rpx; padding: 0 22rpx; border-radius: 999rpx; background: rgba(255,255,255,.45); color: #7d685e; font-size: 21rpx; }
.sku-options button.active { background: #c45b3c; color: #fff; }
.gallery { display: grid; gap: 14rpx; }
.gallery image { width: 100%; border-radius: 20rpx; }
.detail-rich { color: #2b1f1a; font-size: 23rpx; line-height: 1.8; }
.quantity { margin-top: 30rpx; padding: 24rpx; display: flex; justify-content: space-between; align-items: center; }
.stepper { display: flex; align-items: center; gap: 20rpx; }
.stepper button { width: 60rpx; height: 60rpx; padding: 0; border-radius: 50%; background: rgba(196,91,60,.12); color: #a7462e; }
.actions { margin-top: 30rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 14rpx; }
.actions button { min-height: 86rpx; border-radius: 999rpx; font-size: 25rpx; }
.quiet { background: rgba(255,255,255,.52); border: 1rpx solid rgba(255,255,255,.8); }
.primary { background: #c45b3c; color: #fff; }
.state { padding: 50rpx; text-align: center; }
.reviews { margin-top: 28rpx; padding: 24rpx; }
.section-row, .review-head { display: flex; align-items: center; justify-content: space-between; gap: 14rpx; }
.reviews-title { font-family: Georgia, "Songti SC", serif; font-size: 32rpx; }
.review-empty { margin-top: 18rpx; color: #7d685e; font-size: 21rpx; line-height: 1.7; }
.review-row { padding: 20rpx 0; display: grid; gap: 9rpx; border-top: 1rpx solid rgba(255,255,255,.45); font-size: 22rpx; line-height: 1.6; }
.merchant-reply { padding: 12rpx 16rpx; border-radius: 14rpx; background: rgba(196,91,60,.08); color: #7d685e; font-size: 20rpx; }
</style>
