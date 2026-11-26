# Data Automation and Analytics Integration Platform

> **Personal learning demo.** This project is inspired by real-world
> data-automation / analytics architectures. It contains **no proprietary
> company code, names, or data** — only sample/dummy data. It exists to
> demonstrate Spring Boot microservices, JWT auth, file processing, SFTP
> transfer, and a React UI working together.

Business users upload CSV data files. A Spring Boot backend processes the data
using a JSON configuration (which columns to keep, renames, simple validation),
stores the rows in PostgreSQL, converts them to Excel (Apache POI), and
transfers the Excel securely to an SFTP server. An analytics consumer service
polls SFTP, downloads new files, computes a summary, and calls back through
Eureka to update the job status. The user sees the final status in a React UI.

## Tech stack

| Layer        | Technology |
|--------------|------------|
| Backend      | Java 17, Spring Boot 3.3.5, Spring Cloud 2023.0.3 (Eureka, Gateway), Spring Security, Spring Data JPA, Bean Validation |
| Auth         | JWT (jjwt 0.12.x, HS256), BCrypt, roles USER / ADMIN |
| Files        | Apache Commons CSV (read), Apache POI (Excel), JSch (SFTP) |
| Database     | PostgreSQL 16 (one instance, two databases: `auth_db`, `data_db`) |
| Infra        | Docker Compose (PostgreSQL + atmoz/sftp) |
| Frontend     | React 18 + Vite, React Router 6, axios |

## Architecture

```mermaid
flowchart LR
    UI["React UI<br/>:5173"] -->|"HTTP + JWT"| GW["API Gateway<br/>:8080"]
    GW -->|"lb://auth-service"| AUTH["Auth Service<br/>:8081"]
    GW -->|"lb://data-service"| DATA["Data Service<br/>:8082"]
    AUTH --> AUTHDB[("auth_db")]
    DATA --> DATADB[("data_db")]
    DATA -->|"JSch SFTP upload"| SFTP[("SFTP :2222")]
    SFTP -->|"poll + download"| AN["Analytics Consumer<br/>:8083"]
    AN -->|"lb://data-service<br/>status callback"| DATA
    EUR["Eureka :8761"] -.-> AUTH
    EUR -.-> DATA
    EUR -.-> AN
    EUR -.-> GW
```

**Request flow:** UI → Gateway (validates JWT, forwards `X-User-*` headers) →
downstream service (discovered via Eureka). Internal service-to-service calls
(analytics → data) also go through Eureka and bypass the gateway.

**Job status flow:** `UPLOADED → PROCESSED → SENT_TO_SFTP → COMPLETED | FAILED`

## Services and ports

| Service | Port | Responsibility |
|---|---:|---|
| eureka-server | 8761 | Service discovery |
| api-gateway | 8080 | Single entry point, JWT validation, CORS, routing |
| auth-service | 8081 | register / login / me, JWT issuance (db: `auth_db`) |
| data-service | 8082 | CSV upload, config processing, persistence, Excel, SFTP, status (db: `data_db`) |
| analytics-consumer-service | 8083 | Scheduled SFTP poll, Excel summary, status callback |
| frontend | 5173 | React UI |
| PostgreSQL | 5433 | `auth_db` + `data_db` |
| SFTP | 2222 | atmoz/sftp (user `demo`) |

## Project structure

```
data-analytics-platform/
├── pom.xml                      # root aggregator (mvn package builds all 5)
├── docker-compose.yml           # postgres + sftp
├── docker/postgres/init-databases.sql   # creates auth_db + data_db
├── .env.example                 # documented env vars
├── scripts/
│   ├── bootstrap.sh             # prereq check + generate .env + npm install
│   ├── start-infra.sh           # docker compose up + verify databases
│   ├── run-all.sh               # build + start all services (memory-capped)
│   └── stop-all.sh              # stop everything cleanly
├── samples/sales.csv            # sample CSV for testing
├── eureka-server/               # @EnableEurekaServer
├── auth-service/                # JWT, BCrypt, Spring Security, DataSeeder
├── api-gateway/                 # reactive GlobalFilter, lb:// routing, CORS
├── data-service/                # CSV + config + JPA + POI + JSch + status API
├── analytics-consumer-service/  # @Scheduled poller, lb:// callback
└── frontend/                    # Vite + React + React Router + axios
```

## Prerequisites

- **JDK 17+**
- **Maven 3.9+**
- **Node 18+** and **npm**
- **Docker Desktop** (with Compose v2)
- **Git**

## How to run

All commands run in Git Bash from the project root.

```bash
# 1. One-time setup: check tools, generate .env with random secrets, install
#    frontend dependencies.
bash scripts/bootstrap.sh

# 2. Start infrastructure (PostgreSQL on :5433 + SFTP on :2222) and verify
#    auth_db + data_db were created.
bash scripts/start-infra.sh

# 3. Build all modules and start every service in order (memory-capped to
#    -Xmx384m so 5 JVMs fit on an 8 GB machine), then the frontend.
bash scripts/run-all.sh

# 4. Open the UI:   http://localhost:5173
#    Eureka dashboard: http://localhost:8761
```

Stop everything:

