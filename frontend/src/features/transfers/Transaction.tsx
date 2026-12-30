import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { getTransfer, type Transfer } from '../../api/client'
import { Icon } from '../../components/Icon'
import { RequestError } from '../../components/RequestError'
import { formatMoney } from '../accounts/Accounts'

export function Transaction({ token, backTo }: { token: string; backTo: string }) {
  const { id } = useParams()
  const [transfer, setTransfer] = useState<Transfer>()
  const [error, setError] = useState<unknown>()
  useEffect(() => {
    if (!id) return
    const abort = new AbortController()
    getTransfer(token, id, abort.signal).then(setTransfer, (failure) => {
      if (!abort.signal.aborted) setError(failure)
    })
    return () => abort.abort()
  }, [id, token])

  return <>
    <header className="page-header"><div><Icon name="14_receipt" /><h1>Transaction details</h1></div>
      <Link className="secondary" to={backTo}>{backTo === "/review" ? "Back to review desk" : "Back to accounts"}</Link></header>
    {error != null ? <RequestError error={error} /> : !transfer ? <p role="status">Loading transaction…</p> :
      <section className="surface" aria-label="Transfer record">
        <h2>{formatMoney(transfer.amount)} <span className="chip">{transfer.status}</span></h2>
        <dl className="review">
          <dt>Transfer reference</dt><dd>{transfer.transferId}</dd>
          {transfer.reversalOf && <><dt>Original transfer</dt><dd><Link to={'/transfers/' + transfer.reversalOf}>{transfer.reversalOf}</Link></dd></>}
          <dt>Source</dt><dd>{transfer.sourceId}</dd>
          <dt>Destination</dt><dd>{transfer.destinationId}</dd>
          <dt>Status timeline</dt><dd>{new Date(transfer.createdAt).toLocaleString()} · {transfer.status}</dd>
          {transfer.rejectionCode && <><dt>Reason</dt><dd>{transfer.rejectionCode.replaceAll('_', ' ').toLowerCase()}</dd></>}
        </dl>
        {transfer.entries.length > 0 && <table><caption>Ledger entries</caption><thead><tr><th>Side</th><th>Account ID</th><th>Amount</th></tr></thead>
          <tbody>{transfer.entries.map((entry) => <tr key={entry.side}><td>{entry.side}</td><td>{entry.accountId}</td><td>{formatMoney(entry.amount)}</td></tr>)}</tbody>
        </table>}
      </section>}
  </>
}
