import { ApiError } from '../api/client'

export function RequestError({ error }: { error: unknown }) {
  return (
    <div className="request-error" role="alert">
      {error instanceof ApiError ? error.message : 'Something went wrong. Try again.'}
      {error instanceof ApiError && error.requestId && <small>Request {error.requestId}</small>}
    </div>
  )
}
