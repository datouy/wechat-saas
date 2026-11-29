<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import CommandPalette from '../components/CommandPalette.vue'
import BottomDock from '../components/BottomDock.vue'
import { useAuthStore } from '../store/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const palette = ref<InstanceType<typeof CommandPalette> | null>(null)

const adminNav: Array<{ path: string; icon: string; label: string; ownerOnly?: boolean; permissions?: string[] }> = [
  { path: '/dashboard', icon: '今', label: '今天', permissions: ['dashboard.view'] },
  { path: '/products', icon: '商', label: '商品', permissions: ['product.manage'] },
  { path: '/categories', icon: '类', label: '分类', permissions: ['product.manage'] },
  { path: '/orders', icon: '单', label: '订单', permissions: ['order.manage', 'order.fulfill'] },
  { path: '/operations', icon: '履', label: '履约售后', permissions: ['order.manage', 'order.fulfill'] },
  { path: '/staff-verify', icon: '扫', label: '扫码核销', permissions: ['verify.pickup'] },
  { path: '/members', icon: '客', label: '客户', permissions: ['member.manage'] },
  { path: '/membership', icon: '会', label: '会员营销', permissions: ['marketing.manage'] },
  { path: '/storefront', icon: '装', label: '店铺装修', permissions: ['storefront.manage'] },
  { path: '/marketing', icon: '销', label: '营销活动', permissions: ['marketing.manage'] },
  { path: '/stores', icon: '仓', label: '门店仓库', permissions: ['store.manage'] },
  { path: '/notifications', icon: '信', label: '消息中心', permissions: ['marketing.manage'] },
  { path: '/governance', icon: '盾', label: '风控隐私', permissions: ['settings.manage'] },
  { path: '/analytics', icon: '数', label: '经营分析', permissions: ['analytics.view'] },
  { path: '/finance', icon: '财', label: '财务结算', ownerOnly: true, permissions: ['finance.manage'] },
  { path: '/users', icon: '员', label: '员工账号', ownerOnly: true, permissions: ['staff.manage'] },
  { path: '/settings', icon: '设', label: '设置', permissions: ['settings.manage'] },
  { path: '/account', icon: '安', label: '账号安全' },
  { path: '/audit', icon: '审', label: '审计', permissions: ['audit.view'] },
  { path: '/coupons', icon: '券', label: '优惠券', permissions: ['marketing.manage'] },
  { path: '/group-buys', icon: '团', label: '团购', permissions: ['marketing.manage'] },
  { path: '/rankings', icon: '榜', label: '榜单', permissions: ['marketing.manage'] },
  { path: '/community', icon: '区', label: '社区运营', permissions: ['community.manage', 'community.fulfill'] },
  { path: '/forms', icon: '问', label: '问卷', permissions: ['marketing.manage'] },
  { path: '/appointments', icon: '约', label: '预约', permissions: ['marketing.manage', 'order.fulfill'] },
  { path: '/wechat', icon: '微', label: '微信能力', permissions: ['wechat.manage'] }
]

const platformNav: Array<{ path: string; icon: string; label: string; ownerOnly?: boolean; permissions?: string[] }> = [
  { path: '/platform/tenants', icon: '租', label: '租户管理' },
  { path: '/account', icon: '安', label: '账号安全' }
]

const isPlatformAdmin = computed(() => auth.user?.role === 'PLATFORM_ADMIN')
const nav = computed(() => (isPlatformAdmin.value ? platformNav : adminNav)
  .filter(item => (!('ownerOnly' in item) || !item.ownerOnly || auth.user?.role === 'OWNER')
    && canAccess(item.permissions)))
const title = computed(() => String(route.meta.title || '经营台'))

function logout() {
  auth.logout()
  router.push('/login')
}

function canAccess(required?: string[]) {
  if (!required || auth.user?.role === 'OWNER') return true
  const granted = auth.user?.permissions
  if (!Array.isArray(granted)) return true
  return required.some(permission => granted.includes(permission))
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
          <small>{{ auth.user?.role || 'OWNER' }}</small>
        </div>
        <button type="button" class="text-link" @click="logout">退出</button>
      </div>
    </aside>
    <main class="admin-main">
      <header class="admin-topbar">
        <div>
          <p class="eyebrow">{{ isPlatformAdmin ? 'SAAS CONTROL PLANE' : 'COMMUNITY COMMERCE' }}</p>
          <h1>{{ title }}</h1>
        </div>
        <div class="top-actions">
          <button type="button" class="command-trigger" @click="palette?.open()">⌘K 搜索</button>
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

