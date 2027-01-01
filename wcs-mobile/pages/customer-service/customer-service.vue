<script setup>
import { onHide, onShow, onUnload } from '@dcloudio/uni-app'
import { nextTick, ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'

const conversation = ref(null)
const content = ref('')
const sending = ref(false)
const loading = ref(true)
const error = ref('')
const scrollTarget = ref('')
let timer = null

function time(value) {
  return formatDateTime(value, { compact: true })
}

async function load(silent = false) {
  if (!silent) loading.value = true
  error.value = ''
  try {
    conversation.value = await api.serviceConversation()
    await nextTick()
    const messages = conversation.value?.messages || []
    scrollTarget.value = messages.length ? 'msg-' + messages[messages.length - 1].id : ''
  } catch (err) {
    error.value = err.message || '客服消息加载失败'
    if (!silent) uni.showToast({ title: err.message || '客服加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function send() {
  if (!content.value.trim() || sending.value) return
  sending.value = true
  try {
    await api.sendServiceMessage(content.value.trim())
    content.value = ''
    await load(true)
  } catch (err) {
    uni.showToast({ title: err.message || '发送失败', icon: 'none' })
  } finally {
    sending.value = false
  }
}

onShow(() => {
  load()
  clearInterval(timer)
  timer = setInterval(() => load(true), 8000)
})
onHide(() => clearInterval(timer))
onUnload(() => clearInterval(timer))
</script>

<template>
  <view class="page-pad service-page">
    <view class="topline"><view><view class="eyebrow">邻里服务</view><view class="page-title">在线客服</view></view><view class="online" :class="{ offline: !!error }"><view class="online-dot"></view> {{ error ? '连接异常' : '在线' }}</view></view>
    <view class="hint">关于订单、自提、配送和售后的消息都会保存在这里。</view>
    <view v-if="error" class="error-line">{{ error }}<button @click="load()">重新加载</button></view>
    <view class="chat glass">
      <scroll-view scroll-y class="messages" :scroll-into-view="scrollTarget" scroll-with-animation>
        <view v-if="loading" class="empty">正在连接客服…</view>
        <view v-else-if="!error && !conversation?.messages?.length" class="empty">你好，有什么可以帮你？发一条消息开始咨询吧。</view>
        <view v-for="message in conversation?.messages || []" :id="'msg-' + message.id" :key="message.id" :class="['message', message.senderType === 'MEMBER' ? 'mine' : '']">
          <view class="bubble">{{ message.content }}</view><text>{{ message.senderType === 'ADMIN' ? '客服' : '我' }} · {{ time(message.createdAt) }}</text>
        </view>
      </scroll-view>
      <view class="composer"><textarea v-model="content" maxlength="2000" auto-height placeholder="输入消息…" /><button :disabled="sending" @click="send">{{ sending ? '发送中' : '发送' }}</button></view>
    </view>
  </view>
</template>

<style>
.service-page { padding-bottom: 34rpx; }
.topline { display: flex; align-items: flex-start; justify-content: space-between; }
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.online { margin-top: 16rpx; display: flex; align-items: center; gap: 8rpx; color: #4e8d63; font-size: 20rpx; }
.online-dot { width: 10rpx; height: 10rpx; border-radius: 50%; background: #4e9f64; }
.online.offline { color: #9f3f32; }
.online.offline .online-dot { background: #c65d4b; }
.error-line { margin-top: 16rpx; padding: 18rpx 22rpx; border-radius: 22rpx; background: rgba(163,59,47,.12); color: #9f3f32; font-size: 21rpx; }
.error-line button { min-height: 54rpx; margin-left: 14rpx; padding: 0 18rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 19rpx; }
.hint { margin-top: 10rpx; color: #7d685e; font-size: 21rpx; }
.chat { margin-top: 24rpx; padding: 20rpx; }
.messages { height: 880rpx; }
.message { margin-bottom: 20rpx; display: flex; flex-direction: column; align-items: flex-start; gap: 7rpx; }
.message.mine { align-items: flex-end; }
.bubble { max-width: 80%; padding: 18rpx 22rpx; border-radius: 8rpx 24rpx 24rpx 24rpx; background: rgba(255,255,255,.62); font-size: 23rpx; line-height: 1.6; }
.mine .bubble { border-radius: 24rpx 8rpx 24rpx 24rpx; background: rgba(196,91,60,.15); }
.message text { color: #9b887e; font-size: 17rpx; }
.empty { padding: 80rpx 30rpx; color: #7d685e; text-align: center; font-size: 22rpx; line-height: 1.7; }
.composer { padding-top: 16rpx; display: grid; grid-template-columns: 1fr 120rpx; align-items: end; gap: 12rpx; border-top: 1rpx solid rgba(255,255,255,.45); }
.composer textarea { min-height: 82rpx; max-height: 200rpx; padding: 18rpx; border-radius: 20rpx; background: rgba(255,255,255,.48); font-size: 22rpx; }
.composer button { min-height: 78rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 22rpx; }
</style>
