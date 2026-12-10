# Data Automation and Integrated Analytics Tool

A Spring Cloud microservices platform that automates CSV data processing,
generates Excel reports (Apache POI), and dispatches the results to external
analytics platforms — **KNIME, Power BI, Tableau, and a verified ACE
(Analytics Calculation Engine) integration** — with JWT-based security,
per-user ownership isolation, and a React frontend.

The platform was built across twelve phases and is feature-complete:
**142 backend tests green** across nine services + a shared library, and a
production-built React/Vite dashboard.

---

## 1. Project overview

The Data Automation and Integrated Analytics Tool lets a business user upload
a CSV file, have it validated and transformed against a configurable rule set,
produce an Excel workbook of the valid and invalid rows, and then push the
result to one of four analytics platforms (or simply generate the report).
Every step is tracked as a job with an owner, so a user can only see and
download their own work; an administrator can see everything.

The system is decomposed into nine Spring Boot microservices plus a shared
library JAR, coordinated by Netflix Eureka and fronted by a Spring Cloud
Gateway that validates every JWT. There is no Kafka, RabbitMQ, Redis, or
Kubernetes — a single PostgreSQL instance hosts one logical database per
DB-owning service, which keeps the footprint small enough for a laptop.

---

## 2. Problem statement

A data analyst's daily work is repetitive: receive a CSV, clean it, produce a
report, and feed the report into whichever BI or workflow tool the team uses.
Doing this by hand is slow, error-prone, and leaves no audit trail. The
stakeholder wanted one tool that:

- Accepts a CSV and a validation/transform configuration.
- Produces a structured Excel report of valid and invalid rows.
- Stores the report safely (SFTP when configured, local fallback otherwise).
- Dispatches the result to KNIME, Power BI, Tableau, or an internal ACE
  engine, on demand and asynchronously.
- Tracks every job with its owner and status, so results are auditable and
  isolated per user.
- Exposes a single secure entry point (Gateway + JWT) and a dashboard a
  non-technical user can drive.

Each external platform is optional and mock-by-default, so the pipeline runs
end-to-end without any real platform account; real accounts are configured per
adapter when available.

---

## 3. Technology stack

| Layer | Technology |
|-------|-----------|
| Language / build | Java 17 (source), built on JDK 21, Maven 3.9+ multi-module |
| Framework | Spring Boot 3.3.x, Spring Cloud 2023.0.3, Spring Security, Spring Data JPA, Hibernate |
| Gateway | Spring Cloud Gateway (reactive / WebFlux) |
| Discovery | Netflix Eureka |
| Security | RS256 asymmetric JWT (jjwt), BCrypt password hashing |
| CSV / Excel | Apache Commons CSV (RFC 4180), Apache POI (XLSX) |
| Storage | JSch (SFTP) with host-key verification + local fallback |
| Database | PostgreSQL 16, Flyway migrations, HikariCP |
| Frontend | React 18 + TypeScript + Vite 5 + Bootstrap 5 |
| Testing | JUnit 5, Mockito, Spring Boot Test, H2 (PostgreSQL mode) |
| Packaging | Docker + Docker Compose |

No Kafka / RabbitMQ / Redis / Kubernetes. One PostgreSQL instance, one logical
database per DB-owning service.

---

## 4. Architecture

![Microservices architecture](docs/diagrams/architecture.png)

<details><summary>Mermaid source (renders natively on GitHub)</summary>

```mermaid
flowchart TD
    FE["React Frontend<br/>Vite SPA :5173"] --> GW["API Gateway :8080<br/>JWT filter + CORS"]
    GW -. discovery .-> EUR[("Eureka :8761")]
    GW -->|lb://| AUTH["Auth Service :9001<br/>BCrypt + RSA sign"]
    GW -->|lb://| DATA["Data Service :9002<br/>CSV + Excel"]
    GW -->|lb://| AC["Analytics Consumer :9003<br/>orchestration"]
    GW -->|lb://| INT["Integration Services<br/>KNIME :9004 / PowerBI :9005<br/>Tableau :9006 / ACE :9007"]
    AUTH --> PG[("PostgreSQL<br/>auth_db / data_db / analytics_db")]
    DATA --> PG
    AC --> PG
    AUTH -. signs .- KEY[("RSA private key")]
    SL["shared-library (JAR)<br/>public key + JWT verify + DTOs"] -. bundled .-> GW & AUTH & DATA & AC & INT
    AC -. JWT forwarded .-> DATA
    AC -. JWT forwarded .-> INT
```
</details>

