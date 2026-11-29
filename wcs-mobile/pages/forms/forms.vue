<script setup>
import { onShow } from '@dcloudio/uni-app'
import { nextTick, ref } from 'vue'
import { api } from '../../api/client'

const forms = ref([])
const answers = ref({})
const activeForm = ref(null)
const loading = ref(true)
const submitting = ref(false)
const error = ref('')

function time(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

async function load() {
  if (!uni.getStorageSync('wechat_saas_token')) {
    uni.navigateTo({ url: '/pages/login/login' })
    return
  }
  loading.value = true
  error.value = ''
  try {
    forms.value = await api.forms() || []
    if (activeForm.value && !forms.value.some(item => item.id === activeForm.value.id)) closeForm()
  } catch (err) {
    error.value = err && err.message ? err.message : '问卷加载失败'
  } finally {
    loading.value = false
  }
}

async function openForm(form) {
  try {
    activeForm.value = await api.form(form.id)
    answers.value = {}
    nextTick(() => uni.pageScrollTo({ selector: '#form-editor', duration: 260 }))
  } catch (err) {
    uni.showToast({ title: err && err.message ? err.message : '问卷加载失败', icon: 'none' })
  }
}

function closeForm() {
  activeForm.value = null
  answers.value = {}
}

function optionSelected(field, option) {
  const value = answers.value[field.id]
  return field.type === 'checkbox' ? Array.isArray(value) && value.includes(option) : value === option
}

function toggleOption(field, option) {
  if (field.type === 'checkbox') {
    const current = Array.isArray(answers.value[field.id]) ? [...answers.value[field.id]] : []
    const index = current.indexOf(option)
    if (index >= 0) current.splice(index, 1)
    else current.push(option)
    answers.value[field.id] = current
    return
  }
  answers.value[field.id] = option
}

function isEmpty(value) {
  return value === undefined || value === null || String(value).trim() === ''
    || (Array.isArray(value) && value.length === 0)
}

async function submit() {
  if (!activeForm.value) return
  const missing = activeForm.value.fields.find(field => field.required && isEmpty(answers.value[field.id]))
  if (missing) {
    uni.showToast({ title: `请填写：${missing.label}`, icon: 'none' })
    return
  }
  submitting.value = true
  try {
    await api.submitForm(activeForm.value.id, answers.value)
    uni.showToast({ title: '提交成功', icon: 'success' })
    closeForm()
    await load()
  } catch (err) {
    uni.showToast({ title: err && err.message ? err.message : '提交失败', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

onShow(load)
</script>

<template>
  <view class="page-pad form-page">
    <view class="page-head">
      <text class="eyebrow">COMMUNITY VOICE</text>
      <view class="page-title">问卷反馈</view>
      <view class="page-copy">把需求、建议和社区体验告诉我们。每份问卷每个账号限提交一次。</view>
    </view>

    <view v-if="error" class="error-line">{{ error }}</view>
    <view v-if="loading" class="loading glass">正在收集社区里的新问题…</view>

    <template v-else>
      <view v-if="forms.length" class="form-list">
        <view v-for="formItem in forms" :key="formItem.id" class="form-card glass" :class="{ active: activeForm && activeForm.id === formItem.id }">
          <view class="form-card-top">
            <view>
              <view class="form-name">{{ formItem.title }}</view>
              <view class="form-meta">{{ formItem.fields.length }} 个问题 · {{ time(formItem.createdAt) }}</view>
            </view>
            <text class="pill">开放中</text>
          </view>
          <view class="form-desc">{{ formItem.description || '填写这份问卷，帮助社区把服务做得更贴近日常。' }}</view>
          <button class="open-button" @click="openForm(formItem)">{{ activeForm && activeForm.id === formItem.id ? '继续填写' : '开始填写' }} →</button>
        </view>
      </view>
      <view v-else class="loading glass">当前没有开放中的问卷。</view>

      <view v-if="activeForm" id="form-editor" class="editor glass">
        <view class="editor-head">
          <view>
            <text class="eyebrow">FORM IN PROGRESS</text>
            <view class="editor-title">{{ activeForm.title }}</view>
          </view>
          <text class="close-link" @click="closeForm">收起</text>
        </view>
        <view v-if="activeForm.description" class="editor-desc">{{ activeForm.description }}</view>

        <view v-for="(field, index) in activeForm.fields" :key="field.id" class="field-block">
          <view class="field-label">
            <text>{{ index + 1 }}. {{ field.label }}</text>
            <text v-if="field.required" class="required">必填</text>
          </view>

          <textarea
            v-if="field.type === 'textarea'"
            v-model="answers[field.id]"
            class="field-textarea"
            maxlength="1000"
            placeholder="请填写你的回答"
          />
          <input
            v-else-if="field.type === 'text'"
            v-model="answers[field.id]"
            class="field-input"
            maxlength="300"
            placeholder="请填写你的回答"
          />
          <input
            v-else-if="field.type === 'number'"
            v-model="answers[field.id]"
            class="field-input"
            type="number"
            placeholder="请输入数字"
          />
          <view v-else-if="field.type === 'radio' || field.type === 'checkbox'" class="option-list">
            <view
              v-for="option in field.options"
              :key="option"
              class="option-item"
              :class="{ selected: optionSelected(field, option) }"
              @click="toggleOption(field, option)"
            >
              <text class="option-mark">{{ optionSelected(field, option) ? '✓' : '' }}</text>
              <text>{{ option }}</text>
            </view>
            <text v-if="!field.options.length" class="muted">该题暂未配置选项</text>
          </view>
          <view v-else-if="field.type === 'rating'" class="rating-list">
            <text
              v-for="score in 5"
              :key="score"
              class="rating-item"
              :class="{ selected: Number(answers[field.id]) >= score }"
              @click="answers[field.id] = score"
            >{{ score }}</text>
          </view>
          <input
            v-else
            v-model="answers[field.id]"
            class="field-input"
            maxlength="300"
            placeholder="请填写你的回答"
          />
        </view>

        <button class="submit-button" :disabled="submitting" @click="submit">{{ submitting ? '正在提交…' : '提交问卷' }}</button>
      </view>
    </template>
  </view>
</template>

<style>
.form-page { display: grid; gap: 22rpx; }
.page-head { padding: 12rpx 4rpx 4rpx; }
.page-title { margin-top: 6rpx; font-family: Georgia, "Songti SC", serif; font-size: 54rpx; }
.page-copy { margin-top: 10rpx; color: #7d685e; font-size: 22rpx; line-height: 1.7; }
.loading, .error-line { padding: 34rpx; border-radius: 24rpx; text-align: center; color: #7d685e; font-size: 22rpx; }
.error-line { background: rgba(163,59,47,.12); color: #9f3f32; }
.form-list { display: grid; gap: 16rpx; }
.form-card { padding: 26rpx; transition: border-color .18s ease; }
.form-card.active { border-color: rgba(196,91,60,.72); }
.form-card-top, .editor-head, .field-label { display: flex; align-items: flex-start; justify-content: space-between; gap: 16rpx; }
.form-name { font-size: 29rpx; font-weight: 700; }
.form-meta { margin-top: 6rpx; color: #7d685e; font-size: 19rpx; }
.form-desc, .editor-desc { margin-top: 16rpx; color: #7d685e; font-size: 21rpx; line-height: 1.7; }
.open-button { min-height: 64rpx; margin: 20rpx 0 0; padding: 0 22rpx; border-radius: 999rpx; background: rgba(255,255,255,.5); color: #a7462e; font-size: 21rpx; }
.editor { padding: 28rpx; display: grid; gap: 28rpx; scroll-margin-top: 30rpx; }
.editor-title { margin-top: 5rpx; font-family: Georgia, "Songti SC", serif; font-size: 40rpx; }
.close-link { padding-top: 8rpx; color: #a7462e; font-size: 21rpx; }
.field-block { padding-top: 24rpx; display: grid; gap: 14rpx; border-top: 1rpx solid rgba(255,255,255,.46); }
.field-label { color: #2b1f1a; font-size: 23rpx; font-weight: 700; }
.required { flex: 0 0 auto; padding: 5rpx 10rpx; border-radius: 999rpx; background: rgba(196,91,60,.12); color: #a7462e; font-size: 17rpx; font-weight: 500; }
.field-input, .field-textarea { width: 100%; padding: 20rpx 22rpx; border-radius: 20rpx; background: rgba(255,255,255,.46); font-size: 22rpx; }
.field-input { min-height: 78rpx; }
.field-textarea { min-height: 150rpx; }
.option-list { display: grid; gap: 10rpx; }
.option-item { min-height: 72rpx; padding: 0 20rpx; display: flex; align-items: center; gap: 14rpx; border: 1rpx solid rgba(255,255,255,.56); border-radius: 18rpx; background: rgba(255,255,255,.36); font-size: 21rpx; }
.option-item.selected { border-color: rgba(196,91,60,.48); background: rgba(196,91,60,.12); color: #8e3c29; }
.option-mark { width: 34rpx; height: 34rpx; display: grid; place-items: center; border-radius: 50%; background: rgba(255,255,255,.62); color: #a7462e; font-size: 18rpx; }
.rating-list { display: flex; gap: 12rpx; }
.rating-item { width: 70rpx; height: 70rpx; display: grid; place-items: center; border-radius: 20rpx; background: rgba(255,255,255,.42); color: #7d685e; font-family: Georgia, serif; font-size: 26rpx; }
.rating-item.selected { background: #c45b3c; color: #fff; }
.submit-button { min-height: 84rpx; border-radius: 999rpx; background: #c45b3c; color: #fff; font-size: 24rpx; }
.submit-button[disabled] { opacity: .45; }
</style>
