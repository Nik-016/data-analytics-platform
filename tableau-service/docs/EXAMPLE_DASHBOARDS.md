# Tableau Example Dashboards (Phase 6)

Tableau's responsibility is **interactive visualization and dashboard-based data
exploration** — not workflow execution (KNIME) or semantic BI models (Power BI).
The adapter does **not** build a dashboard from the uploaded Excel; it refreshes
a **pre-published dashboard template** (workbook + datasource configured in
Tableau) whose datasource reads the processed sales Excel from shared storage,
then retrieves the actual dashboard view URL from the Tableau REST API.

Build the workbook below once in Tableau Desktop/Authoring against a datasource
that reads `input.xlsx` (columns `region, product, category, quantity,
unit_price, total_amount, sale_date, customer`) and publish it to the configured
Tableau site/project. Record its workbook LUID as `TABLEAU_WORKBOOK_ID`, the
published datasource LUID as `TABLEAU_DATASOURCE_ID`, and (optionally) the view
LUID to return as `TABLEAU_VIEW_ID`.

The example dashboard contains these views (one workbook, multiple sheets) plus
interactive filtering:

1. **Sales by region** — a filled map / bar chart of `total_amount` by `region`.
2. **Product performance** — a bar chart of revenue (`total_amount`) by `product`,
   sorted descending, with quantity on a dual axis.
3. **Sales by category** — a treemap / bar of `total_amount` by `category`.
4. **Sales trends** — a line chart of monthly `total_amount` over `sale_date`
   (truncated to month).
5. **Interactive date and region filtering** — dashboard-level filters on
   `sale_date` (range) and `region` (multi-select) applied to all views, plus a
   "last N months" quick filter.

## How the adapter uses it

1. The analytics-consumer sends the processed Excel to `POST /api/tableau/dashboards`.
2. The adapter stores the Excel on shared storage (the datasource connection reads it).
3. The adapter signs in with a Personal Access Token (`POST /api/{version}/auth/signin`).
4. The adapter refreshes the configured datasource extract
   (`POST /api/{version}/sites/{siteId}/datasources/{datasourceId}/refresh`).
5. The adapter retrieves the workbook + its views
   (`GET /api/{version}/sites/{siteId}/workbooks/{workbookId}`) and returns the
   actual view URL `{baseUrl}/#/views/{workbookContentUrl}/{viewContentUrl}`
   (built from the API-returned `contentUrl`s — not invented).

## Required external setup (Tableau Server or Tableau Cloud)

1. A reachable Tableau Server or Tableau Cloud site. Set `TABLEAU_BASE_URL`
   (e.g. `https://10ay.online.tableau.com` for Cloud, `https://tableau.example.com`
   for Server) + `TABLEAU_API_VERSION` (default `3.21`).
2. A **Personal Access Token** (Settings → My Account → Personal Access Tokens)
   with permissions to refresh the datasource + read the workbook. Set
   `TABLEAU_TOKEN_NAME` / `TABLEAU_TOKEN_SECRET` + `TABLEAU_CONTENT_URL` (the site
   content url; blank for the default site).
3. The workbook template above published to the site; set its LUID as
   `TABLEAU_WORKBOOK_ID`.
4. The published datasource the workbook reads, whose connection points at the
   input Excel on **shared storage** the adapter writes to. Set its LUID as
   `TABLEAU_DATASOURCE_ID`. Configure SFTP (`SFTP_ENABLED=true`) so the adapter
   and Tableau Server read/write the same filesystem.
5. (Optional) the specific view LUID to return as `TABLEAU_VIEW_ID`.
6. `TABLEAU_MOCK=false` to switch from simulation to real execution.

Without items 1–6 the adapter runs in mock mode: it stores the input Excel but
does **not** call Tableau and returns no dashboard URL, so a Tableau analytics
job cannot reach COMPLETED-with-URL (by design — no fake URL).