The frontend calls the Gateway only. The Gateway validates the JWT, resolves
the target service through Eureka (`lb://`), and forwards the request with an
informational `X-User-Name` header. **Every downstream service re-validates
the JWT itself** with the shared public key — it never trusts the Gateway
header for authorization. The Auth Service alone holds the RSA private key and
signs tokens; all other services and the Gateway only verify. The four
integration services are stateless (no database); the Analytics Consumer is the
single job-tracking store for analytics work.

---

## 5. Microservice responsibility table

| Service | Responsibility |
|---------|----------------|
| **shared-library** (JAR, not a service) | RSA public key, JWT verifier + servlet filter, common DTOs, enums, exceptions, storage abstraction |
| **eureka-server** | Service registry and discovery |
| **api-gateway** | Reactive routing, JWT validation, CORS, single public entry point |
| **auth-service** | Users, BCrypt hashing, RS256 JWT signing, login/register/me/validate, admin-only user list, bootstrap admin |
| **data-service** | CSV upload + parsing, JSON processing configs, row validation/transform, PostgreSQL persistence, Apache POI Excel generation, report storage |
| **analytics-consumer** | Async analytics job orchestration: routes `GENERATE_REPORT` to data-service and `PUSH_TO_*` to the integration services; job lifecycle + output storage |
| **knime-service** | KNIME workflow execution adapter (mock/real) |
| **powerbi-service** | Power BI dataset push + report URL retrieval adapter (mock/real) |
| **tableau-service** | Tableau datasource publish adapter (mock/real) |
| **ace-service** | Verified ACE calculation-engine adapter (mock/real) |
| **frontend** | React/Vite dashboard: auth, upload, jobs, analytics, reports, admin |

---

## 6. Service port table

| Service | Default port | Configurable env var |
|---------|--------------|----------------------|
| api-gateway | 8080 | `API_GATEWAY_PORT` |
| eureka-server | 8761 | `EUREKA_SERVER_PORT` |
| auth-service | 9001 | `AUTH_SERVICE_PORT` |
| data-service | 9002 | `DATA_SERVICE_PORT` |
| analytics-consumer | 9003 | `ANALYTICS_CONSUMER_PORT` |
| knime-service | 9004 | `KNIME_SERVICE_PORT` |
| powerbi-service | 9005 | `POWERBI_SERVICE_PORT` |
| tableau-service | 9006 | `TABLEAU_SERVICE_PORT` |
| ace-service | 9007 | `ACE_SERVICE_PORT` |
| frontend (Vite dev) | 5173 | — (vite default) |
| PostgreSQL | 5432 | `POSTGRES_PORT` |

---

## 7. Database architecture

One PostgreSQL 16 instance, three logical databases (created by
`docker/init-db.sh`), each owned exclusively by one service:

| Service | Database | Tables (Flyway) |
|---------|----------|------------------|
| auth-service | `auth_db` | `users`, `user_roles` (V1) |
| data-service | `data_db` | `data_processing_jobs`, `processed_records`, `invalid_records`, `processing_configurations`, `generated_reports` (V1–V3) |
| analytics-consumer | `analytics_db` | `analytics_jobs` + lifecycle columns (V1–V3) |
| knime / powerbi / tableau / ace | — | Stateless, no database |

Each service uses its own HikariCP pool and Flyway migration location, so data
ownership stays clean without running multiple database servers. In tests every
service uses an isolated in-memory H2 (PostgreSQL mode) with `create-drop`, so
`mvn test` needs no Docker.

---

## 8. JWT authentication flow

1. The user posts credentials to `POST /api/auth/login` (public).
2. The Auth Service verifies the password against the BCrypt hash, signs an
   RS256 JWT with its **private** key (`claims`: subject = username, `roles`,
   issuer = `data-analytics-tool`, 1 h expiry), and returns the token.
3. The client sends `Authorization: Bearer <jwt>` on every subsequent call.
4. The Gateway's `GatewayJwtFilter` (order -100) checks the path against the
   public allow-list; for protected routes it verifies the signature and
   expiry with the shared public key, attaches an informational `X-User-Name`
   header, and forwards — or short-circuits with a JSON `401`.
