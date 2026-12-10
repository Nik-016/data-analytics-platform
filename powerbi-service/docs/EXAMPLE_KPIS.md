# Power BI Example KPIs (Phase 7)

Power BI's responsibility is **business intelligence, semantic models, KPIs and
business reports** — not interactive visual exploration (Tableau) or workflow
execution (KNIME). The adapter imports the processed sales Excel, refreshes the
configured semantic model, and retrieves the configured report's actual URL. It
does **not** generate a report from the import — the report is a pre-published
report bound to the semantic model; the adapter only refreshes data and returns
that report's URL.

Build the semantic model + report below once in Power BI Desktop against the
sales data (`region, product, category, quantity, unit_price, total_amount,
sale_date, customer`), publish it to the configured workspace, and record the
semantic model id as `POWERBI_DATASET_ID` and the report id as `POWERBI_REPORT_ID`.

The example report surfaces these KPIs (card visuals + supporting charts):

1. **Total sales** — card: `SUM(total_amount)`.
2. **Total quantity sold** — card: `SUM(quantity)`.
3. **Revenue by region** — bar chart: `total_amount` by `region`.
4. **Top products** — bar chart (top N by revenue): `total_amount` by `product`,
   sorted descending.
5. **Monthly performance** — line chart: `total_amount` by month (from `sale_date`).
6. **Category-wise revenue** — bar/treemap: `total_amount` by `category`.

A slicer on `region` and a date-range slicer on `sale_date` apply to all pages.

## How the adapter uses it

1. The analytics-consumer sends the processed Excel to `POST /api/powerbi/reports`.
2. The adapter acquires an Entra ID bearer token (client-credentials flow,
   `POST {loginUrl}/{tenantId}/oauth2/v2.0/token`, scope
   `https://analysis.windows.net/powerbi/api/.default`).
3. The adapter imports the Excel (`POST /v1.0/myorg/groups/{workspaceId}/imports`,
   multipart, `nameConflict=CreateOrOverwrite`).
4. The adapter refreshes the configured semantic model
   (`POST /v1.0/myorg/groups/{workspaceId}/datasets/{datasetId}/refreshes`).
5. The adapter retrieves the configured report's actual `webUrl`
   (`GET /v1.0/myorg/groups/{workspaceId}/reports/{reportId}`) and returns it.
6. A job is COMPLETED only when import + refresh succeeded AND the report URL was
   retrieved — never just because the import or refresh returned.
7. PDF export (`POST .../reports/{reportId}/ExportToFile`, poll
   `.../exports/{id}`, download `.../exports/{id}/file`) is supported only when
   `POWERBI_EXPORT_ENABLED=true` AND the report is on Premium/PPU capacity.

## Required external setup (Microsoft Entra ID + Power BI)

1. An **Entra ID app registration** (service principal) with client credentials
   (client secret). Grant it the Power BI service-principal access
   (Power BI admin → Developer settings → "Allow service principals to use
   Power BI APIs") and add it to the workspace as a Member/Contributor. Set
   `POWERBI_TENANT_ID` / `POWERBI_CLIENT_ID` / `POWERBI_CLIENT_SECRET`.
2. A Power BI **workspace** (group). Set `POWERBI_WORKSPACE_ID`.
3. The semantic model + report above published to the workspace. Set
   `POWERBI_DATASET_ID` + `POWERBI_REPORT_ID`. The report must be bound to the
   semantic model that reads the imported Excel.
4. (Optional, for PDF export) the report on a **Premium/PPU capacity** workspace.
   Set `POWERBI_EXPORT_ENABLED=true`.
5. `POWERBI_MOCK=false` to switch from simulation to real execution.

Respect workspace, permission and licensing requirements: the service principal
needs Member/Contributor access to the workspace; PDF export needs Premium/PPU.
Without items 1–3 + 5 the adapter runs in mock mode: it does **not** call Power BI
and returns no report URL or PDF, so a Power BI analytics job cannot reach
COMPLETED-with-URL (by design — no fake URL or PDF).
