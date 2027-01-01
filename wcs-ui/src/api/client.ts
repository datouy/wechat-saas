import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import type {
  ApiEnvelope, AppointmentRow, AppointmentServiceRow, AuditRow, CategoryNode, CouponRow, CouponTemplateRow,
  DashboardData, FormRow, FormStatsRow, GroupBuyRow, InventoryAdjustmentRow, LoginResult,
  MemberRow, OrderDetailRow, OrderPageRow, PageResult, PointsView, ProductRow, RefundRow,
  ProductUpsertPayload, PlatformTenantCreatePayload, PlatformTenantRow, PlatformTenantStats, PlatformTenantStatus,
  ServicePlan, TenantSubscription, SubscriptionInvoice,
  RankingBoardRow, RankingConfigRow,
  SubscriptionAdminData, TenantInfo, TenantUserRow, TenantUserRole, TenantUserStatus,
  ShippingTemplateRow, LogisticsTrackRow, WaybillRow, ReviewRow, AfterSaleAdminRow, ServiceConversationRow,
  InvoiceRow, MemberLevelRow, MemberTagRow, PointsProductRow, MarketingCampaignRow,
  StoreBannerRow, StorePageRow, ContentPostRow, MarketingActivityRow, FullReductionRow,
  LeaderWithdrawalRow, ReconciliationRow, ReconciliationSummaryRow, AnalyticsReportRow, CommissionRow,
  SeckillRequestRow, AssetRow, StoreRow, WarehouseRow, WarehouseStockRow, TenantQuotaUsageRow
  , UnifiedNotificationRow, NotificationDeliveryRow, RiskEventRow, PrivacyConsentRow, PaymentBillSummaryRow,
  TokenRefreshResult, AuthSessionRow, ProductImportResult
} from '../types'

const client = axios.create({
  baseURL: '/api',
  timeout: 15000
})

let refreshPromise: Promise<string> | null = null
const rawClient = axios.create({ baseURL: '/api', timeout: 15000, withCredentials: true })

function saveTokens(result: TokenRefreshResult) {
  localStorage.setItem('wechat_saas_token', result.token)
  window.dispatchEvent(new CustomEvent<TokenRefreshResult>('wechat-saas:tokens-refreshed', { detail: result }))
}

function clearSession() {
  localStorage.removeItem('wechat_saas_token')
  localStorage.removeItem('wechat_saas_refresh_token')
  localStorage.removeItem('wechat_saas_user')
  localStorage.removeItem('wechat_saas_tenant')
  window.dispatchEvent(new CustomEvent('wechat-saas:session-expired'))
}

async function refreshAccessToken() {
  if (!refreshPromise) {
    refreshPromise = (async () => {
      try {
        const response = await rawClient.post<ApiEnvelope<TokenRefreshResult>>('/auth/refresh')
        if (!response.data.success || !response.data.data) {
          clearSession()
          throw new Error(response.data.message || '登录状态已失效，请重新登录')
        }
        saveTokens(response.data.data)
        return response.data.data.token
      } catch (error) {
        if (axios.isAxiosError(error) && [401, 403].includes(error.response?.status || 0)) {
          clearSession()
          throw new Error('登录状态已失效，请重新登录')
        }
        throw toFriendlyError(error)
      }
    })().finally(() => { refreshPromise = null })
  }
  return refreshPromise
}

function toFriendlyError(error: unknown): Error {
  if (!axios.isAxiosError(error)) return error instanceof Error ? error : new Error('请求失败，请稍后重试')
  const requestError = error as AxiosError<ApiEnvelope<unknown>>
  const serverMessage = requestError.response?.data?.message
  if (serverMessage) return new Error(serverMessage)
  if (!requestError.response) {
    return new Error(requestError.code === 'ECONNABORTED' || /timeout/i.test(requestError.message)
      ? '请求超时，请检查网络后重试' : '网络连接失败，请检查网络后重试')
  }
  return new Error((requestError.response.status || 0) >= 500
    ? '服务暂时不可用，请稍后重试' : '请求失败，请稍后重试')
}

client.interceptors.request.use(config => {
  const token = localStorage.getItem('wechat_saas_token')
  if (token) config.headers.Authorization = 'Bearer ' + token
  return config
})

