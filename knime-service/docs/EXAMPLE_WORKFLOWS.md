# KNIME Example Workflows (Phase 5)

The KNIME microservice triggers a workflow deployed on a **KNIME Server** (REST
API v4) and passes it the processed sales Excel produced by the data-service.
Each workflow reads its input from shared storage as `input.xlsx` (columns:
`region, product, category, quantity, unit_price, total_amount, sale_date,
customer`) and writes its result to shared storage as `output.xlsx`. The
analytics-consumer retrieves that output and stores it as the analytics job's
output.

Deploy each workflow to the KNIME Server repository at the path configured by
`KNIME_WORKFLOW_PATH` (one workflow per analytics job type, selectable via the
`workflow-path` parameter). The workflows below are specifications you can build
in KNIME Analytics Designer and upload to the Server; they use only standard
nodes.

## 1. Regional sales aggregation

- **Purpose:** total sales amount and units sold per region.
- **Input:** `input.xlsx` (sales rows).
- **Nodes:** Excel Reader → GroupBy (group by `region`; aggregation: sum
  `total_amount`, sum `quantity`, count rows) → Sorter → Excel Writer
  (`output.xlsx`, columns `region, total_sales, units_sold, order_count`).
- **Output:** one row per region with aggregated totals.

## 2. Product performance

- **Purpose:** rank products by revenue and quantity.
- **Input:** `input.xlsx`.
- **Nodes:** Excel Reader → GroupBy (group by `product`; sum `total_amount`,
  sum `quantity`) → Math Formula (revenue share = total_amount / GRAND_TOTAL) →
  Row Filter (top N) → Excel Writer (`output.xlsx`, columns
  `product, revenue, units, revenue_share, rank`).
- **Output:** products ranked by revenue with share.

## 3. Category-wise sales

- **Purpose:** sales distribution across product categories.
- **Input:** `input.xlsx`.
- **Nodes:** Excel Reader → GroupBy (group by `category`; sum `total_amount`,
  sum `quantity`, count distinct `product`) → Excel Writer (`output.xlsx`,
  columns `category, total_sales, units_sold, product_count`).
- **Output:** one row per category.

## 4. Sales trend analysis

- **Purpose:** monthly sales trend over time.
- **Input:** `input.xlsx` (parse `sale_date`).
- **Nodes:** Excel Reader → String to Date (`sale_date`) → Date&Time Shift
  (truncate to month) → GroupBy (group by month; sum `total_amount`,
  sum `quantity`) → Excel Writer (`output.xlsx`, columns `month, total_sales,
  units_sold`).
- **Output:** one row per month, chronological.

## 5. Statistical summaries

- **Purpose:** descriptive statistics on price, quantity and amount.
- **Input:** `input.xlsx`.
- **Nodes:** Excel Reader → GroupBy (no group; aggregation: mean, min, max,
  standard deviation, median over `unit_price`, `quantity`, `total_amount`) →
  Excel Writer (`output.xlsx`, columns `metric, mean, min, max, stdev, median`).
- **Output:** a statistics table for the numeric columns.

## Required external setup (KNIME Server)

1. A reachable **KNIME Server** (the legacy product; KNIME Business Hub is the
   successor and uses a different REST API — not covered by this adapter). Set
   `KNIME_BASE_URL` (e.g. `http://knime-server:8080/knime`).
2. A user with execute permissions on the workflow repository. Set
   `KNIME_USER` / `KNIME_PASSWORD` (HTTP Basic auth).
3. The workflow(s) above uploaded to the repository path set by
   `KNIME_WORKFLOW_PATH` (e.g. `/Users/daia/sales/RegionalAggregation`).
4. **Shared storage** the KNIME Server can read/write alongside the
   analytics-consumer: configure SFTP (`SFTP_ENABLED=true`, host/key settings)
   so `input.xlsx` (written by the adapter) and `output.xlsx` (written by the
   workflow) land on the same filesystem the adapter reads back. The workflow
   must read the input from the `input-path` and write the output to the
   `output-path` passed as input parameters.
5. `KNIME_MOCK=false` to switch from simulation to real execution.

Without items 1–5 the adapter runs in mock mode: it stores the input Excel but
does **not** call KNIME and produces no real output, so an analytics job cannot
reach COMPLETED-with-output (by design — no fake success).
