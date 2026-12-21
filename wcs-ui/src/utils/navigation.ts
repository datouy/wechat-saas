import type { UserInfo } from '../types'

export interface NavigationItem {
  path: string
  icon: string
  label: string
  hint: string
  ownerOnly?: boolean
  roles?: string[]
  permissions?: string[]
}

export const ADMIN_NAVIGATION: NavigationItem[] = [
  { path: '/dashboard', icon: '今', label: '今天', hint: '经营总览', roles: ['OWNER', 'MANAGER'], permissions: ['dashboard.view'] },
  { path: '/products', icon: '商', label: '商品', hint: '商品与库存', permissions: ['product.manage'] },
  { path: '/categories', icon: '类', label: '分类', hint: '多级分类与排序', permissions: ['product.manage'] },
  { path: '/orders', icon: '单', label: '订单', hint: '订单履约', permissions: ['order.manage', 'order.fulfill'] },
  { path: '/operations', icon: '履', label: '履约售后', hint: '运费、物流、核销、客服、评价与发票', permissions: ['order.manage', 'order.fulfill'] },
  { path: '/staff-verify', icon: '扫', label: '扫码核销', hint: '自提二维码扫描工作台', permissions: ['verify.pickup'] },
  { path: '/members', icon: '客', label: '客户', hint: '会员与积分', permissions: ['member.manage'] },
  { path: '/membership', icon: '会', label: '会员营销', hint: '等级、标签、积分商城与精准营销', permissions: ['marketing.manage'] },
  { path: '/storefront', icon: '装', label: '店铺装修', hint: 'Banner、专题页与内容种草', permissions: ['storefront.manage'] },
  { path: '/marketing', icon: '销', label: '营销活动', hint: '秒杀、预售、砍价与满减', permissions: ['marketing.manage'] },
  { path: '/stores', icon: '仓', label: '门店仓库', hint: '门店、仓库、库存和套餐配额', permissions: ['store.manage'] },
  { path: '/notifications', icon: '信', label: '消息中心', hint: '站内信、微信订阅与短信投递', permissions: ['marketing.manage'] },
  { path: '/governance', icon: '盾', label: '风控隐私', hint: '营销防刷、退款频率与隐私授权', permissions: ['settings.manage'] },
  { path: '/analytics', icon: '数', label: '经营分析', hint: '漏斗、复购与活动 ROI', permissions: ['analytics.view'] },
  { path: '/finance', icon: '财', label: '财务结算', hint: '支付对账、佣金和提现', ownerOnly: true, permissions: ['finance.manage'] },
  { path: '/users', icon: '员', label: '员工账号', hint: '角色、账号和密码重置', ownerOnly: true, permissions: ['staff.manage'] },
  { path: '/settings', icon: '设', label: '设置', hint: '门店与安全', permissions: ['settings.manage'] },
  { path: '/account', icon: '安', label: '账号安全', hint: '修改当前登录密码' },
  { path: '/audit', icon: '审', label: '审计', hint: '操作留痕', permissions: ['audit.view'] },
  { path: '/coupons', icon: '券', label: '优惠券', hint: '满减与领取', permissions: ['marketing.manage'] },
  { path: '/group-buys', icon: '团', label: '团购', hint: '成团活动', permissions: ['marketing.manage'] },
  { path: '/rankings', icon: '榜', label: '榜单', hint: '商品、团长、会员与社区榜', permissions: ['marketing.manage'] },
  { path: '/community', icon: '区', label: '社区运营', hint: '自提点、团长、配送与售后', permissions: ['community.manage', 'community.fulfill'] },
  { path: '/forms', icon: '问', label: '问卷', hint: '表单与统计', permissions: ['marketing.manage'] },
  { path: '/appointments', icon: '约', label: '预约', hint: '服务与时段', permissions: ['marketing.manage', 'order.fulfill'] },
  { path: '/wechat', icon: '微', label: '微信能力', hint: '登录支付订阅', permissions: ['wechat.manage'] }
]

export const PLATFORM_NAVIGATION: NavigationItem[] = [
  { path: '/platform/tenants', icon: '租', label: '租户管理', hint: '创建、启停与到期控制' },
  { path: '/account', icon: '安', label: '账号安全', hint: '修改当前登录密码' }
]

export function canAccessNavigation(user: UserInfo | null | undefined, item: NavigationItem): boolean {
  if (!user) return false
  if (item.roles && !item.roles.includes(user.role)) return false
  if (item.ownerOnly && user.role !== 'OWNER') return false
  if (!item.permissions?.length || user.role === 'OWNER') return true
  const granted = Array.isArray(user.permissions) ? user.permissions : []
  return item.permissions.some(permission => granted.includes(permission))
}

export function visibleNavigation(user: UserInfo | null | undefined): NavigationItem[] {
  if (!user) return []
  const items = user.role === 'PLATFORM_ADMIN' ? PLATFORM_NAVIGATION : ADMIN_NAVIGATION
  return items.filter(item => canAccessNavigation(user, item))
}
