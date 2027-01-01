<script setup>
import { onLoad, onShareAppMessage } from '@dcloudio/uni-app'
import { computed, ref, watch } from 'vue'
import { api } from '../../api/client'
import { formatDate } from '../../utils/datetime'

const product = ref(null)
const quantity = ref(1)
const loading = ref(true)
const error = ref('')
const selectedSkuId = ref(null)
const favorited = ref(false)
const favoriting = ref(false)
const reviews = ref([])
const adding = ref(false)
const activeSku = computed(() => (product.value?.skus || []).find(sku => sku.id === selectedSkuId.value) || (product.value?.skus || [])[0] || null)
const displayPrice = computed(() => activeSku.value?.priceCent ?? product.value?.priceCent ?? 0)
const displayOriginal = computed(() => activeSku.value?.originalPriceCent ?? product.value?.originalPriceCent ?? 0)
const displayStock = computed(() => Math.max(0, Number(activeSku.value?.stock ?? product.value?.stock ?? 0)))
const canShowOriginal = computed(() => Number(displayOriginal.value) > Number(displayPrice.value))
const purchaseAvailable = computed(() => !!product.value && displayStock.value > 0 && (!activeSku.value || activeSku.value.enabled !== false))
let productId = null

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function starText(rating) {
  return '★'.repeat(Math.max(0, Math.min(5, Number(rating || 0))))
}

async function addCart() {
  if (!purchaseAvailable.value) {
    uni.showToast({ title: '商品暂时缺货', icon: 'none' }); return
  }
  if (adding.value) return
  adding.value = true
  try {
    await api.addToCart(product.value.id, activeSku.value?.id || null, quantity.value)
    uni.showToast({ title: '已加入购物车', icon: 'success' })
  } catch (err) {
    uni.showToast({ title: err.message || '加入失败', icon: 'none' })
  } finally {
    adding.value = false
  }
}

async function toggleFavorite() {
  if (favoriting.value) return
  favoriting.value = true
  try {
    if (favorited.value) await api.removeFavorite(product.value.id)
    else await api.addFavorite(product.value.id)
    favorited.value = !favorited.value
    uni.showToast({ title: favorited.value ? '已收藏' : '已取消收藏', icon: 'success' })
  } catch (err) {
    uni.showToast({ title: err.message || '操作失败', icon: 'none' })
  } finally {
    favoriting.value = false
  }
}

function openPoster() {
  uni.navigateTo({ url: `/pages/share-poster/share-poster?id=${product.value.id}` })
}

function buyNow() {
  if (!purchaseAvailable.value) {
    uni.showToast({ title: '商品暂时缺货', icon: 'none' }); return
  }
  uni.navigateTo({ url: `/pages/checkout/checkout?productId=${product.value.id}&skuId=${activeSku.value?.id || ''}&quantity=${quantity.value}` })
}

function changeQuantity(delta) {
  if (!purchaseAvailable.value) return
  quantity.value = Math.min(displayStock.value, Math.max(1, quantity.value + delta))
}

watch(selectedSkuId, () => { quantity.value = 1 })
watch(displayStock, stock => {
  if (stock > 0) quantity.value = Math.min(Math.max(1, quantity.value), stock)
})

async function load() {
  if (!productId) return
  loading.value = true
  error.value = ''
  try {
    const item = await api.product(productId)
    product.value = item
    const [favorites, reviewRows] = await Promise.all([
      api.favorites().catch(() => []),
      api.reviews(item.id).catch(() => [])
    ])
    favorited.value = (favorites || []).some(row => row.id === item.id)
    reviews.value = reviewRows || []
    selectedSkuId.value = item.skus?.find(sku => sku.enabled)?.id || item.skus?.[0]?.id || null
  } catch (err) {
    error.value = err.message || '加载失败'
  } finally {
    loading.value = false
  }
}

onLoad(options => {
  productId = options?.id
  if (!productId) {
    loading.value = false
    error.value = '缺少商品编号'
    return
  }
  load()
})

onShareAppMessage(() => ({
  title: product.value ? `推荐「${product.value.name}」` : '邻里团社区好物',
  path: product.value ? `/pages/product-detail/product-detail?id=${product.value.id}` : '/pages/index/index'
}))
</script>

<template>
  <view class="page-pad detail-page">
    <view v-if="loading" class="state glass">正在加载…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button v-if="productId" class="retry" @click="load">重新加载</button></view>
    <template v-else>
      <view class="product-visual glass">
        <image v-if="product.imageUrl" :src="product.imageUrl" mode="aspectFill" class="product-image" />
        <text v-else class="product-mark">{{ product.name.slice(0, 1) }}</text>
      </view>
      <view class="eyebrow">邻里严选</view>
      <view class="title">{{ product.name }}</view>
      <view class="copy">{{ product.description || '社区精选商品' }}</view>
      <view class="price-row">
        <text class="price">{{ money(displayPrice) }}</text>
        <text v-if="canShowOriginal" class="original">{{ money(displayOriginal) }}</text>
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
          <button :disabled="!purchaseAvailable || quantity <= 1" @click="changeQuantity(-1)">−</button>
          <text>{{ quantity }}</text>
          <button :disabled="!purchaseAvailable || quantity >= displayStock" @click="changeQuantity(1)">+</button>
        </view>
      </view>
      <view class="actions">
        <button class="quiet" :disabled="favoriting" @click="toggleFavorite">{{ favoriting ? '处理中…' : (favorited ? '已收藏' : '收藏') }}</button>
        <button class="quiet" @click="openPoster">分享海报</button>
        <button class="quiet" :disabled="!purchaseAvailable || adding" @click="addCart">{{ adding ? '加入中…' : '加入购物车' }}</button>
        <button class="primary" :disabled="!purchaseAvailable" @click="buyNow">立即结算</button>
      </view>
      <view class="reviews glass">
        <view class="section-row"><text class="reviews-title">商品评价</text><text class="muted">{{ reviews.length }} 条</text></view>
        <view v-if="reviews.length === 0" class="review-empty">暂时还没有评价，完成订单后来说说体验吧。</view>
        <view v-for="review in reviews" :key="review.id" class="review-row">
          <view class="review-head"><text>{{ starText(review.rating) }}</text><text class="muted">{{ formatDate(review.createdAt) }}</text></view>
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
.stepper button[disabled], .actions button[disabled] { opacity: .45; }
.actions { margin-top: 30rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 14rpx; }
.actions button { min-height: 86rpx; border-radius: 999rpx; font-size: 25rpx; }
.quiet { background: rgba(255,255,255,.52); border: 1rpx solid rgba(255,255,255,.8); }
.primary { background: #c45b3c; color: #fff; }
.state { padding: 50rpx; text-align: center; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 20rpx; min-height: 64rpx; padding: 0 24rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 21rpx; }
.reviews { margin-top: 28rpx; padding: 24rpx; }
.section-row, .review-head { display: flex; align-items: center; justify-content: space-between; gap: 14rpx; }
.reviews-title { font-family: Georgia, "Songti SC", serif; font-size: 32rpx; }
.review-empty { margin-top: 18rpx; color: #7d685e; font-size: 21rpx; line-height: 1.7; }
.review-row { padding: 20rpx 0; display: grid; gap: 9rpx; border-top: 1rpx solid rgba(255,255,255,.45); font-size: 22rpx; line-height: 1.6; }
.merchant-reply { padding: 12rpx 16rpx; border-radius: 14rpx; background: rgba(196,91,60,.08); color: #7d685e; font-size: 20rpx; }
</style>