5. Each downstream service validates the JWT **again** with the same public
   key via the shared `JwtAuthFilter` + `anyRequest().authenticated()`. It
   extracts the username/roles from the token itself, never from the Gateway
   header.
6. Authorization is owner-scoped: a service loads the resource by id, then
   rejects with `404` if `!isAdmin && !owner.equals(username)` — returning
   "not found" rather than "forbidden" to avoid leaking existence.

The public key lives in `shared-library/src/main/resources/keys/public-key.pem`
and is bundled into every service; the private key lives only in the Auth
Service. Dev keys are committed for convenience — rotate and externalize for
any non-local deployment.

---

## 9. CSV upload and processing flow

![End-to-end data flow](docs/diagrams/data-flow.png)

<details><summary>Mermaid source</summary>

```mermaid
flowchart LR
    U["User"] -->|1 login| AUTH["Auth Service"]
    AUTH -->|2 JWT| U
    U -->|3 upload CSV| DATA["Data Service"]
    DATA -->|4 process + validate| DB[("data_db")]
    DATA -->|5 generate XLSX| POI["Apache POI"]
    POI -->|6 report bytes| ST["Storage<br/>SFTP / local fallback"]
    U -->|7 create analytics job| AC["Analytics Consumer"]
    AC -->|8 generateReport + download| DATA
    AC -->|9 push dataset| PLAT["KNIME / PowerBI<br/>Tableau / ACE"]
    AC -->|10 store output| ST
    U -->|11 poll status + download| FE["React Reports page"]
    FE -->|12 render report| U
```
</details>

`POST /api/data/uploads` accepts a multipart `file` plus either a saved
`configId` or an inline `config` JSON. The flow:

1. **Validate** the file: extension allow-list (`.csv` by default) and a
   Spring multipart size backstop (`DATA_UPLOAD_MAX_FILE_SIZE`, 10 MB).
2. **Parse** with Apache Commons CSV (RFC 4180); the first record is the
   header. Missing required columns or a malformed CSV returns `400` with no
   job row created.
3. **Transform** via `columnMappings` (csvColumn → outputColumn) and validate
   each row against the rules (`NOT_BLANK`, `DECIMAL`, `INTEGER`, `MIN`, `MAX`,
   `LENGTH`, `REGEX`).
4. **Persist** valid and invalid rows atomically in a dedicated
   `@Transactional` bean (`processed_records`, `invalid_records`); the job row
   always survives a processing failure. Invalid rows carry row number, raw
   values, and an error message — they are not a job failure.
5. **Complete** the job (`QUEUED → PROCESSING → COMPLETED/FAILED`) with
   `totalRecords` / `validRecords` / `invalidRecords` and an immutable config
   snapshot.

`GET /api/data/jobs` and `GET /api/data/jobs/{jobId}` return the caller's jobs
(admin sees any); the detail view includes the invalid rows and a sample of
valid records.

---

## 10. Apache POI Excel generation

`ExcelReportService.generate(job, validRecords, invalidRecords)` builds an XLSX
workbook with three sheets:

- **Summary** — job id, status, totals, valid/invalid counts, timestamps.
- **Valid Records** — the successfully transformed rows, using the
  `outputColumns` from the config.
- **Invalid Records** — the failing rows with row number, raw values, and the
  validation error message.

The report is generated only for a `COMPLETED` job (`POST /api/data/jobs/{jobId}/reports`).
The resulting bytes are uploaded to storage and a `generated_reports` row
records the filename, location, path, counts, size, and owner. The endpoint
returns the report metadata; `GET /api/data/jobs/{jobId}/reports` lists a job's
reports and `GET /api/data/jobs/{jobId}/reports/{reportId}/download` returns
the bytes (owner-scoped). Generation is unit-tested (`ExcelReportServiceTest`)
and the full generate→list→download→cross-user-rejected path is covered by
`ReportGenerationIntegrationTest`.

---

## 11. SFTP storage architecture

`SftpService` (JSch) is the production storage backend; when SFTP is disabled
(`SFTP_ENABLED=false`, the default) reports are written to a local fallback
directory so the pipeline runs with no SFTP server. Configuration:

