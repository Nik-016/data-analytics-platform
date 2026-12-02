# Architecture

Data Automation and Integrated Analytics Tool (DAIA) — a Dockerized,
JWT-secured microservices system that ingests CSV data, stores it in PostgreSQL,
generates Apache POI Excel reports, and pushes datasets into KNIME / Power BI /
Tableau / ACE integration platforms. A single-page dashboard talks to an API
Gateway over REST.

---

## 1. Component view

```
                      ┌──────────────────────┐
                      │  frontend/index.html  │  (static, single-file dashboard)
                      │  login · upload ·     │
                      │  jobs · integrations   │
                      └──────────┬───────────┘
                                 │ HTTPS / REST  (CORS-enabled)
                                 ▼
                      ┌──────────────────────┐
                      │     api-gateway       │  Spring Cloud Gateway (WebFlux)
                      │  routes /api/** → lb  │  JWT GlobalFilter + global CORS
                      └──────────┬───────────┘
                                 │  (Eureka service discovery)
   ┌──────────────┬──────────────┼──────────────┬──────────────┬─────────────┐
   ▼              ▼              ▼              ▼              ▼             ▼
┌────────┐  ┌──────────┐  ┌────────────┐  ┌──────────┐  ┌──────────┐  ┌──────────┐
│ auth-  │  │ data-    │  │ analytics- │  │ knime-   │  │ powerbi- │  │ tableau- │
service │  │ service  │  │ consumer   │  │ service  │  │ service  │  │ service  │
│ JWT    │  │ CSV+POI  │  │ orchestr.  │  │ adapter  │  │ adapter  │  │ adapter  │
│ users  │  │ +SFTP    │  │ routes jobs│  │ (mock/   │  │ (mock/   │  │ (mock/   │
└───┬────┘  └────┬─────┘  └─────┬──────┘  └──────────┘  └──────────┘  └──────────┘
    │            │              │                                             ▲
    │            │              │ dispatches PUSH_TO_* ──────────────────────►│ (4 adapters)
    │            │              │ dispatches GENERATE_REPORT ─► data-service  │
    │            │              ▼
    │            │       ┌──────────────┐
    │            └──────►│  PostgreSQL  │◄── auth_db · data_db · analytics_db
    │                    └──────────────┘
    ▼
┌──────────────┐        ┌──────────────┐
│ eureka-server│        │  ace-service │  (4th integration adapter)
│  discovery   │        │  adapter     │
└──────────────┘        └──────────────┘
```

All inter-service calls go through Eureka (`lb://{service-name}`); the JWT is
forwarded so each downstream service re-validates the caller.

---

## 2. Modules

| Module | Port | Role | DB |
|--------|-----:|------|----|
| `eureka-server` | 8761 | Service discovery | — |
| `api-gateway` | 8080 | Single REST entry point; JWT filter + CORS; routes `/api/**` | — |
| `auth-service` | 9001 | Register/login, JWT issue, user management | `auth_db` |
| `data-service` | 9002 | CSV upload + processing, JSON config, POI Excel report, SFTP upload | `data_db` |
| `analytics-consumer` | 9003 | Creates/tracks analytics jobs; routes `GENERATE_REPORT` → data-service, `PUSH_TO_*` → integration services | `analytics_db` |
| `knime-service` | 9004 | KNIME workflow execution adapter (mock/real) | — |
| `powerbi-service` | 9005 | Power BI dataset push adapter | — |
| `tableau-service` | 9006 | Tableau datasource publish adapter | — |
| `ace-service` | 9007 | ACE calculation-pipeline adapter | — |
| `shared-library` | — | Shared DTOs, JWT provider, security base, exception handlers | — |
| `frontend` | — | Single-file HTML dashboard (static) | — |

The four integration services are **stateless adapters** (no DB); the
analytics-consumer is the single job-tracking store for the `PUSH_TO_*` flow.

---

## 3. Request flow (analytics job)

1. Browser dashboard logs in → `POST /api/auth/login` → gateway → auth-service
   → **JWT** returned to the browser (kept in memory).
2. User uploads a CSV → `POST /api/data/uploads` (multipart) → gateway →
   data-service → parse/validate → store rows in `data_db` → returns `jobId`.
3. User creates an analytics job → `POST /api/analytics/jobs`
   `{targetDataJobId, type}` → gateway → analytics-consumer → persists job
   (`QUEUED`) → returns **202** immediately; the async dispatcher then:
   - `GENERATE_REPORT` → calls data-service `POST /api/data/jobs/{id}/reports`
     (POI XLSX, optional SFTP upload) → stores `ReportResponse` as JSON.
   - `PUSH_TO_{KNIME|POWERBI|TABLEAU|ACE}` → calls the matching integration
     service `POST /api/{platform}/jobs` → stores `IntegrationResult` as JSON.
4. The dashboard polls `GET /api/analytics/jobs/{id}` (auto-poll while
   QUEUED/PROCESSING) → renders the typed result.

JWT is relayed on every hop (gateway → service → downstream service), and each
service re-validates it independently (`@PreAuthorize`-style owner isolation).

---

## 4. Data flow

```
CSV file ─► data-service ─► data_db (rows) ─► POI Excel ─► (SFTP or local fallback)
                                       │
                                       └─ targetDataJobId ─► analytics-consumer
                                             │
                                             ├─ GENERATE_REPORT ─► ReportResponse (JSONB on analytics_job)
                                             └─ PUSH_TO_* ─► IntegrationResult (JSONB on analytics_job)
                                                              │
                                                              └─ platform resource (mock/real)
```

`analytics_jobs.result` is a `JSONB` column typed as `JsonNode`, so it holds
either a `ReportResponse` or an `IntegrationResult` depending on the job type.

---

## 5. Security model

- **JWT (RS256)** issued by auth-service; verified by every service from the same
  public key (`shared-library` `JwtTokenProvider`).
- The gateway enforces JWT first (`GatewayJwtFilter`, a `GlobalFilter`); public
  paths are `/api/auth/login`, `/api/auth/register`, actuator health/info.
- Each service also verifies the JWT and applies owner isolation (a user sees
  only their own data/analytics jobs; admin sees all).
- **CORS** is permissive on the gateway for the standalone frontend; no
  `allowCredentials` (Bearer-header auth, no cookies).

---

## 6. Tech stack

- **Java 17**, **Spring Boot 3**, **Spring Cloud** (Gateway, Eureka, LoadBalancer).
- **Spring Security** + **jjwt** (RS256), **Flyway** migrations, **Hibernate 6**.
- **PostgreSQL 16** (one DB per stateful service), **Apache POI** (XLSX),
  **JSch** (SFTP, optional).
- **H2 + Testcontainers-style MockMvc/WebTestClient** for tests.
- **Docker / docker-compose** for the runtime stack.
- **Frontend**: vanilla HTML/CSS/JS single file (no build step).

---

## 7. Build / test

```bash
mvn -B test                 # all 10 modules, ~88 tests
mvn -DskipTests package     # build jars
docker compose up --build   # run the stack
./scripts/e2e-test.sh       # end-to-end (curl + jq) against the running stack
```

See `README.md` for full setup and `PHASE1`–`PHASE5_REPORT.md` for per-phase
detail.
