const BASE_URL = import.meta.env.VITE_API_BASE || 'http://127.0.0.1:8080/api'

function token() {
  return uni.getStorageSync('wechat_saas_token') || ''
}

function request(path, options = {}) {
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
        if (response.statusCode === 401) uni.removeStorageSync('wechat_saas_token')
        reject(new Error(body && body.message ? body.message : '请求失败'))
      },
      fail(error) {
        reject(new Error(error.errMsg || '网络请求失败'))
      }
    })
  })
}

export function newIdempotencyKey(prefix = 'order') {
  return prefix + '-' + Date.now() + '-' + Math.random().toString(16).slice(2)
}

export const api = {
  wxLogin(code, tenantCode) {
    return request('/wx/login', {
      method: 'POST',
      header: { 'X-Tenant-Id': tenantCode },
      data: { code }
    })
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
  orders() {
    return request('/member/orders')
  },
  order(id) {
    return request('/member/orders/' + id)
  },
  payOrder(id) {
    return request('/member/payments/orders/' + id + '/pay', { method: 'POST', data: {} })
  },
  syncPayment(id) {
    return request('/member/payments/orders/' + id + '/sync', { method: 'POST', data: {} })
  },
  afterSales() {
    return request('/member/after-sales')
  },
  createAfterSale(payload) {
    return request('/member/after-sales', { method: 'POST', data: payload })
  },
  cancelAfterSale(id) {
    return request('/member/after-sales/' + id + '/cancel', { method: 'POST', data: {} })
  }
}
