# Architecture

```mermaid
flowchart LR
    Browser[React browser client] -->|Same-origin JSON API| Proxy[Vite development proxy]
    Proxy --> API[Spring Boot modular monolith]
    API -->|Spring Data JPA| PostgreSQL[(PostgreSQL)]
    API -->|Flyway at boot| PostgreSQL
```

Iron uses Spring Security bearer authentication with an expiring JWT and an explicit issuer. The browser keeps the token in memory, and each account query is scoped to the authenticated subject UUID. Refreshing the page requires a new sign-in.

Flyway creates the schema, with optional deterministic demo fixtures selected by the `demo` profile. PostgreSQL stores the authoritative balances. The transfer preview has no write endpoint.

Java 21 and Maven 3.9 meet the [Spring Boot 3.5 system requirements](https://docs.spring.io/spring-boot/3.5/system-requirements.html). Springdoc 2.8 is listed for Boot 3.5 in the [springdoc compatibility matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot). Node 24 meets the [Vite 7 runtime requirements](https://vite.dev/blog/announcing-vite7).
