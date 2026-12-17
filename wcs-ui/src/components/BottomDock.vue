<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../store/auth'
import { canAccessNavigation, PLATFORM_NAVIGATION, visibleNavigation } from '../utils/navigation'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const dockPaths = ['/dashboard', '/products', '/orders', '/operations', '/staff-verify', '/members', '/settings', '/audit']
const items = computed(() => {
  if (auth.user?.role === 'PLATFORM_ADMIN') return PLATFORM_NAVIGATION
  return visibleNavigation(auth.user)
    .filter(item => dockPaths.includes(item.path) && canAccessNavigation(auth.user, item))
    .slice(0, 6)
})

function fullscreen() {
  if (document.fullscreenElement) {
    document.exitFullscreen?.()
  } else {
    document.documentElement.requestFullscreen?.()
  }
}
</script>

<template>
  <nav class="bottom-dock" aria-label="快速导航">
    <button
      v-for="item in items"
      :key="item.path"
      type="button"
      class="dock-item"
      :class="{ active: route.path === item.path }"
      :data-label="item.label"
      @click="router.push(item.path)"
    >
      <span>{{ item.icon }}</span>
    </button>
    <button type="button" class="dock-item" data-label="全屏" @click="fullscreen"><span>⛶</span></button>
  </nav>
</template>

