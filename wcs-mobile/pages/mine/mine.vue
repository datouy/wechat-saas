<script setup>
import { onShow } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api, clearSession } from '../../api/client'
import { label } from '../../utils/labels'

const user = ref(null)
const tenant = ref(null)
const unread = ref(0)

onShow(async () => {
  try {
    user.value = uni.getStorageSync('wechat_saas_user') || null
    tenant.value = uni.getStorageSync('wechat_saas_tenant') || null
  } catch {
    user.value = null
  }
  try { unread.value = Number(await api.notificationUnreadCount() || 0) } catch { unread.value = 0 }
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
    <view class="eyebrow">邻里团会员</view>
    <view class="page-title">我的</view>
    <view class="profile glass">
      <view class="avatar">{{ user && user.nickname ? user.nickname.slice(0, 1) : '邻' }}</view>
      <view class="profile-main">
        <view class="profile-name">{{ user && user.nickname ? user.nickname : '邻里会员' }}</view>
        <view class="profile-role">{{ tenant && tenant.name ? tenant.name : '邻里团' }}</view>
      </view>
    </view>

    <view class="quick-grid">
      <view class="quick-card glass" @click="uni.switchTab({ url: '/pages/orders/orders' })">
        <view class="quick-icon">单</view><strong>我的订单</strong><small>付款 · 自提码</small>
      </view>
      <view class="quick-card glass" @click="uni.navigateTo({ url: '/pages/after-sales/after-sales' })">
        <view class="quick-icon">退</view><strong>退款 / 售后</strong><small>进度随时查</small>
      </view>
      <view class="quick-card glass" @click="uni.navigateTo({ url: '/pages/customer-service/customer-service' })">
        <view class="quick-icon">客</view><strong>联系商家</strong><small>在线客服</small>
      </view>
      <view class="quick-card glass" @click="uni.navigateTo({ url: '/pages/cart/cart' })">
        <view class="quick-icon">购</view><strong>购物车</strong><small>一起结算</small>
      </view>
    </view>

    <view class="group glass">
      <view class="group-title">优惠与会员</view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/coupons/coupons' })"><text>我的优惠券</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/membership/membership' })"><text>会员积分 · 积分商城</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/marketing/marketing' })"><text>限时活动</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/favorites/favorites' })"><text>我的收藏</text><text>→</text></view>
    </view>

    <view class="group glass">
      <view class="group-title">便民服务</view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/notifications/notifications' })"><text>消息通知<text v-if="unread" class="badge">{{ unread }}</text></text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/appointments/appointments' })"><text>预约服务</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/reviews/reviews' })"><text>我的商品评价</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/invoices/invoices' })"><text>电子发票</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/leader-wallet/leader-wallet' })"><text>团长钱包</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/forms/forms' })"><text>问卷反馈</text><text>→</text></view>
    </view>

    <view class="group glass">
      <view class="group-title">账户设置</view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/addresses/addresses' })"><text>收货地址管理</text><text>→</text></view>
      <view class="menu-row" @click="uni.navigateTo({ url: '/pages/privacy/privacy' })"><text>隐私授权与个人信息</text><text>→</text></view>
      <view class="menu-row" @click="logout"><text class="danger">退出登录</text><text>↗</text></view>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; margin-top: 4rpx; }
.profile { margin-top: 26rpx; padding: 28rpx; display: flex; align-items: center; gap: 22rpx; }
.avatar { width: 92rpx; height: 92rpx; display: grid; place-items: center; border-radius: 50%; background: rgba(196,91,60,.18); color: #a7462e; font-family: Georgia, serif; font-size: 40rpx; }
.profile-name { font-size: 34rpx; font-weight: 700; }
.profile-role { margin-top: 6rpx; color: #7d685e; font-size: 22rpx; }
.quick-grid { margin-top: 22rpx; display: grid; grid-template-columns: repeat(4, 1fr); gap: 14rpx; }
.quick-card { padding: 22rpx 10rpx; display: grid; justify-items: center; gap: 8rpx; text-align: center; }
.quick-icon { width: 64rpx; height: 64rpx; border-radius: 20rpx; display: grid; place-items: center; background: rgba(196,91,60,.13); color: #a7462e; font-size: 28rpx; font-weight: 700; }
.quick-card strong { font-size: 23rpx; }
.quick-card small { font-size: 18rpx; color: #9b887e; }
.group { margin-top: 22rpx; padding: 10rpx 26rpx 12rpx; }
.group-title { padding: 20rpx 0 10rpx; color: #a7462e; font-size: 22rpx; font-weight: 700; }
.menu-row { min-height: 88rpx; display: flex; align-items: center; justify-content: space-between; border-top: 1rpx solid rgba(255,255,255,.42); font-size: 25rpx; }
.danger { color: #9f3f32; }
.badge { margin-left: 10rpx; padding: 2rpx 12rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 18rpx; }
</style>

