# FinCore

FinCore is a simulated banking and payment processing engine built with Java 21, Spring Boot 3.5, PostgreSQL, and React with TypeScript. The website supports fictional customer registration, account opening, idempotent internal transfers, statements, transaction details, risk review and compensating reversals. It uses the supplied FinCore icons.

See the [architecture](docs/architecture.md), [API contract](docs/api.md), [deployment runbook](docs/deployment.md), [threat model](docs/security.md), and [milestone plan](PLAN.md).

![FinCore showing the persisted Alice demo balance](docs/screenshots/accounts.png)

[Watch the demo recording](docs/screenshots/fincore-demo.webm) · [Transaction details](docs/screenshots/transaction.png) · [Review desk](docs/screenshots/review-desk.png)

## Run locally

Use JDK 21, Node.js 24 LTS, Git, and Docker with Compose. Start the Docker engine first. From the repository root, create local settings and start PostgreSQL.

PowerShell 7

```powershell
$key = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
(Get-Content -Raw .env.example).Replace('JWT_SIGNING_KEY=', "JWT_SIGNING_KEY=$key") |
    Set-Content -Encoding utf8NoBOM .env
Remove-Variable key
docker compose up -d --wait postgres
```

Bash with OpenSSL

```bash
key="$(openssl rand -base64 32)"
sed "s|^JWT_SIGNING_KEY=$|JWT_SIGNING_KEY=$key|" .env.example > .env
unset key
docker compose up -d --wait postgres
```

Keep the existing `.env` on subsequent runs to retain the local configuration.

### Run the complete Docker demo

```sh
docker compose -f compose.yaml -f compose.demo.yaml --profile events up -d --build --wait
```

