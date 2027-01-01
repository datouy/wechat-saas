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
const GROUPS: Array<{ title: string; paths: string[] }> = [
  { title: '日常经营', paths: ['/dashboard', '/orders', '/operations', '/staff-verify', '/notifications'] },
  { title: '商品与履约设置', paths: ['/products', '/categories', '/stores', '/community'] },
  { title: '拉新与复购', paths: ['/members', '/membership', '/coupons', '/marketing', '/group-buys', '/storefront', '/rankings', '/appointments', '/forms'] },
  { title: '钱、微信与门店管理', paths: ['/finance', '/analytics', '/wechat', '/users', '/settings', '/governance', '/audit', '/account'] }
]
const navGroups = computed(() => {
  if (isPlatformAdmin.value) return [{ title: '', items: nav.value }]
  const used = new Set<string>()
  const groups = GROUPS.map(group => {
    const items = group.paths.map(p => nav.value.find(i => i.path === p)).filter((i): i is NonNullable<typeof i> => Boolean(i))
    items.forEach(i => used.add(i.path))
    return { title: group.title, items }
  }).filter(g => g.items.length)
  const rest = nav.value.filter(i => !used.has(i.path))
  if (rest.length) groups.push({ title: '其他工具', items: rest })
  return groups
})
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
        <div v-for="group in navGroups" :key="group.title || 'all'" class="nav-group">
          <p v-if="group.title" class="nav-group-title">{{ group.title }}</p>
          <router-link v-for="item in group.items" :key="item.path" :to="item.path" class="admin-nav-link" active-class="active" :title="item.hint">
            <span class="nav-icon">{{ item.icon }}</span>
            <span>{{ item.label }}</span>
          </router-link>
        </div>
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

