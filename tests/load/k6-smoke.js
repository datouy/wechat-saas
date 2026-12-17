import http from 'k6/http'
import { check, sleep } from 'k6'
import { Rate, Trend } from 'k6/metrics'

const loginFailures = new Rate('login_failures')
const checkoutFailures = new Rate('checkout_failures')
const checkoutDuration = new Trend('checkout_duration', true)

const baseUrl = __ENV.BASE_URL || 'http://127.0.0.1:18080'
const tenantCode = __ENV.TENANT_CODE || 't-default'
const username = __ENV.ADMIN_USERNAME || 'admin'
const password = __ENV.ADMIN_PASSWORD

export const options = {
  scenarios: {
    browse_and_checkout: {
      executor: 'ramping-vus',
      startVUs: 1,
      stages: [
        { duration: __ENV.RAMP_UP || '1m', target: Number(__ENV.TARGET_VUS || 20) },
        { duration: __ENV.HOLD || '3m', target: Number(__ENV.TARGET_VUS || 20) },
        { duration: '30s', target: 0 }
      ]
    }
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<800', 'p(99)<1500'],
    login_failures: ['rate<0.01'],
    checkout_failures: ['rate<0.01']
  }
}

export function setup() {
  if (!password) throw new Error('ADMIN_PASSWORD is required')
  const response = http.post(`${baseUrl}/api/auth/login`, JSON.stringify({ tenantCode, username, password }), {
    headers: { 'Content-Type': 'application/json' }
  })
  const ok = check(response, { 'setup login succeeds': item => item.status === 200 })
  loginFailures.add(!ok)
  if (!ok) throw new Error(`login failed: HTTP ${response.status}`)
  return { token: response.json('data.token') }
}

export default function (data) {
  const headers = { Authorization: `Bearer ${data.token}` }
  const dashboard = http.get(`${baseUrl}/api/admin/dashboard`, { headers })
  check(dashboard, { 'dashboard succeeds': item => item.status === 200 })

  const products = http.get(`${baseUrl}/api/admin/products?page=1&size=20`, { headers })
  const productsOk = check(products, { 'product list succeeds': item => item.status === 200 })
  if (productsOk) {
    const rows = products.json('data.items') || products.json('data.content') || []
    check(rows, { 'product list is not empty': value => Array.isArray(value) && value.length > 0 })
  }

  const started = Date.now()
  const orders = http.get(`${baseUrl}/api/admin/orders?page=1&size=20`, { headers })
  const ordersOk = check(orders, { 'admin order list succeeds': item => item.status === 200 })
  checkoutDuration.add(Date.now() - started)
  checkoutFailures.add(!ordersOk)
  sleep(1)
}
