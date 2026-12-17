import { expect, test } from '@playwright/test'

const tenantCode = process.env.E2E_TENANT || 't-default'
const username = process.env.E2E_USERNAME || 'admin'
const password = process.env.E2E_PASSWORD || ''

test.skip(!password, 'E2E_PASSWORD is required for a real browser-to-API smoke test')

test.beforeEach(async ({ page }) => {
  await page.goto('/login')
  await page.getByLabel('租户标识').fill(tenantCode)
  await page.getByLabel('用户名').fill(username)
  await page.getByLabel('密码').fill(password)
  await page.getByRole('checkbox').check()
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/dashboard$/)
  const remembered = await page.evaluate(() => JSON.parse(localStorage.getItem('wechat_saas_login_hint') || 'null'))
  expect(remembered?.tenantCode).toBe(tenantCode)
})

test('owner can load the live dashboard and core transaction pages', async ({ page }) => {
  await expect(page.getByRole('heading', { name: '今天的社区，正在发生。' })).toBeVisible()
  await expect(page.getByText('今日成交')).toBeVisible()

  await page.getByRole('link', { name: /商品/ }).click()
  await expect(page).toHaveURL(/\/products$/)
  await expect(page.getByText('有机小青菜').first()).toBeVisible()

  await page.getByRole('link', { name: /订单/ }).click()
  await expect(page).toHaveURL(/\/orders$/)
  await expect(page.getByText('订单号').first()).toBeVisible()
})
