import { performance } from 'node:perf_hooks'

const base = new URL(process.env.FINCORE_LOAD_URL || 'http://127.0.0.1:8080')
if (!['127.0.0.1', 'localhost'].includes(base.hostname)) throw new Error('The load exercise is loopback-only.')
const samples = 100
const clients = 5
const login = await fetch(new URL('/api/auth/login', base), {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ email: 'alice@demo.example', password: 'DemoBank!2026' }),
})
if (!login.ok) throw new Error('Demo login failed.')
const { accessToken } = await login.json()
const durations = []
let errors = 0
const start = performance.now()
await Promise.all(Array.from({ length: clients }, async () => {
  for (let count = 0; count < samples / clients; count++) {
    const begin = performance.now()
    try {
      const result = await fetch(new URL('/api/accounts/me', base), {
        headers: { Authorization: 'Bearer ' + accessToken },
      })
      await result.arrayBuffer()
      if (!result.ok) errors++
    } catch {
      errors++
    }
    durations.push(performance.now() - begin)
  }
}))
durations.sort((a, b) => a - b)
console.log(JSON.stringify({
  route: 'GET /api/accounts/me', samples, clients, errors,
  seconds: Number(((performance.now() - start) / 1000).toFixed(3)),
  p50Ms: Number(durations[Math.ceil(samples * 0.50) - 1].toFixed(2)),
  p95Ms: Number(durations[Math.ceil(samples * 0.95) - 1].toFixed(2)),
}, null, 2))
if (errors) process.exitCode = 1
