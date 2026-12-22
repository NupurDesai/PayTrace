PayTrace
A simulated payment operations and reconciliation platform built
with Java 21, Spring Boot, PostgreSQL, Kafka, and React.
PayTrace models a common payment-operations problem: a payment can be
reported differently by the bank, payment gateway, and merchant. The
system records those source reports, reconciles them, creates actionable
exceptions, and keeps an operational audit trail.
> **Scope:** This is an educational portfolio project. All payment,
> bank, gateway, merchant, and settlement data is simulated. It does not
> move money, connect to real financial institutions, or process real
> customer data.
What it does
Records payments with an `Idempotency-Key` to make safe retries
possible.
Stores independent bank, gateway, and merchant source records for
each transaction.
Searches, filters, views, and exports transaction data.
Runs reconciliation rules to identify matched, awaiting,
auto-resolved, and manual-review outcomes.
Detects possible duplicate successful bank charges within a
five-minute window.
Processes confirmation events through Kafka and ignores previously
processed event IDs.
Creates operational exceptions with assignment, comments, controlled
status transitions, and manager approval for resolution/closure.
Displays settlement status, operational reports, and audit history.
Processes reconciliation in configurable batches using keyset
pagination and a repeatable-read transaction.
Technology
Area          Technology
---
Backend       Java 21, Spring Boot 3.5
API           Spring MVC, Bean Validation, Springdoc OpenAPI
Persistence   Spring Data JPA, Hibernate, Spring JDBC
Database      PostgreSQL 17, Flyway
Messaging     Apache Kafka, Spring Kafka
Security      Spring Security, JWT, BCrypt
Frontend      React 18, TypeScript, Vite, Recharts
Runtime       Docker, Docker Compose, Nginx
Tests         JUnit 5, Spring Boot Test, PostgreSQL integration tests
Architecture
``` mermaid
flowchart LR
    U[Operations user] --> FE[React + TypeScript UI]
    FE --> NG[Nginx]
    NG --> API[Spring Boot modular monolith]
    API --> DB[(PostgreSQL)]
    API --> K[(Kafka)]
    K --> API
    API --> SW[Springdoc / OpenAPI]
```
The backend is a modular monolith: transaction, reconciliation,
exception, authentication, event, and audit/reporting responsibilities
are separated into packages but run in one Spring Boot application.
Main workflows
1. Record a payment
The client sends a payment request with an `Idempotency-Key`. Repeating
the same key and same request returns the existing transaction. Reusing
the key with different request data returns `409 Conflict`.
Each transaction can contain a source record from: - `BANK` -
`GATEWAY` - `MERCHANT`
A missing source status represents a source record that has not been
received.
2. Reconcile transactions
The reconciliation engine compares source-record presence, amount,
currency, and status. It uses a configurable delay (default: 30 minutes)
before deciding whether a pending confirmation should remain awaiting or
require intervention.
---
Outcome                             Meaning
---
`MATCHED`                           All three sources agree on amount,
currency, and a final status.
`AWAITING`                          At least one source is pending and
the configured waiting period has
not elapsed.
`AUTO_RESOLVED`                     Bank and gateway agree on a final
status while merchant confirmation
remains pending beyond the waiting
period. This is a reconciliation
decision; it does not rewrite the
merchant's source evidence.
`MANUAL_REVIEW`                     A source is missing, values differ,
a duplicate is detected, or
statuses remain inconsistent.
Reconciliation runs are persisted with summary counters and
transaction-level results. Processing uses ordered keyset batches; a
single duplicate detector is retained across batches so a duplicate pair
is still detected when it crosses a batch boundary.
3. Handle exceptions
Exceptions are created for reconciliation issues. Operators can assign a
case, add comments, and move it through the following lifecycle:
``` text
OPEN -> INVESTIGATING -> PENDING_APPROVAL -> RESOLVED -> CLOSED
                         ^                 |
                         +-----------------+
```
The application enforces allowed transitions. `RESOLVED` and `CLOSED`
require an administrator or operations-manager role. State changes use a
conditional database update to detect concurrent changes.
4. Process asynchronous confirmations
`POST /api/events/confirmations` publishes a confirmation to Kafka. The
consumer updates a missing or pending source record, records a
transaction event, and writes an audit entry. Processed event IDs are
stored so repeated deliveries are ignored. The listener retries failures
and routes exhausted messages to a dead-letter topic.
Run locally
Prerequisites
Docker Desktop with the Docker Engine running
Docker Compose v2
Ports `3000`, `8080`, and the test database port `5433` available
Java and Maven do not need to be installed on the host for the
Docker-based workflow.
1. Start the PostgreSQL test database
The current automated-test configuration expects PostgreSQL at
`host.docker.internal:5433`.
``` powershell
docker run -d --name paytrace-test-db `
  -e POSTGRES_DB=paytrace_test `
  -e POSTGRES_USER=paytrace `
  -e POSTGRES_PASSWORD=test-only-password `
  -p 5433:5432 postgres:17
```
If the container already exists, start it instead:
``` powershell
docker start paytrace-test-db
```
2. Start PayTrace
From the repository root (the directory containing
`docker-compose.yml`):
``` powershell
docker compose up --build
```
Open: - Frontend: http://localhost:3000 - Backend:
http://localhost:8080 - Swagger UI:
http://localhost:8080/swagger-ui/index.html
The app seeds simulated demo transactions when the database is empty. It
also adds examples for duplicate-charge and amount-mismatch scenarios.
3. Demo login
The Compose configuration uses `paytrace-demo` as the default demo
password unless `DEMO_PASSWORD` is set. Demo users:
Username    Role
---
`admin`     `ADMIN`
`manager`   `OPERATIONS_MANAGER`
`analyst`   `ANALYST`
`viewer`    `VIEWER`
Set a different password before sharing a demo:
``` powershell
$env:DEMO_PASSWORD = "use-a-strong-local-demo-password"
docker compose up --build
```
For a separate viewer password, set `VIEWER_PASSWORD`.
Security note: This is demo authentication, not a production
identity system. The JWT signing key is generated at application
startup, so users must sign in again after a restart. Do not reuse demo
credentials or expose a public instance with default passwords.
Stop the application
``` powershell
docker compose down
```
This stops and removes the Compose containers but preserves the named
PostgreSQL data volume. Do not add `-v` unless you intentionally want to
delete the application database.
Run the tests
The test configuration points to the PostgreSQL test database on port
`5433`. With that container running, execute:
``` powershell
docker run --rm --add-host=host.docker.internal:host-gateway `
  -v "${PWD}:/app" -w /app `
  maven:3.9-eclipse-temurin-21 mvn test
```
For the full Maven verification lifecycle, including
integration-test/verify phases:
``` powershell
docker run --rm --add-host=host.docker.internal:host-gateway `
  -v "${PWD}:/app" -w /app `
  maven:3.9-eclipse-temurin-21 mvn verify
```
The tests cover reconciliation rules, duplicate detection, transaction
idempotency, exception lifecycle/concurrency, security behavior, and
PostgreSQL integration. Run the commands on the current repository state
to confirm the exact test count and result.
API overview
The interactive API contract is available in Swagger UI after the
backend starts.
---
Method                  Endpoint                            Purpose
---
`POST`                  `/api/auth/login`                   Authenticate and
receive a JWT
`POST`                  `/api/transactions`                 Create an idempotent
payment
`GET`                   `/api/transactions`                 Search/filter/page
transactions
`GET`                   `/api/transactions/{id}`            Get transaction details
`GET`                   `/api/transactions/{id}/timeline`   Get transaction event
timeline
`GET`                   `/api/transactions/export`          Export matching
transactions as CSV
`GET`                   `/api/dashboard/summary`            Dashboard summary
`GET`                   `/api/dashboard/trends`             Dashboard trends
`POST`                  `/api/reconciliation/run`           Start a reconciliation
run
`GET`                   `/api/reconciliation/runs`          List recent runs
`GET`                   `/api/reconciliation/runs/{id}`     Get run and transaction
results
`GET/POST`              `/api/exceptions` and               Work exception cases
`/api/exceptions/{id}/...`
`GET`                   `/api/settlements`                  View settlement status
`GET`                   `/api/reports`                      Operational reports
`GET`                   `/api/audit-logs`                   View audit records
`POST`                  `/api/events/confirmations`         Publish a source
confirmation event
Example: create a payment
``` http
POST /api/transactions
Idempotency-Key: payment-demo-001
Content-Type: application/json
Authorization: Bearer <JWT>
```
``` json
{
  "externalRef": "PAY-10001",
  "merchantRef": "MERCHANT-01",
  "customerRef": "CUSTOMER-42",
  "amount": 499.00,
  "currency": "INR",
  "method": "UPI",
  "bankStatus": "SUCCESS",
  "gatewayStatus": "SUCCESS",
  "merchantStatus": "PENDING"
}
```
The exact request/response schema and validation behavior are documented
by the running OpenAPI specification.
Repository structure
``` text
paytrace/
├── frontend/                 # React + TypeScript application
├── src/
│   ├── main/java/com/paytrace/
│   │   ├── auth/              # Login, JWT, roles, user administration
│   │   ├── tx/                # Transactions, source records, search, dashboard
│   │   ├── recon/             # Reconciliation rules, runs, results, batching
│   │   ├── ops/               # Exceptions and settlement operations
│   │   ├── events/             # Kafka confirmation publishing/consuming
│   │   └── audit/              # Audit trail and reports
│   ├── main/resources/
│   │   └── db/migration/       # Flyway SQL migrations
│   └── test/                  # Unit, service, security, and DB tests
├── docker-compose.yml
├── Dockerfile
├── pom.xml
└── README.md
```
Important design decisions
Idempotency: A unique idempotency key protects payment creation
from duplicate client retries.
Independent source evidence: Bank, gateway, and merchant
statuses are retained separately; reconciliation does not silently
overwrite external evidence.
Pure reconciliation rules: The rule evaluator is separated from
persistence and returns a verdict.
Keyset pagination: Reconciliation traverses transactions in
deterministic `(createdAt, id)` order rather than loading the
complete transaction table.
Bounded persistence context: Each batch is flushed and the JPA
persistence context is cleared to avoid retaining every processed
entity.
Consistent run reads: Reconciliation uses a PostgreSQL
repeatable-read transaction.
Duplicate detection across batches: A stateful five-minute
detector is retained for the full run.
Exception concurrency control: A conditional status update
detects stale concurrent changes; database uniqueness protects
against duplicate active exceptions.
Event deduplication: Processed event IDs prevent repeated
confirmation events from being applied twice.
Current limitations
PayTrace is a simulation, not a production payment processor. In
particular:
No real bank, card-network, UPI, or merchant-provider integrations.
No real payment capture, refund, or money movement.
No transactional outbox between PostgreSQL and Kafka.
No distributed lock for coordinating reconciliation across multiple
application instances; the run endpoint is synchronized only within
one JVM.
Demo JWT signing key is ephemeral and demo login throttling is
in-memory.
Kafka is configured as a single-broker local development setup; it
is not a highly available cluster.
Settlement records and source data are simulated.
No production deployment, secrets manager, observability stack, or
load-test benchmark is claimed.
Further reading
Project blueprint --- domain model,
workflows, reconciliation rules, API map, architecture decisions,
testing guide, and interview notes.
Spring Boot
PostgreSQL
Apache Kafka