```bash
bash scripts/stop-all.sh               # stop services, keep docker
bash scripts/stop-all.sh --with-docker # stop services + postgres + sftp
```

Re-run with already-built jars (skip the build): `bash scripts/run-all.sh --no-build`

### Default users (seeded by auth-service on startup)

| Username | Password | Roles |
|---|---|---|
| admin | admin123 | USER, ADMIN |
| user  | user123  | USER |

## API reference

All public API calls go through the gateway at `http://localhost:8080`. Every
endpoint except `register` and `login` requires `Authorization: Bearer <jwt>`.

### Auth (`/api/auth/**` → auth-service)

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/auth/register` | `{username, email, password}` | `{token, username, email, roles}` |
| POST | `/api/auth/login`    | `{username, password}` | `{token, username, email, roles}` |
| GET  | `/api/auth/me`       | — | `{token:null, username, email, roles}` |

### Data (`/api/data/**` → data-service)

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/data/jobs/upload` | multipart `file` + `configName` | `JobResponse` |
| GET  | `/api/data/jobs` | — | `JobResponse[]` (own; admin sees all) |
| GET  | `/api/data/jobs/{id}` | — | `JobResponse` |
| GET  | `/api/data/jobs/{id}/status` | — | `{jobId, status}` |
| PUT  | `/api/data/jobs/{id}/status` | `{status, summary}` | `JobResponse` (internal — called by analytics-consumer) |

### `JobResponse`

```json
{
  "jobId": 1,
  "fileName": "sales.csv",
  "configName": "default",
  "status": "COMPLETED",
  "recordCount": 8,
  "totalAmount": 4379.98,
  "uploadedBy": "admin",
  "uploadedAt": "2026-11-26T10:00:00",
  "completedAt": "2026-11-26T10:00:35",
  "excelFileName": "job-1.xlsx",
  "summary": "8 rows, total 4379.98"
}
```

## Test it with curl

```bash
# Login and save the token
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | grep -oE '"token":"[^"]+"' | cut -d'"' -f4)

# Upload a CSV (runs the full pipeline: parse → store → Excel → SFTP)
curl -s -X POST http://localhost:8080/api/data/jobs/upload \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@samples/sales.csv" \
  -F "configName=default"

# List your jobs
curl -s http://localhost:8080/api/data/jobs -H "Authorization: Bearer $TOKEN"

# Check one job's status (will become COMPLETED once the analytics consumer polls)
curl -s http://localhost:8080/api/data/jobs/1/status -H "Authorization: Bearer $TOKEN"
```

The sample CSV is at `samples/sales.csv` with columns:
`region, product, category, quantity, unit_price, total_amount, sale_date, customer`.

## Testing

Unit tests (Mockito, no Spring context) live in each service's `src/test/java`:

```bash
mvn test            # run all tests across all modules
```

- `auth-service`: `AuthServiceTest` — register/login happy path + duplicate rejection
- `data-service`: `CsvProcessingServiceTest` — CSV parsing, renames, required-column validation

## Configuration

The processing rules live in
`data-service/src/main/resources/processing-config.json` — which source columns
to keep, how to rename them, their type, whether they're required, and which
column the analytics consumer sums. Change the file (no recompile of rules) to
alter column mapping.

All secrets come from `.env` (gitignored, generated by `bootstrap.sh`):

| Variable | Purpose |
|---|---|
| `JWT_SECRET` | HS256 signing key shared by auth-service + gateway (random 48-byte base64) |
| `JWT_EXPIRATION_MS` | Token lifetime (default 3600000 = 1h) |
| `JWT_ISSUER` | Token issuer claim |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` / `POSTGRES_HOST` / `POSTGRES_PORT` | DB connection |
| `AUTH_DB` / `DATA_DB` | Per-service database names |
| `SFTP_HOST` / `SFTP_PORT` / `SFTP_USER` / `SFTP_PASSWORD` | SFTP connection |
| `SFTP_UPLOAD_DIR` / `SFTP_ARCHIVE_DIR` | SFTP folders |
| `VITE_API_BASE_URL` | Gateway URL the frontend calls |

## Screenshots

> _(Add screenshots here once you've run the app.)_
>
> - `docs/screenshots/login.png` — login screen
> - `docs/screenshots/dashboard.png` — upload form + created job
> - `docs/screenshots/jobs.png` — jobs list with status badges
> - `docs/screenshots/job-detail.png` — single job with analytics summary
> - `docs/screenshots/admin.png` — admin view of all users' jobs
> - `docs/screenshots/eureka.png` — Eureka dashboard with 4 registered services

## Notes & limitations

- HS256 with a shared secret keeps auth-service and gateway simple; a production
  system would more often use RS256 (public key in the gateway, private key
  only in auth-service).
- The consumer calls data-service directly via Eureka (bypassing the gateway), so
  the internal `PUT /status` endpoint is intentionally not JWT-protected.
- `ddl-auto: update` is used for convenience; production would use Flyway/Liquibase.
- 5 JVMs are capped at `-Xmx384m` each in `run-all.sh` so they fit on an 8 GB
  machine; raise the cap if you have more RAM.

---

*Personal demo project. No company code or data is used.*
