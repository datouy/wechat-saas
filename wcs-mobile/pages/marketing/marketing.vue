<script setup>
import { onLoad, onShareAppMessage } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'

const activities = ref([])
const reductions = ref([])
const loading = ref(true)
const sharing = ref(null)
const error = ref('')
const startingId = ref(null)

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value) {
  return formatDateTime(value, { compact: true })
}

function typeLabel(type) {
  return { SECKILL: '秒杀', PRESALE: '预售', BARGAIN: '砍价' }[type] || type
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [activityRows, reductionRows] = await Promise.all([api.marketingActivities(), api.fullReductions()])
    activities.value = activityRows || []
    reductions.value = reductionRows || []
  } catch (err) {
    error.value = err.message || '活动加载失败'
  } finally {
    loading.value = false
  }
}

function buy(activity) {
  const activityParam = activity.activityType === 'SECKILL' ? `&seckillActivityId=${activity.id}` : ''
  uni.navigateTo({ url: `/pages/checkout/checkout?productId=${activity.productId}&skuId=${activity.skuId}&quantity=1${activityParam}` })
}

async function startBargain(activity) {
  if (startingId.value) return
  startingId.value = activity.id
  try {
    sharing.value = await api.startBargain(activity.id)
    uni.showToast({ title: '砍价已发起，邀请邻居帮砍', icon: 'none' })
  } catch (err) {
    uni.showToast({ title: err.message || '发起失败', icon: 'none' })
  } finally {
    startingId.value = null
  }
}

async function help(participationId) {
  try {
    const result = await api.helpBargain(participationId)
    uni.showModal({ title: '帮砍成功', content: `当前已砍到 ${money(result.currentPriceCent)}`, showCancel: false })
  } catch (err) {
    uni.showToast({ title: err.message || '帮砍失败', icon: 'none' })
  }
}

onLoad(async options => {
  await load()
  if (options?.participationId) await help(Number(options.participationId))
})

onShareAppMessage(() => sharing.value
  ? { title: '帮我砍一刀，社区好物更便宜', path: `/pages/marketing/marketing?participationId=${sharing.value.id}` }
  : { title: '邻里团限时活动', path: '/pages/marketing/marketing' })
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">限时优惠</view>
    <view class="page-title">限时活动</view>
    <view class="hint">秒杀、预售、砍价与满减都按活动规则自动计算。</view>
    <view v-if="loading" class="state glass">正在加载活动…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button class="retry" @click="load">重新加载</button></view>
    <template v-else>
      <view v-if="sharing" class="bargain-pass glass">
        <view class="eyebrow">我的砍价</view><view class="bargain-price">{{ money(sharing.currentPriceCent) }}</view><view class="muted">已有 {{ sharing.helperCount }} 位邻居帮砍</view><button open-type="share">邀请邻居帮砍</button>
      </view>
      <view v-if="reductions.length" class="reduction-strip glass">
        <view class="eyebrow">满减活动</view>
        <view class="reduction-list"><view v-for="rule in reductions" :key="rule.id"><text class="reduction-strong">满{{ money(rule.thresholdCent) }}</text><text class="reduction-detail">减 {{ money(rule.discountCent) }}</text><text class="reduction-time">{{ time(rule.startAt) }} – {{ time(rule.endAt) }}</text></view></view>
      </view>
      <view class="activity-list">
        <view v-for="activity in activities" :key="activity.id" class="activity-card glass">
          <view class="activity-top"><text class="tag">{{ typeLabel(activity.activityType) }}</text><text class="muted">每人限 {{ activity.perMember }} 件</text></view>
          <view class="activity-name">{{ activity.title }}</view>
          <view class="price-line"><text class="price">{{ money(activity.priceCent) }}</text><text class="muted">剩余 {{ Math.max(0, activity.stock - activity.usedStock) }}</text></view>
          <view class="stock"><view class="stock-fill" :style="{ width: activity.stock ? Math.min(100, activity.usedStock / activity.stock * 100) + '%' : '0%' }"></view></view>
          <view class="activity-foot"><text class="muted">{{ time(activity.startAt) }} – {{ time(activity.endAt) }}</text><button v-if="activity.activityType === 'BARGAIN'" :disabled="startingId === activity.id" @click="startBargain(activity)">{{ startingId === activity.id ? '发起中…' : '发起砍价' }}</button><button v-else @click="buy(activity)">立即购买</button></view>
        </view>
        <view v-if="!activities.length" class="state glass">当前没有进行中的限时活动。</view>
      </view>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.hint { margin-top: 10rpx; color: #7d685e; font-size: 21rpx; }
.state { margin-top: 24rpx; padding: 42rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 18rpx; min-height: 62rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
.bargain-pass { margin-top: 24rpx; padding: 28rpx; text-align: center; }
.bargain-price { margin: 16rpx 0; color: #c45b3c; font-family: Georgia, serif; font-size: 64rpx; }
.bargain-pass button { margin-top: 18rpx; min-height: 72rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; }
.reduction-strip { margin-top: 22rpx; padding: 24rpx; }
.reduction-list { margin-top: 14rpx; display: flex; gap: 12rpx; overflow-x: auto; }
.reduction-list view { min-width: 220rpx; padding: 18rpx; display: grid; gap: 5rpx; border-radius: 18rpx; background: rgba(196,91,60,.08); }
.reduction-strong { color: #a7462e; font-size: 24rpx; }
.reduction-detail { font-size: 20rpx; }
.reduction-time { color: #7d685e; font-size: 16rpx; }
.activity-list { margin-top: 22rpx; display: grid; gap: 16rpx; }
.activity-card { padding: 26rpx; }
.activity-top, .price-line, .activity-foot { display: flex; align-items: center; justify-content: space-between; gap: 14rpx; }
.tag { padding: 6rpx 15rpx; border-radius: 999rpx; background: rgba(196,91,60,.12); color: #a7462e; font-size: 19rpx; font-weight: 700; }
.activity-name { margin-top: 18rpx; font-family: Georgia, "Songti SC", serif; font-size: 34rpx; }
.price-line { margin-top: 16rpx; align-items: baseline; }
.price { color: #c45b3c; font-size: 42rpx; font-weight: 700; }
.stock { height: 8rpx; margin: 16rpx 0; overflow: hidden; border-radius: 999rpx; background: rgba(43,31,26,.08); }
.stock-fill { display: block; height: 100%; background: #c45b3c; }
.activity-foot button { min-height: 62rpx; padding: 0 22rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 21rpx; }
.activity-foot button[disabled] { opacity: .45; }
.muted { color: #7d685e; font-size: 18rpx; }
</style>
