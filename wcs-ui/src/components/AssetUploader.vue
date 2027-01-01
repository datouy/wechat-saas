<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'

const props = withDefaults(defineProps<{
  modelValue: string
  label?: string
  accept?: string
  visibility?: 'PUBLIC' | 'PRIVATE'
}>(), {
  label: '上传图片',
  accept: 'image/jpeg,image/png,image/webp,image/gif',
  visibility: 'PUBLIC'
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const input = ref<HTMLInputElement | null>(null)
const uploading = ref(false)

async function choose(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  target.value = ''
  if (!file) return
  uploading.value = true
  try {
    const asset = await api.uploadAsset(file, props.visibility)
    emit('update:modelValue', asset.url)
    ElMessage.success('素材已上传')
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '上传失败')
  } finally {
    uploading.value = false
  }
}
</script>

<template>
  <div class="asset-uploader">
    <div class="asset-preview" :class="{ empty: !modelValue }">
      <img v-if="modelValue && accept.includes('image')" :src="modelValue" alt="素材预览" />
      <span v-else>{{ modelValue ? '已选择文件' : '暂无图片' }}</span>
    </div>
    <div class="asset-actions">
      <input ref="input" type="file" :accept="accept" hidden @change="choose" />
      <button class="button small" type="button" :disabled="uploading" @click="input?.click()">{{ uploading ? '上传中…' : props.label }}</button>
      <button v-if="modelValue" class="text-link danger" type="button" @click="emit('update:modelValue', '')">移除</button>
    </div>
  </div>
</template>

<style scoped>
.asset-uploader { width: 100%; display: grid; gap: 8px; }
.asset-preview { height: 104px; overflow: hidden; display: grid; place-items: center; border: 1px dashed rgba(43,31,26,.18); border-radius: 14px; background: rgba(255,255,255,.28); color: var(--muted); font-size: 11px; }
.asset-preview img { width: 100%; height: 100%; object-fit: cover; }
.asset-actions { display: flex; align-items: center; gap: 12px; }
.danger { color: #9f3f32; }
</style>
