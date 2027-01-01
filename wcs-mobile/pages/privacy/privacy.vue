<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'
import { formatDate, formatDateTime } from '../../utils/datetime'
import { label } from '../../utils/labels'

const policy = ref(null)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const exporting = ref(false)
const closing = ref(false)
const mandatoryScopes = computed(() => (policy.value?.requiredScopes || []).filter(scope => scope !== 'marketing'))
const scopeText = {
  profile: '微信昵称与会员基础资料',
  order: '订单、售后与支付状态',
  delivery: '收货地址、自提点和物流信息',
  marketing: '会员活动、优惠和新品消息',
  personalization: '根据浏览、收藏和订单生成个性化商品推荐'
}

function time(value) { return value ? formatDateTime(value) : '-' }

async function load() {
  loading.value = true
  error.value = ''
  try { policy.value = await api.privacyPolicy() }
  catch (err) { error.value = err.message || '隐私政策加载失败' }
  finally { loading.value = false }
}

function hasScope(scope) { return Boolean(policy.value?.grantedScopes?.includes(scope)) }
function allMandatoryGranted() { return mandatoryScopes.value.every(hasScope) }

async function consent(granted, scopes) {
  saving.value = true
  try {
    await api.savePrivacyConsent({ policyVersion: policy.value.policyVersion, granted,
      scopes })
    uni.showToast({ title: granted ? '授权成功' : '授权已撤回', icon: 'success' })
    await load()
  } catch (err) { uni.showToast({ title: err.message || '操作失败', icon: 'none' }) }
  finally { saving.value = false }
}

async function exportData() {
  exporting.value = true
  try {
    const data = await api.exportPrivacyData()
    const content = JSON.stringify(data, null, 2)
    if (typeof document !== 'undefined' && typeof Blob !== 'undefined') {
      const url = URL.createObjectURL(new Blob([content], { type: 'application/json;charset=utf-8' }))
      const link = document.createElement('a')
      link.href = url
      link.download = '邻里团个人信息副本-' + ApiDate() + '.json'
      document.body.appendChild(link)
      link.click()
      link.remove()
      URL.revokeObjectURL(url)
      uni.showToast({ title: '个人数据已导出', icon: 'success' })
    } else {
      uni.setClipboardData({ data: content, success() { uni.showToast({ title: '个人数据已复制', icon: 'success' }) } })
    }
  } catch (err) { uni.showToast({ title: err.message || '导出失败', icon: 'none' }) }
  finally { exporting.value = false }
}

function ApiDate() { return formatDate(new Date()) }

