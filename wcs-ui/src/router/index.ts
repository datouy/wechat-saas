import { createRouter, createWebHistory } from 'vue-router'
import AdminLayout from '../layout/AdminLayout.vue'
import { useAuthStore } from '../store/auth'
import { visibleNavigation } from '../utils/navigation'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
    {
      path: '/',
      component: AdminLayout,
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'platform/tenants', name: 'platform-tenants', component: () => import('../views/PlatformTenantsView.vue'), meta: { title: '平台租户', platformOnly: true } },
        { path: 'account', name: 'account', component: () => import('../views/AccountView.vue'), meta: { title: '账号安全' } },
        { path: 'dashboard', name: 'dashboard', component: () => import('../views/DashboardView.vue'), meta: { title: '今天' } },
        { path: 'products', name: 'products', component: () => import('../views/ProductsView.vue'), meta: { title: '商品' } },
        { path: 'categories', name: 'categories', component: () => import('../views/CategoriesView.vue'), meta: { title: '商品分类', ownerOnly: false } },
        { path: 'rankings', name: 'rankings', component: () => import('../views/RankingsView.vue'), meta: { title: '榜单配置' } },
        { path: 'orders', name: 'orders', component: () => import('../views/OrdersView.vue'), meta: { title: '订单' } },
        { path: 'members', name: 'members', component: () => import('../views/MembersView.vue'), meta: { title: '客户' } },
        { path: 'operations', name: 'operations', component: () => import('../views/OperationsView.vue'), meta: { title: '履约与售后' } },
        { path: 'staff-verify', name: 'staff-verify', component: () => import('../views/StaffVerifyView.vue'), meta: { title: '扫码核销' } },
        { path: 'membership', name: 'membership', component: () => import('../views/MembershipView.vue'), meta: { title: '会员与营销' } },
        { path: 'storefront', name: 'storefront', component: () => import('../views/StorefrontView.vue'), meta: { title: '店铺装修' } },
        { path: 'marketing', name: 'marketing', component: () => import('../views/MarketingView.vue'), meta: { title: '营销活动' } },
        { path: 'stores', name: 'stores', component: () => import('../views/StoreOperationsView.vue'), meta: { title: '多门店与仓库' } },
        { path: 'notifications', name: 'notifications', component: () => import('../views/NotificationsView.vue'), meta: { title: '消息中心' } },
        { path: 'governance', name: 'governance', component: () => import('../views/GovernanceView.vue'), meta: { title: '风控与隐私' } },
        { path: 'finance', name: 'finance', component: () => import('../views/FinanceView.vue'), meta: { title: '财务结算', ownerOnly: true } },
        { path: 'analytics', name: 'analytics', component: () => import('../views/AnalyticsView.vue'), meta: { title: '经营分析' } },
        { path: 'users', name: 'users', component: () => import('../views/UsersView.vue'), meta: { title: '员工账号', ownerOnly: true } },
        { path: 'settings', name: 'settings', component: () => import('../views/SettingsView.vue'), meta: { title: '设置' } },
        { path: 'audit', name: 'audit', component: () => import('../views/AuditView.vue'), meta: { title: '审计' } },
        { path: 'coupons', name: 'coupons', component: () => import('../views/CouponsView.vue'), meta: { title: '优惠券' } },
        { path: 'group-buys', name: 'group-buys', component: () => import('../views/GroupBuysView.vue'), meta: { title: '团购' } },
        { path: 'community', name: 'community', component: () => import('../views/CommunityView.vue'), meta: { title: '社区运营' } },
        { path: 'forms', name: 'forms', component: () => import('../views/FormsView.vue'), meta: { title: '问卷' } },
        { path: 'appointments', name: 'appointments', component: () => import('../views/AppointmentsView.vue'), meta: { title: '预约' } },
        { path: 'wechat', name: 'wechat', component: () => import('../views/WechatView.vue'), meta: { title: '微信能力' } },
        { path: ':pathMatch(.*)*', name: 'not-found', component: () => import('../views/NotFoundView.vue'), meta: { title: '页面不存在' } }
      ]
    }
  ]
})

router.beforeEach(to => {
  const auth = useAuthStore()
  if (!to.meta.public && !auth.token) return { name: 'login' }
  const isPlatformAdmin = auth.user?.role === 'PLATFORM_ADMIN'
  if (to.name === 'login' && auth.token) {
    return isPlatformAdmin ? { name: 'platform-tenants' } : { name: 'dashboard' }
  }
  if (to.name === 'not-found') return true
  if (auth.token && isPlatformAdmin && !['platform-tenants', 'account'].includes(String(to.name))) {
    return { name: 'platform-tenants' }
  }
  if (auth.token && !isPlatformAdmin && to.meta.platformOnly) {
    return { name: 'dashboard' }
  }
  if (auth.token && !isPlatformAdmin && to.meta.ownerOnly && auth.user?.role !== 'OWNER') {
    return { name: 'dashboard' }
  }
  if (auth.token && !isPlatformAdmin && to.path !== '/account') {
    const allowed = visibleNavigation(auth.user)
    if (!allowed.some(item => item.path === to.path)) {
      return { path: allowed[0]?.path || '/account' }
    }
  }
  return true
})

export default router

