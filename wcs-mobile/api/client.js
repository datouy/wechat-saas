const BASE_URL = import.meta.env.VITE_API_BASE
  || (import.meta.env.DEV ? 'http://127.0.0.1:8080/api' : '/api')

function token() {
  return uni.getStorageSync('wechat_saas_token') || ''
}

let refreshPromise = null

export function clearSession() {
  uni.removeStorageSync('wechat_saas_token')
  uni.removeStorageSync('wechat_saas_refresh_token')
  uni.removeStorageSync('wechat_saas_user')
  uni.removeStorageSync('wechat_saas_tenant')
}

function clearTokens() {
  clearSession()
  const pages = getCurrentPages()
  const current = pages.length ? pages[pages.length - 1].route : ''
  if (current !== 'pages/login/login') {
    uni.reLaunch({ url: '/pages/login/login' })
  }
}

function refreshAccessToken() {
  if (!refreshPromise) {
    refreshPromise = new Promise((resolve, reject) => {
      const refreshToken = uni.getStorageSync('wechat_saas_refresh_token') || ''
      if (!refreshToken) {
        clearTokens()
        reject(new Error('登录状态已失效，请重新登录'))
        return
      }
      uni.request({
        url: BASE_URL + '/wx/refresh',
        method: 'POST',
        data: { refreshToken },
        header: { 'Content-Type': 'application/json' },
        timeout: 15000,
        success(response) {
          const body = response.data
          if (response.statusCode >= 200 && response.statusCode < 300 && body && body.success) {
            uni.setStorageSync('wechat_saas_token', body.data.token)
            uni.setStorageSync('wechat_saas_refresh_token', body.data.refreshToken)
            resolve(body.data.token)
          } else {
            if ([401, 403].includes(response.statusCode)) clearTokens()
            const fallback = response.statusCode >= 500
              ? '服务暂时不可用，请稍后重试' : '登录状态已失效，请重新登录'
            reject(new Error(body && body.message ? body.message : fallback))
          }
        },
        fail(error) { reject(networkError(error)) }
      })
    }).finally(() => { refreshPromise = null })
  }
  return refreshPromise
}

function request(path, options = {}, authRetried = false) {
  return new Promise((resolve, reject) => {
    const header = Object.assign({}, options.header || {})
    const current = token()
    if (current) header.Authorization = 'Bearer ' + current
    if (options.method && options.method !== 'GET') header['Content-Type'] = 'application/json'
    uni.request({
      url: BASE_URL + path,
      method: options.method || 'GET',
      data: options.data,
      header,
      timeout: 15000,
      success(response) {
        const body = response.data
        if (response.statusCode >= 200 && response.statusCode < 300 && body && body.success) {
          resolve(body.data)
          return
        }
        const isAuthRequest = path.includes('/wx/login') || path.includes('/wx/refresh') || path.includes('/wx/logout')
        if (response.statusCode === 401 && !authRetried && current && !isAuthRequest) {
          refreshAccessToken()
            .then(() => resolve(request(path, options, true)))
            .catch(reject)
          return
        }
        if (response.statusCode === 401) clearTokens()
        const fallback = response.statusCode >= 500
          ? '服务暂时不可用，请稍后重试' : '请求失败，请稍后重试'
        reject(new Error(body && body.message ? body.message : fallback))
      },
      fail(error) {
        reject(networkError(error))
      }
    })
  })
}

function networkError(error) {
  const message = String((error && error.errMsg) || '')
  if (/timeout/i.test(message)) return new Error('请求超时，请检查网络后重试')
  return new Error('网络连接失败，请检查网络后重试')
}

export function newIdempotencyKey(prefix = 'order') {
  return prefix + '-' + Date.now() + '-' + Math.random().toString(16).slice(2)
}

