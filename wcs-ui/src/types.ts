export interface UserInfo {
  id: number
  username: string
  displayName: string
  role: string
  storeId: number | null
  permissions: string[]
}

export interface AuthSessionRow {
  id: number
  deviceLabel: string
  ipAddress: string | null
  createdAt: string
  lastActiveAt: string
  expiresAt: string
  current: boolean
}

export type TenantUserRole = 'OWNER' | 'MANAGER' | 'FULFILLMENT'
export type TenantUserStatus = 'ACTIVE' | 'DISABLED'

export interface TenantUserRow {
  id: number
  username: string
  displayName: string
  role: TenantUserRole
  status: TenantUserStatus
  storeId: number | null
  permissions: string[]
  createdAt: string
}

export interface TenantInfo {
  id: number
  code: string
  name: string
  status: string
}

export type PlatformTenantStatus = 'ACTIVE' | 'SUSPENDED' | 'CLOSED'

export interface PlatformTenantRow {
  id: number
  code: string
  name: string
  status: PlatformTenantStatus
  expiresAt: string | null
  planCode: string
  maxMembers: number
  maxProducts: number
  maxStaff: number
  maxStores: number
  maxStorageMb: number
  createdAt: string
}

export interface PlatformTenantCreatePayload {
  code: string
  name: string
  ownerUsername: string
  ownerPassword: string
  ownerDisplayName: string
  expiresAt: string | null
  planCode?: string
}

export interface PlatformTenantStats {
  total: number
  active: number
  suspended: number
  closed: number
}

export interface ServicePlan {
  id: number
  code: string
  name: string
  description: string | null
  priceCent: number
  billingMonths: number
  trialDays: number
  graceDays: number
  maxMembers: number
  maxProducts: number
  maxStaff: number
  maxStores: number
  maxStorageMb: number
  active: boolean
}

export type SubscriptionStatus = 'TRIAL' | 'ACTIVE' | 'GRACE' | 'EXPIRED' | 'CANCELLED'

export interface TenantSubscription {
  tenantId: number
  planCode: string
  planName: string
  status: SubscriptionStatus
  currentPeriodStart: string
  currentPeriodEnd: string | null
  trialEndsAt: string | null
  graceEndsAt: string | null
  autoRenew: boolean
  priceCent: number
  billingMonths: number
  trialDays: number
  graceDays: number
  maxMembers: number
  maxProducts: number
  maxStaff: number
  maxStores: number
  maxStorageMb: number
}

export interface SubscriptionInvoice {
  id: number
  invoiceNo: string
  planCode: string
  amountCent: number
  billingCycles: number
  coverageStart: string
  coverageEnd: string
  status: 'ISSUED' | 'PAID' | 'VOID'
  invoiceTitle: string | null
  taxNo: string | null
  email: string | null
  downloadUrl: string | null
  paymentChannel: string | null
  paymentReference: string | null
  issuedAt: string
  paidAt: string | null
}

export interface LoginResult {
  token: string
  expiresIn: number
  user: UserInfo
  tenant: TenantInfo
  mfaEnabled: boolean
}

export interface TokenRefreshResult {
  token: string
  expiresIn: number
}

export interface ApiEnvelope<T> {
  success: boolean
  data: T
  message: string
  code: string
}

export interface PageResult<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

export interface DashboardData {
  todayOrders: number
  todayAmountCent: number
  pendingOrders: number
  memberCount: number
  productCount: number
  recentOrders: OrderRow[]
  todos: DashboardTodo[]
  onboarding: DashboardOnboardingTask[]
}

export interface DashboardTodo {
  key: string
  title: string
  detail: string
  count: number
  action: string
  route: string
  tone: 'urgent' | 'attention' | 'normal'
}

export interface DashboardOnboardingTask {
  key: string
  title: string
  detail: string
  route: string
  action: string
  completed: boolean
}

export interface OrderRow {
  id: number
  orderNo: string
  status: string
  payAmountCent: number
  memberName: string
  createdAt: string
}

