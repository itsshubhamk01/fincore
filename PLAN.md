# FinCore delivery plan

| Milestone | Work | Exit gate | Status |
| --- | --- | --- | --- |
| Iron | Repository setup, Spring Boot, React, PostgreSQL, Flyway, fictional seed, login, owned-account list and transfer preview | API starts, migrations apply, both users sign in, and the browser loads persisted balances | Passed |
| Bronze | Registration, account opening and transactions, transfer API and ledger service, validation, ownership and standard errors | API contracts and domain operations pass auth and validation tests | Passed |
| Silver | Deterministic locks, atomic balance and ledger writes, owner-scoped idempotency, canonical request hash | Concurrent debit, conflicting retry, rollback and balance invariant tests pass | Passed |
| Gold | Transactional outbox, Kafka delivery, consumer deduplication, risk review, audit search and compensating reversal | Duplicate delivery and recovery tests pass and the reviewer can exercise the workflow | Passed |
| Platinum | Testcontainers, browser smoke suite, Micrometer, dashboards, CI and safe load test | CI passes and measured workload, latency and failures are documented | Local checks passed, hosted CI pending |
| Diamond | Full Compose demo, staging, runbook, threat model, diagrams, reconciliation report, screenshots and recording | Another developer can reproduce the demo and staging evidence matches documented behavior | Local release passed, hosted staging pending |

Each gate includes running the application, executing the relevant automated tests, fixing verified defects, updating the README and creating a reviewable commit. Staging must use fictional data and requires approval if a paid provider is involved.

Verification for all local gates is recorded in the [README](README.md#iron-verification). V2 and V6 are reserved for demo fixture migrations. Hosted checks require a GitHub repository and a private hosting target.
