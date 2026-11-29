<script setup>
import { onLoad } from '@dcloudio/uni-app'
import { reactive, ref } from 'vue'
import { api } from '../../api/client'

const invoices = ref([])
const orders = ref([])
const loading = ref(true)
const form = reactive({ orderId: '', invoiceType: 'PERSONAL', title: '', taxNo: '', email: '' })

function time(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

async function load(preferredOrderId) {
  loading.value = true
  try {
    const [invoiceRows, orderRows] = await Promise.all([api.invoices(), api.orders()])
    invoices.value = invoiceRows || []
    orders.value = (orderRows || []).filter(order => ['PAID', 'DELIVERING', 'COMPLETED'].includes(order.status))
    if (preferredOrderId && orders.value.some(order => String(order.id) === String(preferredOrderId))) form.orderId = String(preferredOrderId)
    else if (orders.value[0]) form.orderId = String(orders.value[0].id)
  } catch (err) {
    uni.showToast({ title: err.message || '发票加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function selectOrder(event) {
  form.orderId = String(orders.value[Number(event.detail.value)].id)
}

function selectType(event) {
  form.invoiceType = ['PERSONAL', 'COMPANY'][Number(event.detail.value)]
}

async function submit() {
  if (!form.orderId || !form.title.trim()) {
    uni.showToast({ title: '请选择订单并填写发票抬头', icon: 'none' }); return
  }
  if (form.invoiceType === 'COMPANY' && !form.taxNo.trim()) {
    uni.showToast({ title: '企业抬头请填写税号', icon: 'none' }); return
  }
  try {
    await api.requestInvoice({ ...form, orderId: Number(form.orderId), taxNo: form.taxNo || null, email: form.email || null })
    uni.showToast({ title: '开票申请已提交', icon: 'success' })
    await load(form.orderId)
  } catch (err) {
    uni.showToast({ title: err.message || '申请失败', icon: 'none' })
  }
}

function openInvoice(invoice) {
  if (!invoice.downloadUrl) return
  uni.setClipboardData({ data: invoice.downloadUrl, success() { uni.showToast({ title: '下载地址已复制', icon: 'success' }) } })
}

onLoad(options => load(options.orderId))
</script>

<template>
  <view class="page-pad">
    <view class="eyebrow">E-INVOICE</view>
    <view class="page-title">电子发票</view>
    <view v-if="loading" class="state glass">加载中…</view>
    <template v-else>
      <view class="glass form">
        <view class="form-title">申请开票</view>
        <picker v-if="orders.length" :range="orders.map(order => order.orderNo + ' · ' + (order.payAmountCent / 100).toFixed(2) + '元')" @change="selectOrder"><view class="field">订单：{{ orders.find(order => String(order.id) === form.orderId)?.orderNo || '请选择' }}</view></picker>
        <view v-else class="empty">当前没有可开票订单。</view>
        <picker :range="['个人', '企业']" @change="selectType"><view class="field">抬头类型：{{ form.invoiceType === 'COMPANY' ? '企业' : '个人' }}</view></picker>
        <input v-model="form.title" class="field" placeholder="发票抬头" maxlength="120" />
        <input v-if="form.invoiceType === 'COMPANY'" v-model="form.taxNo" class="field" placeholder="纳税人识别号" maxlength="64" />
        <input v-model="form.email" class="field" placeholder="接收邮箱（选填）" maxlength="120" />
        <button class="primary-button" :disabled="!orders.length" @click="submit">提交开票申请</button>
      </view>
      <view class="list">
        <view v-for="invoice in invoices" :key="invoice.id" class="list-item glass">
          <view class="row"><text class="title-small">{{ invoice.title }}</text><text class="pill">{{ invoice.status }}</text></view>
          <text class="muted">订单 #{{ invoice.orderId }} · {{ invoice.invoiceType === 'COMPANY' ? '企业' : '个人' }} · {{ time(invoice.createdAt) }}</text>
          <text v-if="invoice.invoiceNo" class="muted">发票号码：{{ invoice.invoiceNo }}</text>
          <button v-if="invoice.downloadUrl" class="download" @click="openInvoice(invoice)">复制下载地址</button>
        </view>
        <view v-if="!invoices.length" class="empty glass">暂无开票记录。</view>
      </view>
    </template>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.state { margin-top: 24rpx; padding: 42rpx; text-align: center; color: #7d685e; }
.form { margin-top: 24rpx; padding: 26rpx; display: grid; gap: 14rpx; }
.form-title { font-weight: 700; margin-bottom: 4rpx; }
.field { min-height: 76rpx; padding: 20rpx; border-radius: 20rpx; background: rgba(255,255,255,.46); font-size: 22rpx; }
.primary-button { min-height: 80rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 24rpx; }
.list { margin-top: 20rpx; display: grid; gap: 12rpx; }
.list-item { padding: 22rpx; display: grid; gap: 8rpx; }
.row { display: flex; justify-content: space-between; gap: 14rpx; }
.title-small { font-weight: 700; }
.muted { color: #7d685e; font-size: 19rpx; }
.download { margin-top: 8rpx; min-height: 58rpx; border-radius: 999rpx; background: rgba(196,91,60,.12); color: #a7462e; font-size: 19rpx; }
.empty { padding: 34rpx; text-align: center; color: #7d685e; font-size: 21rpx; }
</style>
