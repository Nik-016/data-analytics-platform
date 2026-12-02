# Data Automation and Integrated Analytics Tool

A microservices-based platform that automates CSV data processing and dispatches
the results to external analytics platforms (KNIME, Power BI, Tableau, ACE).

This repository is being built in **five phases**. Only **Phase 1** is implemented
in this commit. See [PHASE1_REPORT.md](PHASE1_REPORT.md) for the completion
report. Do not expect Phase 2–5 features yet.

---

## 1. Five-phase roadmap

| Phase | Goal | Status |
|-------|------|--------|
| **1** | Project foundation, infrastructure, security | ✅ Done |
| **2** | CSV upload, JSON configuration, data processing, PostgreSQL storage | ✅ Done |
| **3** | Apache POI Excel generation, SFTP, Analytics Consumer orchestration | ✅ Done |
| **4** | KNIME / Power BI / Tableau / ACE integration services | ✅ Done |
| **5** | React frontend, end-to-end integration, full testing & docs (this commit) | ✅ Done |

Each phase is built and tested only after the previous one is approved.

---

## 2. Architecture (Phase 1–5)

> Full Phase 1–5 component / request-flow / data-flow / stack view:
> see [`ARCHITECTURE.md`](ARCHITECTURE.md).

```text
                         FRONTEND DASHBOARD  (Phase 5 - frontend/index.html)
                               |
                         API GATEWAY  (WebFlux, validates JWT, routes via Eureka)
                               |
          +--------------------+------------------------+
          |                    |                        |
      AUTH SERVICE        DATA SERVICE            ANALYTICS CONSUMER
      (PostgreSQL)        (PostgreSQL)            (PostgreSQL)
          |                    |                        |
          +---- shared-library (JWT verify, DTOs, exceptions) ----+
                               |
                         EUREKA SERVER  (service registry/discovery)

   KNIME SERVICE   POWER BI SERVICE   TABLEAU SERVICE   ACE SERVICE
   (Phase 4 skeletons: build, register with Eureka, enforce JWT)
```

Mermaid version (renders on GitHub):

```mermaid
flowchart TD
    FE[React Frontend<br/>Phase 5] --> GW
    GW[API Gateway<br/>WebFlux + JWT filter] -->|lb://| EUR[(Eureka Server)]
    GW --> AUTH[Auth Service<br/>PostgreSQL]
    GW --> DATA[Data Service<br/>PostgreSQL]
    GW --> AC[Analytics Consumer<br/>PostgreSQL]
    GW --> KNIME[KNIME Service]
    GW --> PBI[Power BI Service]
    GW --> TAB[Tableau Service]
    GW --> ACE[ACE Service]
    AUTH -. signs .- PRIV[(RSA private key)]
    AUTH & DATA & AC & KNIME & PBI & TAB & ACE -. verify .- PUB[(RSA public key<br/>in shared-library)]
    AUTH & DATA & AC --> PG[(PostgreSQL<br/>auth_db / data_db / analytics_db)]
    AUTH & DATA & AC & KNIME & PBI & TAB & ACE --> EUR
```

---

## 3. Technology stack (fixed)

- **Backend:** Java 17, Spring Boot 3.3.5, Spring Cloud 2023.0.3, Spring Security,
  Spring Data JPA, Hibernate, Maven, REST, JWT (RS256, asymmetric).
- **Frontend:** React 18 + TypeScript + Vite + Bootstrap 5 (Phase 5).
- **Database:** PostgreSQL 16.
- **Infrastructure:** Spring Cloud Gateway, Netflix Eureka, Docker, Docker Compose.
- **Migrations:** Flyway.
- **Testing:** JUnit 5, Mockito, Spring Boot Test, H2 (in tests).

No Kafka / RabbitMQ / Redis / Kubernetes. The single PostgreSQL instance hosts
one logical database per DB-owning service to keep memory low.

---

## 4. Project structure

