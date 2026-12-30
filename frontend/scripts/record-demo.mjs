import { chromium } from 'playwright'
import { mkdir } from 'node:fs/promises'
import { resolve } from 'node:path'
import { tmpdir } from 'node:os'

const base = new URL(process.env.FINCORE_DEMO_URL || 'http://127.0.0.1:4173')
if (!['127.0.0.1', 'localhost'].includes(base.hostname)) throw new Error('Recording is restricted to a local demo.')
const output = resolve(import.meta.dirname, '../../docs/screenshots')
await mkdir(output, { recursive: true })
const browser = await chromium.launch({ channel: process.env.PLAYWRIGHT_CHANNEL || undefined, slowMo: 260 })
const context = await browser.newContext({
  viewport: { width: 1280, height: 800 },
  recordVideo: { dir: tmpdir(), size: { width: 960, height: 600 } },
})
const page = await context.newPage()
const video = page.video()
const pause = (milliseconds = 1100) => page.waitForTimeout(milliseconds)

async function signIn(demoUser) {
  await page.getByRole('button', { name: 'Use ' + demoUser }).click()
  await page.getByRole('button', { name: 'Sign in' }).click()
}

let completedId
let reversed = false
try {
  await page.goto(new URL('/sign-in', base).href)
  await pause()
  await signIn('Alice')
  await page.getByRole('heading', { name: 'Accounts', exact: true }).waitFor()
  await page.screenshot({ path: resolve(output, 'accounts.png') })
  await pause()
  await page.getByRole('link', { name: 'Preview transfer' }).click()
  await page.getByLabel('Destination account ID').fill('20000000-0000-4000-8000-000000000002')
  await page.getByLabel('Amount (INR)').fill('100.00')
  await page.getByRole('button', { name: 'Review transfer' }).click()
  await pause()
  await page.route('**/api/transfers', async (route) => {
    const result = await route.fetch()
    const transfer = await result.json()
    if (transfer.status === 'COMPLETED') completedId = transfer.transferId
    await route.abort()
  }, { times: 1 })
  await page.getByRole('button', { name: 'Confirm transfer' }).click()
  await page.getByRole('button', { name: 'Retry same transfer' }).waitFor()
  await pause()
  await page.getByRole('button', { name: 'Retry same transfer' }).click()
  await page.getByRole('heading', { name: 'Transfer completed' }).waitFor()
  await page.getByRole('link', { name: 'View transaction' }).click()
  await page.getByRole('table', { name: 'Ledger entries' }).waitFor()
  await page.screenshot({ path: resolve(output, 'transaction.png') })
  await pause(1700)
  await page.getByRole('button', { name: 'Sign out' }).click()
  await signIn('reviewer')
  await page.getByRole('heading', { name: 'Review desk' }).waitFor()
  const row = page.getByRole('row').filter({ has: page.locator('a[href="/transfers/' + completedId + '"]') }).filter({ hasText: 'PENDING' })
  for (let attempt = 0; attempt < 12 && !(await row.count()); attempt++) {
    await page.getByRole('button', { name: 'Refresh data' }).click()
    await pause(600)
  }
  await row.getByRole('button', { name: 'Mark reviewed' }).click()
  await page.getByLabel('Transfer reference', { exact: true }).fill(completedId)
  await page.getByRole('button', { name: 'Search audit' }).click()
  await page.getByText('RISK_REVIEWED', { exact: true }).waitFor()
  await page.screenshot({ path: resolve(output, 'review-desk.png'), fullPage: true })
  await pause(1400)
  await page.getByLabel('Original transfer ID').fill(completedId)
  await page.getByLabel('Reason', { exact: true }).fill('Fictional demo correction')
  await page.getByRole('button', { name: 'Review reversal' }).click()
  await pause()
  await page.getByRole('button', { name: 'Confirm reversal' }).click()
  await page.getByText('Reversal completed.', { exact: false }).waitFor()
  reversed = true
  await page.getByRole('link', { name: 'View compensating transaction' }).click()
  await page.getByRole('table', { name: 'Ledger entries' }).waitFor()
  await pause(2000)
  await context.close()
  await video.saveAs(resolve(output, 'fincore-demo.webm'))
  await video.delete()
} finally {
  if (completedId && !reversed) {
    const cid = await fetch(new URL('/api/auth/login', base), {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'reviewer@demo.example', password: 'DemoBank!2026' }),
    }).then((response) => response.json())
    await fetch(new URL('/api/admin/transfers/' + completedId + '/reverse', base), {
      method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + cid.accessToken, 'Idempotency-Key': crypto.randomUUID() },
      body: JSON.stringify({ reason: 'Restore fictional balances after recording interrupted' }),
    })
  }
  await browser.close()
}