export interface ProductRow {
  id: number
  name: string
  description: string
  imageUrl: string
  categoryId: number | null
  priceCent: number
  originalPriceCent: number
  stock: number
  sales: number
  onSale: boolean
  createdAt: string
  detailHtml: string | null
  galleryImages: string[]
  unit: string
  specs: ProductSpecRow[]
  skus: ProductSkuRow[]
}

export interface ProductSpecRow {
  id?: number
  name: string
  values: string[]
}

export interface ProductSkuRow {
  id?: number
  skuCode: string
  specs: Record<string, string>
  specName?: string
  priceCent: number
  originalPriceCent: number
  stock: number
  sales?: number
  imageUrl: string | null
  enabled: boolean
}

export interface CategoryNode {
  id: number
  parentId: number | null
  name: string
  imageUrl: string | null
  sortOrder: number
  enabled: boolean
  createdAt: string
  children: CategoryNode[]
}

export interface ProductUpsertPayload {
  name: string
  description: string
  imageUrl?: string
  categoryId?: number | null
  detailHtml?: string
  galleryImages?: string[]
  unit?: string
  priceCent: number
  originalPriceCent: number
  stock?: number
  onSale: boolean
  specs?: ProductSpecRow[]
  skus?: ProductSkuRow[]
}

export interface InventoryAdjustmentRow {
  id: number
  productId: number
  productName: string
  skuId: number | null
  skuName: string | null
  beforeStock: number
  delta: number
  afterStock: number
  reason: string
  actorName: string
  createdAt: string
  undoneAt: string | null
  reversedAdjustmentId: number | null
}

export interface ProductImportError {
  row: number
  field: string
  message: string
}

export interface ProductImportResult {
  dryRun: boolean
  totalRows: number
  validRows: number
  importedRows: number
  errors: ProductImportError[]
  canImport: boolean
}

export interface OrderPageRow {
  id: number
  orderNo: string
  status: string
  paymentMode: string
  goodsAmountCent: number
  shippingFeeCent: number
  payAmountCent: number
  refundedAmountCent: number
  refundProcessingAmountCent: number
  memberName: string
  logisticsCompany: string
  logisticsNo: string
  createdAt: string
  deliveredAt: string | null
  completedAt: string | null
  couponAmountCent: number
  marketingDiscountCent: number
  memberDiscountCent: number
  memberLevelName: string | null
  deliveryType: string
  pickupPointId: number | null
  pickupPointName: string | null
  receiverName: string | null
  receiverPhone: string | null
  deliveryAddress: string | null
  pickupCode: string | null
  pickupAddress?: string | null
  remark?: string | null
  pickupVerifiedAtText?: string | null
  refundStatusSummary?: string | null
  items?: OrderItemRow[]
}

export interface OrderItemRow {
  id: number
  productId: number
  productName: string
  skuId: number | null
  skuName: string | null
  unitPriceCent: number
  quantity: number
  subtotalCent: number
}

export interface RefundRow {
  id: number
  refundNo: string
  amountCent: number
  reason: string
  status: string
  createdAt: string
  errorMessage?: string | null
}

export interface DiscrepancyOrderRow {
  orderId: number
  orderNo: string
  status: string
  payAmountCent: number
  ledgerInflowCent: number
  ledgerOutflowCent: number
  refundedAmountCent: number
  reason: string
}

export interface OrderDetailRow {
  order: OrderPageRow
  items: OrderItemRow[]
  refunds: RefundRow[]
}

export interface MemberRow {
  id: number
  nickname: string
  phone: string
  points: number
  totalSpentCent: number
  orderCount: number
  createdAt: string
}

export interface PointsLedgerRow {
  id: number
  changeAmount: number
  reason: string
  refId: string
  createdAt: string
}

export interface PointsView {
  memberId: number
  nickname: string
  balance: number
  ledger: PointsLedgerRow[]
}

export interface AuditRow {
  id: number
  tenantId: number
  actorType: string
  actorId: number | null
  actorName: string
  action: string
  resource: string
  resourceId: string
  detail: string
  createdAt: string
}