```text
data-analytics-tool/
├── pom.xml                      # parent POM (module list + dependency versions)
├── docker-compose.yml           # all services + postgres
├── .env.example                 # copy to .env and adjust
├── docker/
│   └── init-db.sh               # creates auth_db / data_db / analytics_db
├── shared-library/              # JAR, not a service: JWT verify, DTOs, exceptions
├── eureka-server/               # service registry
├── api-gateway/                 # WebFlux gateway + JWT filter + routes
├── auth-service/                # users, BCrypt, JWT signing (private key)
├── data-service/                # Phase 2 target; Phase 1 skeleton + DB
├── analytics-consumer/          # Phase 3 target; Phase 1 skeleton + DB
├── knime-service/               # Phase 4 target; Phase 1 skeleton
├── powerbi-service/             # Phase 4 target; Phase 1 skeleton
├── tableau-service/             # Phase 4 target; Phase 1 skeleton
├── ace-service/                 # Phase 4 target; Phase 1 skeleton
├── postman/                     # Phase 1 API collection
└── docs/                        # architecture + reports
```

Every service module follows the same layout:
`config/`, `web/` (or `service/`/`repository/`/`domain/` where needed),
`src/main/resources/application.yml`, and a `Dockerfile`.

---

## 5. Phase 1 & 2 — what is implemented

### Phase 1 — foundation, infrastructure, security

- ✅ Maven multi-module parent + 10 modules that all **build**.
- ✅ Shared Library: JWT verifier (public key), servlet JWT filter, JSON 401/403
  handlers, global exception handler, common DTOs and enums.
- ✅ Eureka Server: service registry, health-aware.
- ✅ API Gateway: reactive (WebFlux), validates JWT via a `GlobalFilter`, routes
  `/api/{auth,data,analytics,knime,powerbi,tableau,ace}/**` to the right service
  through Eureka (`lb://`).
- ✅ Auth Service: PostgreSQL users, BCrypt password hashing, RSA-signed JWTs,
  login/register/me/validate endpoints, admin-only user list, bootstrap admin.
- ✅ Data Service, Analytics Consumer: skeletons with PostgreSQL/Flyway
  connectivity proven and a protected `/status` endpoint.
- ✅ KNIME / Power BI / Tableau / ACE services: skeletons that build, register
  with Eureka and enforce JWT.
- ✅ JWT asymmetric signing: Auth Service signs with the **private** key; every
  other service and the Gateway verify with the **public** key bundled in
  shared-library. Independent validation at Gateway **and** each service.
- ✅ Flyway migrations for auth_db, data_db, analytics_db.
- ✅ Docker Compose + multi-database PostgreSQL init script.
- ✅ `.env.example`, Postman collection, this README, architecture diagram.
- ✅ Unit + integration tests (JUnit 5, Mockito, Spring Boot Test, H2).

### Phase 2 — CSV upload, JSON configuration, data processing

- ✅ CSV upload API (`POST /api/data/uploads`, multipart) with file type + size
  validation (extension allow-list, configurable max size, Spring multipart backstop).
- ✅ CSV parsing with Apache Commons CSV (RFC 4180); first record is the header.
- ✅ JSON processing configuration: save/list/get/delete named configs
  (`/api/data/configs/**`) OR supply an inline config per upload. Validated
  structurally (rule columns, regex patterns) before use.
- ✅ Data transformation via `columnMappings` (csvColumn -> outputColumn) and
  per-row validation rules (`NOT_BLANK`, `DECIMAL`, `INTEGER`, `MIN`, `MAX`,
  `LENGTH`, `REGEX`).
- ✅ Invalid-record handling: failing rows are collected with row number, raw
  values and error messages — not a job failure. Client errors (bad file,
  missing required columns, malformed CSV) return 400 with no job row.
- ✅ PostgreSQL storage: `data_processing_jobs`, `processed_records`,
  `invalid_records`, `processing_configurations` (Flyway V2; JSONB for
  flexible record/config shapes).
