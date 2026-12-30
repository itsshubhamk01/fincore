import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import type { Account } from '../../api/client'
import { formatMoney } from '../accounts/Accounts'

type Draft = { sourceId: string; destinationId: string; amount: string }
type Preview = Draft & { requestId: string }

const uuidPattern = '[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}'
const decimalPattern = '[0-9]{1,17}([.][0-9]{1,2})?'

export function TransferPreview({ accounts, draft, onDraft }: {
  accounts: Account[]
  draft: Draft
  onDraft: (value: Draft) => void
}) {
  const [preview, setPreview] = useState<Preview>()
  const [error, setError] = useState('')
  const active = accounts.filter((account) => account.status === 'ACTIVE')
  const sourceId = active.some((account) => account.id === draft.sourceId) ? draft.sourceId : (active[0]?.id ?? '')
  const source = active.find((account) => account.id === sourceId)

  function change(field: keyof Draft, value: string) {
    onDraft({ ...draft, [field]: value })
    setError('')
    setPreview(undefined)
  }

  function review(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const destinationId = draft.destinationId.toLowerCase()
    if (sourceId === destinationId) {
      setError('Choose a destination different from the source account.')
      return
    }
    if (!/[1-9]/.test(draft.amount)) {
      setError('Enter an amount greater than zero.')
      return
    }
    setPreview((current) => current ?? { sourceId, destinationId, amount: draft.amount, requestId: crypto.randomUUID() })
  }

  return (
    <>
      <header className="page-header">
        <div><h1>Transfer preview</h1><p className="muted">Review the details of a simulated INR transfer.</p></div>
        <Link className="secondary" to="/accounts">Back to accounts</Link>
      </header>
      <p className="notice">Preview only. Transfer submission becomes available in a later milestone.</p>
      {!source ? <p className="notice">An active source account is required.</p> : (
        <div className="transfer-grid">
          <form className="surface" onSubmit={review}>
            <label>Source account
              <select value={sourceId} onChange={(event) => change('sourceId', event.target.value)}>
                {active.map((account) => <option key={account.id} value={account.id}>{account.maskedNumber} · {formatMoney(account.availableBalance)}</option>)}
              </select>
            </label>
            <label>Destination account ID
              <input required pattern={uuidPattern} maxLength={36} placeholder="Account UUID" value={draft.destinationId} onChange={(event) => change('destinationId', event.target.value)} />
            </label>
            <label>Amount (INR)
              <input required inputMode="decimal" pattern={decimalPattern} maxLength={20} placeholder="0.00" value={draft.amount} onChange={(event) => change('amount', event.target.value)} />
            </label>
            {error && <p className="request-error" role="alert">{error}</p>}
            <button className="primary" type="submit">Review transfer</button>
          </form>
          <section className="surface" aria-live="polite">
            <h2>Review</h2>
            {preview ? (
              <dl className="review">
                <dt>From</dt><dd>{source.maskedNumber}</dd>
                <dt>To</dt><dd>{preview.destinationId}</dd>
                <dt>Amount</dt><dd>{formatMoney(preview.amount)}</dd>
                <dt>Draft reference</dt><dd data-testid="draft-reference">{preview.requestId}</dd>
              </dl>
            ) : <p className="muted">Enter the destination and amount to see the preview here.</p>}
          </section>
        </div>
      )}
    </>
  )
}
