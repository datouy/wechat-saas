import automator from 'miniprogram-automator'
import path from 'node:path'

const cliPath = process.env.WECHAT_DEVTOOLS_CLI
if (!cliPath) throw new Error('WECHAT_DEVTOOLS_CLI must point to WeChat DevTools cli.bat or cli')

const projectPath = path.resolve('dist/build/mp-weixin')
const tenantCode = process.env.E2E_TENANT || 't-default'
const mockCode = process.env.E2E_WECHAT_CODE || 'mock-member-a'
const miniProgram = await automator.launch({ cliPath, projectPath, timeout: 90_000 })

try {
  await miniProgram.navigateTo('/pages/login/login')
  const login = await miniProgram.currentPage()
  const inputs = await login.$$('input')
  if (inputs.length < 2) throw new Error('Mini program login inputs were not rendered')
  await inputs[0].input(tenantCode)
  await inputs[1].input(mockCode)
  const loginButton = await login.$('button')
  await loginButton.tap()
  await new Promise(resolve => setTimeout(resolve, 1500))

  const home = await miniProgram.currentPage()
  if (home.path !== 'pages/index/index') {
    throw new Error(`Expected index page after login, received ${home.path}`)
  }
  const token = await miniProgram.callWxMethod('getStorageSync', 'wechat_saas_token')
  if (!token) throw new Error('Mini program login did not store an access token')

  await miniProgram.switchTab('/pages/orders/orders')
  await new Promise(resolve => setTimeout(resolve, 500))
  const orders = await miniProgram.currentPage()
  if (orders.path !== 'pages/orders/orders') {
    throw new Error(`Order tab did not open, received ${orders.path}`)
  }
  process.stdout.write('Mini program login and order page smoke test passed\n')
} finally {
  await miniProgram.close()
}
