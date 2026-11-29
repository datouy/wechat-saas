<script setup>
import { onShow } from '@dcloudio/uni-app'
import { reactive, ref } from 'vue'
import { api } from '../../api/client'

const rows = ref([])
const form = reactive({ receiverName: '', phone: '', province: '', city: '', district: '', detail: '', isDefault: false })

async function load() {
  rows.value = await api.addresses()
}

async function create() {
  if (!form.receiverName || !form.phone || !form.detail) {
    uni.showToast({ title: '请填写收货人、电话和详细地址', icon: 'none' }); return
  }
  await api.createAddress({ ...form })
  Object.assign(form, { receiverName: '', phone: '', province: '', city: '', district: '', detail: '', isDefault: false })
  await load()
}

onShow(load)
</script>

<template>
  <view class="page-pad">
    <view class="page-title">收货地址</view>
    <view class="list">
      <view v-for="item in rows" :key="item.id" class="item glass">
        <view class="name">{{ item.receiverName }} · {{ item.phone }}</view>
        <view class="muted">{{ item.province }}{{ item.city }}{{ item.district }}{{ item.detail }}</view>
        <text v-if="item.isDefault" class="pill">默认</text>
      </view>
    </view>
    <view class="form glass">
      <view class="section-label">新增地址</view>
      <input v-model="form.receiverName" placeholder="收货人" />
      <input v-model="form.phone" placeholder="手机号" />
      <input v-model="form.province" placeholder="省" />
      <input v-model="form.city" placeholder="市" />
      <input v-model="form.district" placeholder="区/县" />
      <input v-model="form.detail" placeholder="详细地址" />
      <button @click="create">保存地址</button>
    </view>
  </view>
</template>

<style>
.page-title { font-family: Georgia, "Songti SC", serif; font-size: 50rpx; }
.list { margin-top: 24rpx; display: grid; gap: 14rpx; }
.item { padding: 24rpx; }
.name { font-weight: 700; }
.muted { margin-top: 8rpx; color: #7d685e; font-size: 22rpx; }
.pill { margin-top: 12rpx; }
.form { margin-top: 26rpx; padding: 26rpx; display: grid; gap: 14rpx; }
.section-label { font-weight: 700; }
.form input { min-height: 72rpx; padding: 0 18rpx; border-radius: 18rpx; background: rgba(255,255,255,.46); }
.form button { min-height: 76rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; }
</style>
