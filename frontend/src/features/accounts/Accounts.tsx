import { Link } from 'react-router-dom'
import type { Account } from '../../api/client'

const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })

export function formatMoney(amount: string) {
  const [whole, fraction = '00'] = amount.split('.')
  return rupees.formatToParts(BigInt(whole)).map((part) =>
    part.type === 'fraction' ? fraction.padEnd(2, '0') : part.value,
  ).join('')
}

export function Accounts({ accounts }: { accounts: Account[] }) {
  return (
    <>
      <header className="page-header">
        <div><h1>Accounts</h1><p className="muted">Available balances for your demo accounts.</p></div>
        {accounts.some((account) => account.status === 'ACTIVE') && <Link className="primary" to="/transfers/new">Preview transfer</Link>}
      </header>
      {accounts.length ? (
        <div className="account-grid">
          {accounts.map((account) => (
            <article className="account-card" key={account.id}>
              <div className="account-meta"><h2>{account.maskedNumber}</h2><span className="chip">{account.status.toLowerCase()}</span></div>
              <p className="balance-label">Available balance</p>
              <p className="balance">{formatMoney(account.availableBalance)}</p>
              <span className="currency">{account.currency}</span>
            </article>
          ))}
        </div>
      ) : <p className="notice">There are no demo accounts assigned to your user.</p>}
    </>
  )
}
