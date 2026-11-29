import axios from 'axios'
import type {
  ApiEnvelope, AppointmentRow, AppointmentServiceRow, AuditRow, CategoryNode, CouponRow, CouponTemplateRow,
  DashboardData, FormRow, FormStatsRow, GroupBuyRow, InventoryAdjustmentRow, LoginResult,
  MemberRow, OrderDetailRow, OrderPageRow, PageResult, PointsView, ProductRow, RefundRow,
  ProductUpsertPayload, PlatformTenantCreatePayload, PlatformTenantRow, PlatformTenantStatus,
  RankingBoardRow, RankingConfigRow,
  SubscriptionAdminData, TenantInfo, TenantUserRow, TenantUserRole, TenantUserStatus
} from '../types'

const client = axios.create({
  baseURL: '/api',
  timeout: 15000
})

client.interceptors.request.use(config => {
  const token = localStorage.getItem('wechat_saas_token')
  if (token) config.headers.Authorization = 'Bearer ' + token
  return config
})

client.interceptors.response.use(
  response => response,
  error => {
    if (error.response && error.response.status === 401) {
      localStorage.removeItem('wechat_saas_token')
    }
    return Promise.reject(error)
  }
)

async function unwrap<T>(promise: Promise<{ data: ApiEnvelope<T> }>): Promise<T> {
  const response = await promise
  if (!response.data.success) throw new Error(response.data.message || '请求失败')
  return response.data.data
}

