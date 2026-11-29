import axios from 'axios'
import type {
  ApiEnvelope, AppointmentRow, AppointmentServiceRow, AuditRow, CategoryNode, CouponRow, CouponTemplateRow,
  DashboardData, FormRow, FormStatsRow, GroupBuyRow, InventoryAdjustmentRow, LoginResult,
  MemberRow, OrderDetailRow, OrderPageRow, PageResult, PointsView, ProductRow, RefundRow,
  ProductUpsertPayload, PlatformTenantCreatePayload, PlatformTenantRow, PlatformTenantStatus,
  RankingBoardRow, RankingConfigRow,
  SubscriptionAdminData, TenantInfo, TenantUserRow, TenantUserRole, TenantUserStatus,
  ShippingTemplateRow, LogisticsTrackRow, WaybillRow, ReviewRow, AfterSaleAdminRow, ServiceConversationRow,
  InvoiceRow, MemberLevelRow, MemberTagRow, PointsProductRow, MarketingCampaignRow,
  StoreBannerRow, StorePageRow, ContentPostRow, MarketingActivityRow, FullReductionRow,
  LeaderWithdrawalRow, ReconciliationRow, ReconciliationSummaryRow, AnalyticsReportRow, CommissionRow,
  SeckillRequestRow, AssetRow, StoreRow, WarehouseRow, WarehouseStockRow, TenantQuotaUsageRow
  , UnifiedNotificationRow, NotificationDeliveryRow, RiskEventRow, PrivacyConsentRow, PaymentBillSummaryRow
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
  platformTenants() {
    return unwrap<PlatformTenantRow[]>(client.get('/platform/tenants'))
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
  handleAfterSale(id: number, approved: boolean, note: string) {
    return unwrap<Record<string, unknown>>(client.post('/admin/after-sales/' + id + '/handle', { approved, note }))
  },
  receiveAfterSaleReturn(id: number, note: string) {
    return unwrap<AfterSaleAdminRow>(client.post('/admin/after-sales/' + id + '/receive-return', { note }))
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
  async exportOrders(status?: string) {
    const response = await client.get('/admin/orders/export.csv', { params: { status }, responseType: 'blob' })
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
  uploadAsset(file: File) {
    const form = new FormData()
    form.append('file', file)
    return unwrap<AssetRow>(client.post('/admin/assets', form))
  },
  deleteAsset(id: number) {
    return unwrap<void>(client.delete('/admin/assets/' + id))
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
    return unwrap<Record<string, unknown>>(client.get('/admin/wechat-config'))
  },
  updateWechatConfig(payload: Record<string, unknown>) {
    return unwrap<Record<string, unknown>>(client.put('/admin/wechat-config', payload))
  }
}

