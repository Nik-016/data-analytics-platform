# ACE Service — verified purpose (Phase 8)

## What ACE is

ACE is the project's **custom internal Analytics Calculation Engine** — a
calculation-pipeline adapter. It is **not** a 3rd-party platform like KNIME,
Tableau or Power BI, and its responsibility is deliberately distinct:

| Platform | Responsibility |
| --- | --- |
| KNIME | Workflow-based analytical processing |
| Tableau | Interactive dashboards and visual exploration |
| Power BI | Business KPIs, semantic models and BI reports |
| **ACE** | **Run a calculation model over a submitted dataset and expose the results** |

The project requirements named the platform "ACE" without expanding it. README.md
(§"ACE") and the Phase 4 report state this assumption explicitly: "ACE is treated
as a custom internal Analytics Calculation Engine (ingest a dataset, run a
calculation model, expose results)."

## Verified attributes

- **External system:** a custom internal calculation engine (REST service at
  `ACE_BASE_URL`, default `http://localhost:9009`). Not a SaaS product.
- **Business purpose:** run a configurable calculation model (`ACE_MODEL`) over
  the processed dataset and expose the calculation results.
- **Input format:** the processed Excel (`POST /api/ace/calculations`, multipart)
  plus the model name and target data job id.
- **API / communication protocol:** REST.
  `POST {baseUrl}/api/{apiVersion}/pipeline/runs` (submit, multipart),
  `GET .../runs/{runId}` (poll status),
  `GET .../runs/{runId}/results` (download output).
- **Authentication:** optional bearer token (`ACE_TOKEN`) if the backend requires it.
- **Output:** the calculation results (octet-stream), plus a run id + results URL.
- **Relationship with Analytics Consumer:** the analytics-consumer triggers ACE
  via `PUSH_TO_ACE`; the ace-service exposes `POST /api/ace/jobs` (legacy push)
  and `POST /api/ace/calculations` (Phase 8 submit/poll/retrieve).

## Live integration status

**Not configured.** No actual ACE backend is deployed in this environment
(`ACE_BASE_URL` points at a notional `http://localhost:9009` that is not running).
The adapter's real-mode REST contract is implemented and unit-tested with a
mocked RestTemplate, but live execution will fail cleanly with an
"ACE backend unreachable / not configured" error until a real calculation engine
exists at `ACE_BASE_URL`.

Mock mode (the default) is honest: it does **not** call the backend and produces
**no** calculation output — a mock run cannot fabricate analytics results.

## To enable live execution (external setup)

1. Stand up the internal Analytics Calculation Engine at `ACE_BASE_URL`
   implementing `POST /api/{apiVersion}/pipeline/runs` (multipart: `file`,
   `model`, `targetDataJobId` → `{runId}`), `GET .../runs/{runId}`
   (→ `{runId, status, ...}`, status ∈ RUNNING/COMPLETED/FAILED), and
   `GET .../runs/{runId}/results` (→ calculation output bytes).
2. (Optional) set `ACE_TOKEN` if the backend requires a bearer token.
3. Set `ACE_MODEL` to the calculation model to run.
4. Set `ACE_MOCK=false`.