- ✅ Job lifecycle: QUEUED → PROCESSING → COMPLETED/FAILED, with stats
  (total/valid/invalid) and an immutable config snapshot.
- ✅ Transaction management: records persisted atomically in a dedicated
  `@Transactional` bean; the job row always survives a processing failure.
- ✅ Job query APIs: `GET /api/data/jobs`, `GET /api/data/jobs/{jobId}`
  (invalid rows + sample valid records); owner-isolated (admin can view any).
- ✅ Sample CSV + JSON config in `samples/`.
- ✅ Tests: CSV processing unit tests + upload/config/job integration tests on H2.

### Phase 3 — Excel generation, SFTP, Analytics Consumer orchestration

- ✅ Apache POI XLSX generation (`ExcelReportService`): a workbook with
  **Summary**, **Valid Records** and **Invalid Records** sheets, built from a
  completed data-processing job's records.
- ✅ SFTP upload (`SftpService`, JSch) of generated reports to a configurable
  SFTP server. When SFTP is disabled (default / tests), reports are written to a
  local fallback directory so the pipeline works without an SFTP server.
- ✅ Report API (`POST /api/data/jobs/{jobId}/reports`) generates + uploads + records
  the report; `GET /api/data/jobs/{jobId}/reports` lists a job's reports.
  Owner-isolated (admin can view any). Reports stored in `generated_reports` (V3).
- ✅ Analytics Consumer orchestration: `AnalyticsJob` entity (QUEUED →
  PROCESSING → COMPLETED/FAILED), asynchronous dispatch via a dedicated
  `@Async` bean, and status APIs (`POST/GET /api/analytics/jobs[/{id}]`).
- ✅ Service-to-service call: analytics-consumer calls data-service by Eureka
  service name (`http://data-service/...`) via a `@LoadBalanced` RestTemplate,
  forwarding the caller's JWT so owner isolation holds end-to-end.
- ✅ The result of a completed analytics job is the data-service `ReportResponse`
  (filename, location, path, counts, size), stored as JSONB on the analytics job.
- ✅ Tests: POI generation unit test, report-generation integration test
  (local fallback), analytics dispatcher unit test, analytics job integration
  test (sync executor + mocked data-service client: COMPLETED / FAILED / owner
  isolation).

### Phase 4 — KNIME / Power BI / Tableau / ACE integration services

- ✅ Four integration services promoted from Phase 1 stubs to working adapters.
  Each exposes `POST /api/{platform}/jobs` to push a dataset into the platform
  and returns an `IntegrationResult` (resource id, resource URL, platform, a
  `mock` flag, raw response).
- ✅ **Mock-by-default**: every adapter simulates the platform push and flags the
  result `mock=true`, so the whole pipeline runs without platform credentials.
  Set `{PLATFORM}_MOCK=false` + credentials to call the real REST API (code is
  structurally complete; not runtime-tested here — see PHASE4_REPORT.md).
- ✅ Platform flavours: KNIME = workflow execution; Power BI = dataset push;
  Tableau = datasource publish; ACE = calculation-pipeline run ("ACE" is treated
  as a custom internal Analytics Calculation Engine; assumption documented).
- ✅ **Analytics-consumer orchestration** completed: `AnalyticsJob.type` now
  routes — `GENERATE_REPORT` → data-service (Phase 3); `PUSH_TO_KNIME` /
  `PUSH_TO_POWERBI` / `PUSH_TO_TABLEAU` / `PUSH_TO_ACE` → the matching
  integration service via a `@LoadBalanced` RestTemplate (JWT forwarded). The
  result is stored as JSON on the analytics job; unknown types are rejected
  with 400 at creation.
- ✅ Stateless adapters: no new databases added (the four services stay
  DB-free; the analytics-consumer remains the single job-tracking store).
- ✅ Tests: per-service adapter unit test + MockMvc integration test
  (mock push + JWT), and analytics dispatcher unit test (GENERATE_REPORT /
  PUSH_TO_POWERBI / failure / unknown-type) + integration test
  (PUSH_TO_POWERBI completes with `result.platform=powerbi`).

