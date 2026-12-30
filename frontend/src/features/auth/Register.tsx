import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { register } from '../../api/client'
import { Brand } from '../../components/Brand'
import { RequestError } from '../../components/RequestError'
import { Icon } from '../../components/Icon'

export function Register() {
  const navigate = useNavigate()
  const [error, setError] = useState<unknown>()
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const form = new FormData(event.currentTarget)
    setBusy(true)
    setError(undefined)
    try {
      await register(String(form.get('email')).trim(), String(form.get('password')))
      navigate('/sign-in', { replace: true, state: { registered: true } })
    } catch (failure) {
      setError(failure)
    } finally {
      setBusy(false)
    }
  }

  return <main className="sign-in">
    <section className="sign-in-intro"><Brand /><div className="intro-copy">
      <h1>Create a demo profile</h1><p>Use a fictional email address for your banking simulation.</p>
    </div></section>
    <section className="sign-in-form"><div className="form-card">
      <Icon name="20_user_profile" /><h2>Register</h2>
      {error != null && <RequestError error={error} />}
      <form onSubmit={submit} aria-busy={busy}>
        <label>Fictional email<input name="email" type="email" maxLength={254} required autoComplete="username" /></label>
        <label>Password<input name="password" type="password" minLength={12} maxLength={72} required autoComplete="new-password" aria-describedby="password-help" /></label>
        <small id="password-help">Use at least 12 characters.</small>
        <button className="primary" disabled={busy}>{busy ? 'Creating profile…' : 'Create profile'}</button>
        <Link to="/sign-in">Back to sign in</Link>
      </form>
    </div></section>
  </main>
}
