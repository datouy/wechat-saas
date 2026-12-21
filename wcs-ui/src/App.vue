<script setup lang="ts">
import { onErrorCaptured, ref } from 'vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'

const crashed = ref(false)
const reloadPage = () => window.location.reload()
const goHome = () => window.location.assign('/')

onErrorCaptured((error, _instance, info) => {
  console.error('[界面错误]', info, error)
  crashed.value = true
  return false
})
</script>

<template>
  <div class="glass-bg" aria-hidden="true"></div>
  <el-config-provider :locale="zhCn">
    <div v-if="crashed" class="fatal-panel glass-card" role="alert">
      <span>!</span>
      <p class="eyebrow">界面恢复</p>
      <h2>当前页面暂时无法显示</h2>
      <p>已保存的数据不会受影响。可以重新加载页面，或返回工作台继续操作。</p>
      <div>
        <button type="button" class="button primary" @click="reloadPage">重新加载</button>
        <button type="button" class="button secondary" @click="goHome">返回工作台</button>
      </div>
    </div>
    <router-view v-else />
  </el-config-provider>
</template>

<style scoped>
.fatal-panel { width: min(520px, calc(100% - 32px)); margin: 12vh auto 0; padding: 36px; text-align: center; }
.fatal-panel > span { width: 48px; height: 48px; display: grid; place-items: center; margin: 0 auto 16px; border-radius: 50%; background: rgba(159, 63, 50, .12); color: #9f3f32; font-size: 24px; font-weight: 800; }
.fatal-panel h2 { margin: 4px 0 8px; }
.fatal-panel p:not(.eyebrow) { color: var(--muted); line-height: 1.7; }
.fatal-panel div { display: flex; justify-content: center; flex-wrap: wrap; gap: 10px; margin-top: 22px; }
</style>

