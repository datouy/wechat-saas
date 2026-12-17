import http from 'k6/http'
import { check } from 'k6'

const baseUrl = __ENV.BASE_URL || 'http://127.0.0.1:18080'
const body = __ENV.NOTIFY_BODY || ''
const required = ['WECHAT_TIMESTAMP', 'WECHAT_NONCE', 'WECHAT_SIGNATURE', 'WECHAT_SERIAL']

for (const key of required) {
  if (!__ENV[key] || !body) throw new Error(`${key} and NOTIFY_BODY are required`)
}

export const options = {
  scenarios: {
    duplicate_callback: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 100),
      timeUnit: '1s',
      duration: __ENV.DURATION || '30s',
      preAllocatedVUs: Number(__ENV.PRE_ALLOCATED_VUS || 30),
      maxVUs: Number(__ENV.MAX_VUS || 200)
    }
  },
  thresholds: {
    http_req_failed: ['rate<0.001'],
    http_req_duration: ['p(95)<500', 'p(99)<1000']
  }
}

export default function () {
  const response = http.post(`${baseUrl}/api/wx/pay/notify`, body, {
    headers: {
      'Content-Type': 'application/json',
      'Wechatpay-Timestamp': __ENV.WECHAT_TIMESTAMP,
      'Wechatpay-Nonce': __ENV.WECHAT_NONCE,
      'Wechatpay-Signature': __ENV.WECHAT_SIGNATURE,
      'Wechatpay-Serial': __ENV.WECHAT_SERIAL
    }
  })
  check(response, {
    'duplicate callback succeeds': item => item.status === 200 && item.json('code') === 'SUCCESS'
  })
}
