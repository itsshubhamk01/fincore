# API contract

All routes below use JSON. The browser sends the JWT as `Authorization: Bearer <token>`. Errors contain `code`, `message` and `requestId`. The server supplies an `X-Request-Id` header. Monetary values in responses are decimal strings.

## Iron

| Route | Access | Request | Success |
| --- | --- | --- | --- |
| POST /api/auth/login | Public | `{email, password}` | 200 `{accessToken, expiresIn, role}` |
| GET /api/accounts/me | Signed in | None | 200 array of `{id, maskedNumber, availableBalance, currency, status}` for the active user |
| GET /actuator/health | Public | None | Aggregate service status |
| GET /v3/api-docs | Public | None | Generated OpenAPI JSON |

Login returns 400 for malformed input and 401 for invalid credentials. Account reads return 401 for missing, expired or invalid tokens.

## Bronze and subsequent contracts

| Route | Access | Request | Success |
| --- | --- | --- | --- |
| POST /api/auth/register | Public | Email and password | 201 customer identity |
| POST /api/accounts | Customer | INR currency | 201 account summary |
| POST /api/transfers | Source owner | `Idempotency-Key` header and `{sourceId, destinationId, amount, currency}` | 201 transfer detail with transferId, sourceId, destinationId, amount, currency, status, rejectionCode, createdAt and entries |
| GET /api/transfers/{id} | Participant or reviewer | Transfer ID | 200 transfer detail and ledger entries |
| GET /api/accounts/{id}/transactions | Owner | Page, size and optional inclusive UTC dates `from` and `through` | 200 page with a stable date and ID sort |
| POST /api/admin/transfers/{id}/reverse | Reviewer or admin | New `Idempotency-Key` and reason | 201 compensating transfer |
| GET /api/admin/risk-flags | Reviewer or admin | Page, size and status PENDING, REVIEWED or ALL | 200 risk flag page |
| POST /api/admin/risk-flags/{id}/review | Reviewer or admin | Flag ID | 200 reviewed flag |
| GET /api/admin/audit-events | Reviewer or admin | Page, size and optional objectId | 200 audit event page |

Silver returns HTTP 200 for replay of the same transfer for an identical owner, key and canonical payload. A different payload with the same key returns 409 `IDEMPOTENCY_CONFLICT`. Inaccessible resources return 404 and insufficient role returns 403.
