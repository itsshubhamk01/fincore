import { Link } from 'react-router-dom'
import { useState } from 'react'
import { ApiError, openAccount, type Account } from '../../api/client'
import { Icon } from '../../components/Icon'
import { RequestError } from '../../components/RequestError'

const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })

export function formatMoney(amount: string) {
  const [whole, fraction = '00'] = amount.split('.')
  return rupees.formatToParts(BigInt(whole)).map((part) =>
    part.type === 'fraction' ? fraction.padEnd(2, '0') : part.value,
  ).join('')
}

export function Accounts({ accounts, token, refresh, expire }: {
  accounts: Account[]; token: string; refresh: () => void; expire: () => void
}) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>()
  const [opened, setOpened] = useState(false)
  async function create() {
    if (busy) return
    setBusy(true)
    setError(undefined)
    setOpened(false)
    try {
      await openAccount(token)
      setOpened(true)
      refresh()
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 401) expire()
      else setError(failure)
    } finally { setBusy(false) }
  }
  const cents = accounts.reduce((total, account) => total + BigInt(account.availableBalance.replace('.', '')), 0n)
  const total = formatMoney((cents / 100n).toString() + '.' + (cents % 100n).toString().padStart(2, '0'))
  return (
    <>
      <header className="page-header">
        <div><Icon name="03_bank_building" /><h1>Accounts</h1><p className="muted">Available balances for your demo accounts.</p></div>
        <div className="page-actions"><button className="secondary" disabled={busy} onClick={create}>{busy ? "Opening…" : "Open INR account"}</button>
        {accounts.some((account) => account.status === 'ACTIVE') && <Link className="primary" to="/transfers/new">Preview transfer</Link>}</div>
      </header>
      {error != null && <RequestError error={error} />}
      {opened && <p className="notice" role="status">INR account opened.</p>}
      {accounts.length > 0 && <section className="surface account-total" aria-label="Account totals">
        <Icon name="06_analytics_chart" /><p>Across {accounts.length} {accounts.length === 1 ? 'account' : 'accounts'} <strong>{total}</strong></p>
      </section>}
      {accounts.length ? (
        <div className="account-grid">
          {accounts.map((account) => (
            <article className="account-card" key={account.id}>
              <div className="account-meta"><h2>{account.maskedNumber}</h2><span className="chip">{account.status.toLowerCase()}</span></div>
              <p className="balance-label">Available balance</p>
              <p className="balance">{formatMoney(account.availableBalance)}</p>
              <span className="currency">{account.currency}</span>
              <div className="account-actions"><Link to={'/accounts/' + account.id + '/transactions'}>View statement</Link>
                <details><summary>Account ID</summary><code>{account.id}</code></details></div>
            </article>
          ))}
        </div>
      ) : <p className="notice">There are no demo accounts assigned to your user.</p>}
    </>
  )
}
