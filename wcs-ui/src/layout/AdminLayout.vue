<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import CommandPalette from '../components/CommandPalette.vue'
import BottomDock from '../components/BottomDock.vue'
import { useAuthStore } from '../store/auth'
import { roleLabel } from '../utils/labels'
import { visibleNavigation } from '../utils/navigation'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const palette = ref<InstanceType<typeof CommandPalette> | null>(null)

const isPlatformAdmin = computed(() => auth.user?.role === 'PLATFORM_ADMIN')
const nav = computed(() => visibleNavigation(auth.user))
const title = computed(() => String(route.meta.title || '经营台'))
const shortcutLabel = /Mac|iPhone|iPad|iPod/.test(`${navigator.platform || ''} ${navigator.userAgent || ''}`) ? '⌘K 搜索' : 'Ctrl K 搜索'

function logout() {
  auth.logout()
  router.push('/login')
}

</script>

<template>
  <div class="admin-shell">
    <aside class="admin-sidebar">
      <div class="admin-brand">
        <span class="brand-orb">邻</span>
        <div>
          <strong>{{ isPlatformAdmin ? '邻里团 SaaS' : '邻里团' }}</strong>
          <small>{{ isPlatformAdmin ? '平台控制台' : (auth.tenant?.name || '社区经营台') }}</small>
        </div>
      </div>
      <nav class="admin-nav">
        <router-link v-for="item in nav" :key="item.path" :to="item.path" class="admin-nav-link" active-class="active">
          <span class="nav-icon">{{ item.icon }}</span>
          <span>{{ item.label }}</span>
        </router-link>
      </nav>
      <div class="admin-user">
        <div class="avatar">{{ auth.user?.displayName?.slice(0, 1) || '邻' }}</div>
        <div>
          <strong>{{ auth.user?.displayName || '经营管理员' }}</strong>
          <small>{{ roleLabel(auth.user?.role || 'OWNER') }}</small>
        </div>
        <button type="button" class="text-link" @click="logout">退出</button>
      </div>
    </aside>
    <main class="admin-main">
      <header class="admin-topbar">
        <div>
          <p class="eyebrow">{{ isPlatformAdmin ? '平台运营控制台' : '社区经营工作台' }}</p>
          <h1>{{ title }}</h1>
        </div>
        <div class="top-actions">
          <button type="button" class="command-trigger" @click="palette?.open()">{{ shortcutLabel }}</button>
          <span class="online-pill"><i></i> 在线</span>
        </div>
      </header>
      <section class="admin-content">
        <router-view />
      </section>
    </main>
    <CommandPalette ref="palette" />
    <BottomDock />
  </div>
</template>

