# PayTrace

Payment reconciliation and operations demo. All bank, gateway and merchant data is simulated.

Run: `docker compose up --build`, open http://localhost:3000. See [SETUP.md](SETUP.md).
API docs: http://localhost:8080/swagger-ui.html

## Architecture
```mermaid
flowchart LR
  U[Browser] --> W[React / Nginx] --> A[Spring Boot modular monolith]
  A --> D[(PostgreSQL)]
  A <--> K[[Kafka]]
```

## Data model
```mermaid
erDiagram
  transactions ||--o{ source_records : has
  transactions ||--o{ transaction_events : has
  transactions ||--o| settlements : has
  transactions ||--o{ reconciliation_results : appears_in
  reconciliation_runs ||--o{ reconciliation_results : contains
  transactions ||--o{ exceptions : raises
  exceptions ||--o{ exception_comments : has
```
Also: app_users, processed_events, audit_logs.

## Tests
`mvn verify` runs unit tests and a PostgreSQL Testcontainers test (needs Docker). CI runs it on each push.

## Not implemented
Redis, refresh tokens and server-side logout, real bank integration, payment capture, feed-file matching,
global search, date range in the top bar, notifications, settings, demo reset, frontend tests,
and Controller, repository and Kafka consumer tests.