### Phase 5 — Frontend dashboard, end-to-end integration, full testing & docs

- ✅ **Frontend dashboard** — `frontend/index.html`, a single self-contained
  **React** app (React 18 + Babel via CDN, JSX, **no build step** — open the file
  directly). Covers login/register, CSV upload, data-jobs list + detail,
  analytics-job creation for all 5 types (`GENERATE_REPORT` +
  `PUSH_TO_KNIME/POWERBI/TABLEAU/ACE`) with auto-polling and typed result
  rendering (report file/rows vs. platform/resource URL/`mock`), and live
  integration-status cards. Responsive; JWT kept in memory only.
- ✅ **Implementation note**: the roadmap named this a "React frontend"; it is
  delivered as one `index.html` that runs React 18 + Babel from a CDN (classic
  runtime, JSX compiled in the browser) — no `npm install` / Vite build step is
  required. The browser needs internet once to fetch React/Babel (cached after).
  Promoting it to a full Vite SPA later is a pure front-end refactor — API
  contracts unchanged.
- ✅ **Gateway CORS** — `spring.cloud.gateway.globalcors` so the standalone
  dashboard can call `/api/**` from any origin (Bearer-header auth, no cookies →
  no `allowCredentials` needed). New test: preflight → `Access-Control-Allow-Origin: *`.
- ✅ **End-to-end test** — `scripts/e2e-test.sh` (curl + jq): login → upload →
  `GENERATE_REPORT` → poll COMPLETED → `PUSH_TO_POWERBI` → poll COMPLETED →
  integration status. Run against `docker compose up`.
- ✅ **Docs** — `ARCHITECTURE.md` (component/request/data flow, stack),
  `PHASE5_REPORT.md`, README frontend/e2e/deployment/troubleshooting sections.
- ✅ **Full test suite green** — 88 tests across all 10 modules (87 from
  Phase 1–4 + 1 new CORS test).

---

## 6. Prerequisites (your Windows laptop)

- Java 17 JDK (Temurin/Oracle) — `java -version` must show 17.
- Maven 3.9+ — `mvn -version`.
- Docker Desktop (with WSL2 backend) — `docker --version`.
- Git Bash (already installed).
- ~4 GB free RAM for the full stack; the “minimal start” below needs ~1.5 GB.

---

## 7. Quick start (Git Bash on Windows)

### 7.1 Configure environment

```bash
cd data-analytics-tool
cp .env.example .env
# edit .env: at minimum change POSTGRES_PASSWORD and DEFAULT_ADMIN_PASSWORD
```

### 7.2 Build all jars (one command, downloads dependencies once)

```bash
mvn -DskipTests package
```

If you also want to run the test suite locally:

```bash
mvn package
```

### 7.3 Option A — run the full stack with Docker Compose

```bash
docker compose up --build
```

Wait ~30–60 s, then open:
- Eureka dashboard: http://localhost:8761 — all 8 client services should appear.
- Gateway health: http://localhost:8080/actuator/health

### 7.4 Option B — minimal start (recommended on limited hardware)

Only what Phase 1 verification needs:

```bash
docker compose up --build postgres eureka-server api-gateway auth-service data-service
```

You can add the remaining services any time with `docker compose up --build knime-service`.

### 7.5 Option C — run services locally without Docker (lightest)

Start PostgreSQL and Eureka however you prefer (local install or the two
containers above), then in separate Git Bash terminals:

```bash
mvn -f auth-service -o spring-boot:run      # port 9001
mvn -f data-service -o spring-boot:run       # port 9002
mvn -f api-gateway -o spring-boot:run        # port 8080
```

Set `POSTGRES_HOST=localhost` and `EUREKA_DEFAULT_ZONE=http://localhost:8761/eureka/`
in your `.env` (or export them) for local runs.

### Frontend dashboard (Phase 5)

The dashboard is a single static file — no install/build step:

