import { useEffect, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { getStatement, type StatementPage } from '../../api/client'
import { Icon } from '../../components/Icon'
import { RequestError } from '../../components/RequestError'
import { formatMoney } from './Accounts'

export function Statement({ token }: { token: string }) {
  const { id } = useParams()
  const [records, setRecords] = useState<StatementPage>()
  const [error, setError] = useState<unknown>()
  const [query, setQuery] = useState({ page: 0, from: '', through: '' })

  useEffect(() => {
    if (!id) return
    const abort = new AbortController()
    getStatement(token, id, query, abort.signal).then(setRecords, (failure) => {
      if (!abort.signal.aborted) setError(failure)
    })
    return () => abort.abort()
  }, [id, token, query])

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    setRecords(undefined)
    setError(undefined)
    setQuery({ page: 0, from: String(fields.get('from')), through: String(fields.get('through')) })
  }

  function paginate(page: number) {
    setRecords(undefined)
    setQuery({ ...query, page })
  }

  return <>
    <header className="page-header"><div><Icon name="13_invoice_document" /><h1>Account statement</h1></div>
      <Link to="/accounts" className="secondary">Back to accounts</Link></header>
    <section className="surface">
      <form onSubmit={search} className="filter-form">
        <label>From (UTC)<input type="date" name="from" /></label>
        <label>Through (UTC)<input type="date" name="through" /></label>
        <button className="secondary">Apply dates</button>
      </form>
      {error != null ? <RequestError error={error} /> : !records ? <p role="status">Loading statement…</p> :
        records.items.length === 0 ? <p className="notice">No transactions match this statement.</p> :
          <div className="table-scroll"><table>
            <caption>Transactions</caption><thead><tr><th>Date</th><th>Direction</th><th>Amount</th><th>Status</th><th>Details</th></tr></thead>
            <tbody>{records.items.map((item) => <tr key={item.transferId}>
              <td>{new Date(item.createdAt).toLocaleString()}</td><td>{item.sourceId === id ? 'Outgoing' : 'Incoming'}</td>
              <td>{formatMoney(item.amount)}</td><td>{item.status}</td><td><Link to={'/transfers/' + item.transferId}>View details</Link></td>
            </tr>)}</tbody>
          </table></div>}
      {records && <nav className="pagination" aria-label="Statement pages">
        <button className="secondary" disabled={!query.page} onClick={() => paginate(query.page - 1)}>Previous</button>
        <span>Page {query.page + 1}</span>
        <button className="secondary" disabled={!records.hasNext} onClick={() => paginate(query.page + 1)}>Next</button>
      </nav>}
    </section>
  </>
}
