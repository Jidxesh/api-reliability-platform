# API Reliability Platform

Register API endpoints and continuously monitor them for availability, latency,
HTTP errors and downtime. Failing endpoints open incidents and send alerts; recovery
closes them automatically.

## Stack

Next.js 16 / React 19 / TypeScript · Java 21 / Spring Boot 3.3 / Spring Security (JWT) ·
PostgreSQL 16 / JPA / Flyway · Redis · Apache Kafka ·
JUnit 5 / Mockito / Testcontainers · Prometheus / Grafana · Docker / GitHub Actions

## Architecture

One codebase, three runtime roles selected by `ARP_ROLE` (comma-separated, or `all`):

- `api`: REST endpoints, authentication, CRUD, dashboard reads
- `worker`: claims due endpoints (`FOR UPDATE SKIP LOCKED`), runs HTTP checks on virtual
  threads with a concurrency cap, writes the latest status to Redis, publishes to Kafka
- `processor`: Kafka consumers that persist results idempotently, detect incidents, and send alerts

```
worker ──check──▶ target API
   │ Redis (latest status)
   └─▶ arp.check-results ──▶ processor: monitoring_results, incident open/resolve
                                   └─▶ arp.incident-events ──▶ processor: alerts (log, email)
```

PostgreSQL is the source of truth. Redis holds only reconstructible cache data.
Kafka decouples check execution from everything downstream.

### Reliability and safety rules

- **Health rule**: UP only when the response arrives within the timeout with a status matching
  the endpoint's spec: an exact code (`200`), a class (`2xx`), a range (`200-299`) or a list
  (`200,204,3xx`). Anything else, timeouts, TLS and connection errors are DOWN.
- **Redirects**: not followed unless the endpoint opts in. When it does, each hop (max 5) is
  resolved by the worker and re-checked by the SSRF guard, and the timeout covers the whole chain.
- **Incidents**: open after `arp.incidents.failure-threshold` consecutive DOWN results (default 2),
  auto-resolve on the next UP, or resolve manually via the API. A partial unique index guarantees
  at most one open incident per endpoint.
- **Alerts**: log, email (when SMTP is configured) and an optional per-user webhook. Slack and
  Discord URLs get their native payload; other URLs receive JSON. Webhook URLs pass the SSRF guard.
- **Retention**: the processor purges raw check results older than `ARP_RETENTION_DAYS`
  (default 35) in small batches, using a BRIN index on `checked_at`.
- **Idempotency**: each check carries a worker-assigned `event_id`; redelivered results are
  dropped. Alerts are tracked per (incident, event, channel) in `alert_logs`, so retries never
  re-send a delivered notification.
- **Kafka failures**: retried with backoff, then parked on `<topic>.DLT`.
- **SSRF**: http(s) only, no credentials in URLs, and every resolved address must be public.
  Loopback, RFC 1918, link-local/cloud metadata, CGNAT, ULA, NAT64-embedded and reserved ranges
  are blocked, both at registration and before every check. Set `ARP_ALLOW_PRIVATE_TARGETS=true`
  only for local testing.
- **Tenancy**: every query is scoped to the authenticated user; other users' IDs return 404.

## API

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/auth/register` | Create account (returns JWT) |
| POST | `/api/auth/login` | Log in (returns JWT) |
| GET | `/api/auth/me` | Current user |
| GET / POST | `/api/endpoints` | List / register endpoints |
| GET / PUT / DELETE | `/api/endpoints/{id}` | View / update (incl. pause via `active`) / delete |
| POST | `/api/endpoints/{id}/check` | Run a check now (picked up within the worker poll interval) |
| GET | `/api/endpoints/{id}/metrics?hours=24` | Uptime, avg/p95 latency, bucketed series, recent checks |
| GET | `/api/incidents?status=OPEN&endpointId=&page=&size=` | List incidents |
| POST | `/api/incidents/{id}/resolve` | Resolve manually |
| GET | `/api/dashboard/summary` | Dashboard statistics and endpoint rows, in one response |
| GET / PUT | `/api/settings` | Read / set the incident webhook URL |
| POST | `/api/settings/webhook/test` | Send a test message to the saved webhook |

Errors use RFC 9457 problem details.

## Local development

    cp .env.example .env
    docker compose up -d                       # Postgres, Redis, Kafka, Mailpit, Prometheus, Grafana
    cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # all roles in one process
    cd frontend && npm install && npm run dev

Frontend :3000 · Backend :8080 · Mailpit (alert emails) :8025 · Prometheus :9090 · Grafana :3001 (admin/admin)

The `local` profile supplies a development JWT secret and enables email via Mailpit. Any other
environment must set `ARP_JWT_SECRET` (32+ characters); the app refuses to start without it.

To run everything in containers, with separately scalable roles:

    echo "ARP_JWT_SECRET=$(openssl rand -base64 48)" >> .env
    docker compose --profile app up -d --build --scale worker=2

Custom Prometheus metrics: `arp_checks_total{status}`, `arp_check_latency_seconds`,
`arp_checks_in_flight`, `arp_kafka_publish_failures_total`.

## Tests

    cd backend && ./mvnw test      # unit tests, no Docker needed
    cd backend && ./mvnw verify    # + integration tests (*IT) against real Postgres/Redis and embedded Kafka

Integration tests start Postgres and Redis with Testcontainers, so Docker must be running. On
Docker Desktop, if Testcontainers fails to start its Ryuk container with a `docker.raw.sock`
mount error, run with:

    TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw verify

Frontend checks: `cd frontend && npm run lint && npx tsc --noEmit && npm run build`.
