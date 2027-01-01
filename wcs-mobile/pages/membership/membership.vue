<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'
import { label } from '../../utils/labels'

const profile = ref(null)
const products = ref([])
const redemptions = ref([])
const messages = ref([])
const loading = ref(true)
const error = ref('')
const redeemingId = ref(null)
const activeTab = ref('mall')

const pendingLevel = computed(() => profile.value?.nextLevel || null)
const progress = computed(() => {
  const next = pendingLevel.value
  if (!next || !next.minSpentCent) return 0
  return Math.min(100, Math.floor((profile.value?.totalSpentCent || 0) / next.minSpentCent * 100))
})

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value) {
  return formatDateTime(value)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [memberProfile, mall, myRedemptions, messageRows] = await Promise.all([
      api.membership(), api.pointsProducts(), api.pointsRedemptions(), api.notifications()
    ])
    profile.value = memberProfile
    products.value = mall || []
    redemptions.value = myRedemptions || []
    messages.value = messageRows || []
  } catch (err) {
    error.value = err.message || '会员信息加载失败'
  } finally {
    loading.value = false
  }
}

async function redeem(product) {
  if (redeemingId.value) return
  const result = await new Promise(resolve => {
    uni.showModal({
      title: '确认兑换',
      content: `使用 ${product.pointsCost} 积分兑换「${product.name}」？`,
      success: modal => resolve(modal.confirm),
      fail: () => resolve(false)
    })
  })
  if (!result) return
  redeemingId.value = product.id
  try {
    await api.redeemPointsProduct(product.id)
    uni.showToast({ title: '兑换成功', icon: 'success' })
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '兑换失败', icon: 'none' })
  } finally {
    redeemingId.value = null
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">会员权益</view>
    <view class="page-title">会员中心</view>
    <view v-if="loading" class="state glass">正在加载会员权益…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button class="retry" @click="load">重新加载</button></view>
    <template v-else-if="profile">
      <view class="member-card glass">
        <view class="member-top"><view><text class="member-name">{{ profile.nickname }}</text><text class="level-name">{{ profile.level?.name || '普通会员' }}</text></view><view class="points"><text>{{ profile.points }}</text><text class="stat-label">可用积分</text></view></view>
        <view class="member-stats"><view><text>{{ money(profile.totalSpentCent) }}</text><text class="stat-label">累计消费</text></view><view><text>{{ profile.orderCount }}</text><text class="stat-label">完成订单</text></view><view><text>{{ profile.growth }}</text><text class="stat-label">成长值</text></view></view>
        <view v-if="pendingLevel" class="next-level"><view class="row"><text>距离「{{ pendingLevel.name }}」</text><text>{{ progress }}%</text></view><view class="progress"><view class="progress-fill" :style="{ width: progress + '%' }"></view></view><text class="level-hint">累计消费 {{ money(pendingLevel.minSpentCent) }} 且完成 {{ pendingLevel.minOrders }} 单即可升级</text></view>
        <view v-if="profile.benefits?.length" class="benefits"><text v-for="benefit in profile.benefits" :key="benefit">{{ benefit }}</text></view>
        <view v-if="profile.tags?.length" class="tags"><text v-for="tag in profile.tags" :key="tag">{{ tag }}</text></view>
      </view>

      <view class="tabs"><button :class="{ active: activeTab === 'mall' }" @click="activeTab = 'mall'">积分商城</button><button :class="{ active: activeTab === 'messages' }" @click="activeTab = 'messages'">会员消息</button><button :class="{ active: activeTab === 'records' }" @click="activeTab = 'records'">兑换记录</button></view>

      <view v-if="activeTab === 'mall'" class="mall-grid">
        <view v-for="product in products" :key="product.id" class="mall-card glass">
          <image v-if="product.imageUrl" :src="product.imageUrl" mode="aspectFill" />
          <view v-else class="product-cover">{{ product.name.slice(0, 1) }}</view>
          <text class="product-name">{{ product.name }}</text><text class="muted">{{ product.pointsCost }} 积分 · 剩 {{ product.stock }}</text>
          <button :disabled="redeemingId === product.id || product.stock <= 0 || profile.points < product.pointsCost" @click="redeem(product)">{{ redeemingId === product.id ? '兑换中…' : '立即兑换' }}</button>
        </view>
        <view v-if="!products.length" class="empty glass">积分商城正在准备中。</view>
      </view>

      <view v-else-if="activeTab === 'messages'" class="list">
        <view v-for="message in messages" :key="message.id" class="list-item glass"><view class="row"><text class="title-small">{{ message.title }}</text><text class="muted">{{ time(message.createdAt) }}</text></view><text class="content">{{ message.content }}</text></view>
        <view v-if="!messages.length" class="empty glass">暂无会员专属消息。</view>
      </view>

      <view v-else class="list">
        <view v-for="item in redemptions" :key="item.id" class="list-item glass"><view class="row"><text class="title-small">积分商品 #{{ item.productId }}</text><text class="pill">{{ label('redemptionStatus', item.status) }}</text></view><text class="content">消耗 {{ item.pointsCost }} 积分 · {{ time(item.createdAt) }}</text></view>
        <view v-if="!redemptions.length" class="empty glass">暂无兑换记录。</view>
      </view>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.state { margin-top: 24rpx; padding: 42rpx; text-align: center; color: #7d685e; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 18rpx; min-height: 62rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
.member-card { margin-top: 24rpx; padding: 28rpx; }
.member-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 20rpx; }
.member-name { display: block; font-family: Georgia, "Songti SC", serif; font-size: 40rpx; }
.level-name { display: inline-block; margin-top: 10rpx; padding: 6rpx 16rpx; border-radius: 999rpx; background: rgba(196,91,60,.12); color: #a7462e; font-size: 19rpx; }
.points { display: grid; text-align: right; }
.points text { font-family: Georgia, serif; font-size: 48rpx; }
.stat-label { color: #7d685e; font-size: 18rpx; }
.member-stats { margin-top: 24rpx; display: grid; grid-template-columns: repeat(3,1fr); gap: 12rpx; }
.member-stats view { padding: 16rpx; display: grid; gap: 5rpx; border-radius: 18rpx; background: rgba(255,255,255,.32); }
.member-stats text { font-size: 25rpx; font-weight: 700; }
.next-level { margin-top: 22rpx; display: grid; gap: 10rpx; }
.row { display: flex; align-items: center; justify-content: space-between; gap: 14rpx; }
.progress { height: 10rpx; overflow: hidden; border-radius: 999rpx; background: rgba(43,31,26,.08); }
.progress-fill { display: block; height: 100%; border-radius: inherit; background: #c45b3c; }
.level-hint { color: #7d685e; font-size: 18rpx; }
.benefits, .tags { margin-top: 18rpx; display: flex; flex-wrap: wrap; gap: 8rpx; }
.benefits text { padding: 6rpx 12rpx; border-radius: 999rpx; background: rgba(196,91,60,.08); color: #a7462e; font-size: 18rpx; }
.tags text { color: #7d685e; font-size: 18rpx; }
.tabs { margin-top: 24rpx; display: grid; grid-template-columns: repeat(3,1fr); gap: 9rpx; }
.tabs button { min-height: 64rpx; border-radius: 999rpx; background: rgba(255,255,255,.4); color: #7d685e; font-size: 20rpx; }
.tabs button.active { background: #c45b3c; color: #fff; }
.mall-grid { margin-top: 18rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 16rpx; }
.mall-card { padding: 16rpx; display: grid; gap: 9rpx; }
.mall-card image, .product-cover { width: 100%; height: 210rpx; border-radius: 18rpx; object-fit: cover; }
.product-cover { display: grid; place-items: center; background: rgba(196,91,60,.12); color: #a7462e; font-family: Georgia, serif; font-size: 58rpx; }
.product-name { font-size: 23rpx; font-weight: 700; }
.mall-card button { min-height: 58rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 19rpx; }
.mall-card button[disabled] { opacity: .45; }
.list { margin-top: 18rpx; display: grid; gap: 12rpx; }
.list-item { padding: 22rpx; }
.title-small { font-weight: 700; }
.content { margin-top: 8rpx; display: block; color: #7d685e; font-size: 21rpx; line-height: 1.7; }
.muted { color: #7d685e; font-size: 18rpx; }
.empty { margin-top: 18rpx; padding: 36rpx; text-align: center; color: #7d685e; font-size: 21rpx; }
</style>
