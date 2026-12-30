export type Session = {
  accessToken: string
  expiresIn: number
  role: 'CUSTOMER' | 'REVIEWER' | 'ADMIN'
}

export type Account = {
  id: string
  maskedNumber: string
  availableBalance: string
  currency: 'INR'
  status: 'ACTIVE' | 'FROZEN' | 'CLOSED'
}

export class ApiError extends Error {
  constructor(readonly status: number, readonly code: string, message: string, readonly requestId?: string) {
    super(message)
  }
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')
  let response: Response
  try {
    response = await fetch(path, { ...options, headers })
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw new ApiError(0, 'NETWORK_ERROR', 'FinCore could not be reached. Check your connection and try again.')
  }
  if (!response.ok) {
    const error = await response.json().catch(() => null)
    throw new ApiError(response.status, error?.code ?? 'REQUEST_FAILED',
      error?.message ?? 'FinCore could not complete this request. Try again.',
      error?.requestId ?? response.headers.get('X-Request-Id') ?? undefined)
  }
  return response.json()
}

export function login(email: string, password: string) {
  return request<Session>('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  })
}

export function listAccounts(token: string, signal: AbortSignal) {
  return request<Account[]>('/api/accounts/me', { headers: { Authorization: 'Bearer ' + token }, signal })
}
