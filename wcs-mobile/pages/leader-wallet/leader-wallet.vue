<script setup>
import { onShow } from '@dcloudio/uni-app'
import { reactive, ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'
import { label } from '../../utils/labels'

const account = ref(null)
const withdrawals = ref([])
const loading = ref(true)
const submitting = ref(false)
const unavailable = ref('')
const form = reactive({ amountYuan: '', accountName: '', accountNo: '', bankName: '' })

function money(cents) {
  return '¥' + (Number(cents || 0) / 100).toFixed(2)
}

function time(value) {
  return formatDateTime(value)
}

async function load() {
  loading.value = true
  unavailable.value = ''
  try {
    const [leaderAccount, rows] = await Promise.all([api.leaderAccount(), api.leaderWithdrawals()])
    account.value = leaderAccount
    withdrawals.value = rows || []
    form.amountYuan = leaderAccount.availableCent ? String(leaderAccount.availableCent / 100) : ''
  } catch (err) {
    unavailable.value = err.message || '当前账号不是团长'
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (submitting.value) return
  const rawAmount = String(form.amountYuan || '').trim()
  if (!/^\d+(\.\d{1,2})?$/.test(rawAmount)) {
    uni.showToast({ title: '请输入正确的提现金额，最多两位小数', icon: 'none' }); return
  }
  const amountCent = Math.round(Number(rawAmount) * 100)
  if (!amountCent || !form.accountName.trim() || !form.accountNo.trim()) {
    uni.showToast({ title: '请填写提现金额和收款账户', icon: 'none' }); return
  }
  const availableCent = Number(account.value?.availableCent || 0)
  if (amountCent > availableCent) {
    uni.showToast({ title: `提现金额不能超过可提现余额 ${money(availableCent)}`, icon: 'none' }); return
  }
  submitting.value = true
  try {
    await api.requestLeaderWithdrawal({
      amountCent,
      accountName: form.accountName.trim(),
      accountNo: form.accountNo.trim(),
      bankName: form.bankName.trim() || null
    })
    uni.showToast({ title: '提现申请已提交', icon: 'success' })
    form.accountName = ''
    form.accountNo = ''
    form.bankName = ''
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '提现失败', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">团长收益</view>
    <view class="page-title">团长钱包</view>
    <view v-if="loading" class="state glass">加载中…</view>
    <view v-else-if="unavailable" class="state glass">{{ unavailable }}</view>
    <template v-else-if="account">
      <view class="account-card glass">
        <text class="label">可提现余额</text><text class="amount">{{ money(account.availableCent) }}</text>
        <view class="stats"><view><text>{{ money(account.pendingCent) }}</text><text class="stat-label">待结算</text></view><view><text>{{ money(account.frozenCent) }}</text><text class="stat-label">冻结中</text></view><view><text>{{ money(account.withdrawnCent) }}</text><text class="stat-label">已提现</text></view></view>
      </view>
      <view class="glass form">
        <view class="form-title">申请提现</view>
        <input v-model="form.amountYuan" type="digit" class="field" placeholder="提现金额（元）" />
        <input v-model="form.accountName" class="field" maxlength="40" placeholder="收款人姓名" />
        <input v-model="form.accountNo" class="field" maxlength="64" placeholder="银行卡号 / 收款账号" />
        <input v-model="form.bankName" class="field" maxlength="80" placeholder="开户行（选填）" />
        <button class="primary-button" :disabled="submitting" @click="submit">{{ submitting ? '正在提交…' : '提交提现申请' }}</button>
      </view>
      <view class="list">
        <view v-for="row in withdrawals" :key="row.id" class="list-item glass"><view class="row"><text>{{ money(row.amountCent) }}</text><text class="pill">{{ label('withdrawalStatus', row.status) }}</text></view><text class="muted">{{ time(row.createdAt) }} · {{ row.bankName || '' }} {{ row.accountNo }}</text><text v-if="row.reviewNote" class="muted">审核备注：{{ row.reviewNote }}</text></view>
        <view v-if="!withdrawals.length" class="state glass">暂无提现记录。</view>
      </view>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.state { margin-top: 24rpx; padding: 42rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.account-card { margin-top: 24rpx; padding: 30rpx; background: linear-gradient(135deg, rgba(43,31,26,.94), rgba(88,54,41,.9)); color: #fffaf4; }
.label { color: rgba(255,250,244,.65); font-size: 20rpx; }
.amount { margin-top: 8rpx; display: block; font-family: Georgia, serif; font-size: 64rpx; }
.stats { margin-top: 24rpx; display: grid; grid-template-columns: repeat(3,1fr); gap: 12rpx; }
.stats view { padding: 14rpx; display: grid; gap: 4rpx; border-radius: 16rpx; background: rgba(255,255,255,.1); }
.stats text { font-size: 23rpx; }
.stat-label { color: rgba(255,250,244,.58); font-size: 17rpx; }
.form { margin-top: 20rpx; padding: 26rpx; display: grid; gap: 13rpx; }
.form-title { font-weight: 700; }
.field { min-height: 74rpx; padding: 18rpx; border-radius: 18rpx; background: rgba(255,255,255,.48); font-size: 22rpx; }
.primary-button { min-height: 78rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 23rpx; }
.primary-button[disabled] { opacity: .45; }
.list { margin-top: 20rpx; display: grid; gap: 12rpx; }
.list-item { padding: 22rpx; display: grid; gap: 7rpx; }
.row { display: flex; justify-content: space-between; gap: 14rpx; }
.muted { color: #7d685e; font-size: 19rpx; }
</style>
