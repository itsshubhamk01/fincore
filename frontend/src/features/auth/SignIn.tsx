import { useState, type FormEvent } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { Icon } from '../../components/Icon'
import { login, type Session } from '../../api/client'
import { Brand } from '../../components/Brand'
import { RequestError } from '../../components/RequestError'

export function SignIn({ onSignIn, expired }: { onSignIn: (session: Session, email: string) => void; expired: boolean }) {
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>()

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    setBusy(true)
    setError(undefined)
    try {
      const normalizedEmail = email.trim().toLowerCase()
      onSignIn(await login(normalizedEmail, password), normalizedEmail)
    } catch (failure) {
      setError(failure)
    } finally {
      setBusy(false)
    }
  }

  function fillDemo(name: 'alice' | 'bob' | 'reviewer') {
    setEmail(name + '@demo.example')
    setPassword('DemoBank!2026')
    setError(undefined)
  }

  return (
    <main className="sign-in">
      <section className="sign-in-intro">
        <Brand />
        <div className="intro-copy">
          <p className="eyebrow">Banking simulation</p>
          <h1>Demo banking<br />workspace</h1>
          <p>Inspect a demo balance and preview an internal transfer using fictional accounts.</p>
        </div>
        <div className="intro-pattern" aria-hidden="true"><i /><i /><i /></div>
        <p className="intro-footer">FinCore · Fictional accounts</p>
      </section>
      <section className="sign-in-form">
        <div className="form-card">
          <Icon name="16_padlock" />
          <h2>Sign in</h2>
          {location.state?.registered && <p className="notice" role="status">Profile created. Sign in to open an account.</p>}
          <p className="muted">Choose a demo user to fill in their credentials.</p>
          <div className="demo-buttons">
            <button type="button" className="secondary" disabled={busy} onClick={() => fillDemo('alice')}>Use Alice</button>
            <button type="button" className="secondary" disabled={busy} onClick={() => fillDemo('bob')}>Use Bob</button>
            <button type="button" className="secondary" disabled={busy} onClick={() => fillDemo('reviewer')}>Use reviewer</button>
          </div>
          {expired && <p className="notice" role="status">Your session expired. Sign in again to continue.</p>}
          {error != null && <RequestError error={error} />}
          <form onSubmit={submit} aria-busy={busy}>
            <label>Email<input type="email" autoComplete="username" maxLength={254} required value={email} onChange={(event) => setEmail(event.target.value)} /></label>
            <label>Password<input type="password" autoComplete="current-password" maxLength={72} required value={password} onChange={(event) => setPassword(event.target.value)} /></label>
            <button className="primary" disabled={busy} type="submit">{busy ? 'Signing in…' : 'Sign in'}</button>
          </form>
          <p className="register-link"><Link to="/register">Create a demo profile</Link></p>
        </div>
      </section>
    </main>
  )
}
