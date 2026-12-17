<script setup>
import { onShow } from '@dcloudio/uni-app'
import { reactive, ref } from 'vue'
import { api } from '../../api/client'

const rows = ref([])
const loading = ref(true)
const submitting = ref(false)
const error = ref('')
const form = reactive({ receiverName: '', phone: '', province: '', city: '', district: '', detail: '', isDefault: false })

async function load(showLoading = true) {
  if (showLoading) loading.value = true
  error.value = ''
  try {
    rows.value = await api.addresses() || []
  } catch (err) {
    if (showLoading) error.value = err.message || '地址加载失败'
    else throw err
  } finally {
    if (showLoading) loading.value = false
  }
}

async function create() {
  if (submitting.value) return
  const receiverName = form.receiverName.trim()
  const phone = form.phone.trim()
  const detail = form.detail.trim()
  if (!receiverName || !phone || !detail) {
    uni.showToast({ title: '请填写收货人、电话和详细地址', icon: 'none' }); return
  }
  if (!/^1[3-9]\d{9}$/.test(phone)) {
    uni.showToast({ title: '请输入正确的 11 位手机号', icon: 'none' }); return
  }
  submitting.value = true
  try {
    await api.createAddress({
      receiverName,
      phone,
      province: form.province.trim(),
      city: form.city.trim(),
      district: form.district.trim(),
      detail,
      isDefault: form.isDefault
    })
    uni.showToast({ title: '地址已保存', icon: 'success' })
    Object.assign(form, { receiverName: '', phone: '', province: '', city: '', district: '', detail: '', isDefault: false })
    await load(false)
  } catch (err) {
    uni.showToast({ title: err.message || '地址保存失败', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="page-title">收货地址</view>
    <view class="page-note">保存常用收货地址，结算时可快速选择。</view>
    <view v-if="loading" class="state glass">正在加载地址…</view>
    <view v-else-if="error" class="state glass error">{{ error }}<view><button class="retry" @click="load()">重新加载</button></view></view>
    <view v-else-if="!rows.length" class="state glass">还没有收货地址，先在下方添加一个吧。</view>
    <view class="list">
      <view v-for="item in rows" :key="item.id" class="item glass">
        <view class="name">{{ item.receiverName }} · {{ item.phone }}</view>
        <view class="muted">{{ item.province }}{{ item.city }}{{ item.district }}{{ item.detail }}</view>
        <text v-if="item.isDefault" class="pill">默认</text>
      </view>
    </view>
    <view class="form glass">
      <view class="section-label">新增地址</view>
      <input v-model="form.receiverName" maxlength="40" placeholder="收货人" />
      <input v-model="form.phone" type="number" maxlength="11" placeholder="手机号" />
      <input v-model="form.province" maxlength="40" placeholder="省" />
      <input v-model="form.city" maxlength="40" placeholder="市" />
      <input v-model="form.district" maxlength="40" placeholder="区/县" />
      <input v-model="form.detail" maxlength="200" placeholder="详细地址" />
      <view class="switch-row"><view><view class="switch-label">设为默认地址</view><view class="switch-hint">结算时优先使用</view></view><switch :checked="form.isDefault" color="#c45b3c" @change="form.isDefault = $event.detail.value" /></view>
      <button :disabled="submitting" @click="create">{{ submitting ? '正在保存…' : '保存地址' }}</button>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.page-note { margin-top: 8rpx; color: #7d685e; font-size: 21rpx; }
.state { margin-top: 22rpx; padding: 36rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.state.error { color: #9f3f32; background: rgba(163,59,47,.12); }
.retry { margin-top: 20rpx; min-height: 64rpx; padding: 0 24rpx; border-radius: 999rpx; background: rgba(255,255,255,.56); color: #9f3f32; font-size: 21rpx; }
.list { margin-top: 24rpx; display: grid; gap: 14rpx; }
.item { padding: 24rpx; }
.name { font-weight: 700; }
.muted { margin-top: 8rpx; color: #7d685e; font-size: 22rpx; }
.pill { margin-top: 12rpx; }
.form { margin-top: 26rpx; padding: 26rpx; display: grid; gap: 14rpx; }
.section-label { font-weight: 700; }
.form input { min-height: 72rpx; padding: 0 18rpx; border-radius: 18rpx; background: rgba(255,255,255,.46); }
.form button { min-height: 76rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; }
.form button[disabled] { opacity: .45; }
.switch-row { min-height: 76rpx; padding: 0 6rpx; display: flex; align-items: center; justify-content: space-between; gap: 16rpx; }
.switch-label { font-size: 23rpx; font-weight: 700; }
.switch-hint { margin-top: 4rpx; color: #7d685e; font-size: 19rpx; }
</style>
