# Architecture

Data Automation and Integrated Analytics Platform — a Dockerized, JWT-secured
Spring Boot microservices system that ingests CSV/Excel data, stores it in
PostgreSQL, exports the dataset via SFTP (or local fallback), runs it through an
analytics platform (KNIME / Power BI / Tableau / ACE, or a built-in Excel
report), and serves a real, downloadable result through a React/Vite SPA.

---

## 1. Component view

```
                       ┌─────────────────────────┐
                       │   frontend (React/Vite)  │
                       │  dashboard · upload ·    │
                       │  datasets · analytics ·  │
                       │  results · reports       │
                       └───────────┬─────────────┘
                                   │ REST (CORS-enabled)
                                   ▼
                       ┌─────────────────────────┐
                       │      api-gateway         │  Spring Cloud Gateway (WebFlux)
                       │  routes /api/** → lb      │  JWT GlobalFilter + global CORS
                       └───────────┬─────────────┘
                                   │ (Eureka service discovery)
   ┌───────────┬───────────┬───────┴────────┬───────────┬───────────┬───────────┐
   ▼           ▼           ▼                ▼           ▼           ▼           ▼
┌────────┐ ┌────────┐ ┌──────────────┐ ┌─────────┐ ┌───────────┐ ┌──────────┐ ┌────────┐
│ auth-  │ │ data-  │ │ analytics-   │ │ knime-  │ │ powerbi-  │ │ tableau- │ │  ace-  │
│service │ │service │ │ consumer     │ │ service │ │ service   │ │ service  │ │service │
│ auth_db│ │ data_db│ │ analytics_db │ │ (mock/  │ │ (mock/    │ │ (mock/   │ │(mock/  │
│        │ │        │ │              │ │  real)  │ │  real)    │ │  real)   │ │ real)  │
└────────┘ └────────┘ └──────┬───────┘ └─────────┘ └───────────┘ └──────────┘ └────────┘
                            │ RestTemplate (Eureka lb) + forwarded JWT
                            └────────────────────────────────────────────►
   shared-library: DTOs · enums · JWT verifier + KeyLoader · MockAnalyticsOutputGenerator
   eureka-server: service registry
```

All services register with Eureka and are addressed by service name
(`http://data-service/...`). The caller's `Authorization` header is forwarded on
every inter-service call so owner isolation holds end to end.

---

## 2. Request flow — analytics job

```
React                Gateway          analytics-consumer           data-service          platform-service
  │ POST /api/analytics/jobs ─────────► │                            │                      │
  │  {targetDataJobId, type, ...}       │ create job (QUEUED, 202)   │                      │
  │                                     │ async dispatch:            │                      │
  │                                     │  VALIDATING ──────────────►│                      │
  │                                     │  UPLOADING  POST /export ─►│ SftpService.upload   │
  │                                     │  ◄── bytes + X-Export-Location (LOCAL/SFTP) + counts │
  │                                     │  SUBMITTED                 │                      │
  │                                     │  RUNNING   POST /executions (multipart file+counts) ─►│
  │                                     │                                   adapter.execute  │
  │                                     │                                   MockAnalyticsOutputGenerator
  │                                     │  ◄── output CSV bytes + X-* headers (mock, summary)   │
  │                                     │  RETRIEVING_OUTPUT store output                       │
  │ GET /api/analytics/jobs/{id} ◄──────│ COMPLETED (only if output OR resourceUrl)             │
  │ GET /api/analytics/jobs/{id}/output/download (owner-scoped) ► output bytes                  │
```

For `GENERATE_REPORT` the consumer calls `POST /api/data/jobs/{id}/reports` +
`GET .../reports/{reportId}/download`, stores the Excel report bytes, and serves
it from the same output-download endpoint (no platform call).

---

## 3. Key endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/auth/login`, `/api/auth/register` | JWT issue |
| POST | `/api/data/uploads` | CSV/Excel upload + validation + storage |
| GET | `/api/data/jobs`, `/api/data/jobs/{id}` | Dataset list / detail (owner-scoped) |
| POST | `/api/data/jobs/{id}/reports`, GET `.../reports`, GET `.../reports/{rid}/download` | Excel report generate / list / download |
| POST | `/api/data/jobs/{id}/export` | Dataset export CSV (SFTP/local) + counts — analytics input |
| POST | `/api/analytics/jobs`, GET `/api/analytics/jobs[/{id}]` | Analytics job create / list / get |
| GET | `/api/analytics/jobs/{id}/output/download` | Owner-scoped output download |
| POST | `/api/{platform}/jobs` | Legacy push-by-ID (mock/real descriptor) |
| POST | `/api/{platform}/executions` | File-based execution (multipart) — mock real output / real honest error |

---

## 4. Job state machine (analytics)

```
QUEUED → VALIDATING → UPLOADING → SUBMITTED → RUNNING → RETRIEVING_OUTPUT → COMPLETED
                                                              ↘ any state → FAILED
GENERATE_REPORT: QUEUED → VALIDATING → RUNNING → RETRIEVING_OUTPUT → COMPLETED
```

`AnalyticsJob` persists: `status`, `type`, `targetDataJobId`, `ownerUsername`,
`result` (JSON — ReportResponse or IntegrationResult carrying the analysis
summary in `rawResponse`), `outputFilename`, `outputLocation` (LOCAL on the
consumer), `exportLocation` (LOCAL/SFTP from data-service), `resourceUrl`,
`mockResult`, `errorMessage`, timestamps. Flyway migrations V1–V4.

---

## 5. Security

- JWT (RS256) signed by auth-service with the RSA private key (never leaves it);
  verified by the gateway + every service via the shared public key.
- Owner isolation: cross-user access to jobs / reports / outputs → 404.
- File validation: extension allow-list (`csv,xlsx`), size limit, safe filenames,
  path-traversal-safe report/output storage (no symlinks, parent-dir confinement).
- No hardcoded credentials; `.env.example` carries placeholders only; keys + `.env`
  are git-ignored. Generate the dev RSA keypair with `scripts/gen-keys.sh`.

---

## 6. Java / Maven target

Source/target is **Java 17** (`<java.version>17</java.version>`), built on **JDK
21**. The Maven compiler uses `--release 17`. Spring Boot 3.2 / Spring Cloud 2023.
Run on JDK 17 or 21.