| Property | Default | Notes |
|----------|---------|-------|
| `SFTP_ENABLED` | false | Enable to upload to a real SFTP server |
| `SFTP_HOST` / `SFTP_PORT` | localhost / 22 | |
| `SFTP_USER` / `SFTP_PASSWORD` | empty | Password auth |
| `SFTP_PRIVATE_KEY_PATH` | empty | Key auth (mutually exclusive with password) |
| `SFTP_BASE_DIR` | /data-analytics/reports | Remote base directory |
| `SFTP_HOST_KEY_VERIFICATION` | no | `no` (dev) / `strict` (prod, needs `SFTP_KNOWN_HOSTS_PATH`) / `accept-new` |
| `SFTP_MAX_ATTEMPTS` / `SFTP_BACKOFF_MS` | 3 / 500 | Retries on transient failures (auth/config errors are not retried) |
| `SFTP_CONNECT_TIMEOUT` / `SFTP_SESSION_TIMEOUT` | 10000 / 10000 ms | |

Security: host-key verification is enforced in code (`strict` and `accept-new`
require a `known_hosts` file and throw if missing). Storage paths are
**server-controlled** (derived from the owner + job id, never user-supplied),
and `sanitizeSegment` rejects path separators and null bytes, so traversal is
impossible. `LocalStorageTest` and `SftpServiceTest` cover upload/download,
missing file, connection failure, strict-host-key rejection, and path
traversal.

---

## 12. Analytics Consumer workflow

![Analytics execution sequence](docs/diagrams/analytics-sequence.png)

<details><summary>Mermaid source</summary>

```mermaid
sequenceDiagram
    actor U as User
    participant FE as Frontend
    participant GW as Gateway
    participant AC as AnalyticsConsumer
    participant DS as DataService
    participant PA as PlatformAdapter
    participant ST as Storage
    U->>FE: Create analytics job
    FE->>GW: POST /api/analytics/jobs (JWT)
    GW->>GW: validate JWT
    GW->>AC: forward
    AC-->>FE: 202 QUEUED (jobId)
    FE-->>U: show jobId
    AC->>DS: generateReport + downloadReport (JWT forwarded)
    DS-->>AC: report bytes
    AC->>PA: push dataset (mock or real)
    PA-->>AC: IntegrationResult
    AC->>ST: store output file
    AC->>AC: mark job COMPLETED
    U->>FE: poll status
    FE->>GW: GET /api/analytics/jobs/{id}
    GW->>AC: forward
    AC-->>FE: COMPLETED + result
    U->>FE: download output
    FE->>GW: GET .../output/download
    GW->>AC: forward
    AC->>ST: read output
    AC-->>U: report bytes (owner-scoped)
```
</details>

`POST /api/analytics/jobs` accepts `{targetDataJobId, type?}` and returns
`202 QUEUED` immediately. The `AnalyticsJob.type` routes the async orchestrator:

- `GENERATE_REPORT` (default) → calls data-service `generateReport` + `downloadReport`.
- `PUSH_TO_KNIME` / `PUSH_TO_POWERBI` / `PUSH_TO_TABLEAU` / `PUSH_TO_ACE` →
  calls the matching integration service via a `@LoadBalanced` RestTemplate,
  forwarding the caller's JWT so owner isolation holds end-to-end.

The orchestrator runs on a dedicated `@Async` bean, progresses the job through
`QUEUED → VALIDATING → UPLOADING → SUBMITTED → RUNNING → RETRIEVING_OUTPUT →
COMPLETED` (or `FAILED`/`TIMED_OUT`), stores the output file, and writes the
result JSON on the job. Duplicate prevention: a new job for the same
owner/data-job/type is rejected with `409` while a non-terminal one is running.
`GET /api/analytics/jobs/{id}` returns status + result; `GET /api/analytics/jobs`
lists the caller's jobs; `GET /api/analytics/jobs/{id}/output/download` returns
the stored output bytes (owner-scoped).

---

## 13. KNIME responsibility and setup

The KNIME service executes a KNIME workflow against the uploaded dataset and
returns an `IntegrationResult` (execution id, resource URL, `mock` flag, raw
response). It reads input from and writes output to shared storage (SFTP or
local fallback).