export interface CouponTemplateRow {
  id: number
  name: string
  thresholdCent: number
  amountCent: number
  validDays: number
  limitPerMember: number
  enabled: boolean
  createdAt: string
}

export interface CouponRow {
  id: number
  templateId: number
  memberId: number
  name: string
  thresholdCent: number
  amountCent: number
  status: string
  expireAt: string
  createdAt: string
}

export interface GroupBuyRow {
  id: number
  productId: number
  skuId: number | null
  productName: string
  skuName: string
  title: string
  description: string | null
  coverImageUrl: string | null
  groupPriceCent: number
  minParticipants: number
  maxParticipants: number
  maxPerMember: number
  sessionExpireMinutes: number
  status: string
  startAt: string
  endAt: string
  successAt: string | null
  participantCount: number
  remaining: number
  createdAt: string
  sessions: GroupBuySessionRow[]
}

export interface GroupBuySessionRow {
  id: number
  activityId: number
  activityTitle: string
  productId: number
  skuId: number | null
  inviteCode: string
  leaderMemberId: number
  leaderName: string
  status: string
  requiredParticipants: number
  maxParticipants: number
  paidCount: number
  pendingCount: number
  remaining: number
  endAt: string
  successAt: string | null
  createdAt: string
  currentMemberId: number | null
  currentMemberStatus: string | null
  currentOrderId: number | null
}

export interface RankingConfigRow {
  id: number
  rankingType: 'PRODUCT' | 'LEADER' | 'MEMBER' | 'COMMUNITY'
  title: string
  periodDays: number
  limitSize: number
  enabled: boolean
  updatedAt: string
}

export interface RankingEntryRow {
  rank: number
  subjectId: number
  name: string
  valueCent: number
  secondaryValue: number
  unit: string
}

export interface RankingBoardRow {
  rankingType: string
  title: string
  periodDays: number
  limitSize: number
  generatedAt: string
  entries: RankingEntryRow[]
}

export interface FormField {
  id: string
  label: string
  type: string
  options: string[]
  required: boolean
}

export interface FormRow {
  id: number
  title: string
  description: string
  fields: FormField[]
  status: string
  createdAt: string
}

export interface FormStatsRow {
  formId: number
  title: string
  total: number
  fields: Array<{
    id: string
    label: string
    type: string
    distribution: Record<string, number>
    average: number | null
    answered: number
  }>
}

export interface AppointmentServiceRow {
  id: number
  name: string
  priceCent: number
  durationMinutes: number
  capacityPerSlot: number
  slots: string[]
  enabled: boolean
  createdAt: string
}

export interface AppointmentRow {
  id: number
  serviceId: number
  serviceName: string
  memberId: number
  appointmentDate: string
  slot: string
  note: string
  status: string
  createdAt: string
}

export interface SubscriptionAdminData {
  templates: Record<string, { templateId?: string; page?: string }>
  outbox: Array<{
    id: number
    event: string
    title: string
    templateId: string
    status: string
    attempts: number
    error: string
    sentAt: string | null
    createdAt: string
  }>
}

export interface ShippingZoneRow {
  id?: number
  provincePattern: string
  cityPattern: string
  feeCent: number
  freeThresholdCent: number | null
}

export interface ShippingTemplateRow {
  id?: number
  name: string
  defaultFeeCent: number
  freeThresholdCent: number | null
  enabled: boolean
  isDefault: boolean
  zones: ShippingZoneRow[]
}

export interface LogisticsTrackRow {
  id: number
  nodeTime: string
  company: string | null
  trackingNo: string | null
  description: string
  status: string | null
}

export interface WaybillRow {
  id: number
  orderId: number
  provider: string
  company: string
  waybillNo: string
  status: string
  createdAt: string
}

export interface ReviewRow {
  id: number
  memberId: number
  orderId: number
  orderItemId: number
  productId: number
  skuId: number | null
  rating: number
  content: string
  images: string[]
  status: string
  merchantReply: string | null
  repliedAt: string | null
  createdAt: string
}

