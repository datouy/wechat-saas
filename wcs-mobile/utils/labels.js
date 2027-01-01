const LABELS = {
  role: {
    MEMBER: '社区会员',
    PLATFORM_ADMIN: '平台管理员',
    OWNER: '商户负责人',
    MANAGER: '运营管理员',
    FULFILLMENT: '履约人员'
  },
  orderStatus: {
    PENDING: '待支付',
    PAID: '待发货',
    DELIVERING: '配送中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
    REFUNDED: '已退款'
  },
  deliveryType: {
    PICKUP: '社区自提',
    HOME: '送货上门'
  },
  paymentMode: {
    WECHAT: '微信支付',
    WECHAT_MOCK: '模拟支付',
    MOCK: '模拟支付'
  },
  couponStatus: {
    UNUSED: '可使用',
    RESERVED: '下单占用中',
    USED: '已使用',
    EXPIRED: '已过期'
  },
  afterSaleType: {
    REFUND: '仅退款',
    RETURN_REFUND: '退货退款',
    EXCHANGE: '换货',
    COMPLAINT: '投诉建议'
  },
  afterSaleStatus: {
    PENDING: '待商家处理',
    APPROVED: '已受理，正在处理',
    REFUNDING: '退款处理中',
    REFUND_FAILED: '退款失败，请联系商家',
    REFUNDED: '退款已原路退回',
    REJECTED: '未通过',
    WAIT_RETURN: '请寄回商品',
    RETURNING: '退货途中，待商家收货',
    RECEIVED: '商家已收到退货',
    WAIT_EXCHANGE: '待换货',
    EXCHANGED: '已换货',
    CANCELLED: '已取消'
  },
  invoiceStatus: {
    REQUESTED: '待开票',
    ISSUED: '已开票'
  },
  redemptionStatus: {
    COMPLETED: '已兑换'
  },
  withdrawalStatus: {
    REQUESTED: '审核中',
    APPROVED: '已通过',
    REJECTED: '已驳回',
    PAID: '已打款'
  },
  privacyStatus: {
    GRANTED: '已授权',
    REVOKED: '已撤回',
    NOT_GRANTED: '待授权'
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
    MOCKED: '模拟发送'
  },
  channel: {
    IN_APP: '站内消息',
    WECHAT_SUBSCRIBE: '微信订阅消息',
    SMS: '短信',
    WECHAT: '微信消息'
  },
  event: {
    orderPaid: '订单支付',
    orderRefunded: '退款进度',
    marketingCampaign: '会员活动',
    system: '系统通知'
  },
  logisticsStatus: {
    CREATED: '已揽收',
    PICKED_UP: '已揽收',
    IN_TRANSIT: '运输中',
    DELIVERING: '派送中',
    SIGNED: '已签收',
    EXCEPTION: '物流异常',
    UPDATE: '物流更新'
  },
  groupBuyStatus: {
    OPEN: '拼团中',
    SUCCESS: '已成团',
    FAILED: '未成团',
    CANCELLED: '已取消'
  },
  contentBlockType: {
    HERO: '首屏主视觉',
    IMAGE: '图片',
    PRODUCT: '商品卡片',
    CONTENT: '图文内容',
    NOTICE: '公告'
  },
  appointmentStatus: {
    BOOKED: '已预约',
    CANCELLED: '已取消',
    COMPLETED: '已完成'
  }
}

export function label(group, value, fallback = '') {
  if (value === null || value === undefined || value === '') return fallback
  return LABELS[group]?.[value] || String(value)
}