```bash
# Option A (simplest): double-click frontend/index.html  (opens via file://)
# Option B (recommended, stable origin):
cd frontend && python -m http.server 8000     # visit http://localhost:8000/
```

In the dashboard's top bar, set the API base to `http://localhost:8080` (the
gateway). Sign in (`admin` / `change-me`), upload `samples/sample.csv`, then
create analytics jobs of any type and watch the results. The gateway has CORS
enabled, so the file can call the API from any local origin.

### End-to-end test (Phase 5)

```bash
./scripts/e2e-test.sh        # curl + jq; run against `docker compose up`
# overrides: DAIA_BASE, DAIA_USER, DAIA_PASS, DAIA_CSV
```

It logs in, uploads a CSV, runs `GENERATE_REPORT` and `PUSH_TO_POWERBI`, polls
both to COMPLETED, and checks all four integration services' status.

---

## 8. Verify Phase 1 functionality (Git Bash + curl)

```bash
# 1) Login as the bootstrap admin -> receive a JWT
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"change-me-now"}' | python -c "import sys,json;print(json.load(sys.stdin)['accessToken'])")
echo "$TOKEN"

# 2) Call a protected endpoint WITHOUT token -> 401
curl -i http://localhost:8080/api/data/status

# 3) Call the SAME endpoint WITH token -> 200 and the service identifies itself
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/data/status

# 4) Every other protected service also enforces JWT
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/analytics/status
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/knime/status

# 5) Admin-only endpoint works as admin, fails (403) for a normal user
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/auth/users

# 6) Register a new user
curl -s -X POST http://localhost:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"secret123","email":"alice@datatool.local"}'
```

Expected: step 2 returns `401 Unauthorized`; step 3 returns `200` with a JSON body
like `{"service":"data-service","status":"UP","user":"admin",...}`.

Postman alternative: import `postman/data-analytics-tool.phase1.postman_collection.json`,
run “1. Login” first (it saves the token to a variable), then the rest.

### 8.1 Verify Phase 2 (CSV upload + processing)

```bash
# 1) Save a named configuration (use samples/sample-config.json body)
CFG_ID=$(curl -s -X POST http://localhost:8080/api/data/configs \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d @samples/sample-config.json | python -c "import sys,json;print(json.load(sys.stdin)['id'])")

# 2) Upload a CSV using that configuration
curl -s -X POST http://localhost:8080/api/data/uploads \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@samples/sample.csv" \
  -F "configId=$CFG_ID"
# -> {"status":"COMPLETED","totalRecords":5,"validRecords":3,"invalidRecords":2,...}

# Or upload with an INLINE config (no saved config needed):
curl -s -X POST http://localhost:8080/api/data/uploads \
  -H "Authorization: Bearer $TOKEN" \
  -F 'file=@samples/sample.csv' \
  -F 'config={"requiredColumns":["order_id","amount","customer"],"columnMappings":{"order_id":"orderId","amount":"amount","customer":"customerName"},"validations":[{"column":"orderId","type":"NOT_BLANK"},{"column":"amount","type":"DECIMAL","min":0},{"column":"customerName","type":"NOT_BLANK"}],"outputColumns":["orderId","amount","customerName"]}'

# 3) Inspect a job (replace <jobId> from the upload response)
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/data/jobs/<jobId>

# 4) Wrong extension -> 400
curl -i -X POST http://localhost:8080/api/data/uploads -H "Authorization: Bearer $TOKEN" \
  -F 'file=@README.md' -F "configId=$CFG_ID"
```

Expected: the upload returns `COMPLETED` with `validRecords`/`invalidRecords`
counts; the job detail shows the invalid rows (with reasons) and a sample of
valid records.

### 8.2 Verify Phase 3 (Excel report + analytics job)