export interface AfterSaleAdminRow {
  id: number
  orderId: number
  orderNo: string | null
  memberId: number
  memberName: string | null
  type: string
  reason: string
  desiredAmountCent: number
  status: string
  evidenceAssetIds?: number[]
  handleNote: string | null
  handledAt: string | null
  slaDeadline: string
  overdue: boolean
  returnCompany: string | null
  returnTrackingNo: string | null
  returnedAt: string | null
  receivedAt: string | null
  exchangeCompany: string | null
  exchangeTrackingNo: string | null
  exchangeShippedAt: string | null
  exchangedAt: string | null
  createdAt: string
  refundStatus?: string | null
  refundAmountCent?: number | null
  refundError?: string | null
  orderItemId?: number | null
}

export interface ServiceMessageRow {
  id: number
  senderType: string
  senderId: number | null
  content: string
  createdAt: string
}

export interface ServiceConversationRow {
  id: number
  memberId: number
  memberName: string
  status: string
  assignedUserId: number | null
  lastMessageAt: string
  messages: ServiceMessageRow[]
}

export interface InvoiceRow {
  id: number
  orderId: number
  invoiceType: string
  title: string
  taxNo: string | null
  email: string | null
  status: string
  invoiceNo: string | null
  downloadUrl: string | null
  issuedAt: string | null
  createdAt: string
}

export interface MemberLevelRow {
  id: number
  name: string
  minSpentCent: number
  minOrders: number
  pointsMultiplierBps: number
  discountBps: number
  freeShipping: boolean
  benefitsJson: string
  enabled: boolean
}

export interface MemberTagRow {
  id: number
  name: string
  color: string | null
}

export interface PointsProductRow {
  id: number
  name: string
  imageUrl: string | null
  pointsCost: number
  stock: number
  enabled: boolean
}

export interface MarketingCampaignRow {
  id: number
  name: string
  audienceType: string
  levelId: number | null
  tagId: number | null
  minOrders: number
  couponTemplateId: number | null
  messageTitle: string
  messageContent: string
  status: string
  recipientCount: number
  channelsJson?: string
  sentAt: string | null
  createdAt: string
}

export interface StoreBannerRow {
  id: number
  title: string | null
  imageUrl: string
  linkUrl: string | null
  sortOrder: number
  enabled: boolean
}

export interface StorePageRow {
  id: number
  slug: string
  title: string
  blocksJson: string
  status: string
  publishedAt: string | null
  createdAt: string
}

export interface ContentPostRow {
  id: number
  title: string
  coverUrl: string | null
  summary: string | null
  contentHtml: string | null
  productIdsJson: string
  status: string
  publishedAt: string | null
  createdAt: string
}

export interface AssetRow {
  id: number
  key: string
  originalName: string
  mimeType: string
  sizeBytes: number
  provider: string
  url: string
  visibility?: 'PUBLIC' | 'PRIVATE'
  createdAt: string
}

export interface MarketingActivityRow {
  id: number
  activityType: string
  title: string
  productId: number
  skuId: number
  priceCent: number
  stock: number
  usedStock: number
  perMember: number
  startAt: string
  endAt: string
  costCent: number
  configJson: string
  enabled: boolean
}

export interface SeckillRequestRow {
  id: number
  requestNo: string
  activityId: number
  memberId: number
  status: string
  orderId: number | null
  errorMessage: string | null
  createdAt: string
  updatedAt: string
}

export interface FullReductionRow {
  id: number
  title: string
  thresholdCent: number
  discountCent: number
  startAt: string
  endAt: string
  enabled: boolean
}

export interface LeaderWithdrawalRow {
  id: number
  leaderId: number
  memberId: number
  amountCent: number
  accountName: string
  accountNo: string
  bankName: string | null
  status: string
  reviewNote: string | null
  reviewedAt: string | null
  paidAt: string | null
  createdAt: string
}