**Status: IMPLEMENTED BUT NOT LIVE-VERIFIED.** Mock-by-default
(`KNIME_MOCK=true`) simulates the workflow run. Real-mode REST calls against a
KNIME Server (REST API v4) are structurally complete and unit-tested with a
mocked RestTemplate, but not runtime-tested — no KNIME Server was connected.

**Real setup** — set in `.env`:
```
KNIME_MOCK=false
KNIME_BASE_URL=http://knime-server:8080/knime
KNIME_USER=<server user>
KNIME_PASSWORD=<server password>
KNIME_WORKFLOW_PATH=/Users/daia/DataLoad
KNIME_INPUT_FILE_NAME=input.xlsx
KNIME_OUTPUT_FILE_NAME=output.xlsx
```
Connect timeouts: `KNIME_CONNECT_TIMEOUT_MS=10000`, `KNIME_READ_TIMEOUT_MS=60000`.

---

## 14. Tableau responsibility and setup

The Tableau service publishes the dataset as a Tableau datasource (and can
refresh a configured datasource / retrieve a dashboard view URL), returning an
`IntegrationResult`.

**Status: IMPLEMENTED BUT NOT LIVE-VERIFIED.** Mock-by-default
(`TABLEAU_MOCK=true`). Real-mode calls against the Tableau REST API (v3.21)
are structurally complete and unit-tested with a mocked RestTemplate, but not
runtime-tested — no Tableau site/Personal Access Token was connected.

**Real setup** — set in `.env`:
```
TABLEAU_MOCK=false
TABLEAU_BASE_URL=https://10ay.online.tableau.com
TABLEAU_CONTENT_URL=<site content url, e.g. myteam>
TABLEAU_TOKEN_NAME=<Personal Access Token name>
TABLEAU_TOKEN_SECRET=<Personal Access Token secret>
TABLEAU_PROJECT_ID=<project LUID>
TABLEAU_DATASOURCE_ID=<published datasource LUID to refresh>
TABLEAU_WORKBOOK_ID=<workbook LUID>      # optional
TABLEAU_VIEW_ID=<view LUID>              # optional
```
Connect timeouts: `TABLEAU_CONNECT_TIMEOUT_MS=10000`, `TABLEAU_READ_TIMEOUT_MS=60000`.

---

## 15. Power BI responsibility and setup

The Power BI service pushes the dataset into a Power BI semantic model, can
refresh a configured dataset, and retrieves the configured report's URL for
the dashboard.

**Status: IMPLEMENTED BUT NOT LIVE-VERIFIED.** Mock-by-default
(`POWERBI_MOCK=true`). Real-mode calls against the Power BI REST API
(authenticated via Entra ID client-credentials flow) are structurally complete
and unit-tested with a mocked RestTemplate, but not runtime-tested — no Entra
ID tenant / service principal was connected.

**Real setup** — set in `.env`:
```
POWERBI_MOCK=false
POWERBI_TENANT_ID=<Entra ID tenant id>
POWERBI_CLIENT_ID=<app registration client id>
POWERBI_CLIENT_SECRET=<client secret>
POWERBI_WORKSPACE_ID=<workspace (group) id>
POWERBI_DATASET_ID=<semantic model id to refresh>
POWERBI_REPORT_ID=<report id whose URL is retrieved>
POWERBI_EXPORT_ENABLED=false             # PDF export requires Premium/PPU
```
Timeouts: `POWERBI_CONNECT_TIMEOUT_MS=10000`, `POWERBI_READ_TIMEOUT_MS=60000`,
`POWERBI_REFRESH_TIMEOUT_MS=60000`, `POWERBI_EXPORT_TIMEOUT_MS=120000`.

---

## 16. ACE verified responsibility and setup

ACE is treated as a custom internal **Analytics Calculation Engine** — a
REST service that runs a named calculation model over the uploaded dataset
and returns a result payload. The ACE adapter submits the dataset, polls the
run to completion, retrieves the result, and stores it.

**Status: REAL AND VERIFIED (structurally).** The adapter (`AceAdapter`) makes
real REST calls (model submission + polling + result retrieval) with proper
timeout + retry handling and returns an `IntegrationResult`. It is verified by:

- `AceAdapterTest` — 7 unit tests covering happy path, polling, failure, and
  timeout, using a mocked `RestTemplate` against scripted REST responses.
