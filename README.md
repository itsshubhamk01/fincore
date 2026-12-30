# FinCore

FinCore is a simulated banking and payment processing engine built with Java 21, Spring Boot 3.5, PostgreSQL, and React with TypeScript. **Iron is complete.** The local demo lets Alice and Bob sign in, see their own persisted balances, and preview an internal transfer.

See the [architecture](docs/architecture.md), [API contract](docs/api.md), and [milestone plan](PLAN.md).

![FinCore showing the persisted Alice demo balance](docs/screenshots/iron-accounts.png)

[View the sign-in screen](docs/screenshots/iron-sign-in.png).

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

Keep the existing `.env` on subsequent runs to retain the local configuration. Open two terminals from the repository root.

| Terminal | PowerShell | Bash |
| --- | --- | --- |
| API | `cd backend` then `.\mvnw.cmd spring-boot:run` | `cd backend` then `./mvnw spring-boot:run` |
| Web | `cd frontend`, `npm.cmd ci`, then `npm.cmd run dev` | `cd frontend`, `npm ci`, then `npm run dev` |

| Local service | Address |
| --- | --- |
| Demo web app | [127.0.0.1:5173](http://127.0.0.1:5173) |
| API health | [127.0.0.1:8080/actuator/health](http://127.0.0.1:8080/actuator/health) |
| Swagger UI | [127.0.0.1:8080/swagger-ui.html](http://127.0.0.1:8080/swagger-ui.html) |
| PostgreSQL | `127.0.0.1:55432` |

Stop the API and web terminals with Ctrl+C, then run `docker compose down` from the root to stop PostgreSQL. Compose retains the named database volume.

## Demo walkthrough

1. Open the web app, select **Use Alice**, then **Sign in**. Verify account ending **0001** shows **INR 1,000.00**.
2. Select **Preview transfer**, enter Bob’s account ID `20000000-0000-4000-8000-000000000002` and amount `100.00`, then select **Review transfer**. Repeating review with the same draft retains the draft reference. Iron only previews transfers.
3. Sign out and use **Use Bob** to confirm account ending **0002** shows **INR 250.00**.

The fictional email addresses are `alice@demo.example` and `bob@demo.example`. Both use `DemoBank!2026`. Flyway seeds them only with the demo profile. Use a dedicated local database for demo data and keep the demo profile enabled for that database.

To inspect database state directly, run this from the root.

```sh
docker compose exec -T postgres psql -U fincore -d fincore \
  -c 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank' \
  -c 'SELECT right(account_number, 4) AS account_suffix, available_balance, currency FROM accounts ORDER BY id'
```

## Tests

- Backend from `backend/` with the demonstration database running. Run `./mvnw verify` or `.\mvnw.cmd verify`. Tests exercise the Spring REST endpoints against PostgreSQL.
- Frontend from `frontend/`. Run `npm run lint` for the TypeScript check and `npm run build` for the production bundle. Use `npm.cmd` on Windows if your PowerShell configuration requires it.
- Browser smoke tests from `frontend/` with the API running. Install the test browser once with `node ./node_modules/@playwright/test/cli.js install chromium`, then run `npm test`. To use installed Edge on Windows, set `$env:PLAYWRIGHT_CHANNEL = 'msedge'` before running `npm.cmd test`.

## Iron verification

| Check | Observed result |
| --- | --- |
| PostgreSQL and Flyway | PostgreSQL 17.10 became healthy. Flyway applied V1 and V2 and returned both seeded balances. |
| Backend | Maven Wrapper verification passed 5 JUnit tests. The packaged API returned `UP` and served the generated OpenAPI contract. |
| Frontend | Lockfile install, TypeScript check and production build passed. |
| Browser | Both Playwright smoke tests passed on installed Edge with the live API. Tests cover demo sign-in, account isolation, invalid credentials, a mobile-width sign-out, and a stable transfer preview reference. |

## Roadmap

Bronze adds account and transfer operations, statements, registration, validation and the ledger. Silver adds concurrency and idempotency guarantees. Gold adds Kafka delivery, risk review, auditing and reversals. Platinum adds integration and operational verification. Diamond adds the full container demo, staging and portfolio evidence.