export const api = {
  login(tenantCode: string, username: string, password: string) {
    return unwrap<LoginResult>(client.post('/auth/login', { tenantCode, username, password }))
  },
  me() {
    return unwrap<LoginResult['user']>(client.get('/auth/me'))
  },
  changePassword(currentPassword: string, newPassword: string) {
    return unwrap<void>(client.put('/auth/password', { currentPassword, newPassword }))
  },
  dashboard() {
    return unwrap<DashboardData>(client.get('/admin/dashboard'))
  },
  products(params: { keyword?: string; categoryId?: number; sort?: string; onSale?: boolean; lowStock?: boolean; page?: number; size?: number }) {
    return unwrap<PageResult<ProductRow>>(client.get('/admin/products', { params }))
  },
  product(id: number) {
    return unwrap<ProductRow>(client.get('/admin/products/' + id))
  },
  createProduct(payload: ProductUpsertPayload) {
    return unwrap<ProductRow>(client.post('/admin/products', payload))
  },
  updateProduct(id: number, payload: Partial<ProductUpsertPayload>) {
    return unwrap<ProductRow>(client.put('/admin/products/' + id, payload))
  },
  offShelfProduct(id: number) {
    return unwrap<ProductRow>(client.delete('/admin/products/' + id))
  },
  adjustments(id: number) {
    return unwrap<InventoryAdjustmentRow[]>(client.get('/admin/products/' + id + '/inventory-adjustments'))
  },
  adjustStock(id: number, payload: { skuId?: number | null; delta: number; reason: string }) {
    return unwrap<InventoryAdjustmentRow>(client.post('/admin/products/' + id + '/inventory-adjustments', payload))
  },
  undoAdjustment(id: number) {
    return unwrap<InventoryAdjustmentRow>(client.post('/admin/inventory-adjustments/' + id + '/undo'))
  },
  orders(params: { status?: string; page?: number; size?: number }) {
    return unwrap<PageResult<OrderPageRow>>(client.get('/admin/orders', { params }))
  },
  orderDetail(id: number) {
    return unwrap<OrderDetailRow>(client.get('/admin/orders/' + id))
  },
  payOrder(id: number) {
    return unwrap<OrderPageRow>(client.post('/admin/orders/' + id + '/pay'))
  },
  deliverOrder(id: number, payload: { company: string; trackingNo: string }) {
    return unwrap<OrderPageRow>(client.post('/admin/orders/' + id + '/deliver', payload))
  },
  completeOrder(id: number) {
    return unwrap<OrderPageRow>(client.post('/admin/orders/' + id + '/complete'))
  },
  cancelOrder(id: number, reason: string) {
    return unwrap<OrderPageRow>(client.post('/admin/orders/' + id + '/cancel', { reason }))
  },
  refundOrder(id: number, amountCent: number | null, reason: string, idempotencyKey: string) {
    return unwrap<RefundRow>(client.post('/admin/orders/' + id + '/refund', { amountCent, reason }, {
      headers: { 'Idempotency-Key': idempotencyKey }
    }))
  },
  members(params: { keyword?: string; page?: number; size?: number }) {
    return unwrap<PageResult<MemberRow>>(client.get('/admin/members', { params }))
  },
  memberPoints(id: number) {
    return unwrap<PointsView>(client.get('/admin/members/' + id + '/points'))
  },
  adjustPoints(id: number, amount: number, reason: string) {
    return unwrap<PointsView>(client.post('/admin/members/' + id + '/points', { amount, reason }))
  },
  auditLogs(params: { action?: string; page?: number; size?: number }) {
    return unwrap<PageResult<AuditRow>>(client.get('/admin/audit-logs', { params }))
  },
  couponTemplates() {
    return unwrap<CouponTemplateRow[]>(client.get('/admin/coupons/templates'))
  },
  createCouponTemplate(payload: Record<string, unknown>) {
    return unwrap<CouponTemplateRow>(client.post('/admin/coupons/templates', payload))
  },
  updateCouponTemplate(id: number, payload: Record<string, unknown>) {
    return unwrap<CouponTemplateRow>(client.put('/admin/coupons/templates/' + id, payload))
  },
  issuedCoupons() {
    return unwrap<CouponRow[]>(client.get('/admin/coupons'))
  },
  groupBuys() {
    return unwrap<GroupBuyRow[]>(client.get('/admin/group-buys'))
  },
  createGroupBuy(payload: Record<string, unknown>) {
    return unwrap<GroupBuyRow>(client.post('/admin/group-buys', payload))
  },
  cancelGroupBuy(id: number) {
    return unwrap<GroupBuyRow>(client.post('/admin/group-buys/' + id + '/cancel'))
  },
  productCategories() {
    return unwrap<CategoryNode[]>(client.get('/admin/product-categories'))
  },
  createProductCategory(payload: Record<string, unknown>) {
    return unwrap<CategoryNode>(client.post('/admin/product-categories', payload))
  },
  updateProductCategory(id: number, payload: Record<string, unknown>) {
    return unwrap<CategoryNode>(client.put('/admin/product-categories/' + id, payload))
  },
  deleteProductCategory(id: number) {
    return unwrap<void>(client.delete('/admin/product-categories/' + id))
  },
  rankingConfigs() {
    return unwrap<RankingConfigRow[]>(client.get('/admin/rankings/configs'))
  },
  updateRankingConfig(type: string, payload: Record<string, unknown>) {
    return unwrap<RankingConfigRow>(client.put('/admin/rankings/configs/' + type, payload))
  },
  rankingPreview(type: string, days?: number) {
    return unwrap<RankingBoardRow>(client.get('/admin/rankings/preview', { params: { type, days } }))
  },
  forms() {
    return unwrap<FormRow[]>(client.get('/admin/forms'))
  },
  createForm(payload: Record<string, unknown>) {
    return unwrap<FormRow>(client.post('/admin/forms', payload))
  },
  formStats(id: number) {
    return unwrap<FormStatsRow>(client.get('/admin/forms/' + id + '/stats'))
  },
  appointmentServices() {
    return unwrap<AppointmentServiceRow[]>(client.get('/admin/appointment-services'))
  },
  createAppointmentService(payload: Record<string, unknown>) {
    return unwrap<AppointmentServiceRow>(client.post('/admin/appointment-services', payload))
  },
  appointments() {
    return unwrap<AppointmentRow[]>(client.get('/admin/appointments'))
  },
  completeAppointment(id: number) {
    return unwrap<AppointmentRow>(client.post('/admin/appointments/' + id + '/complete'))
  },
  cancelAppointment(id: number) {
    return unwrap<AppointmentRow>(client.post('/admin/appointments/' + id + '/cancel'))
  },
  subscriptionAdmin() {
    return unwrap<SubscriptionAdminData>(client.get('/admin/subscriptions'))
  },
  testSubscription(payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.post('/admin/subscriptions/test', payload))
  },
  tenant() {
    return unwrap<TenantInfo>(client.get('/admin/tenant'))
  },
  adminUsers() {
    return unwrap<TenantUserRow[]>(client.get('/admin/users'))
  },
  createAdminUser(payload: { username: string; password: string; displayName: string; role: TenantUserRole }) {
    return unwrap<TenantUserRow>(client.post('/admin/users', payload))
  },
  updateAdminUser(id: number, payload: { displayName?: string; role?: TenantUserRole; status?: TenantUserStatus }) {
    return unwrap<TenantUserRow>(client.put('/admin/users/' + id, payload))
  },
  resetAdminUserPassword(id: number, password: string) {
    return unwrap<void>(client.put('/admin/users/' + id + '/password', { password }))
  },
  platformTenants() {
    return unwrap<PlatformTenantRow[]>(client.get('/platform/tenants'))
  },
  createPlatformTenant(payload: PlatformTenantCreatePayload) {
    return unwrap<PlatformTenantRow>(client.post('/platform/tenants', payload))
  },
  updatePlatformTenantLifecycle(id: number, status: PlatformTenantStatus, expiresAt: string | null) {
    return unwrap<PlatformTenantRow>(client.patch('/platform/tenants/' + id + '/lifecycle', { status, expiresAt }))
  },
  communities() {
    return unwrap<Record<string, unknown>[]>(client.get('/admin/community/communities'))
  },
  createCommunity(payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.post('/admin/community/communities', payload))
  },
  pickupPoints(admin = true) {
    return unwrap<Record<string, unknown>[]>(client.get(admin ? '/admin/community/pickup-points' : '/member/pickup-points'))
  },
  createPickupPoint(payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.post('/admin/community/pickup-points', payload))
  },
  leaders() {
    return unwrap<Record<string, unknown>[]>(client.get('/admin/community/leaders'))
  },
  createLeader(payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.post('/admin/community/leaders', payload))
  },
  deliveryBatches() {
    return unwrap<Record<string, unknown>[]>(client.get('/admin/delivery-batches'))
  },
  createDeliveryBatch(payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.post('/admin/delivery-batches', payload))
  },
  commissions() {
    return unwrap<Record<string, unknown>[]>(client.get('/admin/commissions'))
  },
  settleCommission(id: number) {
    return unwrap<Record<string, unknown>>(client.post('/admin/commissions/' + id + '/settle'))
  },
  afterSales() {
    return unwrap<Record<string, unknown>[]>(client.get('/admin/after-sales'))
  },
  handleAfterSale(id: number, approved: boolean, note: string) {
    return unwrap<Record<string, unknown>>(client.post('/admin/after-sales/' + id + '/handle', { approved, note }))
  },
  wechatConfig() {
    return unwrap<Record<string, unknown>>(client.get('/admin/wechat-config'))
  },
  updateWechatConfig(payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.put('/admin/wechat-config', payload))
  }
}

