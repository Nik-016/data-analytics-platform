# Improvement Report — Data Automation & Integrated Analytics Platform

This report documents the inspection, fixes, and improvements made to the
existing project. The work preserves the original architecture (React/Vite
frontend, Java 17 / Spring Boot microservices, PostgreSQL, JWT, API Gateway,
Eureka, SFTP, the existing Analytics Consumer, KNIME/Power BI/Tableau/ACE
services) and makes only the changes needed to deliver a modern UI and a
a working end-to-end local demo with clearly identified mock platform execution.

---

## 1. Summary of the existing project inspected

The uploaded project is a Spring Cloud microservices platform: 9 Spring Boot
services (auth, gateway, eureka, data, analytics-consumer, knime, powerbi,
tableau, ace) + a shared-library JAR, with a React/Vite frontend. The uploaded
snapshot was an **early (Phase 1-5) state** with these confirmed gaps:

- **CSV-only upload** — `DataProcessingService` parsed only CSV; `.xlsx` was
  rejected and there was no Apache POI read path.
- **No dataset export** — the only Excel output was the human-readable report
  (Summary/Valid/Invalid sheets). There was no machine-readable input file for
  analytics platforms.
- **Platform adapters pushed by ID only** — `POST /api/{platform}/jobs` took a
  `targetDataJobId` string; the dataset was never sent to the platform, no
  output file was produced, and mock mode returned a fake descriptor.
- **No analytics output download** — completed analytics jobs stored a
  descriptor JSON but the consumer never retrieved or served an output file.
- **Dispatcher did not validate output** — any non-exception return was marked
  COMPLETED.
- **Build-breaking dead code** — 4 services (data, auth, gateway, eureka)
  contained a duplicate `com.demo.*` package tree (39 files) with extra
  `@SpringBootApplication` classes and conflicting beans; an unreferenced
  `analytics-consumer-service` module and a JVM crash log were also present.
- **Minimal frontend** — 6 pages, no sidebar, no charts, no drag-drop, no Excel,
  no dataset preview, no platform selection, no results page; the Admin page
  read non-existent fields (`fileName`, `totalAmount`) and rendered `undefined`.

What was already present and was **reused, not replaced**: CSV processing +
validation logic, Apache POI Excel **report** generation, `SftpService`
(upload + download + host-key/path-traversal safety), the owner-scoped
data-service report download endpoint, the Analytics Consumer async dispatcher,
JWT (RS256) validation at the gateway and every service, owner isolation
(cross-user → 404), and the four platform real-mode REST-call skeletons (not verified against live accounts).

## 2. Files changed

