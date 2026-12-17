<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { ref } from 'vue'
import { api } from '../../api/client'
import { label } from '../../utils/labels'

const policy = ref(null)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const scopeText = {
  profile: '微信昵称与会员基础资料',
  order: '订单、售后与支付状态',
  delivery: '收货地址、自提点和物流信息',
  marketing: '会员活动、优惠和新品消息'
}

function time(value) { return value ? String(value).replace('T', ' ').slice(0, 16) : '-' }

async function load() {
  loading.value = true
  error.value = ''
  try { policy.value = await api.privacyPolicy() }
  catch (err) { error.value = err.message || '隐私政策加载失败' }
  finally { loading.value = false }
}

async function consent(granted) {
  saving.value = true
  try {
    await api.savePrivacyConsent({ policyVersion: policy.value.policyVersion, granted,
      scopes: policy.value.requiredScopes })
    uni.showToast({ title: granted ? '授权成功' : '授权已撤回', icon: 'success' })
    await load()
  } catch (err) { uni.showToast({ title: err.message || '操作失败', icon: 'none' }) }
  finally { saving.value = false }
}

onLoad(load)
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">隐私保护</view><view class="page-title">隐私与授权</view>
    <view class="copy">我们仅在你授权的范围内处理会员、订单、履约和营销数据。你可以随时撤回非履约必需的授权。</view>
    <view v-if="loading" class="state glass">加载中…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button class="retry" @click="load">重新加载</button></view>
    <template v-else-if="policy">
      <view class="policy-card glass"><view class="row"><text class="version">政策版本 {{ policy.policyVersion }}</text><text class="pill">{{ label('privacyStatus', policy.status, '待授权') }}</text></view><view class="scope-list"><view v-for="scope in policy.requiredScopes" :key="scope"><text>{{ scopeText[scope] || scope }}</text><text :class="['check', { active: policy.grantedScopes?.includes(scope) }]">{{ policy.grantedScopes?.includes(scope) ? '已授权' : '待授权' }}</text></view></view><view class="dates"><text>最近授权：{{ time(policy.grantedAt) }}</text><text v-if="policy.revokedAt">最近撤回：{{ time(policy.revokedAt) }}</text></view></view>
      <view class="buttons"><button class="primary" :disabled="saving || policy.status === 'GRANTED'" @click="consent(true)">同意并继续</button><button class="quiet" :disabled="saving || policy.status !== 'GRANTED'" @click="consent(false)">撤回授权</button></view>
      <view class="note glass">撤回营销授权不影响订单支付、物流和售后履约。完整隐私政策以租户在微信小程序后台提交的版本为准。</view>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }.copy { margin-top: 12rpx; color: #7d685e; font-size: 22rpx; line-height: 1.7; }.state { margin-top: 22rpx; padding: 40rpx; text-align: center; color: #7d685e; }.policy-card { margin-top: 24rpx; padding: 26rpx; }.row { display: flex; align-items: center; justify-content: space-between; gap: 14rpx; }.version { font-weight: 700; }.scope-list { margin-top: 18rpx; display: grid; gap: 10rpx; }.scope-list view { padding: 16rpx; display: flex; align-items: center; justify-content: space-between; gap: 14rpx; border-radius: 18rpx; background: rgba(255,255,255,.38); font-size: 21rpx; }.check { color: #9b887e; font-size: 18rpx; }.check.active { color: #397a4c; }.dates { margin-top: 18rpx; display: grid; gap: 6rpx; color: #9b887e; font-size: 18rpx; }.buttons { margin-top: 22rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 14rpx; }.buttons button { min-height: 80rpx; border-radius: 999rpx; font-size: 23rpx; }.primary { background: #c45b3c; color: #fff; }.quiet { background: rgba(255,255,255,.5); color: #2b1f1a; }.note { margin-top: 20rpx; padding: 20rpx; color: #7d685e; font-size: 19rpx; line-height: 1.7; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 18rpx; min-height: 62rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
</style>
