<script setup>
import { onShow } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'
import { api } from '../../api/client'
import { formatDateTime } from '../../utils/datetime'
import { label } from '../../utils/labels'

const services = ref([])
const appointments = ref([])
const slots = ref([])
const selectedServiceId = ref(null)
const selectedSlot = ref('')
const note = ref('')
const selectedDate = ref(todayString())
const loading = ref(true)
const slotLoading = ref(false)
const submitting = ref(false)
const error = ref('')
const cancellingId = ref(null)

const selectedService = computed(() => services.value.find(item => item.id === selectedServiceId.value) || null)

function todayString() {
  const date = new Date()
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function money(cents) {
  const amount = Number(cents || 0) / 100
  return amount > 0 ? '¥' + amount.toFixed(2) : '免费'
}

function time(value) {
  return formatDateTime(value)
}

async function load() {
  if (!uni.getStorageSync('wechat_saas_token')) {
    uni.navigateTo({ url: '/pages/login/login' })
    return
  }
  loading.value = true
  error.value = ''
  try {
    const [serviceRows, appointmentRows] = await Promise.all([api.appointmentServices(), api.appointments()])
    services.value = serviceRows || []
    appointments.value = appointmentRows || []
    if (selectedServiceId.value && !services.value.some(item => item.id === selectedServiceId.value)) {
      selectedServiceId.value = null
      slots.value = []
    }
  } catch (err) {
    error.value = err && err.message ? err.message : '预约信息加载失败'
  } finally {
    loading.value = false
  }
}

async function chooseService(service) {
  selectedServiceId.value = service.id
  selectedSlot.value = ''
  await loadSlots()
}

async function loadSlots() {
  if (!selectedServiceId.value) return
  slotLoading.value = true
  selectedSlot.value = ''
  try {
    slots.value = await api.appointmentSlots(selectedServiceId.value, selectedDate.value) || []
  } catch (err) {
    slots.value = []
    uni.showToast({ title: err && err.message ? err.message : '可约时段加载失败', icon: 'none' })
  } finally {
    slotLoading.value = false
  }
}

function changeDate(event) {
  selectedDate.value = event.detail.value
  loadSlots()
}

function chooseSlot(slot) {
  if (slot.available <= 0) return
  selectedSlot.value = slot.slot
}

async function submit() {
  if (!selectedServiceId.value) {
    uni.showToast({ title: '请先选择服务', icon: 'none' })
    return
  }
  if (!selectedSlot.value) {
    uni.showToast({ title: '请选择预约时段', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    await api.bookAppointment({
      serviceId: selectedServiceId.value,
      date: selectedDate.value,
      slot: selectedSlot.value,
      note: note.value.trim()
    })
    uni.showToast({ title: '预约成功', icon: 'success' })
    selectedSlot.value = ''
    note.value = ''
    await Promise.all([loadSlots(), load()])
  } catch (err) {
    uni.showToast({ title: err && err.message ? err.message : '预约失败', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

function confirmCancel() {
  return new Promise(resolve => {
    uni.showModal({
      title: '取消预约',
      content: '确定取消这次服务预约吗？',
      confirmText: '取消预约',
      confirmColor: '#9f3f32',
      success(result) { resolve(result.confirm) },
      fail() { resolve(false) }
    })
  })
}

async function cancel(item) {
  if (cancellingId.value || !(await confirmCancel())) return
  cancellingId.value = item.id
  try {
    await api.cancelAppointment(item.id)
    uni.showToast({ title: '预约已取消', icon: 'success' })
    await load()
    if (selectedServiceId.value) await loadSlots()
  } catch (err) {
    uni.showToast({ title: err && err.message ? err.message : '取消失败', icon: 'none' })
  } finally {
    cancellingId.value = null
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad appointment-page">
    <view class="page-head">
      <text class="eyebrow">预约服务</text>
      <view class="page-title">预约服务</view>
      <view class="page-copy">选择服务、日期与空闲时段，到店后出示预约记录即可。</view>
    </view>

    <view v-if="error" class="error-line">{{ error }}</view>
    <view v-if="loading" class="loading glass">正在查看可预约服务…</view>

    <template v-else>
      <view v-if="services.length" class="service-list">
        <view
          v-for="service in services"
          :key="service.id"
          class="service-card glass"
          :class="{ selected: selectedServiceId === service.id }"
          @click="chooseService(service)"
        >
          <view class="service-top">
            <view class="service-mark">{{ service.name.slice(0, 1) }}</view>
            <view class="service-main">
              <view class="service-name">{{ service.name }}</view>
              <view class="service-meta">{{ service.durationMinutes }} 分钟 · 每时段 {{ service.capacityPerSlot }} 人</view>
            </view>
            <text class="pill">{{ money(service.priceCent) }}</text>
          </view>
          <view class="slot-preview">
            <text v-for="slot in service.slots.slice(0, 4)" :key="slot">{{ slot }}</text>
            <text v-if="service.slots.length > 4">+{{ service.slots.length - 4 }}</text>
          </view>
          <view class="select-hint">{{ selectedServiceId === service.id ? '已选择，请在下方选择时段' : '点击选择此服务 →' }}</view>
        </view>
      </view>
      <view v-else class="loading glass">暂无开放预约的服务。</view>

      <view v-if="selectedService" class="booking glass">
        <view class="booking-head">
          <view>
            <text class="eyebrow">选择时段</text>
            <view class="booking-title">{{ selectedService.name }}</view>
          </view>
          <text class="muted">{{ money(selectedService.priceCent) }}</text>
        </view>

        <picker mode="date" :value="selectedDate" :start="todayString()" @change="changeDate">
          <view class="picker-row"><text>预约日期</text><text>{{ selectedDate }} ›</text></view>
        </picker>

        <view class="slot-title">可预约时段</view>
        <view v-if="slotLoading" class="slot-loading">正在查询余量…</view>
        <view v-else-if="slots.length" class="slot-grid">
          <button
            v-for="slot in slots"
            :key="slot.slot"
            type="button"
            class="slot-button"
            :class="{ active: selectedSlot === slot.slot }"
            :disabled="slot.available <= 0"
            @click="chooseSlot(slot)"
          >
            <text>{{ slot.slot }}</text>
            <text class="slot-availability">{{ slot.available > 0 ? `余 ${slot.available}` : '已满' }}</text>
          </button>
        </view>
        <view v-else class="slot-loading">当天暂无可预约时段</view>

        <textarea v-model="note" class="note-input" maxlength="100" placeholder="补充说明（选填）" />
        <button class="submit-button" :disabled="submitting || !selectedSlot" @click="submit">{{ submitting ? '正在预约…' : '确认预约' }}</button>
      </view>

      <view class="section-head">
        <view><text class="eyebrow">我的预约</text><view class="section-title">预约记录</view></view>
        <text class="muted">{{ appointments.length }} 条</text>
      </view>
      <view v-if="appointments.length" class="appointment-list">
        <view v-for="item in appointments" :key="item.id" class="appointment-card glass">
          <view class="appointment-top">
            <view><view class="appointment-name">{{ item.serviceName }}</view><view class="appointment-time">{{ item.appointmentDate }} · {{ item.slot }}</view></view>
            <text class="pill" :class="item.status.toLowerCase()">{{ label('appointmentStatus', item.status, '已预约') }}</text>
          </view>
          <view v-if="item.note" class="appointment-note">{{ item.note }}</view>
          <view class="appointment-foot">
            <text>创建于 {{ time(item.createdAt) }}</text>
            <text v-if="item.status === 'BOOKED' && cancellingId !== item.id" class="cancel-link" @click="cancel(item)">取消预约</text>
            <text v-else-if="cancellingId === item.id" class="cancel-link">正在取消…</text>
          </view>
        </view>
      </view>
      <view v-else-if="!loading" class="loading glass">还没有预约记录。</view>
    </template>
  </view>
</template>

<style>
.appointment-page { display: grid; gap: 22rpx; }
.page-head { padding: 12rpx 4rpx 4rpx; }
.page-title { margin-top: 6rpx; font-family: Georgia, "Songti SC", serif; font-size: 54rpx; }
.page-copy { margin-top: 10rpx; color: #7d685e; font-size: 22rpx; line-height: 1.7; }
.loading, .error-line { padding: 34rpx; border-radius: 24rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.error-line { background: rgba(163,59,47,.12); color: #9f3f32; }
.service-list, .appointment-list { display: grid; gap: 16rpx; }
.service-card { padding: 26rpx; transition: transform .18s ease, border-color .18s ease; }
.service-card.selected { border-color: rgba(196,91,60,.72); box-shadow: 0 24rpx 64rpx rgba(156,70,44,.18); }
.service-top { display: flex; align-items: center; gap: 18rpx; }
.service-mark { width: 72rpx; height: 72rpx; flex: 0 0 auto; display: grid; place-items: center; border-radius: 22rpx; background: rgba(196,91,60,.15); color: #a7462e; font-family: Georgia, serif; font-size: 30rpx; }
.service-main { flex: 1; min-width: 0; }
.service-name { font-size: 28rpx; font-weight: 700; }
.service-meta { margin-top: 6rpx; color: #7d685e; font-size: 20rpx; }
.slot-preview { margin-top: 18rpx; display: flex; flex-wrap: wrap; gap: 10rpx; }
.slot-preview text { padding: 8rpx 14rpx; border-radius: 999rpx; background: rgba(255,255,255,.42); color: #7d685e; font-size: 19rpx; }
.select-hint { margin-top: 16rpx; color: #a7462e; font-size: 20rpx; }
.booking { padding: 28rpx; display: grid; gap: 22rpx; }
.booking-head, .appointment-top, .appointment-foot, .section-head { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; }
.booking-title { margin-top: 5rpx; font-family: Georgia, "Songti SC", serif; font-size: 38rpx; }
.picker-row { min-height: 76rpx; padding: 0 22rpx; display: flex; align-items: center; justify-content: space-between; border-radius: 18rpx; background: rgba(255,255,255,.46); font-size: 22rpx; }
.picker-row text:last-child { color: #a7462e; }
.slot-title { font-size: 22rpx; font-weight: 700; }
.slot-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12rpx; }
.slot-button { min-height: 92rpx; margin: 0; padding: 12rpx; display: grid; place-items: center; gap: 4rpx; border-radius: 20rpx; background: rgba(255,255,255,.44); color: #2b1f1a; font-size: 23rpx; }
.slot-availability { color: #7d685e; font-size: 18rpx; }
.slot-button.active { background: #c45b3c; color: #fff; }
.slot-button.active .slot-availability { color: rgba(255,255,255,.78); }
.slot-button[disabled] { opacity: .38; }
.slot-loading { padding: 28rpx; border-radius: 20rpx; background: rgba(255,255,255,.3); text-align: center; color: #7d685e; font-size: 21rpx; }
.note-input { width: 100%; min-height: 140rpx; padding: 20rpx 22rpx; border-radius: 20rpx; background: rgba(255,255,255,.46); font-size: 22rpx; }
.submit-button { min-height: 82rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 24rpx; }
.submit-button[disabled] { opacity: .45; }
.section-head { margin-top: 12rpx; }
.section-title { margin-top: 5rpx; font-family: Georgia, "Songti SC", serif; font-size: 38rpx; }
.appointment-card { padding: 24rpx; }
.appointment-name { font-size: 26rpx; font-weight: 700; }
.appointment-time { margin-top: 6rpx; color: #a7462e; font-size: 22rpx; }
.appointment-note { margin-top: 16rpx; padding: 16rpx; border-radius: 18rpx; background: rgba(255,255,255,.34); color: #7d685e; font-size: 21rpx; }
.appointment-foot { margin-top: 18rpx; color: #7d685e; font-size: 19rpx; }
.cancel-link { color: #9f3f32; }
.pill.cancelled { background: rgba(43,31,26,.08); color: #7d685e; }
.pill.completed { background: rgba(78,159,100,.14); color: #397a4c; }
</style>
