const LABELS: Record<string, Record<string, string>> = {
  role: {
    MEMBER: '社区会员',
    PLATFORM_ADMIN: '平台管理员',
    OWNER: '商户负责人',
    MANAGER: '运营管理员',
    FULFILLMENT: '履约人员'
  },
  tenantStatus: {
    ACTIVE: '正常营业',
    SUSPENDED: '已暂停',
    CLOSED: '已关闭'
  },
  orderStatus: {
    PENDING: '待支付',
    PAID: '待发货',
    DELIVERING: '配送中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
    REFUNDED: '已退款'
  },
  refundStatus: {
    REQUESTED: '待提交',
    SUBMITTING: '提交中',
    PROCESSING: '退款处理中',
    SUCCESS: '退款已到账',
    FAILED: '退款失败'
  },
  paymentMode: {
    WECHAT: '微信支付',
    WECHAT_MOCK: '模拟支付',
    MOCK: '模拟支付',
    BALANCE: '余额支付',
    CASH: '现金支付'
  },
  deliveryType: {
    PICKUP: '社区自提',
    HOME: '送货上门'
  },
  afterSaleType: {
    REFUND: '仅退款',
    RETURN_REFUND: '退货退款',
    EXCHANGE: '换货',
    COMPLAINT: '投诉建议'
  },
  afterSaleStatus: {
    PENDING: '待商家处理',
    APPROVED: '已同意（待执行）',
    REFUNDING: '退款处理中',
    REFUND_FAILED: '退款失败',
    REFUNDED: '退款已到账',
    REJECTED: '已拒绝',
    WAIT_RETURN: '待顾客寄回',
    RETURNING: '待商家验收退货',
    RECEIVED: '换货已收货',
    WAIT_EXCHANGE: '待换货',
    EXCHANGED: '已换货',
    CANCELLED: '已取消'
  },
  groupBuyStatus: {
    DRAFT: '草稿',
    OPEN: '拼团中',
    ACTIVE: '进行中',
    SUCCESS: '已成团',
    FAILED: '未成团',
    CLOSED: '已结束',
    CANCELLED: '已取消'
  },
  groupSessionStatus: {
    OPEN: '拼团中',
    SUCCESS: '已成团',
    FAILED: '未成团',
    CLOSED: '已关闭',
    CANCELLED: '已取消'
  },
  deliveryBatchStatus: {
    DRAFT: '待发布',
    PENDING: '待配送',
    PREPARING: '备货中',
    READY: '待取货',
    DELIVERING: '配送中',
    COMPLETED: '已完成',
    CANCELLED: '已取消'
  },
  commissionStatus: {
    PENDING: '待结算',
    FROZEN: '冻结中',
    SETTLED: '已结算',
    CANCELLED: '已取消'
  },
  withdrawalStatus: {
    REQUESTED: '待审核',
    APPROVED: '待打款',
    REJECTED: '已驳回',
    PAID: '已打款',
    CANCELLED: '已取消'
  },
  notificationStatus: {
    UNREAD: '未读',
    READ: '已读'
  },
  deliveryStatus: {
    PENDING: '待发送',
    QUEUED: '排队中',
    SENT: '已发送',
    FAILED: '发送失败',
    MOCKED: '模拟发送',
    RETRY: '等待重试',
    CANCELLED: '已取消'
  },
  channel: {
    IN_APP: '站内消息',
    WECHAT: '微信订阅消息',
    WECHAT_SUBSCRIBE: '微信订阅消息',
    SMS: '短信'
  },
  event: {
    system: '系统消息',
    systemMessage: '系统消息',
    orderPaid: '订单支付',
    orderRefunded: '退款进度',
    orderShipped: '订单发货',
    orderCompleted: '订单完成',
    marketingCampaign: '会员活动',
    groupBuySuccess: '拼团成功',
    groupBuyFailed: '拼团失败',
    afterSaleUpdated: '售后进度'
  },
  logisticsStatus: {
    CREATED: '已创建运单',
    PICKED_UP: '已揽收',
    IN_TRANSIT: '运输中',
    DELIVERING: '派送中',
    SIGNED: '已签收',
    EXCEPTION: '物流异常',
    UPDATE: '物流更新',
    RETURNED: '已退回'
  },
  invoiceStatus: {
    REQUESTED: '待开票',
    ISSUED: '已开票',
    CANCELLED: '已作废'
  },
  invoiceType: {
    PERSONAL: '个人发票',
    COMPANY: '企业普通发票',
    VAT_SPECIAL: '增值税专用发票'
  },
  reviewStatus: {
    PENDING: '待审核',
    APPROVED: '已通过',
    REJECTED: '已隐藏'
  },
  formStatus: {
    DRAFT: '草稿',
    OPEN: '进行中',
    PUBLISHED: '已发布',
    CLOSED: '已关闭'
  },
  appointmentStatus: {
    BOOKED: '已预约',
    PENDING: '待确认',
    CONFIRMED: '已确认',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
    NO_SHOW: '未到店'
  },
  couponStatus: {
    UNUSED: '可使用',
    RESERVED: '下单占用中',
    USED: '已使用',
    EXPIRED: '已过期'
  },
  campaignStatus: {
    DRAFT: '草稿',
    SCHEDULED: '待发送',
    SENDING: '发送中',
    SENT: '已发送',
    FAILED: '发送失败',
    CANCELLED: '已取消'
  },
  privacyStatus: {
    GRANTED: '已授权',
    REVOKED: '已撤回',
    PENDING: '待授权'
  },
  privacyScope: {
    profile: '个人资料',
    order: '订单信息',
    delivery: '收货与配送',
    marketing: '营销通知'
  },
  contentStatus: {
    DRAFT: '草稿',
    PUBLISHED: '已发布',
    OFFLINE: '已下线',
    ARCHIVED: '已归档'
  },
  seckillRequestStatus: {
    QUEUED: '排队中',
    REQUESTED: '排队中',
    PROCESSING: '处理中',
    COMPLETED: '已完成',
    FAILED: '失败',
    CANCELLED: '已取消'
  },
  subscriptionStatus: {
    TRIAL: '试用中',
    ACTIVE: '服务中',
    GRACE: '宽限期',
    EXPIRED: '已到期',
    CANCELLED: '已取消'
  },
  subscriptionInvoiceStatus: {
    ISSUED: '待收款',
    PAID: '已收款',
    VOID: '已作废'
  },
  channelFlow: {
    WECHAT: '微信支付',
    WECHAT_MOCK: '模拟支付',
    MOCK: '模拟支付',
    BALANCE: '余额支付',
    MANUAL: '人工调整',
    SYSTEM: '系统记账'
  },
  billMismatchType: {
    MISSING_IN_BILL: '账单缺少订单',
    MISSING_LOCAL: '本地缺少订单',
    AMOUNT_MISMATCH: '金额不一致'
  },
  riskDecision: {
    BLOCK: '已拦截',
    ALLOW: '已放行'
  },
  riskSubjectType: {
    ORDER: '订单',
    COUPON_TEMPLATE: '优惠券模板',
    MARKETING_ACTIVITY: '营销活动',
    BARGAIN: '砍价活动',
    POINTS_PRODUCT: '积分商品'
  },
  servicePlan: {
    STANDARD: '标准版',
    PROFESSIONAL: '专业版',
    ENTERPRISE: '企业版'
  }
}

export function label(group: string, value: unknown, fallback = '未设置'): string {
  if (value === null || value === undefined || value === '') return fallback
  const key = String(value)
  const labels = LABELS[group]
  return labels?.[key] || labels?.[key.toUpperCase()] || key
}

export function roleLabel(value: unknown): string {
  return label('role', value, '未知角色')
}
