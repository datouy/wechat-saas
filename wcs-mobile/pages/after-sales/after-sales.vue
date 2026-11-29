<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, reactive, ref } from 'vue'
import { api } from '../../api/client'

const orders = ref([])
const rows = ref([])
const form = reactive({ orderId: '', type: 'REFUND', reason: '', desiredAmountCent: null })
const returningId = ref(null)
const returnForm = reactive({ company: '', trackingNo: '' })
const orderNames = computed(() => orders.value.map(order => `${order.orderNo} · ${order.payAmountCent / 100}元`))

async function load() {
  const [orderRows, afterSaleRows] = await Promise.all([api.orders(), api.afterSales()])
  orders.value = (orderRows || []).filter(order => ['PAID', 'DELIVERING', 'COMPLETED'].includes(order.status))
  rows.value = afterSaleRows || []
}

function chooseOrder(event) {
  const order = orders.value[Number(event.detail.value)]
  form.orderId = order?.id || ''
  form.desiredAmountCent = order ? order.payAmountCent - (order.refundedAmountCent || 0) : null
}

async function submit() {
  if (!form.orderId || !form.reason) {
    uni.showToast({ title: '请选择订单并填写原因', icon: 'none' }); return
  }
  await api.createAfterSale({
    ...form,
    desiredAmountCent: form.desiredAmountCent ? Number(form.desiredAmountCent) : null
  })
  form.reason = ''
  await load()
}

async function cancel(item) {
  await api.cancelAfterSale(item.id)
  await load()
}

function chooseType(event) {
  form.type = ['REFUND', 'RETURN_REFUND', 'EXCHANGE', 'COMPLAINT'][Number(event.detail.value)]
}

function openReturn(item) {
  returningId.value = item.id
  returnForm.company = ''
  returnForm.trackingNo = ''
}

async function submitReturn(item) {
  if (!returnForm.company.trim() || !returnForm.trackingNo.trim()) {
    uni.showToast({ title: '请填写退货物流公司和单号', icon: 'none' }); return
  }
  try {
    await api.submitAfterSaleReturn(item.id, { ...returnForm })
    returningId.value = null
    uni.showToast({ title: '退货物流已提交', icon: 'success' })
    await load()
  } catch (err) {
    uni.showToast({ title: err.message || '提交失败', icon: 'none' })
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="page-title">售后</view>
    <view class="glass form">
      <picker :range="orderNames" @change="chooseOrder">
        <view class="picker-row">选择订单：{{ form.orderId || '请选择' }}</view>
      </picker>
      <picker :range="['仅退款', '退货退款', '换货', '投诉建议']" @change="chooseType"><view class="picker-row">售后类型：{{ { REFUND: '仅退款', RETURN_REFUND: '退货退款', EXCHANGE: '换货', COMPLAINT: '投诉建议' }[form.type] }}</view></picker>
      <input v-model="form.reason" placeholder="说明售后原因" maxlength="300" />
      <input v-model.number="form.desiredAmountCent" type="number" placeholder="售后金额（分，留空为剩余可退）" />
      <button @click="submit">提交申请</button>
    </view>
    <view class="list">
      <view v-for="item in rows" :key="item.id" class="item glass">
        <view class="row"><text>#{{ item.orderId }} · {{ item.type }}</text><text class="pill">{{ item.status }}</text></view>
        <view class="muted">{{ item.reason }}</view>
        <view v-if="item.overdue" class="overdue">已超过商家处理时效，请通过在线客服催促</view>
        <view v-if="item.slaDeadline && !item.overdue" class="muted">预计 {{ String(item.slaDeadline).replace('T', ' ').slice(0, 16) }} 前处理</view>
        <view v-if="item.returnCompany" class="muted">退货物流：{{ item.returnCompany }} {{ item.returnTrackingNo }}</view>
        <view v-if="item.status === 'WAIT_EXCHANGE'" class="muted">商家已收货，正在准备换货寄出。</view>
        <view v-if="item.exchangeCompany" class="muted">换货物流：{{ item.exchangeCompany }} {{ item.exchangeTrackingNo }}</view>
        <text v-if="item.status === 'PENDING'" class="cancel" @click="cancel(item)">取消申请</text>
        <button v-if="item.status === 'WAIT_RETURN'" class="return-button" @click="openReturn(item)">填写退货物流</button>
        <view v-if="returningId === item.id" class="return-form"><input v-model="returnForm.company" placeholder="退货物流公司" /><input v-model="returnForm.trackingNo" placeholder="退货物流单号" /><button @click="submitReturn(item)">提交退货物流</button></view>
      </view>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.form { margin-top: 24rpx; padding: 24rpx; display: grid; gap: 14rpx; }
.picker-row, .form input { min-height: 72rpx; padding: 20rpx; border-radius: 18rpx; background: rgba(255,255,255,.46); }
.form button { min-height: 76rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; }
.list { margin-top: 24rpx; display: grid; gap: 14rpx; }
.item { padding: 24rpx; }
.row { display: flex; justify-content: space-between; gap: 14rpx; }
.muted { margin-top: 10rpx; color: #7d685e; font-size: 22rpx; }
.cancel { display: block; margin-top: 14rpx; color: #9f3f32; font-size: 21rpx; }
.overdue { margin-top: 10rpx; padding: 10rpx 14rpx; border-radius: 12rpx; background: rgba(159,63,50,.1); color: #9f3f32; font-size: 19rpx; }
.return-button { margin-top: 14rpx; min-height: 62rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 20rpx; }
.return-form { margin-top: 14rpx; display: grid; gap: 10rpx; }
.return-form input { min-height: 66rpx; padding: 16rpx; border-radius: 16rpx; background: rgba(255,255,255,.48); font-size: 21rpx; }
.return-form button { min-height: 64rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 20rpx; }
</style>
