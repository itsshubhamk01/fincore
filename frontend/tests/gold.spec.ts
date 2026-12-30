import { expect, test } from '@playwright/test'

test('reviewer signs in to the operations desk with risk, audit and reversal controls', async ({ page }) => {
  await page.goto('/sign-in')
  await page.getByRole('button', { name: 'Use reviewer' }).click()
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('heading', { name: 'Review desk' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Risk queue' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Audit trail' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Review reversal' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Accounts' })).toHaveCount(0)
})
