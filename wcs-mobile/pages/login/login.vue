<script setup>
import { ref } from 'vue'
import { api } from '../../api/client'

const loading = ref(false)
const error = ref('')
const manualLoginEnabled = import.meta.env.DEV || import.meta.env.VITE_ALLOW_MOCK_LOGIN === 'true'
const manualCode = ref(manualLoginEnabled ? 'mock-member-a' : '')
const defaultTenant = import.meta.env.VITE_DEFAULT_TENANT
  || (manualLoginEnabled ? 't-default' : '')
const tenantCode = ref(uni.getStorageSync('wechat_saas_tenant_code') || defaultTenant)
const tenantScene = ref(uni.getStorageSync('wechat_saas_tenant_scene') || '')
const resolvedTenant = ref(null)

function wechatLoginCode() {
  return new Promise(resolve => {
    uni.login({
      provider: 'weixin',
      success(result) { resolve(result.code || '') },
      fail() { resolve('') }
    })
  })
}

async function submit() {
  loading.value = true
  error.value = ''
  try {
    let code = await wechatLoginCode()
    if (!code) code = manualCode.value.trim()
    if (!code) throw new Error('未获取到微信登录 code')
    const hints = { tenantCode: tenantCode.value.trim(), scene: tenantScene.value, appId: miniprogramAppId() }
    if (!tenantCode.value.trim() && !tenantScene.value) {
      resolvedTenant.value = await api.resolveTenant(hints)
      tenantCode.value = resolvedTenant.value.code
    }
    const result = await api.wxLogin(code, hints)
    uni.setStorageSync('wechat_saas_token', result.token)
    uni.setStorageSync('wechat_saas_refresh_token', result.refreshToken)
    uni.setStorageSync('wechat_saas_user', result.member)
    uni.setStorageSync('wechat_saas_tenant', result.tenant)
    uni.setStorageSync('wechat_saas_tenant_code', result.tenant.code)
    uni.showToast({ title: result.mock ? '模拟微信登录成功' : '微信登录成功', icon: 'success' })
    setTimeout(() => uni.switchTab({ url: '/pages/index/index' }), 300)
  } catch (err) {
    error.value = err && err.message ? err.message : '登录失败'
  } finally {
    loading.value = false
  }
}

function miniprogramAppId() {
  try { return uni.getAccountInfoSync().miniProgram?.appId || '' } catch { return '' }
}
</script>

<template>
  <view class="login-page">
    <view class="login-brand">邻</view>
    <text class="eyebrow">社区电商</text>
    <view class="login-title">把社区好物<br />带回生活。</view>
    <view class="login-copy">微信授权后查看附近团购、订单、优惠券与会员权益。</view>
    <view class="form glass">
      <view v-if="resolvedTenant || tenantCode" class="tenant-chip">
        <text>{{ resolvedTenant?.name || '当前商户' }}</text>
        <text class="tenant-code">{{ resolvedTenant?.code || tenantCode }}</text>
      </view>
      <view v-if="manualLoginEnabled" class="field">
        <text>H5 调试登录码</text>
        <input v-model="manualCode" maxlength="128" placeholder="请输入测试登录码" />
      </view>
      <view class="hint">{{ manualLoginEnabled ? '商户会根据小程序码、子域名或 AppID 自动识别；当前开发环境可填写联调 code。' : '商户会根据当前入口自动识别，无需填写租户编码。' }}</view>
      <view v-if="error" class="error-line">{{ error }}</view>
      <button class="primary-button" :disabled="loading" @click="submit">{{ loading ? '正在登录…' : '微信一键登录' }}</button>
    </view>
  </view>
</template>

<style>
.login-page { min-height: 100vh; padding: 80rpx 40rpx; }
.login-brand { width: 86rpx; height: 86rpx; display: grid; place-items: center; border-radius: 30rpx 30rpx 30rpx 8rpx; background: #c45b3c; color: #fff; font-family: Georgia, serif; font-size: 42rpx; box-shadow: 0 18rpx 40rpx rgba(196,91,60,.24); }
.login-title { margin-top: 18rpx; font-family: Georgia, "Songti SC", serif; font-size: 64rpx; line-height: 1.16; letter-spacing: -2rpx; }
.login-copy { margin-top: 14rpx; color: #7d685e; font-size: 24rpx; }
.form { margin-top: 44rpx; padding: 30rpx; }
.field { display: grid; gap: 10rpx; margin-bottom: 22rpx; color: #7d685e; font-size: 21rpx; }
.field input { min-height: 84rpx; padding: 0 22rpx; border-radius: 24rpx; background: rgba(255,255,255,.52); border: 1rpx solid rgba(255,255,255,.7); color: #2b1f1a; font-size: 26rpx; }
.tenant-chip { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20rpx; padding: 18rpx 22rpx; border-radius: 22rpx; background: rgba(255,255,255,.38); font-size: 24rpx; }
.tenant-code { color: #9c7c6e; font-size: 20rpx; letter-spacing: 1rpx; }
.hint { padding: 16rpx; border-radius: 20rpx; background: rgba(255,255,255,.3); color: #7d685e; font-size: 20rpx; line-height: 1.6; }
.primary-button { margin-top: 22rpx; min-height: 88rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 26rpx; }
.error-line { margin: 16rpx 0; padding: 16rpx; border-radius: 20rpx; background: rgba(163,59,47,.12); color: #9f3f32; font-size: 21rpx; }
</style>

