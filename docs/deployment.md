# FinCore deployment runbook

## Local release

1. Start Docker and generate a local `.env` as shown in the README.
2. If a host-run API already owns port 8080, stop it or choose another `FINCORE_API_PORT`.
3. Build and start the API, frontend, PostgreSQL and Kafka. Run from the root.

   ```sh
   docker compose -f compose.yaml -f compose.demo.yaml --profile events up -d --build --wait
   ```

4. Open [the containerized website](http://127.0.0.1:4173), sign in as Alice, and check the account and transfer workflow. Sign in as the reviewer to inspect risk and audit records.
5. Check aggregate health at [127.0.0.1:4173/actuator/health](http://127.0.0.1:4173/actuator/health), readiness at the API and container state with `docker compose -f compose.yaml -f compose.demo.yaml --profile events ps`.
6. To run Grafana and Prometheus with the release, set `FINCORE_PROM_CONFIG=prometheus.yml` and add `-f compose.monitoring.yaml` to the Compose command. The dashboard and datasource run on loopback.

The API and web runtime images run as unprivileged users. The database and broker use named volumes. The frontend serves static assets and proxies the API and aggregate health on the same origin.

## Private staging

Use a dedicated Linux Docker host with persistent disk, a separate database and Kafka storage, and an authenticated private ingress or SSH tunnel. Budget for the full stack before provisioning a hosted environment. Store the signing key and database password in the hosting secret store or an access-restricted environment file. Use fresh credentials and isolate staging from any real banking system.

Set `FINCORE_IMAGE_TAG` to the tested Git revision. Use the local release Compose command on the private host. Only expose the web endpoint through HTTPS ingress. Keep PostgreSQL, Kafka, API management, Grafana and Prometheus on the private network. Use the same private tunnel for Swagger and operations access. The staging profile carries well-known fictional credentials and is intended for invited reviewers.

## Migrations and rollback

1. Confirm the target revision and run `./mvnw verify` plus frontend install, checks, build and Playwright against the release candidate.
2. Back up the database. Stop the web and API during any migration window that may alter existing tables. Start one new API instance first. Flyway validates prior checksums and applies pending changes before readiness. Confirm `flyway_schema_history` and run reconciliation before reopening traffic.
3. If migration fails, inspect API and PostgreSQL logs and preserve the database and its version history. Fix and test a forward migration or restore the pre-release backup to a fresh database and deploy the prior matching versions. Avoid changing checksums or rolling application code back over an incompatible schema.
4. Restart only the affected service with the Compose project and profiles for that environment. Inspect `logs --tail 100 api kafka`, health and oldest outbox age before declaring recovery.

## Backup and restore

Run the backup pipeline on the trusted host. Custom-format backups contain fictional demo identities and password hashes. Store them in restricted storage.

```sh
docker compose exec -T postgres pg_dump -U fincore -d fincore -Fc > fincore.dump
```

Create a fresh restore database on an isolated host or container. Point the restore command at that new database. Verify the Flyway versions and run reconciliation before switching traffic.

```sh
docker compose exec -T postgres createdb -U fincore fincore_restore
docker compose exec -T postgres pg_restore --exit-on-error -U fincore -d fincore_restore < fincore.dump
```

## Reconciliation

Pipe the report into PostgreSQL from the root. It reads a single consistent snapshot.

```sh
docker compose exec -T postgres psql -U fincore -d fincore -qAt < scripts/reconcile.sql
```

PowerShell uses `Get-Content -Raw scripts/reconcile.sql | docker compose exec -T postgres psql -U fincore -d fincore -qAt`. Empty mismatch arrays and equal opening and available totals indicate agreement. An account mismatch compares the stored available balance with its opening balance plus net ledger movement. For databases upgraded from Gold, V7 derives the opening baseline from balances and existing entries at migration time. Historical mismatches preceding that baseline need independent opening evidence.


## GitHub Pages and a hosted API

GitHub Pages serves the browser bundle. Deploy the Java API, PostgreSQL and Kafka separately and use only fictional data. Configure the API with `FINCORE_WEB_ORIGIN=https://itsshubhamk01.github.io` to accept browser requests from Pages. The repository path belongs in the frontend base path and is omitted from the HTTPS origin. The site switches to hash routes for project Pages so direct navigation and reloads work without server rewrites.

For a private reviewer demo, keep reviewer access controlled. Before exposing the API, replace well-known reviewer credentials and apply a request size limit, authentication rate limiting and HTTPS at the host ingress. Keep Prometheus and Grafana private, and use managed secrets for database and JWT configuration.

After the API is healthy on HTTPS, set the repository Actions variable `FINCORE_API_ORIGIN` to its origin, select GitHub Actions as the Pages source, and run **Deploy FinCore frontend**. The workflow checks API health before publishing. The repository must be eligible for GitHub Pages. Verify browser sign-in, a fictional transfer, and the statement against the hosted API before sharing the site.
