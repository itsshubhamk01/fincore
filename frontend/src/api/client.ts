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

const apiOrigin = (import.meta.env.VITE_FINCORE_API_ORIGIN || '').replace(/\/$/, '')

export function apiUrl(path: string) {
  return apiOrigin + path
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')
  let response: Response
  try {
    response = await fetch(apiUrl(path), { ...options, headers })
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

export type Transfer = {
  transferId: string
  sourceId: string
  destinationId: string
  amount: string
  currency: 'INR'
  status: 'COMPLETED' | 'REJECTED'
  rejectionCode: string | null
  createdAt: string
  reversalOf: string | null
  entries: { accountId: string; side: 'DEBIT' | 'CREDIT'; amount: string }[]
}

export type StatementPage = { items: Transfer[]; page: number; size: number; hasNext: boolean }

function post<T>(url: string, data: unknown, additional: Record<string, string> = {}) {
  return request<T>(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...additional },
    body: JSON.stringify(data),
  })
}

export function register(email: string, password: string) {
  return post<{ id: string }>('/api/auth/register', { email, password })
}

export function openAccount(token: string) {
  return post<Account>('/api/accounts', { currency: 'INR' }, { Authorization: 'Bearer ' + token })
}

export function createTransfer(token: string, draft: { sourceId: string; destinationId: string; amount: string; requestId: string }) {
  const { sourceId, destinationId, amount, requestId } = draft
  return post<Transfer>('/api/transfers', { sourceId, destinationId, amount, currency: 'INR' }, {
    Authorization: 'Bearer ' + token, 'Idempotency-Key': requestId,
  })
}

export function getTransfer(token: string, id: string, signal: AbortSignal) {
  return request<Transfer>('/api/transfers/' + encodeURIComponent(id), { headers: { Authorization: 'Bearer ' + token }, signal })
}

export function getStatement(token: string, id: string, filter: { page: number; from: string; through: string }, signal: AbortSignal) {
  const query = new URLSearchParams({ page: String(filter.page) })
  if (filter.from) query.set('from', filter.from)
  if (filter.through) query.set('through', filter.through)
  return request<StatementPage>('/api/accounts/' + encodeURIComponent(id) + '/transactions?' + query, {
    headers: { Authorization: 'Bearer ' + token }, signal,
  })
}

export type RiskFlag = { id: string; transferId: string; ruleCode: string; reviewStatus: string; createdAt: string }
export type AuditRow = { id: string; actorId: string | null; action: string; objectId: string; occurredAt: string }
export type ReviewPage<T> = { items: T[]; hasNext: boolean }

function reviewerGet<T>(token: string, path: string, query: URLSearchParams, signal: AbortSignal) {
  return request<T>(path + '?' + query, { headers: { Authorization: 'Bearer ' + token }, signal })
}

export function riskFlags(token: string, status: string, page: number, signal: AbortSignal) {
  return reviewerGet<ReviewPage<RiskFlag>>(token, '/api/admin/risk-flags', new URLSearchParams({ status, page: String(page) }), signal)
}

export function auditEvents(token: string, objectId: string, page: number, signal: AbortSignal) {
  const query = new URLSearchParams({ page: String(page) })
  if (objectId) query.set('objectId', objectId)
  return reviewerGet<ReviewPage<AuditRow>>(token, '/api/admin/audit-events', query, signal)
}

export function reviewRisk(token: string, id: string) {
  return post<RiskFlag>('/api/admin/risk-flags/' + encodeURIComponent(id) + '/review', {}, { Authorization: 'Bearer ' + token })
}

export function reverseTransfer(token: string, draft: { id: string; key: string; reason: string }) {
  return post<Transfer>('/api/admin/transfers/' + encodeURIComponent(draft.id) + '/reverse', { reason: draft.reason }, {
    Authorization: 'Bearer ' + token, 'Idempotency-Key': draft.key,
  })
}