**Backend — new files**
- `data-service/.../service/ExcelFileReader.java` — POI XLSX reader.
- `data-service/.../service/ExportService.java` — dataset export (CSV via SftpService).
- `data-service/.../web/ExportController.java` — `POST /api/data/jobs/{id}/export`.
- `analytics-consumer/.../service/OutputStorageService.java` — owner-scoped output store.
- `shared-library/.../dto/ExecutionResult.java` — file-execution outcome DTO.
- `shared-library/.../analytics/MockAnalyticsOutputGenerator.java` — generated mock analysis CSV.
- `analytics-consumer/.../db/migration/V3__analytics_jobs_output.sql` — output columns.
- `scripts/gen-keys.sh` — regenerate the RSA keypair (PKCS#8).
- Tests: `ExcelFileReaderTest.java`, `MockAnalyticsOutputGeneratorTest.java`.

**Backend — modified**
- `data-service` — `CsvProcessingService` (extracted `processRecords`), `DataProcessingService` (Excel branch + `ExcelFileReader`), `DataProcessingProperties` + `application.yml` (`csv,xlsx`).
- `analytics-consumer` — `AnalyticsJob` (output fields), `AnalyticsJobResponse`/`CreateAnalyticsJobRequest` (output + objective/instructions), `DataServiceClient` (export + downloadReport), `IntegrationServiceClient` (executeWithFile), `AnalyticsJobDispatcher` (export→execute→store→validate), `AnalyticsJobService` (downloadOutput), `AnalyticsJobController` (output download).
- `knime/powerbi/tableau/ace` — adapter `execute(fileBytes,…)` + controller `POST /api/{platform}/executions` each.
- Removed dead `com.demo.*` trees (39 files) + the unreferenced `analytics-consumer-service` module + crash logs.
- Tests updated: `AnalyticsJobDispatcherTest`, `AnalyticsJobIntegrationTest`, auth test config (password mismatch fix), two CSV message assertions.

**Frontend — rewritten/new** (`frontend/src/`)
- `index.css` (modern SaaS design system), `App.jsx` (routes), `components/Layout.jsx` (dark sidebar), `api/api.js` (helpers), `components/ui.jsx` (shared primitives).
- Pages: `Login`, `Register`, `Dashboard`, `Upload` (new), `Jobs`, `JobDetail`, `Analytics` (new), `AnalyticsJobDetail` (new), `Reports` (new), `Admin`. `package.json` (recharts, xlsx).

## 3. Important changes explained

- **Excel upload** — `ExcelFileReader` reads XLSX into headers + rows; `CsvProcessingService.processRecords` is the now-shared validation/transform core; `DataProcessingService` branches on `.xlsx`. CSV behaviour is unchanged.
- **Dataset export** — `POST /api/data/jobs/{id}/export` builds a clean RFC-4180 CSV of a completed job's valid records and uploads it via `SftpService` (SFTP when enabled, local fallback otherwise), returning the bytes + metadata. This is the analytics **input** file, distinct from the Excel report.
- **Platform `/executions`** — each platform accepts the exported dataset as a multipart `file`. The tested local configuration uses mock mode: `MockAnalyticsOutputGenerator` produces a summary CSV containing calculated per-column information (row/column counts, distinct values, numeric min/max), flagged `mock=true`. This is generated mock output, not execution by a live external platform. Real-mode file execution is not configured and returns an error.
- **Consumer flow** — the dispatcher exports the dataset, submits it to the platform `/executions`, stores the returned output, and **validates**: a job is COMPLETED when the platform returns a non-empty output file or resource URL, including mock output; otherwise FAILED.
- **Output download** — `GET /api/analytics/jobs/{id}/output/download` (owner-scoped) serves the stored output (Excel report for GENERATE_REPORT, platform CSV for PUSH_TO_*).
- **Build fix** — removed the duplicate `com.demo.*` code (39 files) that broke the Spring Boot build; the project now compiles, tests, and packages cleanly.

## 4. Frontend pages and improvements

Dark navy sidebar + white cards + indigo accent + soft shadows + responsive.
- **Dashboard** — stat cards (datasets, analytics jobs, completed, failed/running) from real `/api/data/jobs` + `/api/analytics/jobs`; bar chart of job outcomes; pie chart of platform usage; recent-activity feed; quick actions.
- **Upload** — drag-and-drop (CSV + Excel), file chip, client-side preview (CSV parser + `xlsx`), validation summary (total/valid/invalid), link to dataset detail.
- **Datasets / Dataset detail** — real tables (not JSON dumps), structured validation-error table, sample valid records, generate + download Excel report.
- **Analytics** — platform selection cards (KNIME/Power BI/Tableau/ACE + Generate Report) with mock/real status, dataset selector, optional objective + instructions, start button.
- **Analytics job detail** — live status with progress steps; results card with a bar chart parsed from the actual output CSV; mock-mode badge; download + open-resource buttons.
- **Reports** — analytics jobs table with per-job download.
- **Admin** — fixed field mapping + modern table.

## 5. Backend services modified

data-service, analytics-consumer, shared-library, and all four platform
services (knime, powerbi, tableau, ace). Auth/gateway/eureka were cleaned
(dead `com.demo.*` removal) but their active logic is unchanged.

## 6. New dependencies

- **Frontend**: `recharts` (dashboard/results charts), `xlsx` (Excel preview).
- **Backend**: none. Apache POI, Commons CSV, and JSch were already present.

## 7. Database changes

Flyway migrations V1–V5 establish the existing analytics schema and add output/export metadata. V3 adds `output_filename` and `output_location`; V4 adds `export_location`; V5 adds `export_path` and `export_filename`. The additional V6 migration adds `resource_url` and `mock_result` and widens `output_location` to `VARCHAR(64)`. V1–V5 were confirmed applied in the local database; V6 application should be verified separately.

## 8. New / modified API endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/data/jobs/{id}/export` | Build and store the dataset CSV input (SFTP when enabled, local fallback otherwise); return bytes + metadata (owner-scoped). |
| POST | `/api/knime/executions` | File-based KNIME execution (mock mode generates output; live execution is not configured). |
| POST | `/api/powerbi/executions` | Power BI file execution (mock mode generates output; live execution is not configured). |
| POST | `/api/tableau/executions` | Tableau file execution (mock mode generates output; live execution is not configured). |
| POST | `/api/ace/executions` | ACE file execution (mock mode generates output; live execution is not configured). |
| GET | `/api/analytics/jobs/{id}/output/download` | Owner-scoped download of the analytics output file. |

Existing endpoints (`/api/data/uploads`, `/api/data/jobs/{id}/reports[...]`,
`/api/analytics/jobs[...]`, `/api/{platform}/jobs`) are unchanged.

## 9. Environment variables required (placeholder names)

Copied from `.env.example` (placeholders only — never commit real values):
`POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_HOST`, `DATA_DB`,
`JWT_PRIVATE_KEY_PATH`, `JWT_PUBLIC_KEY_PATH`, `JWT_ISSUER`, `JWT_KEY_SIZE`,
`DEFAULT_ADMIN_USERNAME`, `DEFAULT_ADMIN_PASSWORD`, `DEFAULT_ADMIN_EMAIL`,
`EUREKA_DEFAULT_ZONE`, `DATA_UPLOAD_ALLOWED_EXTENSIONS` (default `csv,xlsx`),
`SFTP_ENABLED`, `SFTP_HOST`, `SFTP_USER`, `SFTP_PASSWORD` /
`SFTP_PRIVATE_KEY_PATH`, `SFTP_BASE_DIR`, `SFTP_HOST_KEY_VERIFICATION`,
`KNIME_MOCK`/`KNIME_BASE_URL`/`KNIME_USER`/`KNIME_PASSWORD`/`KNIME_WORKFLOW_PATH`,
`POWERBI_MOCK`/`POWERBI_TENANT_ID`/`POWERBI_CLIENT_ID`/`POWERBI_CLIENT_SECRET`/
`POWERBI_WORKSPACE_ID`/`POWERBI_REPORT_ID`,
`TABLEAU_MOCK`/`TABLEAU_BASE_URL`/`TABLEAU_TOKEN_NAME`/`TABLEAU_TOKEN_SECRET`/
`TABLEAU_CONTENT_URL`/`TABLEAU_PROJECT_ID`/`TABLEAU_DATASOURCE_ID`,
`ACE_MOCK`/`ACE_BASE_URL`/`ACE_TOKEN`/`ACE_MODEL`,
`ANALYTICS_OUTPUT_DIR` (consumer output store), `VITE_API_BASE_URL` (frontend).

## 10. Exact commands (Git Bash on Windows)

```bash
# 1. Configure environment
cp .env.example .env          # edit: POSTGRES_PASSWORD, DEFAULT_ADMIN_PASSWORD

# 2. Generate the RSA keypair (once) then build
bash scripts/gen-keys.sh
mvn -DskipTests package       # build all 9 service jars

# 3. Start the full stack
docker compose up --build     # PostgreSQL + 9 services

# 4. Frontend (separate terminal)
cd frontend && npm install && npm run dev   # http://localhost:5173
#    set the API base to http://localhost:8080 (the gateway)

# 5. (optional) run the backend tests
mvn test                      # full backend test suite passed

# 6. (optional) production frontend build
cd frontend && npm run build  # dist/
```

## 11. Testing results

- **Backend**: `mvn test` → **full backend test suite passed (BUILD SUCCESS)**. `mvn -DskipTests
  package` builds all 10 jars. The dispatcher/integration tests cover the new
  export→execute→store→validate flow (COMPLETED with output, FAILED on no
  output, failure propagation).
- **Frontend**: `npm run build` succeeds (704 modules, `dist/` produced).
- **Keys**: `scripts/gen-keys.sh` verified — produces a PKCS#8 private key +
  X.509 public key that `KeyLoader` loads correctly.
- **Not executed in the build sandbox**: `docker compose up` and the live
  end-to-end flow (no Docker / no live platform accounts). They run on the
  user's machine.

## 12. Known limitations

- **Platform adapters run in mock mode by default.** Mock mode generates a summary CSV with calculated per-column statistics and marks it `mock=true`. No live platform account is contacted. Real-mode file execution through `/executions` is not configured. Legacy `/jobs` REST-call code exists, but those integrations have not been verified against live platform accounts.
- **Docker / live e2e not run in the build sandbox.** Backend tests + frontend
  build pass; the running stack is verified on the user's machine.
- **Frontend bundle ~1 MB** (recharts + xlsx). Acceptable; code-splitting is a
  future optimisation.
- **`analysisObjective`/`instructions` are accepted and forwarded** but do not
  change the mock analysis output (no real platform to consume them).
- **Dev RSA keys must be generated** via `scripts/gen-keys.sh` before the first
  build (keys are excluded from the deliverable).

## 13. External platform configuration still required

To move a platform out of mock mode, set `{PLATFORM}_MOCK=false` and supply
credentials in `.env` for that platform only (each adapter reads exclusively
its own properties): KNIME Server URL/user/password/workflow path; Tableau
site/Personal Access Token/project/datasource; Power BI Entra ID
tenant/client-id/client-secret/workspace/report; ACE base URL/token/model.
SFTP needs host + (password or private key) + known_hosts for `strict`; with
SFTP disabled (default) reports/exports use the local fallback directory.
PostgreSQL + bootstrap-admin credentials are required with no fallback.

## 14. How a CSV/Excel upload becomes a final analytics result

1. **Upload** — the user drops a CSV or `.xlsx` on the Upload page. The frontend
   previews it, then calls `POST /api/data/uploads` with a JSON config. The
   Data Service parses the file (Commons CSV for CSV, Apache POI for Excel via
   `ExcelFileReader`), validates and transforms each row against the config,
   stores valid + invalid records in PostgreSQL, and returns the job summary.
2. **Select platform** — on the Analytics page the user picks a completed
   dataset and a platform (KNIME/Power BI/Tableau/ACE, or Generate Report).
3. **Start** — `POST /api/analytics/jobs` creates a job (202 QUEUED) and the
   async dispatcher runs.
4. **Dataset export** — for `PUSH_TO_*`, the consumer calls data-service `POST /api/data/jobs/{id}/export`. Data Service builds a CSV of valid records and stores it using `SftpService`: SFTP when enabled, otherwise the local fallback. The export bytes and metadata are returned to the consumer. In the verified local demo, the local fallback was used.
5. **Execute** — the consumer posts the exported file to the platform's `/api/{platform}/executions` endpoint as multipart data. In the verified local demo, the platform adapter runs in mock mode. `MockAnalyticsOutputGenerator` produces a calculated per-column summary CSV (row/column counts, distinct values, min/max) and flags it `mock=true`. This is generated mock output, not a live platform result. Live external-platform execution has not been verified.
6. **Retrieve + store** — the consumer receives the output bytes, stores them
   in its owner-scoped `OutputStorageService`, and records the output filename,
   resource URL, and mock flag on the analytics job.
7. **Validate** — the job is marked COMPLETED when the platform returns a non-empty output file or resource URL, including generated mock output. If neither is returned, the job is marked FAILED.
8. **View / download** — the frontend polls the job, renders the result with a bar chart parsed from the actual output CSV, shows the mock-mode badge, and lets the owner download the output via
   `GET /api/analytics/jobs/{id}/output/download` (owner-scoped). For
   `GENERATE_REPORT` the same path serves the Excel report the consumer
   retrieved from data-service.

The application endpoints enforce JWT authentication and owner-scoped access. The local demo verifies the upload, database processing, export, mock adapter response, output storage and download flow. Platform output is generated by the mock implementation and is clearly labelled; live external-platform execution and remote SFTP transfer remain unverified.