```bash
# 0) Upload a CSV first (see 8.1) and note the data jobId.

# 1) Generate an XLSX report directly from data-service (writes to the local
#    fallback dir when SFTP is disabled, or uploads to SFTP when enabled).
curl -s -X POST http://localhost:8080/api/data/jobs/<dataJobId>/reports \
  -H "Authorization: Bearer $TOKEN"
# -> {"filename":"report-<uuid>-<ts>.xlsx","location":"LOCAL","path":"/tmp/datatool-reports/...","fileSize":...,"validRecordCount":3,"invalidRecordCount":2}

curl -s http://localhost:8080/api/data/jobs/<dataJobId>/reports -H "Authorization: Bearer $TOKEN"

# 2) Or kick off an async analytics job that orchestrates the report generation
#    through the Analytics Consumer (it calls data-service internally).
AJOB=$(curl -s -X POST http://localhost:8080/api/analytics/jobs \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"targetDataJobId":"<dataJobId>"}')
echo "$AJOB"   # {"status":"QUEUED", ...}
AJOB_ID=$(echo "$AJOB" | python -c "import sys,json;print(json.load(sys.stdin)['jobId'])")

# 3) Poll until COMPLETED (a few seconds; the result carries the report).
curl -s http://localhost:8080/api/analytics/jobs/$AJOB_ID -H "Authorization: Bearer $TOKEN"
# -> {"status":"COMPLETED","result":{"filename":"report-...xlsx","location":"LOCAL","path":"..."}, ...}
```

To upload reports to a real SFTP server, set `SFTP_ENABLED=true` and
`SFTP_HOST/USER/PASSWORD/PRIVATE_KEY_PATH/BASE_DIR` in `.env`.

---

