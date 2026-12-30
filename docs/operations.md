# FinCore operations

## Monitoring

Enable the `metrics` profile alongside `demo,kafka` when running the API locally. Spring exposes readiness and liveness under `/actuator/health`. Prometheus scrapes `/actuator/prometheus`. The public website proxy should forward only the aggregate health route.

On Docker Desktop, start monitoring for a host-run API from the repository root.

```sh
docker compose -f compose.yaml -f compose.monitoring.yaml up -d prometheus grafana
```

Open [Grafana](http://127.0.0.1:3000/d/fincore-health) and [Prometheus targets](http://127.0.0.1:9091/targets). The dashboard shows request latency and 5xx rate, persisted transfer counts, oldest unpublished event age, duplicate requests and ledger discrepancies. Rejected business transfers are counted separately from HTTP 5xx responses. The newest samples may take one scrape interval to appear.

## Broker recovery

Inspect `docker compose --profile events ps` and the Kafka and API logs. When the broker is unavailable, the transfer response and balance changes can still commit. Its outbox row remains pending. Restart Kafka and check that the oldest unpublished event age returns to zero. An acknowledged event can be published again after a database update failure. The consumer records each event ID once in the same transaction as its audit and flag writes.

## Bounded local benchmark

Run `node scripts/load-demo.mjs` from the repository root with the API running. The script targets loopback only and runs 100 authenticated reads with five concurrent clients. It writes no transfer records.

The 30 December 2026 run used Windows 11, an Intel Core Ultra 5 225H, 15.4 GiB RAM, Java 21, Node.js 24 and PostgreSQL 17.10 in Docker Desktop with approximately 7.5 GiB allocated to Docker. The authenticated Alice account list contained one account. The dataset included seeded identities and the accumulated fictional transfer and smoke-test records.

| Metric | Observed |
| --- | --- |
| Endpoint | GET /api/accounts/me |
| Clients and requests | 5 concurrent, 100 total |
| Errors | 0 |
| Elapsed | 0.389 seconds |
| Median | 17 ms |
| p95 | 26.65 ms |

These values characterize one local, small read workload. Transfer write latency and hosted capacity require separate measurements.
