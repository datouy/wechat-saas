<script setup>
import { onShow } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'
import { label } from '../../utils/labels'

const templates = ref([])
const mine = ref([])
const loading = ref(true)
const error = ref('')
const claimingId = ref(null)

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [templateRows, couponRows] = await Promise.all([api.couponTemplates(), api.coupons()])
    templates.value = templateRows || []
    mine.value = couponRows || []
  } catch (err) {
    error.value = err.message || '优惠券加载失败'
  } finally {
    loading.value = false
  }
}

async function claim(item) {
  if (claimingId.value) return
  claimingId.value = item.id
  try {
    await api.claimCoupon(item.id)
    uni.showToast({ title: '领取成功', icon: 'success' })
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '领取失败', icon: 'none' })
  } finally {
    claimingId.value = null
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="page-title">优惠券</view>
    <view v-if="loading" class="state glass">正在加载优惠券…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button class="retry" @click="load">重新加载</button></view>
    <template v-else>
    <view class="section-label">可领取</view>
    <view class="list">
      <view v-for="item in templates" :key="item.id" class="coupon glass">
        <view><strong>{{ item.name }}</strong><view class="muted">满 {{ money(item.thresholdCent) }} 可用</view></view>
        <view class="right"><text class="amount">{{ money(item.amountCent) }}</text><button :disabled="claimingId === item.id" @click="claim(item)">{{ claimingId === item.id ? '领取中…' : '领取' }}</button></view>
      </view>
      <view v-if="!templates.length" class="state glass">暂无可领取的优惠券。</view>
    </view>
    <view class="section-label mine-label">我的优惠券</view>
    <view class="list">
      <view v-for="item in mine" :key="item.id" class="coupon glass">
        <view><strong>{{ item.name }}</strong><view class="muted">满 {{ money(item.thresholdCent) }} 可用</view></view>
        <view class="right"><text class="amount">{{ money(item.amountCent) }}</text><text class="pill">{{ label('couponStatus', item.status) }}</text></view>
      </view>
      <view v-if="!mine.length" class="state glass">还没有领取优惠券。</view>
    </view>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.section-label { margin-top: 28rpx; font-weight: 700; }
.mine-label { margin-top: 42rpx; }
.list { margin-top: 16rpx; display: grid; gap: 12rpx; }
.coupon { padding: 24rpx; display: flex; justify-content: space-between; align-items: center; }
.muted { margin-top: 6rpx; color: #7d685e; font-size: 21rpx; }
.right { display: flex; align-items: center; gap: 12rpx; }
.amount { font-size: 34rpx; font-weight: 700; }
.right button { min-height: 58rpx; padding: 0 22rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 21rpx; }
.right button[disabled] { opacity: .45; }
.state { margin-top: 22rpx; padding: 38rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 18rpx; min-height: 62rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
</style>