type RetriableRequest = InternalAxiosRequestConfig & { _authRetried?: boolean }

client.interceptors.response.use(response => response, async error => {
  const request = error.config as RetriableRequest | undefined
  const url = String(request?.url || '')
  if (error.response?.status === 401 && request && !request._authRetried
      && !url.includes('/auth/login') && !url.includes('/auth/refresh')) {
    request._authRetried = true
    try {
      const token = await refreshAccessToken()
      request.headers.Authorization = 'Bearer ' + token
      return client(request)
    } catch (refreshError) {
      return Promise.reject(toFriendlyError(refreshError))
    }
  }
  return Promise.reject(toFriendlyError(error))
})

async function unwrap<T>(promise: Promise<{ data: ApiEnvelope<T> }>): Promise<T> {
  const response = await promise
  if (!response.data.success) throw new Error(response.data.message || '请求失败')
  return response.data.data
}

export const api = {
  async login(tenantCode: string, username: string, password: string, mfaCode = '') {
    const result = await unwrap<LoginResult>(client.post('/auth/login', { tenantCode, username, password, mfaCode }))
    saveTokens({ token: result.token, expiresIn: result.expiresIn })
    return result
  },
  logout() {
    return rawClient.post('/auth/logout')
  },
  sessions() {
    return unwrap<AuthSessionRow[]>(client.get('/auth/sessions'))
  },
  revokeSession(id: number) {
    return unwrap<void>(client.delete('/auth/sessions/' + id))
  },
  revokeOtherSessions() {
    return unwrap<{ revoked: number }>(client.delete('/auth/sessions/others'))
  },
  mfaStatus() {
    return unwrap<{ enabled: boolean }>(client.get('/auth/mfa'))
  },
  setupMfa() {
    return unwrap<{ secret: string; otpauthUri: string }>(client.post('/auth/mfa/setup'))
  },
  enableMfa(code: string) {
    return unwrap<{ enabled: boolean }>(client.post('/auth/mfa/enable', { code }))
  },
  disableMfa(password: string, code: string) {
    return unwrap<{ enabled: boolean }>(client.delete('/auth/mfa', { data: { password, code } }))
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
  async productImportTemplate() {
    const response = await client.get<Blob>('/admin/products/import-template', { responseType: 'blob' })
    return response.data
  },
  importProducts(file: File, dryRun = true) {
    const form = new FormData()
    form.append('file', file)
    return unwrap<ProductImportResult>(client.post('/admin/products/import', form, {
      params: { dryRun }, timeout: 60000
    }))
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
  orders(params: { status?: string; keyword?: string; deliveryType?: string; page?: number; size?: number }) {
    return unwrap<PageResult<OrderPageRow>>(client.get('/admin/orders', { params }))
  },
  syncOrderPayment(id: number) {
    return unwrap<OrderPageRow>(client.post('/admin/orders/' + id + '/sync-payment'))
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
  refundOrder(id: number, amountCent: number | null, reason: string, idempotencyKey: string, restoreStock?: boolean) {
    return unwrap<RefundRow>(client.post('/admin/orders/' + id + '/refund', { amountCent, reason, restoreStock }, {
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
  createAdminUser(payload: { username: string; password: string; displayName: string; role: TenantUserRole; storeId?: number | null; permissions?: string[] }) {
    return unwrap<TenantUserRow>(client.post('/admin/users', payload))
  },
  updateAdminUser(id: number, payload: { displayName?: string; role?: TenantUserRole; status?: TenantUserStatus; storeId?: number | null; permissions?: string[] }) {
    return unwrap<TenantUserRow>(client.put('/admin/users/' + id, payload))
  },
  resetAdminUserPassword(id: number, password: string) {
    return unwrap<void>(client.put('/admin/users/' + id + '/password', { password }))
  },
  permissionCatalog() {
    return unwrap<Record<string, string>>(client.get('/admin/users/permissions'))
  },
  platformTenants(params: { page?: number; size?: number; keyword?: string; status?: string } = {}) {
    return unwrap<PageResult<PlatformTenantRow>>(client.get('/platform/tenants', { params }))
  },
  platformTenantStats() {
    return unwrap<PlatformTenantStats>(client.get('/platform/tenants/stats'))
  },
  servicePlans() {
    return unwrap<ServicePlan[]>(client.get('/platform/service-plans'))
  },
  tenantSubscription(tenantId: number) {
    return unwrap<TenantSubscription>(client.get('/platform/tenants/' + tenantId + '/subscription'))
  },
  tenantSubscriptionInvoices(tenantId: number) {
    return unwrap<SubscriptionInvoice[]>(client.get('/platform/tenants/' + tenantId + '/subscription/invoices'))
  },
  issueTenantRenewalInvoice(tenantId: number, payload: { billingCycles: number; invoiceTitle?: string; taxNo?: string; email?: string }) {
    return unwrap<SubscriptionInvoice>(client.post('/platform/tenants/' + tenantId + '/subscription/invoices', payload))
  },
  payTenantRenewalInvoice(tenantId: number, invoiceId: number, payload: { downloadUrl?: string; paymentChannel: string; paymentReference: string }) {
    return unwrap<SubscriptionInvoice>(client.post('/platform/tenants/' + tenantId + '/subscription/invoices/' + invoiceId + '/pay', payload))
  },
  setTenantAutoRenew(tenantId: number, enabled: boolean) {
    return unwrap<TenantSubscription>(client.patch('/platform/tenants/' + tenantId + '/subscription/auto-renew', { enabled }))
  },
  createPlatformTenant(payload: PlatformTenantCreatePayload) {
    return unwrap<PlatformTenantRow>(client.post('/platform/tenants', payload))
  },
  updatePlatformTenantLifecycle(id: number, status: PlatformTenantStatus, expiresAt: string | null) {
    return unwrap<PlatformTenantRow>(client.patch('/platform/tenants/' + id + '/lifecycle', { status, expiresAt }))
  },
  updatePlatformTenantPlan(id: number, payload: Record<string, unknown>) {
    return unwrap<PlatformTenantRow>(client.patch('/platform/tenants/' + id + '/plan', payload))
  },
  stores() {
    return unwrap<StoreRow[]>(client.get('/admin/store-operations/stores'))
  },
  createStore(payload: Record<string, unknown>) {
    return unwrap<StoreRow>(client.post('/admin/store-operations/stores', payload))
  },
  updateStore(id: number, payload: Record<string, unknown>) {
    return unwrap<StoreRow>(client.put('/admin/store-operations/stores/' + id, payload))
  },
  warehouses(storeId?: number) {
    return unwrap<WarehouseRow[]>(client.get('/admin/store-operations/warehouses', { params: { storeId } }))
  },
  createWarehouse(payload: Record<string, unknown>) {
    return unwrap<WarehouseRow>(client.post('/admin/store-operations/warehouses', payload))
  },
  updateWarehouse(id: number, payload: Record<string, unknown>) {
    return unwrap<WarehouseRow>(client.put('/admin/store-operations/warehouses/' + id, payload))
  },
  warehouseStocks(id: number) {
    return unwrap<WarehouseStockRow[]>(client.get('/admin/store-operations/warehouses/' + id + '/stocks'))
  },
  setWarehouseStock(id: number, payload: Record<string, unknown>) {
    return unwrap<WarehouseStockRow>(client.put('/admin/store-operations/warehouses/' + id + '/stocks', payload))
  },
  tenantUsage() {
    return unwrap<TenantQuotaUsageRow>(client.get('/admin/store-operations/usage'))
  },
  notifications() {
    return unwrap<UnifiedNotificationRow[]>(client.get('/admin/notifications'))
  },
  notificationDeliveries() {
    return unwrap<NotificationDeliveryRow[]>(client.get('/admin/notifications/deliveries'))
  },
  sendNotification(payload: Record<string, unknown>) {
    return unwrap<number>(client.post('/admin/notifications/send', payload))
  },
  importWechatBill(date: string) {
    return unwrap<PaymentBillSummaryRow>(client.post('/admin/finance/wechat-bill/import', null, { params: { date } }))
  },
  uploadWechatBill(file: File, date: string) {
    const form = new FormData()
    form.append('file', file)
    return unwrap<PaymentBillSummaryRow>(client.post('/admin/finance/wechat-bill/import', form, {
      params: { date }, timeout: 60000
    }))
  },
  financeDiscrepancies(days = 30) {
    return unwrap<import('../types').DiscrepancyOrderRow[]>(client.get('/admin/finance/reconciliation/discrepancies', { params: { days } }))
  },
  wechatBillSummary(date: string) {
    return unwrap<PaymentBillSummaryRow>(client.get('/admin/finance/wechat-bill/summary', { params: { date } }))
  },
  riskEvents(decision?: string) {
    return unwrap<RiskEventRow[]>(client.get('/admin/risk-events', { params: { decision } }))
  },
  riskRules() {
    return unwrap<Record<string, { label: string; limit: number; window: string }>>(client.get('/admin/risk-rules'))
  },
  privacyConsents() {
    return unwrap<PrivacyConsentRow[]>(client.get('/admin/privacy-consents'))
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
    return unwrap<CommissionRow[]>(client.get('/admin/commissions'))
  },
  settleCommission(id: number) {
    return unwrap<CommissionRow>(client.post('/admin/commissions/' + id + '/settle'))
  },
  afterSales() {
    return unwrap<Record<string, unknown>[]>(client.get('/admin/after-sales'))
  },
  handleAfterSale(id: number, approved: boolean, note: string, restoreStock?: boolean) {
    return unwrap<AfterSaleAdminRow>(client.post('/admin/after-sales/' + id + '/handle', { approved, note, restoreStock }))
  },
  retryAfterSaleRefund(id: number) {
    return unwrap<AfterSaleAdminRow>(client.post('/admin/after-sales/' + id + '/retry-refund'))
  },
  retryOrderRefund(orderId: number, refundId: number) {
    return unwrap<RefundRow>(client.post('/admin/orders/' + orderId + '/refunds/' + refundId + '/retry'))
  },
  receiveAfterSaleReturn(id: number, note: string, restoreStock?: boolean) {
    return unwrap<AfterSaleAdminRow>(client.post('/admin/after-sales/' + id + '/receive-return', { note, restoreStock }))
  },
  shipAfterSaleExchange(id: number, company: string, trackingNo: string) {
    return unwrap<AfterSaleAdminRow>(client.post('/admin/after-sales/' + id + '/exchange-ship', { company, trackingNo }))
  },
  shippingTemplates() {
    return unwrap<ShippingTemplateRow[]>(client.get('/admin/shipping-templates'))
  },
  createShippingTemplate(payload: Record<string, unknown>) {
    return unwrap<ShippingTemplateRow>(client.post('/admin/shipping-templates', payload))
  },
  updateShippingTemplate(id: number, payload: Record<string, unknown>) {
    return unwrap<ShippingTemplateRow>(client.put('/admin/shipping-templates/' + id, payload))
  },
  deleteShippingTemplate(id: number) {
    return unwrap<void>(client.delete('/admin/shipping-templates/' + id))
  },
  logistics(orderId: number) {
    return unwrap<LogisticsTrackRow[]>(client.get('/admin/orders/' + orderId + '/logistics'))
  },
  addLogistics(orderId: number, payload: Record<string, unknown>) {
    return unwrap<LogisticsTrackRow>(client.post('/admin/orders/' + orderId + '/logistics', payload))
  },
  syncLogistics(orderId: number, phone?: string) {
    return unwrap<LogisticsTrackRow[]>(client.post('/admin/orders/' + orderId + '/logistics/sync', { phone }))
  },
  createWaybill(orderId: number, company: string, prefillTrackingNo: string) {
    return unwrap<WaybillRow>(client.post('/admin/orders/' + orderId + '/waybill', { company, prefillTrackingNo }))
  },
  verifyPickup(orderId: number, code: string) {
    return unwrap<OrderPageRow>(client.post('/admin/orders/' + orderId + '/pickup-verify', { code }))
  },
  verifyPickupCode(code: string) {
    return unwrap<OrderPageRow>(client.post('/admin/orders/pickup-verify-code', { code }))
  },
  bulkDeliver(rows: Array<{ orderId: number; company: string; trackingNo: string }>) {
    return unwrap<OrderPageRow[]>(client.post('/admin/orders/bulk-deliver', rows))
  },
  async exportOrders(status?: string, keyword?: string, deliveryType?: string) {
    const response = await client.get('/admin/orders/export.csv', { params: { status, keyword, deliveryType }, responseType: 'blob' })
    return response.data as Blob
  },
  reviews() {
    return unwrap<ReviewRow[]>(client.get('/admin/reviews'))
  },
  moderateReview(id: number, status: string) {
    return unwrap<ReviewRow>(client.post('/admin/reviews/' + id + '/moderate', { status }))
  },
  replyReview(id: number, content: string) {
    return unwrap<ReviewRow>(client.post('/admin/reviews/' + id + '/reply', { content }))
  },
  serviceConversations() {
    return unwrap<ServiceConversationRow[]>(client.get('/admin/service-conversations'))
  },
  replyServiceConversation(id: number, content: string) {
    return unwrap<Record<string, unknown>>(client.post('/admin/service-conversations/' + id + '/messages', { content }))
  },
  claimServiceConversation(id: number) {
    return unwrap<ServiceConversationRow>(client.post('/admin/service-conversations/' + id + '/claim'))
  },
  closeServiceConversation(id: number) {
    return unwrap<ServiceConversationRow>(client.post('/admin/service-conversations/' + id + '/close'))
  },
  invoices() {
    return unwrap<InvoiceRow[]>(client.get('/admin/invoices'))
  },
  issueInvoice(id: number, invoiceNo: string, downloadUrl: string) {
    return unwrap<InvoiceRow>(client.post('/admin/invoices/' + id + '/issue', { invoiceNo, downloadUrl }))
  },
  memberLevels() {
    return unwrap<MemberLevelRow[]>(client.get('/admin/member-levels'))
  },
  createMemberLevel(payload: Record<string, unknown>) {
    return unwrap<MemberLevelRow>(client.post('/admin/member-levels', payload))
  },
  updateMemberLevel(id: number, payload: Record<string, unknown>) {
    return unwrap<MemberLevelRow>(client.put('/admin/member-levels/' + id, payload))
  },
  memberTags() {
    return unwrap<MemberTagRow[]>(client.get('/admin/member-tags'))
  },
  createMemberTag(payload: Record<string, unknown>) {
    return unwrap<MemberTagRow>(client.post('/admin/member-tags', payload))
  },
  assignMemberTags(memberId: number, tagIds: number[]) {
    return unwrap<void>(client.put('/admin/members/' + memberId + '/tags', { tagIds }))
  },
  pointsProducts() {
    return unwrap<PointsProductRow[]>(client.get('/admin/points-products'))
  },
  createPointsProduct(payload: Record<string, unknown>) {
    return unwrap<PointsProductRow>(client.post('/admin/points-products', payload))
  },
  updatePointsProduct(id: number, payload: Record<string, unknown>) {
    return unwrap<PointsProductRow>(client.put('/admin/points-products/' + id, payload))
  },
  marketingCampaigns() {
    return unwrap<MarketingCampaignRow[]>(client.get('/admin/marketing-campaigns'))
  },
  createMarketingCampaign(payload: Record<string, unknown>) {
    return unwrap<MarketingCampaignRow>(client.post('/admin/marketing-campaigns', payload))
  },
  sendMarketingCampaign(id: number) {
    return unwrap<MarketingCampaignRow>(client.post('/admin/marketing-campaigns/' + id + '/send'))
  },
  storeBanners() {
    return unwrap<StoreBannerRow[]>(client.get('/admin/store-banners'))
  },
  createStoreBanner(payload: Record<string, unknown>) {
    return unwrap<StoreBannerRow>(client.post('/admin/store-banners', payload))
  },
  updateStoreBanner(id: number, payload: Record<string, unknown>) {
    return unwrap<StoreBannerRow>(client.put('/admin/store-banners/' + id, payload))
  },
  storePages() {
    return unwrap<StorePageRow[]>(client.get('/admin/store-pages'))
  },
  createStorePage(payload: Record<string, unknown>) {
    return unwrap<StorePageRow>(client.post('/admin/store-pages', payload))
  },
  updateStorePage(id: number, payload: Record<string, unknown>) {
    return unwrap<StorePageRow>(client.put('/admin/store-pages/' + id, payload))
  },
  contentPosts() {
    return unwrap<ContentPostRow[]>(client.get('/admin/content-posts'))
  },
  createContentPost(payload: Record<string, unknown>) {
    return unwrap<ContentPostRow>(client.post('/admin/content-posts', payload))
  },
  updateContentPost(id: number, payload: Record<string, unknown>) {
    return unwrap<ContentPostRow>(client.put('/admin/content-posts/' + id, payload))
  },
  assets() {
    return unwrap<AssetRow[]>(client.get('/admin/assets'))
  },
  uploadAsset(file: File, visibility: 'PUBLIC' | 'PRIVATE' = 'PUBLIC') {
    const form = new FormData()
    form.append('file', file)
    return unwrap<AssetRow>(client.post('/admin/assets', form, { params: { visibility } }))
  },
  deleteAsset(id: number) {
    return unwrap<void>(client.delete('/admin/assets/' + id))
  },
  async privateAssetBlob(id: number) {
    const response = await client.get<Blob>('/admin/assets/' + id + '/content', { responseType: 'blob' })
    return response.data
  },
  marketingActivities() {
    return unwrap<MarketingActivityRow[]>(client.get('/admin/marketing-activities'))
  },
  createMarketingActivity(payload: Record<string, unknown>) {
    return unwrap<MarketingActivityRow>(client.post('/admin/marketing-activities', payload))
  },
  updateMarketingActivity(id: number, payload: Record<string, unknown>) {
    return unwrap<MarketingActivityRow>(client.put('/admin/marketing-activities/' + id, payload))
  },
  seckillRequests() {
    return unwrap<SeckillRequestRow[]>(client.get('/admin/seckill/requests'))
  },
  fullReductions() {
    return unwrap<FullReductionRow[]>(client.get('/admin/full-reductions'))
  },
  createFullReduction(payload: Record<string, unknown>) {
    return unwrap<FullReductionRow>(client.post('/admin/full-reductions', payload))
  },
  updateFullReduction(id: number, payload: Record<string, unknown>) {
    return unwrap<FullReductionRow>(client.put('/admin/full-reductions/' + id, payload))
  },
  financeSummary(days = 30) {
    return unwrap<ReconciliationSummaryRow>(client.get('/admin/finance/reconciliation/summary', { params: { days } }))
  },
  reconciliation(days = 30) {
    return unwrap<ReconciliationRow[]>(client.get('/admin/finance/reconciliation', { params: { days } }))
  },
  leaderWithdrawals() {
    return unwrap<LeaderWithdrawalRow[]>(client.get('/admin/leader-withdrawals'))
  },
  reviewLeaderWithdrawal(id: number, approved: boolean, note: string) {
    return unwrap<LeaderWithdrawalRow>(client.post('/admin/leader-withdrawals/' + id + '/review', { approved, note }))
  },
  markLeaderWithdrawalPaid(id: number) {
    return unwrap<LeaderWithdrawalRow>(client.post('/admin/leader-withdrawals/' + id + '/paid'))
  },
  analytics(days = 30) {
    return unwrap<AnalyticsReportRow>(client.get('/admin/analytics/business', { params: { days } }))
  },
  wechatConfig() {
    return unwrap<import('../types').WechatConfigView>(client.get('/admin/wechat-config'))
  },
  updateWechatConfig(payload: Record<string, unknown>) {
    return unwrap<import('../types').WechatConfigView>(client.put('/admin/wechat-config', payload))
  },
  probeWechatConfig() {
    return unwrap<{ localPassed: boolean; wechatReachable: boolean; successMessage: string | null; errorMessage: string | null; serverPublicIp: string | null }>(
      client.post('/admin/wechat-config/probe')
    )
  },
  updatePickupPoint(id: number, payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.put('/admin/community/pickup-points/' + id, payload))
  },
  updateCommunity(id: number, payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.put('/admin/community/communities/' + id, payload))
  }
}