export const api = {
  resolveTenant({ tenantCode = '', scene = '', appId = '' } = {}) {
    const query = new URLSearchParams()
    if (tenantCode) query.set('tenant', tenantCode)
    if (scene) query.set('scene', scene)
    if (appId) query.set('appId', appId)
    return request('/public/tenant/resolve' + (query.toString() ? '?' + query.toString() : ''))
  },
  wxLogin(code, { tenantCode = '', scene = '', appId = '' } = {}) {
    return request('/wx/login', {
      method: 'POST',
      data: { code, tenantCode, scene, appId }
    })
  },
  logout(refreshToken) {
    return request('/wx/logout', { method: 'POST', data: { refreshToken } })
  },
  products(params = {}) {
    const query = new URLSearchParams({ page: String(params.page || 1), size: String(params.size || 20) })
    if (params.keyword) query.set('keyword', params.keyword)
    if (params.categoryId) query.set('categoryId', String(params.categoryId))
    if (params.sort) query.set('sort', params.sort)
    return request('/member/products?' + query.toString())
  },
  product(id) {
    return request('/member/products/' + id)
  },
  productCategories() {
    return request('/member/product-categories')
  },
  hotProducts(days = 7, limit = 10) {
    return request('/member/discovery/hot?days=' + days + '&limit=' + limit)
  },
  recommendations(limit = 10) {
    return request('/member/discovery/recommendations?limit=' + limit)
  },
  ranking(type, days) {
    const query = new URLSearchParams({ type })
    if (days) query.set('days', String(days))
    return request('/member/rankings?' + query.toString())
  },
  coupons() {
    return request('/member/coupons')
  },
  couponTemplates() {
    return request('/member/coupons/templates')
  },
  claimCoupon(id) {
    return request('/member/coupons/claim/' + id, { method: 'POST', data: {} })
  },
  groupBuys() {
    return request('/member/group-buys')
  },
  joinGroupBuy(id) {
    return request('/member/group-buys/' + id + '/join', { method: 'POST', data: {} })
  },
  startGroupBuy(id) {
    return request('/member/group-buys/' + id + '/sessions', { method: 'POST', data: {} })
  },
  joinGroupSession(id) {
    return request('/member/group-buys/sessions/' + id + '/join', { method: 'POST', data: {} })
  },
  joinGroupInvite(code) {
    return request('/member/group-buys/invites/' + encodeURIComponent(code) + '/join', { method: 'POST', data: {} })
  },
  subscriptions() {
    return request('/member/subscriptions')
  },
  authorizeSubscription(decisions) {
    return request('/member/subscriptions/authorize', { method: 'POST', data: { decisions } })
  },
  appointmentServices() {
    return request('/member/appointment-services')
  },
  appointmentSlots(serviceId, date) {
    const query = new URLSearchParams({ serviceId: String(serviceId), date })
    return request('/member/appointment-slots?' + query.toString())
  },
  appointments() {
    return request('/member/appointments')
  },
  bookAppointment(payload) {
    return request('/member/appointments', { method: 'POST', data: payload })
  },
  cancelAppointment(id) {
    return request('/member/appointments/' + id + '/cancel', { method: 'POST', data: {} })
  },
  forms() {
    return request('/member/forms')
  },
  form(id) {
    return request('/member/forms/' + id)
  },
  submitForm(id, answers) {
    return request('/member/forms/' + id + '/submit', { method: 'POST', data: { answers } })
  },
  pickupPoints() {
    return request('/member/pickup-points')
  },
  addresses() {
    return request('/member/addresses')
  },
  createAddress(payload) {
    return request('/member/addresses', { method: 'POST', data: payload })
  },
  cart() {
    return request('/member/cart')
  },
  addToCart(productId, skuId, quantity = 1) {
    return request('/member/cart', { method: 'POST', data: { productId, skuId, quantity } })
  },
  updateCartItem(id, quantity) {
    return request('/member/cart/' + id, { method: 'PUT', data: { quantity } })
  },
  removeCartItem(id) {
    return request('/member/cart/' + id, { method: 'DELETE' })
  },
  clearCart() {
    return request('/member/cart', { method: 'DELETE' })
  },
  createOrder(payload, idempotencyKey) {
    return request('/member/orders', {
      method: 'POST',
      data: payload,
      header: { 'Idempotency-Key': idempotencyKey }
    })
  },
  quoteOrder(payload, seckill = false) {
    return request('/member/orders/quote' + (seckill ? '?seckill=true' : ''), {
      method: 'POST',
      data: payload
    })
  },
  orders() {
    return request('/member/orders')
  },
  order(id) {
    return request('/member/orders/' + id)
  },
  pickupQr(id) {
    return request('/member/orders/' + id + '/pickup-qr')
  },
  logistics(orderId) {
    return request('/member/orders/' + orderId + '/logistics')
  },
  payOrder(id) {
    return request('/member/payments/orders/' + id + '/pay', { method: 'POST', data: {} })
  },
  syncPayment(id) {
    return request('/member/payments/orders/' + id + '/sync', { method: 'POST', data: {} })
  },
  cancelOrder(id, reason) {
    return request('/member/orders/' + id + '/cancel', { method: 'POST', data: { reason: reason || '用户主动取消' } })
  },
  afterSales() {
    return request('/member/after-sales')
  },
  createAfterSale(payload) {
    return request('/member/after-sales', { method: 'POST', data: payload })
  },
  cancelAfterSale(id) {
    return request('/member/after-sales/' + id + '/cancel', { method: 'POST', data: {} })
  },
  submitAfterSaleReturn(id, payload) {
    return request('/member/after-sales/' + id + '/return-shipment', { method: 'POST', data: payload })
  },
  favorites() {
    return request('/member/favorites')
  },
  addFavorite(productId) {
    return request('/member/favorites/' + productId, { method: 'POST', data: {} })
  },
  removeFavorite(productId) {
    return request('/member/favorites/' + productId, { method: 'DELETE' })
  },
  reviews(productId) {
    return request('/member/products/' + productId + '/reviews')
  },
  createReview(payload) {
    return request('/member/reviews', { method: 'POST', data: payload })
  },
  serviceConversation() {
    return request('/member/service-conversation')
  },
  sendServiceMessage(content) {
    return request('/member/service-conversation/messages', { method: 'POST', data: { content } })
  },
  invoices() {
    return request('/member/invoices')
  },
  requestInvoice(payload) {
    return request('/member/invoices', { method: 'POST', data: payload })
  },
  membership() {
    return request('/member/membership')
  },
  memberLevels() {
    return request('/member/levels')
  },
  pointsProducts() {
    return request('/member/points-products')
  },
  redeemPointsProduct(id) {
    return request('/member/points-products/' + id + '/redeem', { method: 'POST', data: {} })
  },
  pointsRedemptions() {
    return request('/member/points-redemptions')
  },
  marketingMessages() {
    return request('/member/marketing-messages')
  },
  notifications() {
    return request('/member/notifications')
  },
  notificationUnreadCount() {
    return request('/member/notifications/unread-count')
  },
  readNotification(id) {
    return request('/member/notifications/' + id + '/read', { method: 'POST', data: {} })
  },
  readAllNotifications() {
    return request('/member/notifications/read-all', { method: 'POST', data: {} })
  },
  privacyPolicy() {
    return request('/member/privacy/policy')
  },
  savePrivacyConsent(payload) {
    return request('/member/privacy/consent', { method: 'POST', data: payload })
  },
  exportPrivacyData() {
    return request('/member/privacy/export')
  },
  closePrivacyAccount(confirmation) {
    return request('/member/privacy/account/close', { method: 'POST', data: { confirmation } })
  },
  uploadPrivateAsset(filePath) {
    return new Promise((resolve, reject) => {
      uni.uploadFile({
        url: BASE_URL + '/member/assets',
        filePath,
        name: 'file',
        header: token() ? { Authorization: 'Bearer ' + token() } : {},
        timeout: 30000,
        success(response) {
          let body = response.data
          try { body = typeof body === 'string' ? JSON.parse(body) : body } catch { /* keep raw response */ }
          if (response.statusCode >= 200 && response.statusCode < 300 && body?.success) {
            resolve(body.data)
          } else {
            reject(new Error(body?.message || '凭证上传失败，请稍后重试'))
          }
        },
        fail(error) { reject(networkError(error)) }
      })
    })
  },
  storefront() {
    return request('/member/storefront')
  },
  storePage(slug) {
    return request('/member/store-pages/' + encodeURIComponent(slug))
  },
  contentPost(id) {
    return request('/member/content-posts/' + id)
  },
  marketingActivities() {
    return request('/member/marketing-activities')
  },
  fullReductions() {
    return request('/member/full-reductions')
  },
  startBargain(id) {
    return request('/member/marketing-activities/' + id + '/bargain/start', { method: 'POST', data: {} })
  },
  startSeckill(activityId, payload, idempotencyKey) {
    return request('/member/seckill/' + activityId + '/orders', {
      method: 'POST',
      data: payload,
      header: { 'Idempotency-Key': idempotencyKey }
    })
  },
  seckillRequest(requestNo) {
    return request('/member/seckill/requests/' + encodeURIComponent(requestNo))
  },
  helpBargain(participationId) {
    return request('/member/bargains/' + participationId + '/help', { method: 'POST', data: {} })
  },
  leaderAccount() {
    return request('/member/leader-account')
  },
  leaderWithdrawals() {
    return request('/member/leader-withdrawals')
  },
  requestLeaderWithdrawal(payload) {
    return request('/member/leader-withdrawals', { method: 'POST', data: payload })
  }
}
