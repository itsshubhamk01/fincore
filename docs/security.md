# FinCore threat model

FinCore handles simulated INR balances, credentials for fictional customers and reviewers, ledger history, and operational events. Its trust boundaries are the browser to the proxy, the proxy to Spring, Spring to PostgreSQL and Kafka, and the private management network.

| Threat | Control |
| --- | --- |
| Access to another customer's account or transfer | Server derives identity from the verified JWT. Account reads and statements are owner-scoped. Transfer detail requires a participant or reviewer. |
| Unauthorized review or reversal | Spring Security checks reviewer or administrator roles for every admin route. Registration can only create customers. |
| Duplicate, conflicting or competing writes | PostgreSQL reserves one owner-scoped key and checks the normalized fingerprint. Account rows lock in consistent UUID order before balances change. |
| Inconsistent or rewritten ledger | The transaction commits both updates and both entries, or rolls back. PostgreSQL rejects line-item updates and deletes. Reversals append new entries. |
| Token misuse or password disclosure | JWTs use externally configured signing material, issuer and expiry validation. BCrypt stores password hashes. Tokens remain in browser memory. Logs omit request bodies and authorization headers. |
| Request flooding and oversized input | The release nginx configuration caps request bodies and rate-limits registration and login. The standalone developer API binds to loopback by default. |
| Exposure of operational infrastructure | The release website publishes only the API and aggregate health routes. Restrict management endpoints to trusted networks and use HTTPS on hosted ingress. |
| Unavailable Kafka or repeated event delivery | The PostgreSQL outbox retains pending events and the consumer deduplicates durable event IDs. |

The demo uses one API, one PostgreSQL instance and a single Kafka broker. Kafka's local listeners use plaintext within the local environment. A public multi-tenant or real-money service would require independently reviewed identity, ingress, database roles, broker authentication, backups and alerts. Keep demo credentials and anonymous local Grafana behind the loopback or private staging boundary. V7 provides a reproducible starting point for reconciliation and application-level controls do not protect against a compromised database administrator.
