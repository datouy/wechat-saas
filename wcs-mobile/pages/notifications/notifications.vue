<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'
import { label } from '../../utils/labels'

const rows = ref([])
const loading = ref(true)
const error = ref('')
const readingAll = ref(false)
const hasUnread = computed(() => rows.value.some(item => item.status === 'UNREAD'))

function time(value) { return formatDateTime(value) }

async function load() {
  loading.value = true
  error.value = ''
  try { rows.value = await api.notifications() }
  catch (err) { error.value = err.message || '消息加载失败' }
  finally { loading.value = false }
}

async function open(item) {
  try {
    if (item.status === 'UNREAD') {
      await api.readNotification(item.id)
      item.status = 'READ'
    }
    if (item.pagePath && String(item.pagePath).startsWith('/pages/')) uni.navigateTo({ url: item.pagePath })
    else if (item.pagePath && String(item.pagePath).startsWith('pages/')) uni.navigateTo({ url: '/' + item.pagePath })
  } catch (err) {
    uni.showToast({ title: err.message || '消息打开失败', icon: 'none' })
  }
}

async function readAll() {
  if (readingAll.value || !hasUnread.value) return
  readingAll.value = true
  try {
    await api.readAllNotifications()
    rows.value.forEach(item => { item.status = 'READ' })
    uni.showToast({ title: '已全部标记为已读', icon: 'success' })
  } catch (err) {
    uni.showToast({ title: err.message || '标记失败', icon: 'none' })
  } finally {
    readingAll.value = false
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="head-row"><view><view class="eyebrow">消息通知</view><view class="page-title">消息中心</view></view><button class="read-all" :disabled="readingAll || !hasUnread" @click="readAll">{{ readingAll ? '处理中…' : '全部已读' }}</button></view>
    <view v-if="loading" class="state glass">正在加载消息…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<button class="retry" @click="load">重新加载</button></view>
    <view v-else class="list">
      <view v-for="item in rows" :key="item.id" :class="['item glass', { unread: item.status === 'UNREAD' }]" @click="open(item)"><view class="item-head"><text class="item-title">{{ item.title }}</text><text class="dot" v-if="item.status === 'UNREAD'"></text></view><text class="content">{{ item.content }}</text><view class="item-foot"><text>{{ label('event', item.eventCode, '系统通知') }}</text><text>{{ time(item.createdAt) }}</text></view><view class="channels"><text v-for="delivery in item.deliveries" :key="delivery.id">{{ label('channel', delivery.channel, '消息') }} · {{ label('deliveryStatus', delivery.status, '处理中') }}</text></view></view>
      <view v-if="!rows.length" class="state glass">还没有消息。</view>
    </view>
  </view>
</template>

<style>
.head-row { display: flex; align-items: flex-start; justify-content: space-between; gap: 20rpx; }.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }.read-all { min-height: 58rpx; padding: 0 20rpx; border-radius: 999rpx; background: rgba(255,255,255,.48); color: #a7462e; font-size: 19rpx; }.list { margin-top: 24rpx; display: grid; gap: 12rpx; }.item { padding: 22rpx; }.item.unread { border-color: rgba(196,91,60,.28); background: rgba(255,248,242,.68); }.item-head, .item-foot { display: flex; align-items: center; justify-content: space-between; gap: 14rpx; }.item-title { font-weight: 700; font-size: 24rpx; }.dot { width: 12rpx; height: 12rpx; border-radius: 50%; background: #c45b3c; }.content { margin-top: 10rpx; display: block; color: #7d685e; font-size: 21rpx; line-height: 1.7; }.item-foot { margin-top: 12rpx; color: #9b887e; font-size: 17rpx; }.channels { margin-top: 8rpx; display: flex; flex-wrap: wrap; gap: 7rpx; }.channels text { padding: 4rpx 8rpx; border-radius: 999rpx; background: rgba(196,91,60,.08); color: #a7462e; font-size: 15rpx; }.state { margin-top: 22rpx; padding: 40rpx; text-align: center; color: #7d685e; font-size: 21rpx; }
.read-all[disabled] { opacity: .42; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 18rpx; min-height: 62rpx; border-radius: 999rpx; background: rgba(196,91,60,.14); color: #a7462e; font-size: 21rpx; }
</style>
