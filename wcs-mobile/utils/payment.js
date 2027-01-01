import { api } from '../api/client'

export function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms))
}

export function isCancelledPayment(error) {
  const msg = String((error && (error.errMsg || error.message)) || '')
  return /cancel/i.test(msg) || msg.includes('取消支付') || msg.includes('已取消')
}

/**
 * Pays a pending order and confirms the outcome with the backend.
 * For real WeChat JSAPI payment, after wx.requestPayment succeeds we poll syncPayment
 * a few times so even a slow callback resolves to "已支付" instead of leaving the user guessing.
 *
 * Returns:
 *   { paid: true, simulated: boolean }
 *   { paid: false, cancelled: true, orderId, message }
 *   { paid: false, pending: true, orderId, message }  // user paid in WeChat, awaiting confirmation
 */
export async function payAndConfirm(orderId, options = {}) {
  const { timeoutRetries = 6, retryIntervalMs = 1500 } = options
  const payment = await api.payOrder(orderId)
  if (payment.alreadyPaid) return { paid: true, simulated: false, alreadyPaid: true }
  if (payment.mock) {
    await api.syncPayment(orderId)
    return { paid: true, simulated: true }
  }

  await requestWechatPayment(payment)

  let lastSync = null
  for (let i = 0; i < timeoutRetries; i += 1) {
    try {
      lastSync = await api.syncPayment(orderId)
      if (lastSync && lastSync.status === 'PAID') return { paid: true, simulated: false }
      if (lastSync && lastSync.compensating) {
        return { paid: false, pending: true, orderId, message: '订单已超时关闭，已扣款项正在自动原路退回，预计几分钟内到账' }
      }
    } catch {
      // Transient network hiccup while polling; keep retrying.
    }
    await sleep(retryIntervalMs)
  }
  return {
    paid: false,
    pending: true,
    orderId,
    message: (lastSync && lastSync.message) || '支付结果正在确认中，稍后可在「我的订单」查看，系统也会自动核对到账'
  }
}

export function requestWechatPayment(payment) {
  return new Promise((resolve, reject) => {
    if (typeof uni === 'undefined' || typeof uni.requestPayment !== 'function') {
      reject(new Error('请在微信小程序中完成支付'))
      return
    }
    uni.requestPayment({
      provider: 'wxpay',
      timeStamp: String(payment.timeStamp),
      nonceStr: payment.nonceStr,
      package: payment.package,
      signType: payment.signType || 'RSA',
      paySign: payment.paySign,
      success: resolve,
      fail: error => reject(new Error(error && error.errMsg ? error.errMsg : '微信支付未完成'))
    })
  })
}
