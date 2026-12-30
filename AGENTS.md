# FinCore repository guidance

Read PLAN.md, README.md and the project blueprint before changing a milestone. Work in milestone order and verify each exit gate before moving on. Record the commands, results and outstanding checks. Keep milestone commits reviewable.

- Keep the Java API in `backend/` and the React client in `frontend/`. Organize Java by feature and keep controllers, DTOs and persistence responsibilities distinct.
- Use PostgreSQL and versioned Flyway migrations. Validate the schema with Hibernate. Preserve the migration history.
- Use fixed-scale BigDecimal for money. Guard money movement and idempotency in the database transaction. Preserve append-only ledger history.
- Authorize objects and roles server-side. Keep production credentials outside source control and exclude sensitive payloads from logs.
- Use fictional demo data. Obtain explicit approval before using paid providers or production systems.
- Run relevant tests and the live workflow at each milestone. Report actual results and keep unchecked gates visible.