Open the [containerized website](http://127.0.0.1:4173). To stop the release and retain its data, run `docker compose -f compose.yaml -f compose.demo.yaml --profile events down`.

If port 8080 is occupied, set `FINCORE_API_PORT=18080` before starting Compose. The containerized website still uses port 4173. To use Vite with that API, set `FINCORE_DEV_API_URL=http://127.0.0.1:18080` in the Vite terminal.

### Run the developer servers

For Vite development with a host-run API, stop the containerized API if it owns port 8080, then open two terminals from the repository root.

| Terminal | PowerShell | Bash |
| --- | --- | --- |
| API | `cd backend` then `.\mvnw.cmd spring-boot:run` | `cd backend` then `./mvnw spring-boot:run` |
| Web | `cd frontend`, `npm.cmd ci`, then `npm.cmd run dev` | `cd frontend`, `npm ci`, then `npm run dev` |

| Local service | Address |
| --- | --- |
| Vite development app | [127.0.0.1:5173](http://127.0.0.1:5173) |
| API health | [127.0.0.1:8080/actuator/health](http://127.0.0.1:8080/actuator/health) |
| Swagger UI | [127.0.0.1:8080/swagger-ui.html](http://127.0.0.1:8080/swagger-ui.html) |
| PostgreSQL | `127.0.0.1:55432` |

Stop the API and web terminals with Ctrl+C, then run `docker compose --profile events down` from the root to stop PostgreSQL and Kafka. Compose retains the named database volume.

## Demo walkthrough

1. Open the web app, select **Use Alice**, then **Sign in**. On a fresh database, account ending **0001** starts with **INR 1,000.00**.
2. Select **Preview transfer**, enter Bob’s account ID `20000000-0000-4000-8000-000000000002` and amount `100.00`, then select **Review transfer** and **Confirm transfer**. The detail page shows the debit and credit.
3. Open the account statement to verify the transfer. Sign out and use **Use Bob** to verify the incoming transfer and **INR 350.00** after one transfer on a fresh database.
4. Try an amount greater than the available balance. FinCore records a rejected transfer with no ledger entries or balance changes.

The fictional email addresses are `alice@demo.example` and `bob@demo.example`. Both use `DemoBank!2026`. Flyway seeds them only with the demo profile. Use a dedicated local database for demo data and keep the demo profile enabled for that database.

To inspect database state directly, run this from the root.

```sh
docker compose exec -T postgres psql -U fincore -d fincore \
  -c 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank' \
  -c 'SELECT right(account_number, 4) AS account_suffix, available_balance, currency FROM accounts ORDER BY id'
```

## Reviewer and event delivery

Start the local broker with `docker compose --profile events up -d --wait kafka`. Use `SPRING_PROFILES_ACTIVE=demo,kafka` in the API terminal (`$env:SPRING_PROFILES_ACTIVE = 'demo,kafka'` in PowerShell). Sign in with **Use reviewer** or `reviewer@demo.example` and the demo password. A completed transfer of INR 100.00 or more enters the risk queue after Kafka delivery. Review its flag, filter audit by transfer ID, then use the same ID and a reason to create a compensating reversal.

During a broker outage the API keeps accepting transfers and records undelivered events in PostgreSQL. Restart the broker, watch the review queue, and verify the outbox rows acquire a publication timestamp. Duplicate delivery is harmless because the consumer records each event ID in the same transaction as its audit and risk changes.

## Tests

- Backend from `backend/` with Docker running. The suite starts fresh PostgreSQL and Kafka instances. Run `./mvnw verify` or `.\mvnw.cmd verify`. Tests exercise the Spring REST endpoints against PostgreSQL.
- Frontend from `frontend/`. Run `npm run lint` for the TypeScript check and `npm run build` for the production bundle. Use `npm.cmd` on Windows if your PowerShell configuration requires it.
- Browser smoke tests from `frontend/` with the API running. Install the test browser once with `node ./node_modules/@playwright/test/cli.js install chromium`, then run `npm test`. To use installed Edge on Windows, set `$env:PLAYWRIGHT_CHANNEL = 'msedge'` before running `npm.cmd test`.

## Iron verification

| Check | Observed result |
| --- | --- |
| PostgreSQL and Flyway | PostgreSQL 17.10 became healthy. Flyway applied V1 and V2 and returned both seeded balances. |
| Backend | Maven Wrapper verification passed 5 JUnit tests. The packaged API returned `UP` and served the generated OpenAPI contract. |
| Frontend | Lockfile install, TypeScript check and production build passed. |
| Browser | Both Playwright smoke tests passed on installed Edge with the live API. Tests cover demo sign-in, account isolation, invalid credentials, a mobile-width sign-out, and a stable transfer preview reference. |

## Bronze verification

PostgreSQL applied V3. Maven verification passed all 7 tests, including a successful INR 100.00 transfer (Alice 900.00, Bob 350.00), balanced ledger entries, registration, account opening, ownership and missing headers. The production frontend bundle built successfully. All 3 Playwright tests passed in Edge against the live API, including registration and a rejected transfer that appeared in a statement.

The UI uses SVGs supplied in the FinCore icon archive. Bronze introduced the idempotency header.

## Silver verification

PostgreSQL applied V4. All 9 backend tests passed. Two competing debits on an isolated account produced one completion and one rejection. A forced credit-ledger failure rolled back both balances and released the request key. An identical replay returned the same transfer, equivalent decimal input matched the original hash, and a changed amount returned HTTP 409. All 3 Edge tests passed, including retry with the same key after a committed response was dropped. The packaged API and frontend build succeeded.

## Gold verification

PostgreSQL applied V5 and V6. Ten backend tests passed, including consumer deduplication, reviewer-only reversal, replay of a reversal and preservation of the original ledger. Four Edge smoke tests passed. With Kafka unavailable, a live INR 100.00 transfer completed and its outbox row remained pending. After the broker recovered, the flag appeared, was reviewed, and a compensating reversal restored Alice to INR 1,000.00 and Bob to INR 250.00.

## Platinum verification

The fresh PostgreSQL and Kafka Testcontainers suite passed 11 integration tests, including live Kafka delivery and Prometheus exposition. Lockfile install, type checks, production build and all four browser checks passed. Prometheus scraped the API, Grafana loaded the six dashboard panels, and the 100-request read benchmark recorded zero errors and 26.65 ms p95. See [operations and workload details](docs/operations.md). The GitHub Actions workflow is committed. A hosted CI run remains pending because the local repository has no configured remote.

## Diamond verification

The API and frontend images built from source and ran as non-root users. The full Docker release started with PostgreSQL, Kafka, Prometheus and Grafana. Migration V7 applied against both a fresh test database and the existing demo database. All 11 backend tests and four browser tests passed, including the browser suite against the release on port 4173. The release served the supplied SVGs, returned HTTP 413 for oversized requests, and kept the metrics endpoint behind the website proxy.

The recorded flow shows a completed transfer, retry using the same key after a lost response, its paired ledger entries, risk review and a compensating reversal. The reversal restored Alice and Bob to their seeded balances. The [reconciliation sample](docs/reconciliation-example.json) shows 15 transfers, 16 ledger entries and zero account or transfer mismatches. To reproduce it, follow the [deployment runbook](docs/deployment.md#reconciliation).

The [deployment runbook](docs/deployment.md) covers private staging, upgrades, backups and recovery. Hosted staging and the hosted GitHub Actions run remain pending. The local repository has no GitHub remote or configured hosting target.
