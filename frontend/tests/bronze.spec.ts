import { expect, test } from '@playwright/test'

test('registers, opens an account and sees a persisted rejection in its statement', async ({ page }) => {
  const email = 'browser-' + crypto.randomUUID() + '@demo.example'
  const password = 'DemoBank!2026'
  await page.goto('/register')
  await page.getByLabel('Fictional email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Create profile' }).click()
  await expect(page.getByText('Profile created.', { exact: false })).toBeVisible()
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Sign in' }).click()
  await page.getByRole('button', { name: 'Open INR account' }).click()
  await expect(page.getByText('₹0.00', { exact: true }).last()).toBeVisible()
  await page.getByRole('link', { name: 'Preview transfer' }).click()
  await page.getByLabel('Destination account ID').fill('20000000-0000-4000-8000-000000000002')
  await page.getByLabel('Amount (INR)').fill('100.00')
  await page.getByRole('button', { name: 'Review transfer' }).click()
  const lostResponse = page.waitForRequest((request) => request.url().endsWith('/api/transfers') && request.method() === 'POST')
  await page.route('**/api/transfers', async (route) => {
    await route.fetch()
    await route.abort()
  }, { times: 1 })
  await page.getByRole('button', { name: 'Confirm transfer' }).click()
  const firstRequest = await lostResponse
  await expect(page.getByRole('button', { name: 'Retry same transfer' })).toBeVisible()
  const replay = page.waitForResponse((response) => response.url().endsWith('/api/transfers') && response.status() === 200)
  await page.getByRole('button', { name: 'Retry same transfer' }).click()
  expect((await replay).request().headers()['idempotency-key']).toBe(firstRequest.headers()['idempotency-key'])
  await expect(page.getByText('Transfer rejected')).toBeVisible()
  await page.getByRole('link', { name: 'View transaction' }).click()
  await expect(page.getByText('insufficient funds', { exact: true })).toBeVisible()
  await page.getByRole('link', { name: 'Back to accounts' }).click()
  await page.getByRole('link', { name: 'View statement' }).click()
  await expect(page.getByRole('row').filter({ hasText: 'REJECTED' })).toBeVisible()
})