- `AceIntegrationTest` — 2 MockMvc tests covering the full push endpoint.
- `SecurityIntegrationTest` — 3 tests (401 without JWT, 401 with garbage JWT,
  200 with a valid JWT).

A live ACE backend endpoint was not connected in the build sandbox, so the
real HTTP path is verified structurally (against mocked REST responses), not
against a running ACE server.

**Real setup** — set in `.env`:
```
ACE_MOCK=false
ACE_BASE_URL=https://ace.example.com
ACE_TOKEN=<bearer token>
ACE_MODEL=<calculation model name>
```
Connect timeouts: `ACE_CONNECT_TIMEOUT_MS=10000`, `ACE_READ_TIMEOUT_MS=60000`.

---

## 17. Analytics output retrieval

When an analytics job reaches `COMPLETED` with a stored output file, the
output is downloadable via `GET /api/analytics/jobs/{jobId}/output/download`
(owner-scoped — `loadOwnedJob` rejects cross-user access with `404`). The
response is the raw bytes with a `Content-Disposition` attachment header
carrying the stored filename. For `GENERATE_REPORT` jobs this is the Excel
workbook; for `PUSH_TO_*` jobs that produce a file (KNIME), it is the
platform's output file; for `PUSH_TO_*` jobs that only return a URL (Power BI,
Tableau publish), `outputFilename` is absent and the result carries the
resource URL instead. If no output file is available, the endpoint returns
`404`. The output's `location` and `path` are server-stored (never
user-supplied).

---

## 18. React Reports page

The dashboard is a real Vite SPA under `frontend/` (React 18 + TypeScript +
Vite 5 + Bootstrap 5), with `react-router` pages:

| Page | Purpose |
|------|---------|
| `Login` / `Register` | Authentication; JWT kept in memory |
| `Dashboard` | Landing: quick links + integration status cards |
| `Jobs` / `JobDetail` | List + detail of the caller's data-processing jobs |
| `Analytics` / `AnalyticsJobDetail` | Create analytics jobs (all 5 types) with auto-polling + typed result rendering |
| `Reports` | Lists analytics jobs and downloads their outputs |
| `Admin` | Admin-only user list |

The Reports page (`frontend/src/pages/Reports.jsx`) fetches the caller's
analytics jobs via `GET /api/analytics/jobs`, shows status + result, and
offers a download button that calls `GET /api/analytics/jobs/{id}/output/download`
(with the Bearer token) — the browser saves the bytes as a file. A "Open
dashboard" link renders the platform resource URL (Power BI/Tableau) in a new
tab when the result carries one. `ProtectedRoute` guards every authenticated
page; `Layout` provides the nav bar. The app is responsive and points at the
Gateway (`http://localhost:8080`).

---

