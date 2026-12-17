<script setup>
import { onShow } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api, clearSession } from '../../api/client'
import { label } from '../../utils/labels'

const user = ref(null)
const tenant = ref(null)

onShow(() => {
  try {
    user.value = uni.getStorageSync('wechat_saas_user') || null
    tenant.value = uni.getStorageSync('wechat_saas_tenant') || null
  } catch (err) {
    user.value = null
  }
})

function logout() {
  uni.showModal({
    title: '退出登录',
    content: '确定要退出当前会员账号吗？',
    confirmText: '退出',
    confirmColor: '#9f3f32',
    success: async result => {
      if (!result.confirm) return
      const refreshToken = uni.getStorageSync('wechat_saas_refresh_token') || ''
      if (refreshToken) {
        try { await api.logout(refreshToken) } catch { /* 本地会话仍需清理 */ }
      }
      clearSession()
      uni.reLaunch({ url: '/pages/login/login' })
    }
  })
}
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">会员中心</view>
    <view class="page-title">我的</view>
    <view class="profile glass">
      <view class="avatar">{{ user && user.nickname ? user.nickname.slice(0, 1) : '邻' }}</view>
      <view class="profile-main">
        <view class="profile-name">{{ user && user.nickname ? user.nickname : '邻里会员' }}</view>
        <view class="profile-role">{{ label('role', user && user.role, '社区会员') }} · {{ tenant && tenant.name ? tenant.name : '邻里团' }}</view>
      </view>
    </view>
    <view class="menu glass">
      <view class="menu-row" @click="uni.switchTab({ url: '/pages/orders/orders' })"><text>我的订单</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/cart/cart' })"><text>购物车</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/coupons/coupons' })"><text>优惠券</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/membership/membership' })"><text>会员中心 · 积分商城</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/marketing/marketing' })"><text>限时活动</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/favorites/favorites' })"><text>我的收藏</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/reviews/reviews' })"><text>商品评价</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/customer-service/customer-service' })"><text>在线客服</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/notifications/notifications' })"><text>消息中心</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/privacy/privacy' })"><text>隐私与授权</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/invoices/invoices' })"><text>电子发票</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/leader-wallet/leader-wallet' })"><text>团长钱包</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/appointments/appointments' })"><text>预约服务</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/forms/forms' })"><text>问卷反馈</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/after-sales/after-sales' })"><text>售后服务</text><text>→</text></view>
      <view class="menu-row" @click="uni.switchTab({ url: '/pages/products/products' })"><text>社区好物</text><text>→</text></view>
      <view class="menu-row" @click="logout"><text class="danger">退出登录</text><text>↗</text></view>
    </view>
    <view class="soft-note">会员权益、积分兑换、活动价、自提核销、售后时效和电子发票均已接入交易链路。</view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; margin-top: 4rpx; }
.profile { margin-top: 30rpx; padding: 30rpx; display: flex; align-items: center; gap: 22rpx; }
.avatar { width: 96rpx; height: 96rpx; display: grid; place-items: center; border-radius: 50%; background: rgba(196,91,60,.18); color: #a7462e; font-family: Georgia, serif; font-size: 42rpx; }
.profile-name { font-size: 34rpx; font-weight: 700; }
.profile-role { margin-top: 6rpx; color: #7d685e; font-size: 22rpx; }
.menu { margin-top: 20rpx; padding: 8rpx 26rpx; }
.menu-row { min-height: 92rpx; display: flex; align-items: center; justify-content: space-between; border-top: 1rpx solid rgba(255,255,255,.42); font-size: 25rpx; }
.menu-row:first-child { border-top: 0; }
.danger { color: #9f3f32; }
.soft-note { margin-top: 24rpx; padding: 20rpx; border-radius: 24rpx; background: rgba(255,255,255,.34); color: #7d685e; font-size: 20rpx; line-height: 1.7; }
</style>

