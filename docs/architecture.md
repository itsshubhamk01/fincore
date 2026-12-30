# Architecture

```mermaid
flowchart LR
    Browser[React browser client] -->|Same-origin JSON API| Proxy[Same-origin Vite or nginx proxy]
    Proxy --> API[Spring Boot modular monolith]
    API -->|Spring Data JPA| PostgreSQL[(PostgreSQL)]
    API -->|Flyway at boot| PostgreSQL
    API -->|Published outbox events| Kafka[(Kafka)]
    Kafka -->|At-least-once delivery| API
```

FinCore uses Spring Security bearer authentication with an expiring JWT and an explicit issuer. The browser keeps the token in memory, and each account query is scoped to the authenticated subject UUID. Refreshing the page requires a new sign-in.

Flyway creates the schema, with optional deterministic demo fixtures selected by the `demo` profile. PostgreSQL stores the authoritative balances. Transfer creation reserves a unique owner and request key, then locks both account rows in PostgreSQL UUID order. The transfer, both balance updates and the append-only ledger entries share one transaction. Requests store a normalized SHA-256 fingerprint. The database preserves earlier Bronze history and uses its earliest response for duplicate legacy keys.

Java 21 and Maven 3.9 meet the [Spring Boot 3.5 system requirements](https://docs.spring.io/spring-boot/3.5/system-requirements.html). Springdoc 2.8 is listed for Boot 3.5 in the [springdoc compatibility matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot). Node 24 meets the [Vite 7 runtime requirements](https://vite.dev/blog/announcing-vite7).


## Transfer sequence

```mermaid
sequenceDiagram
    actor Customer
    participant API as Spring API
    participant DB as PostgreSQL
    participant Broker as Kafka
    Customer->>API: Submit INR transfer and key
    API->>DB: Reserve owner and key, then lock accounts
    alt First valid request
        API->>DB: Write balance updates, ledger, audit and outbox
        DB-->>API: Commit
        API-->>Customer: 201 and transfer reference
        API->>Broker: Publish committed outbox event
        Broker->>API: Deliver event
        API->>DB: Deduplicate and record risk flag
    else Identical replay
        API-->>Customer: 200 and original result
    else Different payload with same key
        API-->>Customer: 409 conflict
    end
```

## Design tradeoffs

- PostgreSQL transactions hold balances, ledger entries, the idempotency reservation and outbox together. Keeping these writes in one service removes a cross-service consistency boundary. Kafka carries downstream events after commit.
- A failed funding check persists a rejected transfer for review and replay. A write failure rolls back the reservation and all money changes, allowing the same key to be retried.
- Reversals append a linked transfer with opposite entries. They require available funds in the original receiving account and a reviewer-provided reason.
- The outbox polls one event at a time in the demo. Higher throughput would need measured changes to batch sizing, partitioning and retention.
- The operations dashboard uses database queries at scrape time on the small demo dataset. A larger deployment would need indexed summaries or asynchronous reconciliation to bound query costs.