## 19. API documentation

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/auth/login` | public | `{tokenType, accessToken, expiresIn, username, roles}` |
| POST | `/api/auth/register` | public* | Create a USER (ADMIN role needs an admin token) |
| GET  | `/api/auth/me` | JWT | Current authenticated user |
| GET  | `/api/auth/validate` | JWT | `{valid:true}` token liveness check |
| GET  | `/api/auth/users` | JWT + ADMIN | List users |
| GET  | `/api/data/status` | JWT | Data Service liveness + caller |
| POST | `/api/data/uploads` | JWT | Upload CSV (`file` + `config` or `configId`); returns job summary |
| GET  | `/api/data/jobs` | JWT | List the caller's data jobs |
| GET  | `/api/data/jobs/{jobId}` | JWT | Job detail: invalid rows + sample valid records |
| POST | `/api/data/jobs/{jobId}/reports` | JWT | Generate XLSX, upload to SFTP/local, return metadata |
| GET  | `/api/data/jobs/{jobId}/reports` | JWT | List a job's reports |
| GET  | `/api/data/jobs/{jobId}/reports/{reportId}/download` | JWT | Download report bytes (owner-scoped) |
| POST | `/api/data/configs` | JWT | Save a named JSON processing config |
| GET  | `/api/data/configs` | JWT | List the caller's configs |
| GET  | `/api/data/configs/{id}` | JWT | Get one config |
| DELETE | `/api/data/configs/{id}` | JWT | Delete a config (owner or admin) |
| GET  | `/api/analytics/status` | JWT | Analytics Consumer liveness |
| POST | `/api/analytics/jobs` | JWT | Create analytics job `{targetDataJobId[, type]}` → 202 QUEUED |
| GET  | `/api/analytics/jobs` | JWT | List the caller's analytics jobs |
| GET  | `/api/analytics/jobs/{jobId}` | JWT | Status + result |
| GET  | `/api/analytics/jobs/{jobId}/output/download` | JWT | Download output bytes (owner-scoped) |
| GET  | `/api/knime/status` | JWT | KNIME liveness |
| POST | `/api/knime/jobs` | JWT | Push dataset to KNIME → `IntegrationResult` |
| GET  | `/api/powerbi/status` | JWT | Power BI liveness |
| POST | `/api/powerbi/jobs` | JWT | Push dataset to Power BI → `IntegrationResult` |
| GET  | `/api/tableau/status` | JWT | Tableau liveness |
| POST | `/api/tableau/jobs` | JWT | Publish datasource to Tableau → `IntegrationResult` |
| GET  | `/api/ace/status` | JWT | ACE liveness |
| POST | `/api/ace/jobs` | JWT | Submit dataset to ACE → `IntegrationResult` |
| GET  | `/actuator/health` | public | Health (every service) |

\* `/register` is public so the first users can be created; production should
restrict it to admins or an invite flow.

---

## 20. Environment configuration

Copy `.env.example` to `.env` and adjust. Key groups:

- **PostgreSQL:** `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_HOST`,
  `POSTGRES_PORT`, `AUTH_DB`, `DATA_DB`, `ANALYTICS_DB`.
- **JWT:** `JWT_PRIVATE_KEY_PATH`, `JWT_PUBLIC_KEY_PATH`, `JWT_ISSUER`,
  `JWT_EXPIRATION_MS`, `JWT_KEY_SIZE`.
- **Bootstrap admin:** `DEFAULT_ADMIN_USERNAME`, `DEFAULT_ADMIN_PASSWORD`,
  `DEFAULT_ADMIN_EMAIL`.
- **Eureka / ports:** `EUREKA_DEFAULT_ZONE`, `EUREKA_HOST`, per-service
  `*_PORT`.
- **Data upload:** `DATA_UPLOAD_MAX_FILE_SIZE`, `DATA_UPLOAD_ALLOWED_EXTENSIONS`.
- **SFTP:** `SFTP_ENABLED`, `SFTP_HOST/PORT/USER/PASSWORD/PRIVATE_KEY_PATH`,
  `SFTP_BASE_DIR`, `SFTP_HOST_KEY_VERIFICATION`, `SFTP_KNOWN_HOSTS_PATH`.
- **Platforms (each adapter reads only its own):** `KNIME_*`, `POWERBI_*`,
  `TABLEAU_*`, `ACE_*`.

`.env` is git-ignored; `.env.example` contains placeholders only (`CHANGE_ME`,
`replace-me`, empty credential fields). No real passwords or tokens are
committed.

---

## 21. Local setup commands

```bash
# 1. Configure environment
cp .env.example .env
#   edit .env: at minimum change POSTGRES_PASSWORD and DEFAULT_ADMIN_PASSWORD

# 2. Build all jars (downloads dependencies once)
mvn -DskipTests package        # or: mvn package   (runs tests too)

# 3. Start the full stack
docker compose up --build
#   minimal: docker compose up --build postgres eureka-server api-gateway auth-service data-service

# 4. Frontend (separate terminal)
cd frontend && npm install && npm run dev
#   open http://localhost:5173 — set API base to http://localhost:8080

# 5. Smoke test
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"<DEFAULT_ADMIN_PASSWORD>"}' \
  | python -c "import sys,json;print(json.load(sys.stdin)['accessToken'])")
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/data/status
```

Without Docker, run PostgreSQL + Eureka locally, then in separate terminals:
`mvn -f auth-service spring-boot:run`, `mvn -f data-service spring-boot:run`,
`mvn -f api-gateway spring-boot:run` (set `POSTGRES_HOST=localhost` and
`EUREKA_DEFAULT_ZONE=http://localhost:8761/eureka/` in `.env`).

---

## 22. Testing instructions