## 9. API reference (Phase 1 + 2 + 3)

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/auth/login` | public | Returns `{tokenType, accessToken, expiresIn, username, roles}` |
| POST | `/api/auth/register` | public* | Creates a USER; assigning ADMIN requires an admin token |
| GET  | `/api/auth/me` | JWT | Current authenticated user |
| GET  | `/api/auth/validate` | JWT | `{valid:true}` — token liveness check |
| GET  | `/api/auth/users` | JWT + ADMIN | Lists users |
| GET  | `/api/data/status` | JWT | Data Service liveness + caller |
| POST | `/api/data/uploads` | JWT | Upload a CSV (`file` + `config` or `configId`); processes synchronously, returns job summary |
| GET  | `/api/data/jobs` | JWT | List the caller's data-processing jobs |
| GET  | `/api/data/jobs/{jobId}` | JWT | Job detail: invalid rows + sample valid records |
| POST | `/api/data/jobs/{jobId}/reports` | JWT | Generate XLSX from the job's records, upload to SFTP (or local fallback), return report metadata |
| GET  | `/api/data/jobs/{jobId}/reports` | JWT | List the reports generated for a job |
| POST | `/api/data/configs` | JWT | Save a named JSON processing configuration |
| GET  | `/api/data/configs` | JWT | List the caller's saved configurations |
| GET  | `/api/data/configs/{id}` | JWT | Get one configuration |
| DELETE | `/api/data/configs/{id}` | JWT | Delete a configuration (owner or admin) |
| GET  | `/api/analytics/status` | JWT | Analytics Consumer liveness |
| POST | `/api/analytics/jobs` | JWT | Create an analytics job (`{targetDataJobId[, type]}`); returns 202 + QUEUED job, dispatches async |
| GET  | `/api/analytics/jobs` | JWT | List the caller's analytics jobs |
| GET  | `/api/analytics/jobs/{jobId}` | JWT | Analytics job status + result (COMPLETED carries the data-service report) |
| GET  | `/api/knime/status` | JWT | KNIME service liveness |
| POST | `/api/knime/jobs` | JWT | Push a dataset into KNIME (execute workflow); returns `IntegrationResult` |
| GET  | `/api/powerbi/status` | JWT | Power BI service liveness |
| POST | `/api/powerbi/jobs` | JWT | Push a dataset into Power BI; returns `IntegrationResult` |
| GET  | `/api/tableau/status` | JWT | Tableau service liveness |
| POST | `/api/tableau/jobs` | JWT | Publish a dataset as a Tableau datasource; returns `IntegrationResult` |
| GET  | `/api/ace/status` | JWT | ACE service liveness |
| POST | `/api/ace/jobs` | JWT | Submit a dataset to the ACE calculation pipeline; returns `IntegrationResult` |
| GET  | `/actuator/health` | public | Health (every service) |

\* `/register` is public so the first users can be created; production should
restrict it to admins or an invite flow.

---

## 10. Security model

- **Asymmetric JWT (RS256).** The Auth Service holds the **private** key
  (`auth-service/src/main/resources/keys/private-key.pem`) and signs tokens.
  The matching **public** key lives in `shared-library/src/main/resources/keys/public-key.pem`
  and is bundled into every service, so each one verifies tokens independently.
- **No shared runtime service.** Shared Library is a plain JAR reused at compile
  time; it never appears in the request path.
- **Defense in depth.** The Gateway validates the JWT and rejects invalid
  requests early, but every downstream service validates the JWT **again** with
  its own filter. Services do not trust the `X-User-Name` header the Gateway adds.
- **Stateless.** No HTTP sessions anywhere; every protected call carries `Authorization: Bearer <jwt>`.
- **Passwords** are stored only as BCrypt hashes. Login returns the same error
  for an unknown username and a wrong password (no username enumeration).
- **Keys are dev keys** checked in for convenience. In production override
  `JWT_PRIVATE_KEY_PATH` / `JWT_PUBLIC_KEY_PATH` with `file:` paths from your
  secret manager and rotate them.

> The dev RSA keypair can be regenerated any time with
> `bash scripts/regen-keys.sh` style commands (see `gen-keys.sh` in this repo’s
> build scripts) — but then every service must be rebuilt so the public key matches.

---

## 11. Database ownership

One PostgreSQL container, three logical databases (created by `docker/init-db.sh`):

| Service | Database | Owner |
|---------|----------|-------|
| auth-service | `auth_db` | auth-service only (users, user_roles) |
| data-service | `data_db` | data-service (Phase 2: processed records) |
| analytics-consumer | `analytics_db` | analytics-consumer (Phase 3: analytics jobs) |
| knime / powerbi / tableau / ace | — | No database in Phase 1 |

Each service uses its own HikariCP pool and Flyway migration location, so data
ownership stays clean without running multiple database servers.

---

## 12. Testing

Run the whole suite:

```bash
mvn test
```

What is covered (see each module’s `src/test`):

- **shared-library:** JWT sign→verify round trip; expired / wrong-issuer /
  tampered / garbage tokens rejected; role→authority mapping.
- **auth-service:** `AuthService` unit tests (success, wrong password, unknown
  user); `UserService` unit tests (duplicate username/email, role assignment,
  password hashing); `AuthControllerIntegrationTest` end-to-end on H2
  (login→token→/me→200, missing token→401, admin-only→403, duplicate→409,
  invalid payload→400).
- **api-gateway:** reactive WebTestClient tests (health public, protected route
  without token→401, with valid token accepted, public route bypasses filter).
- **data-service:** full security integration test (H2 + JPA boots, 401 without
  token, 200 with a valid token signed by a generated keypair, health public).
- **analytics-consumer:** context boots (DB), 401 without token, health public.
- **knime / powerbi / tableau / ace:** each boots, enforces 401, exposes public
  health. The valid-token success path is identical across skeletons (shared
  `BaseSecurityConfig` + `JwtAuthFilter`) and is proven by the data-service test.

Tests use H2 in PostgreSQL mode and disable Eureka, so no Docker is required to
run `mvn test`.

---

## 13. Configuration (`.env`)

See `.env.example` for the full list with comments. Key groups:

- **PostgreSQL:** `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_HOST`,
  `POSTGRES_PORT`, `AUTH_DB`, `DATA_DB`, `ANALYTICS_DB`.
- **JWT:** `JWT_PRIVATE_KEY_PATH`, `JWT_PUBLIC_KEY_PATH`, `JWT_ISSUER`,
  `JWT_EXPIRATION_MS`, `JWT_KEY_SIZE`.
- **Bootstrap admin:** `DEFAULT_ADMIN_USERNAME`, `DEFAULT_ADMIN_PASSWORD`,
  `DEFAULT_ADMIN_EMAIL`.
- **Eureka / ports:** `EUREKA_*`, per-service `*_PORT`.
- **JVM:** `JAVA_OPTS` (kept modest: `MaxRAMPercentage=75`, G1GC).

Never commit the real `.env` (it is in `.gitignore`).

---

## 14. Troubleshooting

- **`release version 17 not supported` during `mvn package`:** your `JAVA_HOME`
  points to a JRE or a JDK missing `ct.sym`. Install a full JDK 17 (Temurin) and
  ensure `java -version` shows 17 and `javac` is on PATH.
- **Services do not appear in Eureka:** give them ~30 s; check each service’s log
  for `Registered instance`. Confirm `EUREKA_DEFAULT_ZONE` is reachable from the
  container (`http://eureka-server:8761/eureka/` inside Compose).
