<script setup>
import { onShow } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'

const templates = ref([])
const mine = ref([])

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

async function load() {
  const [templateRows, couponRows] = await Promise.all([api.couponTemplates(), api.coupons()])
  templates.value = templateRows || []
  mine.value = couponRows || []
}

async function claim(item) {
  try {
    await api.claimCoupon(item.id)
    uni.showToast({ title: '领取成功', icon: 'success' })
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '领取失败', icon: 'none' })
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="page-title">优惠券</view>
    <view class="section-label">可领取</view>
    <view class="list">
      <view v-for="item in templates" :key="item.id" class="coupon glass">
        <view><strong>{{ item.name }}</strong><view class="muted">满 {{ money(item.thresholdCent) }} 可用</view></view>
        <view class="right"><text class="amount">{{ money(item.amountCent) }}</text><button @click="claim(item)">领取</button></view>
      </view>
    </view>
    <view class="section-label mine-label">我的优惠券</view>
    <view class="list">
      <view v-for="item in mine" :key="item.id" class="coupon glass">
        <view><strong>{{ item.name }}</strong><view class="muted">满 {{ money(item.thresholdCent) }} 可用</view></view>
        <view class="right"><text class="amount">{{ money(item.amountCent) }}</text><text class="pill">{{ item.status }}</text></view>
      </view>
    </view>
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
</style>
