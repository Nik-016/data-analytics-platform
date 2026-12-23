# Data Automation and Integrated Analytics Platform

A microservices platform that ingests **CSV or Excel** files, validates and stores
the records in PostgreSQL, exports the dataset (via SFTP or local fallback), runs
it through an analytics platform (**KNIME, Power BI, Tableau, ACE**, or a built-in
Excel report), and serves downloadable reports and analytics outputs through a modern
React/Vite single-page UI.

> The platform adapters default to **mock mode**. They calculate summaries from
> uploaded records (per-column statistics, sales metrics, and group-by summaries
> when applicable) and return generated JSON and CSV outputs, flagged
> `mockResult=true`. Mock execution does not contact an external platform.
> Live external platform execution is not configured in this build.

---

## Stack

| Layer | Technology |
|---|---|
| Frontend | React 18 + Vite 5, react-router 6, axios, recharts, xlsx |
| Backend | Java 17 source target, built on JDK 21; Spring Boot 3 / Spring Cloud |
| Database | PostgreSQL (one logical DB per service) |
| Auth | JWT (RS256) — signed by auth-service, verified by the gateway + every service |
| Discovery | Eureka |
| Gateway | Spring Cloud Gateway (WebFlux) — single entry point, JWT filter, CORS |
| File transfer | SFTP (JSch) with a local fallback when disabled |
| Build | Maven 3.9+ (multi-module), npm/Vite for the frontend |

---

## Modules

| Module | Responsibility |
|---|---|
| `shared-library` | DTOs, enums, JWT verifier + key loader, mock analytics generator, exception handling |
| `eureka-server` | Service registration and discovery |
| `api-gateway` | Frontend entry point, request routing, gateway-level JWT security |
| `auth-service` | Login, registration, JWT signing (RSA private key stays here) |
| `data-service` | CSV/Excel upload, validation, processing, PostgreSQL storage, Excel report generation, dataset export (SFTP) |
| `analytics-consumer` | Creates + dispatches analytics jobs, exports the dataset, submits to a platform, retrieves + stores the output, owner-scoped download |
| `knime-service` / `powerbi-service` / `tableau-service` / `ace-service` | File-based platform execution (`/executions`) — mock mode generates summary output; live file execution is not configured |
| `frontend` | React/Vite SPA — dashboard, upload, datasets, analytics, results, reports, admin |

---

## End-to-end flow

1. **Upload** — drop a CSV or `.xlsx` on the Upload page → `POST /api/data/uploads`. Data Service parses (Commons CSV or Apache POI), validates, transforms, stores valid/invalid records in PostgreSQL.
2. **Select platform** — pick a completed dataset + a platform on the Analytics page.
3. **Start** — `POST /api/analytics/jobs` → 202 QUEUED; the async dispatcher runs.
4. **Export (SFTP)** — the consumer calls `POST /api/data/jobs/{id}/export`; data-service builds a CSV of the valid records and uploads it via `SftpService` (SFTP when enabled, **LOCAL** fallback otherwise — surfaced as `exportLocation` on the job).
5. **Execute** — the consumer posts the exported file to `POST /api/{platform}/executions` (multipart). In mock mode, `MockAnalyticsOutputGenerator` produces a structured JSON summary and a sectioned CSV; these are generated mock outputs, not analysis by a live external platform.
6. **Retrieve + store** — the consumer stores the output bytes (owner-scoped) and records the output filename, resource URL, mock flag, and export location.
7. **Validate** — `COMPLETED` when a non-empty output file or resource URL exists, including generated mock output; otherwise `FAILED`.
8. **View / download** — the React results page renders the JSON summary as stat cards, tables, and group-by bar charts, shows the mock disclaimer, and offers an owner-scoped download (`GET /api/analytics/jobs/{id}/output/download`).

Job states: `QUEUED → VALIDATING → UPLOADING → SUBMITTED → RUNNING → RETRIEVING_OUTPUT → COMPLETED` (or `FAILED` from any state). `GENERATE_REPORT` skips `UPLOADING`/`SUBMITTED`.