```bash
# Full backend suite (needs no Docker — uses H2)
mvn test                       # 142 tests, 0 failures, 0 errors, 0 skipped

# Per module
mvn -pl data-service -am test
mvn -pl analytics-consumer -am test
mvn -pl ace-service -am test

# Frontend production build
cd frontend && npm run build   # ✓ built (dist/)
```

**Coverage by module (142 tests total):**

| Module | Tests |
|--------|-------|
| shared-library | 6 |
| api-gateway | 5 |
| auth-service | 16 |
| data-service | 44 |
| analytics-consumer | 23 |
| knime-service | 12 |
| powerbi-service | 13 |
| tableau-service | 11 |
| ace-service | 12 |

What is covered: CSV processing, Excel generation, storage (local + SFTP error
paths), orchestration + status transitions, JWT validation at the Gateway and
every protected service, RBAC, owner isolation / cross-user `404`, SFTP
host-key enforcement, path-traversal rejection, and each platform adapter
(mocked REST). Security tests include unauthorized (401) and cross-user report
access (404) for both the data-service report download and the analytics
output download.

---

## 23. Known limitations

- **Platform adapters run in mock mode by default.** KNIME, Power BI, Tableau,
  and ACE real-mode REST calls are structurally complete and unit-tested with
  mocked REST templates, but no live platform account was connected in the
  build sandbox. A live platform test is not claimed.
- **Docker / `docker compose up` / the e2e shell script are configured but
  were not executed in the build sandbox** (no Docker there). They run on the
  user's machine.
- **Frontend has no automated unit/browser tests.** The Vite SPA builds cleanly
  (`npm run build`) and is verified by build + code review, but there is no
  vitest/jest suite or browser harness.
- **Dev RSA keys are committed** for local convenience only. Rotate and
  externalize (`JWT_PRIVATE_KEY_PATH` / `JWT_PUBLIC_KEY_PATH` from a secret
  manager) for any non-local deployment.
- **Actuator `health` shows full details.** Acceptable for a learning/internal
  tool; restrict `show-details` to `never` and expose only via a private
  network for production.
- **Optional future hardening (out of scope):** CI/CD pipeline,
  Prometheus/Grafana/Alertmanager, Nginx SSL, Kubernetes manifests, a frontend
  test suite.
- **"ACE" is an assumption** — the requirements named the platform "ACE"
  without expanding it; it is treated as a custom internal Analytics
  Calculation Engine (documented in the ACE adapter).

---

## 24. External account and credential requirements

To move an adapter from mock to real, supply real credentials in `.env` for
that adapter only (each adapter reads exclusively its own `app.{platform}`
properties — no cross-adapter credential access):

| Platform | Required credentials | Status without them |
|----------|----------------------|---------------------|
| KNIME | `KNIME_BASE_URL`, `KNIME_USER`, `KNIME_PASSWORD`, `KNIME_WORKFLOW_PATH` | Mock mode (simulated run) |
| Tableau | `TABLEAU_BASE_URL`, `TABLEAU_CONTENT_URL`, `TABLEAU_TOKEN_NAME`, `TABLEAU_TOKEN_SECRET`, `TABLEAU_PROJECT_ID`, `TABLEAU_DATASOURCE_ID` | Mock mode (simulated publish) |
| Power BI | `POWERBI_TENANT_ID`, `POWERBI_CLIENT_ID`, `POWERBI_CLIENT_SECRET`, `POWERBI_WORKSPACE_ID`, `POWERBI_REPORT_ID` (Entra ID app registration + service principal) | Mock mode (simulated push) |
| ACE | `ACE_BASE_URL`, `ACE_TOKEN`, `ACE_MODEL` | Mock mode (simulated calculation) |
| SFTP | `SFTP_HOST`, `SFTP_USER` + `SFTP_PASSWORD` or `SFTP_PRIVATE_KEY_PATH`, `SFTP_KNOWN_HOSTS_PATH` (`strict`) | Local fallback directory |
| PostgreSQL | `POSTGRES_USER`, `POSTGRES_PASSWORD` | Required — no fallback |
| Bootstrap admin | `DEFAULT_ADMIN_PASSWORD` | Required — no fallback |

None of these credentials are committed; `.env.example` contains only
placeholders. Never commit `.env`, private keys, or generated reports — all are
git-ignored.