export interface CommissionRow {
  id: number
  orderId: number
  orderNo: string
  leaderId: number
  pickupPointId: number | null
  amountCent: number
  status: string
  settledAt: string | null
  createdAt: string
}

export interface ReconciliationRow {
  date: string
  channel: string
  inflowCent: number
  outflowCent: number
  netCent: number
}

export interface ReconciliationSummaryRow {
  days: number
  expectedInflowCent: number
  expectedOutflowCent: number
  actualInflowCent: number
  actualOutflowCent: number
  expectedNetCent: number
  actualNetCent: number
  differenceCent: number
  balanced: boolean
}

export interface AnalyticsCampaignRow {
  activityId: number
  title: string
  type: string
  costCent: number
  revenueCent: number
  roi: number
}

export interface AnalyticsReportRow {
  days: number
  since: string
  views: number
  cartAdds: number
  orderCount: number
  paidCount: number
  repurchaseEvents: number
  buyers: number
  repeatBuyers: number
  repurchaseRate: number
  revenueCent: number
  viewToCartRate: number
  cartToOrderRate: number
  orderToPaidRate: number
  viewToPaidRate: number
  funnel: Array<{ name: string; count: number }>
  campaignRoi: AnalyticsCampaignRow[]
}

export interface StoreRow {
  id: number
  code: string
  name: string
  address: string | null
  phone: string | null
  enabled: boolean
  isDefault: boolean
}

export interface WarehouseRow {
  id: number
  storeId: number
  code: string
  name: string
  address: string | null
  enabled: boolean
  isDefault: boolean
}

export interface WarehouseStockRow {
  id: number
  skuId: number
  skuName: string
  stock: number
  lockedStock: number
  updatedAt: string
}

export interface TenantQuotaUsageRow {
  planCode: string
  maxMembers: number
  memberCount: number
  maxProducts: number
  productCount: number
  maxStaff: number
  staffCount: number
  maxStores: number
  storeCount: number
  maxStorageMb: number
  storageUsedMb: number
}

export interface NotificationDeliveryRow {
  id: number
  notificationId: number
  channel: string
  status: string
  attempts: number
  providerMessageId: string | null
  errorMessage: string | null
  sentAt: string | null
  createdAt: string
}

export interface UnifiedNotificationRow {
  id: number
  memberId: number
  eventCode: string
  title: string
  content: string
  pagePath: string | null
  status: string
  readAt: string | null
  createdAt: string
  deliveries: NotificationDeliveryRow[]
}

export interface RiskEventRow {
  id: number
  memberId: number
  actionCode: string
  subjectType: string | null
  subjectId: string | null
  decision: string
  riskScore: number
  reason: string | null
  metadataJson: string | null
  createdAt: string
}

export interface PrivacyConsentRow {
  id: number
  memberId: number
  policyVersion: string
  scopes: string[]
  status: string
  grantedAt: string | null
  revokedAt: string | null
  ipAddress: string | null
  createdAt: string
}

export interface PaymentBillMismatchRow {
  type: string
  orderNo: string
  localAmountCent: number
  billAmountCent: number
  message: string
}

export interface PaymentBillSummaryRow {
  date: string
  localCount: number
  billCount: number
  matchedAmountCent: number
  localAmountCent: number
  billAmountCent: number
  differenceCent: number
  balanced: boolean
  mismatches: PaymentBillMismatchRow[]
  localRefundCent?: number
  billRefundCent?: number
}

export interface WechatCheckItem {
  key: string
  label: string
  passed: boolean
  message: string
}

export interface WechatConfigView {
  appId: string | null
  hasAppSecret: boolean
  mchId: string | null
  hasApiV3Key: boolean
  serialNo: string | null
  hasPrivateKey: boolean
  publicKeyId: string | null
  hasPublicKey: boolean
  notifyUrl: string | null
  subscribeTemplatesJson: string | null
  mock: boolean
  paymentEnabled: boolean
  loginReady: boolean
  paymentReady: boolean
  checks: WechatCheckItem[]
}