---

## Quick start (Git Bash on Windows)

```bash
cp .env.example .env            # set POSTGRES_PASSWORD, DEFAULT_ADMIN_PASSWORD
bash scripts/gen-keys.sh        # generate the RSA keypair (once) — PKCS#8
# Run once per environment. Do not rerun unless intentionally rotating JWT keys.
mvn -DskipTests package         # build all service jars
docker compose up --build       # PostgreSQL + 9 services
cd frontend && npm install && npm run dev   # http://localhost:5173 (API base http://localhost:8080)
```

Demo users (bootstrap admin): `admin` / the `DEFAULT_ADMIN_PASSWORD` you set.

---

## Testing

```bash
mvn test          # full backend test suite passed (BUILD SUCCESS)
cd frontend && npm run build
```

Tests cover: CSV/Excel processing + validation, the analytics dispatch flow
(export → execute → store → validate, COMPLETED only with output, FAILED on
no-output / platform-unavailable / unknown-type), the rich mock output generator
(sales metrics, group-bys, numeric/categorical stats, empty input), JWT security,
owner isolation, and report/output downloads.

The local service stack was tested without Docker; live external platform calls were not tested.

---

## External platform configuration

Each adapter reads only its own properties and defaults to mock mode. To enable
real mode for one platform, set `{PLATFORM}_MOCK=false` and supply credentials
in `.env` for that platform (see `.env.example`):

- **KNIME** — `KNIME_BASE_URL`, `KNIME_USER`, `KNIME_PASSWORD`, `KNIME_WORKFLOW_PATH`
- **Power BI** — Entra ID: `POWERBI_TENANT_ID`, `POWERBI_CLIENT_ID`, `POWERBI_CLIENT_SECRET`, `POWERBI_WORKSPACE_ID`, `POWERBI_REPORT_ID`
- **Tableau** — `TABLEAU_BASE_URL`, `TABLEAU_TOKEN_NAME`, `TABLEAU_TOKEN_SECRET`, `TABLEAU_CONTENT_URL`, `TABLEAU_PROJECT_ID`
- **ACE** — `ACE_BASE_URL`, `ACE_TOKEN`, `ACE_MODEL`

Real-mode file execution (`/executions`) requires platform-specific output
retrieval not wired in this build; it fails honestly with a clear message. The
legacy `POST /api/{platform}/jobs` push endpoint keeps its structural real REST
calls. SFTP needs `SFTP_ENABLED=true` + host + (password or private key) +
known hosts for strict verification; otherwise the local fallback is used and
labelled `LOCAL`.

### SFTP hand-off (input file)

For `PUSH_TO_*` jobs, data-service builds the analytics input CSV **from the
valid records stored in PostgreSQL** (never from the original upload) and hands
it over via `SftpService` to `<SFTP_BASE_DIR>/<dataJobId>/export-<dataJobId>-<ts>.csv`
(directories are created as needed). The consumer stores the reference on the
analytics job (`exportLocation`, `exportPath`, `exportFilename`).

- `SFTP_ENABLED=false` (default): the file goes to `SFTP_LOCAL_FALLBACK_DIR`; the
  job shows `exportLocation=LOCAL`, and the UI labels it "LOCAL fallback - not a
  real SFTP transfer".
- `SFTP_ENABLED=true`: real upload. **Host-key verification is on by default**
  and requires `SFTP_KNOWN_HOSTS` (an OpenSSH `known_hosts` file, e.g. created
  with `ssh-keyscan -p 22 <host>`). An unknown/changed host key, bad credentials
  or an unreachable server fail the analytics job - there is no silent fallback.
  `SFTP_STRICT_HOST_KEY_CHECKING=false` exists for throw-away dev servers only.

See [`ARCHITECTURE.md`](ARCHITECTURE.md) for the component/request-flow view and
[`IMPROVEMENT_REPORT.md`](IMPROVEMENT_REPORT.md) for the detailed change log.
