<script setup lang="ts">
import { computed } from 'vue'
import { useAuthStore } from '../store/auth'

const auth = useAuthStore()
const home = computed(() => auth.user?.role === 'PLATFORM_ADMIN' ? '/platform/tenants' : '/dashboard')
</script>

<template>
  <section class="not-found glass-card">
    <span class="not-found-code">404</span>
    <p class="eyebrow">页面走丢了</p>
    <h2>没有找到这个页面</h2>
    <p>链接可能已经变更，或者当前账号没有可用的入口。</p>
    <div class="not-found-actions">
      <router-link class="button primary" :to="home">返回工作台</router-link>
      <button type="button" class="button secondary" @click="$router.back()">返回上一页</button>
    </div>
  </section>
</template>

<style scoped>
.not-found { min-height: 420px; display: grid; place-content: center; justify-items: center; padding: 50px 24px; text-align: center; }
.not-found-code { font: 700 78px/1 Georgia, "Songti SC", serif; color: rgba(196, 91, 60, .2); letter-spacing: -.06em; }
.not-found h2 { margin: 4px 0 8px; font-size: 26px; }
.not-found > p:not(.eyebrow) { margin: 0; color: var(--muted); }
.not-found-actions { display: flex; flex-wrap: wrap; justify-content: center; gap: 10px; margin-top: 24px; }
</style>
