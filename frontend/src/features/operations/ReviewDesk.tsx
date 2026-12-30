import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { auditEvents, reviewRisk, riskFlags, reverseTransfer, type AuditRow, type RiskFlag, type ReviewPage } from '../../api/client'
import { Icon } from '../../components/Icon'
import { RequestError } from '../../components/RequestError'

export function ReviewDesk({ token }: { token: string }) {
  const [revision, setRevision] = useState(0)
  const [status, setStatus] = useState('PENDING')
  const [riskPage, setRiskPage] = useState(0)
  const [auditPage, setAuditPage] = useState(0)
  const [objectId, setObjectId] = useState('')
  const [risk, setRisk] = useState<ReviewPage<RiskFlag>>()
  const [audit, setAudit] = useState<ReviewPage<AuditRow>>()
  const [riskError, setRiskError] = useState<unknown>()
  const [auditError, setAuditError] = useState<unknown>()
  const [actionError, setActionError] = useState<unknown>()
  const [confirmation, setConfirmation] = useState<{ id: string; reason: string; key: string }>()
  const [reversed, setReversed] = useState('')
  const [busy, setBusy] = useState(false)
  const actionInFlight = useRef(false)
  const reversalForm = useRef<HTMLFormElement>(null)

  useEffect(() => {
    const controller = new AbortController()
    riskFlags(token, status, riskPage, controller.signal).then((value) => {
      setRisk(value); setRiskError(undefined)
    }, (error: unknown) => { if (!controller.signal.aborted) setRiskError(error) })
    return () => controller.abort()
  }, [token, status, riskPage, revision])

  useEffect(() => {
    const controller = new AbortController()
    auditEvents(token, objectId, auditPage, controller.signal).then((value) => {
      setAudit(value); setAuditError(undefined)
    }, (error: unknown) => { if (!controller.signal.aborted) setAuditError(error) })
    return () => controller.abort()
  }, [token, objectId, auditPage, revision])

  async function act(action: () => Promise<void>) {
    if (actionInFlight.current) return
    actionInFlight.current = true
    setBusy(true)
    setActionError(undefined)
    try {
      await action()
      setRevision((value) => value + 1)
    } catch (error) {
      setActionError(error)
    } finally {
      actionInFlight.current = false
      setBusy(false)
    }
  }

  function prepare(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    setReversed('')
    setActionError(undefined)
    setConfirmation({ id: String(fields.get('id')).trim(), reason: String(fields.get('reason')).trim(), key: crypto.randomUUID() })
  }

  return <>
    <header className="page-header"><div><Icon name="05_security_shield" /><h1>Review desk</h1>
      <p className="muted">Review simulated risk, inspect the audit trail and reverse completed transfers.</p></div>
      <button className="secondary" onClick={() => setRevision((value) => value + 1)}>Refresh data</button>
    </header>
    {actionError != null && <RequestError error={actionError} />}
    <section className="surface operations-panel">
      <h2>Risk queue</h2>
      <label>Review status <select value={status} onChange={(event) => { setRiskPage(0); setStatus(event.target.value) }}>
        <option value="PENDING">Pending</option><option value="REVIEWED">Reviewed</option><option value="ALL">All</option>
      </select></label>
      {riskError != null ? <RequestError error={riskError} /> : !risk ? <p role="status">Loading risk flags…</p> :
        risk.items.length === 0 ? <p className="notice">No flags match this filter.</p> : <div className="table-scroll"><table>
          <thead><tr><th>Rule</th><th>Status</th><th>Transfer</th><th>Action</th></tr></thead>
          <tbody>{risk.items.map((flag) => <tr key={flag.id}><td>{flag.ruleCode}</td><td>{flag.reviewStatus}</td>
            <td><Link to={'/transfers/' + flag.transferId}>Transfer details</Link></td>
            <td>{flag.reviewStatus === 'PENDING' && <button className="secondary" disabled={busy}
              onClick={() => void act(async () => { await reviewRisk(token, flag.id) })}>Mark reviewed</button>}</td>
          </tr>)}</tbody>
        </table></div>}
      <nav className="pagination" aria-label="Risk queue pages"><button className="secondary" disabled={!riskPage} onClick={() => setRiskPage(riskPage - 1)}>Previous</button>
        <span>Page {riskPage + 1}</span><button className="secondary" disabled={!risk?.hasNext} onClick={() => setRiskPage(riskPage + 1)}>Next</button></nav>
    </section>
    <section className="surface operations-panel">
      <h2>Audit trail</h2>
      <form className="filter-form" onSubmit={(event) => {
        event.preventDefault()
        setAuditPage(0)
        setObjectId(String(new FormData(event.currentTarget).get('search')).trim())
      }}>
        <label>Transfer reference<input name="search" placeholder="All transfer references" maxLength={36} /></label>
        <button className="secondary">Search audit</button>
      </form>
      {auditError != null ? <RequestError error={auditError} /> : !audit ? <p role="status">Loading audit…</p> :
        audit.items.length === 0 ? <p className="notice">No audit events match.</p> : <div className="table-scroll"><table>
          <thead><tr><th>Time</th><th>Action</th><th>Actor</th><th>Transfer</th></tr></thead>
          <tbody>{audit.items.map((row) => <tr key={row.id}><td>{new Date(row.occurredAt).toLocaleString()}</td><td>{row.action}</td>
            <td>{row.actorId ?? 'System'}</td><td><Link to={'/transfers/' + row.objectId}>{row.objectId}</Link></td></tr>)}</tbody>
        </table></div>}
      <nav className="pagination" aria-label="Audit pages"><button className="secondary" disabled={!auditPage} onClick={() => setAuditPage(auditPage - 1)}>Previous</button>
        <span>Page {auditPage + 1}</span><button className="secondary" disabled={!audit?.hasNext} onClick={() => setAuditPage(auditPage + 1)}>Next</button></nav>
    </section>
    <section className="surface operations-panel">
      <h2>Compensating reversal</h2>
      <form ref={reversalForm} onSubmit={prepare}><fieldset disabled={busy || confirmation != null}>
        <label>Original transfer ID<input name="id" required maxLength={36} /></label>
        <label>Reason<input name="reason" required maxLength={300} /></label>
        <button className="secondary">Review reversal</button>
      </fieldset></form>
      {confirmation && <div className="notice" role="group" aria-label="Confirm reversal">
        <p>Reverse transfer {confirmation.id}?</p><p>{confirmation.reason}</p>
        <div className="page-actions">
          <button className="secondary" disabled={busy} onClick={() => setConfirmation(undefined)}>Cancel</button>
          <button className="primary" disabled={busy} onClick={() => void act(async () => {
            const result = await reverseTransfer(token, confirmation)
            setReversed(result.transferId)
            setConfirmation(undefined)
            reversalForm.current?.reset()
          })}>Confirm reversal</button>
        </div>
      </div>}
      {reversed && <p className="notice" role="status">Reversal completed. <Link to={'/transfers/' + reversed}>View compensating transaction</Link></p>}
    </section>
  </>
}
