import { StrictMode, useCallback, useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, HashRouter, NavLink, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { ApiError, listAccounts, type Account, type Session } from './api/client'
import { Brand } from './components/Brand'
import { ServiceStatus } from './components/ServiceStatus'
import { RequestError } from './components/RequestError'
import { Accounts } from './features/accounts/Accounts'
import { SignIn } from './features/auth/SignIn'
import { TransferPreview } from './features/transfers/TransferPreview'
import { Icon } from './components/Icon'
import { Register } from './features/auth/Register'
import { Statement } from './features/accounts/Statement'
import { Transaction } from './features/transfers/Transaction'
import { ReviewDesk } from './features/operations/ReviewDesk'
import './styles.css'

const emptyDraft: { sourceId: string; destinationId: string; amount: string; requestId?: string } = { sourceId: '', destinationId: '', amount: '' }

function Workspace({ session, signOut, expire, draft, setDraft }: {
  session: Session
  signOut: () => void
  expire: () => void
  draft: typeof emptyDraft
  setDraft: (draft: typeof emptyDraft) => void
}) {
  const [attempt, setAttempt] = useState(0)
  const [state, setState] = useState<{ accounts: Account[] } | { error: unknown }>()
  const location = useLocation()

  useEffect(() => {
    const abort = new AbortController()
    listAccounts(session.accessToken, abort.signal).then(
      (accounts) => { if (!abort.signal.aborted) setState({ accounts }) },
      (error: unknown) => {
        if (abort.signal.aborted) return
        if (error instanceof ApiError && error.status === 401) expire()
        else setState({ error })
      },
    )
    return () => abort.abort()
  }, [session.accessToken, attempt, expire])

  const reviewer = session.role !== 'CUSTOMER'
  if (!(reviewer && location.pathname === '/review') && !/^\/(accounts(\/[^/]+\/transactions)?|transfers\/[^/]+)$/.test(location.pathname)) return <Navigate to={reviewer ? "/review" : "/accounts"} replace />

  return (
    <div className="workspace">
      <a className="skip-link" href="#content" onClick={(event) => {
        event.preventDefault()
        document.getElementById('content')?.focus()
      }}>Skip to content</a>
      <aside className="sidebar">
        <Brand />
        <nav aria-label="Workspace">
          {reviewer ? <NavLink to="/review"><Icon name="05_security_shield" />Review desk</NavLink> : <>
            <NavLink to="/accounts"><Icon name="02_wallet" />Accounts</NavLink>
            <NavLink to="/transfers/new"><Icon name="04_transaction_swap" />Transfers</NavLink>
          </>}
        </nav>
        <div className="sidebar-footer">
          <span>{session.role.toLowerCase()} · Demo</span>
          <ServiceStatus />
          <button className="sign-out" onClick={signOut}>Sign out</button>
        </div>
      </aside>
      <main className="workspace-main" id="content" tabIndex={-1}>
        {!state && <div role="status" className="surface"><Icon name="30_loading_spinner" />Loading accounts…</div>}
        {state && 'error' in state && (
          <div className="surface"><RequestError error={state.error} /><button className="secondary" onClick={() => { setState(undefined); setAttempt(attempt + 1) }}>Retry</button></div>
        )}
        {state && 'accounts' in state && (
          <Routes>
            {reviewer && <Route path="/review" element={<ReviewDesk token={session.accessToken} />} />}
            {reviewer && <Route path="/accounts" element={<Navigate to="/review" replace />} />}
            {reviewer && <Route path="/transfers/new" element={<Navigate to="/review" replace />} />}
            {!reviewer && <Route path="/accounts" element={<Accounts accounts={state.accounts} token={session.accessToken} refresh={() => setAttempt((value) => value + 1)} expire={expire} />} />}
            <Route path="/transfers/new" element={<TransferPreview token={session.accessToken} accounts={state.accounts} draft={draft} onDraft={setDraft} onComplete={() => setAttempt((value) => value + 1)} onExpired={expire} />} />
            <Route path="/accounts/:id/transactions" element={<Statement key={location.pathname} token={session.accessToken} />} />
            <Route path="/transfers/:id" element={<Transaction key={location.pathname} backTo={reviewer ? "/review" : "/accounts"} token={session.accessToken} />} />
          </Routes>
        )}
      </main>
    </div>
  )
}

function App() {
  const [session, setSession] = useState<Session>()
  const [expired, setExpired] = useState(false)
  const [draftOwner, setDraftOwner] = useState('')
  const [draft, setDraft] = useState(emptyDraft)
  const expire = useCallback(() => {
    setExpired(true)
    setSession(undefined)
  }, [])

  useEffect(() => {
    if (!session) return
    const timer = window.setTimeout(expire, session.expiresIn * 1000)
    return () => window.clearTimeout(timer)
  }, [session, expire])

  return session ? (
    <Workspace session={session} expire={expire} draft={draft} setDraft={setDraft}
      signOut={() => { setSession(undefined); setDraft(emptyDraft); setExpired(false) }} />
  ) : (
    <Routes>
      <Route path="/sign-in" element={<SignIn onSignIn={(value, email) => {
        if (email !== draftOwner) setDraft(emptyDraft)
        setDraftOwner(email)
        setExpired(false)
        setSession(value)
      }} expired={expired} />} />
      <Route path="/register" element={<Register />} />
      <Route path="*" element={<Navigate to="/sign-in" replace />} />
    </Routes>
  )
}

const Router = import.meta.env.BASE_URL === '/' ? BrowserRouter : HashRouter
createRoot(document.getElementById('root')!).render(<StrictMode><Router><App /></Router></StrictMode>)
