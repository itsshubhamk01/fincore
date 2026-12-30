import { expect, test } from '@playwright/test'

test('Alice signs in, reads her balance and previews a transfer with a stable reference', async ({ page }) => {
  await page.goto('/accounts')
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
  await page.getByRole('button', { name: 'Use Alice' }).click()
  await page.getByRole('button', { name: 'Sign in' }).click()

  await expect(page.getByRole('heading', { name: 'Accounts' })).toBeVisible()
  await expect(page.getByText('₹1,000.00', { exact: true }).last()).toBeVisible()
  await expect(page.getByText('•••• 0002')).toHaveCount(0)

  await page.getByRole('link', { name: 'Preview transfer' }).click()
  await page.getByLabel('Destination account ID').fill('20000000-0000-4000-8000-000000000002')
  await page.getByLabel('Amount (INR)').fill('100.00')
  await page.getByRole('button', { name: 'Review transfer' }).click()
  await expect(page.getByText('₹100.00', { exact: true })).toBeVisible()
  const previewId = page.getByTestId('draft-reference')
  await expect(previewId).toHaveText(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/)
  const firstId = await previewId.textContent()
  await page.getByRole('button', { name: 'Review transfer' }).click()
  await expect(previewId).toHaveText(firstId!)
})

test('invalid credentials keep the sign-in form and Bob receives his own account', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/sign-in')
  await page.getByRole('button', { name: 'Use Bob' }).click()
  await page.getByLabel('Password').fill('bad-password')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toContainText('Email or password is incorrect')
  await expect(page.getByLabel('Email')).toHaveValue('bob@demo.example')

  await page.getByRole('button', { name: 'Use Bob' }).click()
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByText('₹250.00', { exact: true }).last()).toBeVisible()
  await expect(page.getByText('•••• 0001')).toHaveCount(0)
  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
})