- **`401` even with a token after regenerating keys:** the public key in the
  running services is stale. Rebuild all jars (`mvn package`) and restart.
- **`503` from the Gateway on a valid token:** the target service is not
  registered yet (Eureka empty). Start that service.
- **PostgreSQL `password authentication failed`:** the volume was created with an
  old password. Remove the volume: `docker compose down -v` and `up` again.
- **Frontend dashboard cannot reach the API (CORS error in the browser console):**
  the gateway must be up and the dashboard's "API base URL" must point at it
  (`http://localhost:8080`). CORS is pre-configured (`globalcors`); if you
  changed the gateway config, ensure `allowed-origins: "*"` is present. Serving
  the file via `python -m http.server 8000` (origin `http://localhost:8000`) is
  more reliable than `file://`.
- **Analytics job stuck in QUEUED/PROCESSING:** the analytics-consumer async
  pool may be full, or a downstream service (data-service / an integration
  service) is down. Check the analytics-consumer log; `GET /api/analytics/jobs/{id}`
  shows `errorMessage` when FAILED.

---

## 15. Known issues / project scope

- **Phases 1–5 are complete.** CSV processing, Apache POI Excel, SFTP upload,
  analytics-consumer orchestration, the four KNIME/Power BI/Tableau/ACE
  integration adapters, and the frontend dashboard are all implemented and
  tested (88 tests across 10 modules).
- **Frontend is React in a single self-contained `index.html`** (React 18 +
  Babel via CDN, classic runtime, JSX compiled in the browser) — not a Vite/npm
  SPA. This honors the environment's no-build-step rule for web deliverables
  while still being real React (components, hooks, state). The browser needs
  internet once to fetch React/Babel from the CDN (cached afterwards).
  Promoting it to a Vite SPA is a pure front-end refactor — the API contracts
  are unchanged.
- **Integration adapters run in mock mode by default** (simulated push, flagged
  `mock=true`). Real-mode platform REST calls are structurally complete but not
  runtime-tested (no platform credentials/tenants in the build sandbox). Set
  `{PLATFORM}_MOCK=false` + credentials to enable them.
- **Docker / `docker compose up` / `scripts/e2e-test.sh` are configured but not
  executed in the build sandbox** (no Docker there). They are run on the user's
  machine. See `PHASE5_REPORT.md` for the full honest scope notes.
- **Optional future hardening (out of roadmap):** Kubernetes manifests, a
  CI/CD pipeline, a Prometheus/Grafana/Alertmanager stack, Nginx SSL, a
  release zip. These need a target cluster/registry and are left for a
  dedicated deployment phase.
- The dev RSA keypair is committed for local convenience only; rotate and
  externalize for any non-local deployment.
- "ACE" is treated as a custom internal Analytics Calculation Engine (the
  requirements named the platform "ACE" without expanding it); see Phase 4.
