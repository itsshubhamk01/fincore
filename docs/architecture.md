# Architecture

```mermaid
flowchart LR
    Browser[React browser client] -->|Same-origin JSON API| Proxy[Vite development proxy]
    Proxy --> API[Spring Boot modular monolith]
    API -->|Spring Data JPA| PostgreSQL[(PostgreSQL)]
    API -->|Flyway at boot| PostgreSQL
    API -->|Published outbox events| Kafka[(Kafka)]
    Kafka -->|At-least-once delivery| API
```

Iron uses Spring Security bearer authentication with an expiring JWT and an explicit issuer. The browser keeps the token in memory, and each account query is scoped to the authenticated subject UUID. Refreshing the page requires a new sign-in.

Flyway creates the schema, with optional deterministic demo fixtures selected by the `demo` profile. PostgreSQL stores the authoritative balances. Transfer creation reserves a unique owner and request key, then locks both account rows in PostgreSQL UUID order. The transfer, both balance updates and the append-only ledger entries share one transaction. Requests store a normalized SHA-256 fingerprint. The database preserves earlier Bronze history and uses its earliest response for duplicate legacy keys.

Java 21 and Maven 3.9 meet the [Spring Boot 3.5 system requirements](https://docs.spring.io/spring-boot/3.5/system-requirements.html). Springdoc 2.8 is listed for Boot 3.5 in the [springdoc compatibility matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot). Node 24 meets the [Vite 7 runtime requirements](https://vite.dev/blog/announcing-vite7).
