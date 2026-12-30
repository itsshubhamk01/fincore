import { useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { ApiError, createTransfer, type Account, type Transfer } from '../../api/client'
import { Icon } from '../../components/Icon'
import { RequestError } from '../../components/RequestError'
import { formatMoney } from '../accounts/Accounts'

type Draft = { sourceId: string; destinationId: string; amount: string; requestId?: string }
type Preview = Draft & { requestId: string }
const uuidPattern = '[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}'
const decimalPattern = '[0-9]{1,17}([.][0-9]{1,2})?'

export function TransferPreview({ token, accounts, draft, onDraft, onComplete, onExpired }: {
  token: string
  accounts: Account[]
  draft: Draft
  onDraft: (value: Draft) => void
  onComplete: () => void
  onExpired: () => void
}) {
  const [preview, setPreview] = useState<Preview>()
  const [result, setResult] = useState<Transfer>()
  const [error, setError] = useState<unknown>()
  const [busy, setBusy] = useState(false)
  const submitting = useRef(false)
  const [submitted, setSubmitted] = useState(false)
  const active = accounts.filter((account) => account.status === 'ACTIVE')
  const sourceId = active.some((account) => account.id === draft.sourceId) ? draft.sourceId : (active[0]?.id ?? '')
  const source = active.find((account) => account.id === sourceId)

  function change(field: keyof Draft, value: string) {
    onDraft({ ...draft, [field]: value, requestId: undefined })
    setError(undefined)
    setPreview(undefined)
    setSubmitted(false)
  }

  function review(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const destinationId = draft.destinationId.toLowerCase()
    if (sourceId === destinationId || !/[1-9]/.test(draft.amount)) {
      setError(new ApiError(400, 'INVALID_INPUT', 'Use a different destination and an amount greater than zero.'))
      return
    }
    const reviewed = { sourceId, destinationId, amount: draft.amount, requestId: draft.requestId ?? crypto.randomUUID() }
    onDraft(reviewed)
    setPreview(reviewed)
    setError(undefined)
  }

  async function send() {
    if (!preview || submitting.current) return
    submitting.current = true
    setBusy(true)
    setError(undefined)
    try {
      const response = await createTransfer(token, preview)
      setResult(response)
      onDraft({ sourceId, destinationId: '', amount: '' })
      onComplete()
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 401) onExpired()
      else {
        setError(failure)
        if (!(failure instanceof ApiError) || failure.status < 400 || failure.status >= 500) setSubmitted(true)
      }
    } finally {
      setBusy(false)
      submitting.current = false
    }
  }

  return <>
    <header className="page-header"><div><Icon name="04_transaction_swap" /><h1>Transfer preview</h1>
      <p className="muted">Review and confirm a simulated INR transfer.</p></div>
      <Link className="secondary" to="/accounts">Back to accounts</Link></header>
    {result ? <section className="surface" role="status">
      <Icon name={result.status === 'COMPLETED' ? '28_checkmark_success' : '29_alert_error'} />
      <h2>{result.status === 'COMPLETED' ? 'Transfer completed' : 'Transfer rejected'}</h2>
      {result.rejectionCode && <p className="notice">{result.rejectionCode.replaceAll('_', ' ').toLowerCase()}</p>}
      <Link className="primary" to={'/transfers/' + result.transferId}>View transaction</Link>
      <button className="secondary" onClick={() => {
        setResult(undefined); setPreview(undefined); setSubmitted(false)
        onDraft({ sourceId, destinationId: '', amount: '' })
      }}>New transfer</button>
    </section> : !source ? <p className="notice">An active source account is required.</p> :
      <div className="transfer-grid">
        <form className="surface" onSubmit={review}>
          <fieldset disabled={busy || submitted}>
            <label>Source account<select value={sourceId} onChange={(event) => change('sourceId', event.target.value)}>
              {active.map((account) => <option key={account.id} value={account.id}>{account.maskedNumber} · {formatMoney(account.availableBalance)}</option>)}
            </select></label>
            <label>Destination account ID<input required pattern={uuidPattern} maxLength={36} placeholder="Account UUID" value={draft.destinationId}
              onChange={(event) => change('destinationId', event.target.value)} /></label>
            <label>Amount (INR)<input required inputMode="decimal" pattern={decimalPattern} maxLength={20} placeholder="0.00" value={draft.amount}
              onChange={(event) => change('amount', event.target.value)} /></label>
            <button className="primary">Review transfer</button>
          </fieldset>
        </form>
        <section className="surface" aria-live="polite">
          <h2>Review</h2>
          {error != null && <RequestError error={error} />}
          {submitted && <p className="notice">The result is unknown. Retry with the same draft reference to recover the original result.</p>}
          {preview ? <>
            <dl className="review">
              <dt>From</dt><dd>{source.maskedNumber}</dd>
              <dt>To</dt><dd>{preview.destinationId}</dd>
              <dt>Amount</dt><dd>{formatMoney(preview.amount)}</dd>
              <dt>Draft reference</dt><dd data-testid="draft-reference">{preview.requestId}</dd>
            </dl>
            <button className="primary" disabled={busy} onClick={send}>{busy ? 'Submitting…' : submitted ? 'Retry same transfer' : 'Confirm transfer'}</button>
          </> : <p className="muted">Enter the destination and amount to see your review.</p>}
        </section>
      </div>}
  </>
}
