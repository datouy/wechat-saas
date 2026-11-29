<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, reactive, ref } from 'vue'
import { api } from '../../api/client'

const orders = ref([])
const rows = ref([])
const form = reactive({ orderId: '', type: 'REFUND', reason: '', desiredAmountCent: null })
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
  await api.createAfterSale({ ...form })
  form.reason = ''
  await load()
}

async function cancel(item) {
  await api.cancelAfterSale(item.id)
  await load()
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
      <input v-model="form.reason" placeholder="说明售后原因" maxlength="300" />
      <button @click="submit">提交申请</button>
    </view>
    <view class="list">
      <view v-for="item in rows" :key="item.id" class="item glass">
        <view class="row"><text>#{{ item.orderId }} · {{ item.type }}</text><text class="pill">{{ item.status }}</text></view>
        <view class="muted">{{ item.reason }}</view>
        <text v-if="item.status === 'PENDING'" class="cancel" @click="cancel(item)">取消申请</text>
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
</style>