async function closeAccount() {
  const first = await new Promise(resolve => uni.showModal({
    title: '注销账号', content: '注销后将删除收货地址、购物车、收藏、浏览记录和客服会话，并清除订单中的姓名、电话和地址。订单退款等依法留存的记录会继续保存。',
    confirmText: '继续', confirmColor: '#9f3f32', success: result => resolve(result.confirm), fail: () => resolve(false)
  }))
  if (!first) return
  const second = await new Promise(resolve => uni.showModal({
    title: '确认注销', editable: true, placeholderText: '请输入：确认注销', confirmText: '永久注销', confirmColor: '#9f3f32',
    success: result => resolve(result.confirm ? result.content || '' : ''), fail: () => resolve('')
  }))
  if (second !== '确认注销') {
    if (second) uni.showToast({ title: '输入内容不正确', icon: 'none' })
    return
  }
  closing.value = true
  try {
    await api.closePrivacyAccount(second)
    ;['wechat_saas_token', 'wechat_saas_refresh_token', 'wechat_saas_member', 'wechat_saas_tenant'].forEach(key => uni.removeStorageSync(key))
    uni.showModal({ title: '账号已注销', showCancel: false, success() { uni.reLaunch({ url: '/pages/login/login' }) } })
  } catch (err) { uni.showToast({ title: err.message || '注销失败', icon: 'none' }) }
  finally { closing.value = false }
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
      <view class="policy-card glass"><view class="row"><text class="version">{{ policy.policyTitle || '隐私保护政策' }} · {{ policy.policyVersion }}</text><text class="pill">{{ label('privacyStatus', policy.status, '待授权') }}</text></view><view class="scope-list"><view v-for="scope in mandatoryScopes" :key="scope"><text>{{ scopeText[scope] || scope }}</text><text :class="['check', { active: hasScope(scope) }]">{{ hasScope(scope) ? '已授权' : '待授权' }}</text></view></view><view class="dates"><text>最近授权：{{ time(policy.grantedAt) }}</text><text v-if="policy.revokedAt">最近撤回：{{ time(policy.revokedAt) }}</text><text v-if="policy.retentionDays">一般信息保存期限：{{ policy.retentionDays }} 天，法律另有要求除外</text></view></view>
      <view class="buttons"><button class="primary" :disabled="saving || allMandatoryGranted()" @click="consent(true, mandatoryScopes)">同意必要授权</button><button class="quiet" :disabled="saving || !mandatoryScopes.some(hasScope)" @click="consent(true, mandatoryScopes)">恢复必要授权</button></view>
      <view class="policy-card glass"><view class="row"><text class="version">可选营销授权</text><text class="pill">{{ hasScope('marketing') ? '已授权' : '未授权' }}</text></view><view class="copy">用于发送会员活动、优惠券和新品消息。你可以单独开启或关闭，不影响订单支付、物流和售后。</view><view class="buttons"><button class="primary" :disabled="saving || hasScope('marketing')" @click="consent(true, ['marketing'])">同意营销消息</button><button class="quiet" :disabled="saving || !hasScope('marketing')" @click="consent(false, ['marketing'])">撤回营销授权</button></view></view>
      <view class="policy-card glass"><view class="row"><text class="version">可选个性化推荐</text><text class="pill">{{ hasScope('personalization') ? '已授权' : '未授权' }}</text></view><view class="copy">开启后根据你的浏览、加购和购买记录推荐商品。关闭后只展示按销量产生的通用热销榜，同时停止保存与你账号关联的行为记录。</view><view class="buttons"><button class="primary" :disabled="saving || hasScope('personalization')" @click="consent(true, ['personalization'])">开启个性化推荐</button><button class="quiet" :disabled="saving || !hasScope('personalization')" @click="consent(false, ['personalization'])">关闭个性化推荐</button></view></view>
      <view class="note glass">隐私联系人：{{ policy.privacyContact }}。<text v-if="policy.policyUrl">完整政策：{{ policy.policyUrl }}</text></view>
      <view class="policy-card glass"><view class="row"><text class="version">账号与数据</text></view><view class="copy">你可以获取个人信息副本，或注销账号并清除身份信息。订单、退款、发票等依法留存的财务记录会保留，但个人字段会匿名化。</view><view class="buttons"><button class="primary" :disabled="exporting || closing" @click="exportData">{{ exporting ? '正在整理…' : '导出个人信息' }}</button><button class="quiet danger" :disabled="closing || exporting" @click="closeAccount">{{ closing ? '正在注销…' : '注销账号' }}</button></view></view>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }.copy { margin-top: 12rpx; color: #7d685e; font-size: 22rpx; line-height: 1.7; }.state { margin-top: 22rpx; padding: 40rpx; text-align: center; color: #7d685e; }.policy-card { margin-top: 24rpx; padding: 26rpx; }.row { display: flex; align-items: center; justify-content: space-between; gap: 14rpx; }.version { font-weight: 700; }.scope-list { margin-top: 18rpx; display: grid; gap: 10rpx; }.scope-list view { padding: 16rpx; display: flex; align-items: center; justify-content: space-between; gap: 14rpx; border-radius: 18rpx; background: rgba(255,255,255,.38); font-size: 21rpx; }.check { color: #9b887e; font-size: 18rpx; }.check.active { color: #397a4c; }.dates { margin-top: 18rpx; display: grid; gap: 6rpx; color: #9b887e; font-size: 18rpx; }.buttons { margin-top: 22rpx; display: grid; grid-template-columns: 1fr 1fr; gap: 14rpx; }.buttons button { min-height: 80rpx; border-radius: 999rpx; font-size: 23rpx; }.primary { background: #c45b3c; color: #fff; }.quiet { background: rgba(255,255,255,.5); color: #2b1f1a; }.note { margin-top: 20rpx; padding: 20rpx; color: #7d685e; font-size: 19rpx; line-height: 1.7; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 18rpx; min-height: 62rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
.danger { color: #9f3f32; }
</style>
