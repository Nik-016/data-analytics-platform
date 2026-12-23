package com.datatool.shared.analytics;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Produces a calculated, business-useful mock analytics output from an uploaded dataset,
 * used by the platform adapters in mock mode so the end-to-end pipeline returns
 * a downloadable generated result without contacting any external platform.
 *
 * <p>Two outputs are produced from the actual exported records:
 * <ul>
 *   <li><b>summary</b> — a structured JSON string the Analytics Consumer stores
 *       on the job and the React frontend renders as charts + tables. It
 *       contains: a dataset overview, record counts (total/valid/invalid when
 *       supplied by the caller), per-column statistics (numeric: min/max/average/
 *       missing/distinct; categorical: distinct/missing/top values), and — only
 *       when the data has sales-like columns — sales metrics (total sales,
 *       total quantity, average transaction value) and group-by summaries
 *       (sales by region / product / category).</li>
 *   <li><b>content</b> — a sectioned CSV (section, metric, column, value) that
 *       mirrors the summary and is the downloadable artifact.</li>
 * </ul>
 *
 * <p>Column roles are detected by name (case-insensitive), so the report adapts
 * to whatever columns are present — it never assumes a sales schema and never
 * fabricates values. The result is always flagged {@code mock=true} by the
 * caller so it is never mistaken for a real platform report.
 *
 * <p>Self-contained: a minimal RFC-4180 CSV parser + a tiny JSON builder, so
 * shared-library needs no extra dependency.
 */
public final class MockAnalyticsOutputGenerator {

    private MockAnalyticsOutputGenerator() {
    }

    /** The generated output: CSV bytes, a filename, and the full JSON summary string. */
    public record Output(byte[] content, String filename, String summary) {
    }

    /** Backwards-compatible entry point (counts unknown). */
    public static Output generate(String platform, byte[] inputBytes, String inputFilename) {
        return generate(platform, inputBytes, inputFilename, -1, -1, -1);
    }

    /**
     * @param totalRecords  dataset total records (from data-service), or -1 if unknown
     * @param validRecords  dataset valid records (exported rows), or -1 if unknown
     * @param invalidRecords dataset invalid records, or -1 if unknown
     */
    public static Output generate(String platform, byte[] inputBytes, String inputFilename,
                                  int totalRecords, int validRecords, int invalidRecords) {
        List<String> headers = new ArrayList<>();
        List<List<String>> rows = new ArrayList<>();
        parseCsv(inputBytes, headers, rows);

        int recordsAnalyzed = rows.size();
        int valid = validRecords >= 0 ? validRecords : recordsAnalyzed;

        Map<String, ColumnStats> stats = computeStats(headers, rows);
        List<ColumnStats> numericCols = stats.values().stream().filter(s -> s.numeric).toList();
        List<ColumnStats> categoricalCols = stats.values().stream().filter(s -> !s.numeric).toList();

        // Detect sales-like columns by name (case-insensitive).
        String amountCol = findColumn(headers, List.of("total_amount", "totalamount", "amount", "sales", "revenue", "value"));
        String quantityCol = findColumn(headers, List.of("quantity", "qty"));
        String regionCol = findColumn(headers, List.of("region", "country", "area", "market"));
        String productCol = findColumn(headers, List.of("product", "item", "sku", "productname"));
        String categoryCol = findColumn(headers, List.of("category", "type", "segment", "group"));

        boolean hasAmount = amountCol != null && stats.get(amountCol) != null && stats.get(amountCol).numeric;
        boolean hasQuantity = quantityCol != null && stats.get(quantityCol) != null && stats.get(quantityCol).numeric;

        SalesMetrics sales = null;
        List<GroupBySummary> groupBys = new ArrayList<>();
        if (hasAmount) {
            sales = computeSales(headers, rows, amountCol, quantityCol, hasQuantity);
            for (String groupCol : new String[]{regionCol, productCol, categoryCol}) {
                if (groupCol != null) {
                    groupBys.add(computeGroupBy(headers, rows, groupCol, amountCol));
                }
            }
        }

        String json = buildJson(platform, inputFilename, headers, recordsAnalyzed, valid,
                totalRecords, validRecords, invalidRecords, numericCols, categoricalCols, sales, groupBys);
        byte[] csv = buildCsv(platform, inputFilename, headers, recordsAnalyzed,
                totalRecords, validRecords, invalidRecords, numericCols, categoricalCols, sales, groupBys);
        String filename = platform + "-output-" + UUID.randomUUID() + ".csv";
        return new Output(csv, filename, json);
    }

    // ---- statistics ----

    private static Map<String, ColumnStats> computeStats(List<String> headers, List<List<String>> rows) {
        Map<String, ColumnStats> stats = new LinkedHashMap<>();
        for (String h : headers) {
            stats.put(h, new ColumnStats(h));
        }
        for (List<String> row : rows) {
            for (int c = 0; c < headers.size(); c++) {
                String value = c < row.size() ? row.get(c) : "";
                ColumnStats s = stats.get(headers.get(c));
                if (value != null && !value.isBlank()) {
                    s.nonBlank++;
                    String trimmed = value.trim();
                    s.distinctValues.add(trimmed);
                    s.valueCounts.merge(trimmed, 1, Integer::sum);
                    BigDecimal n = toBigDecimal(trimmed);
                    if (n != null) {
                        if (s.min == null || n.compareTo(s.min) < 0) s.min = n;
                        if (s.max == null || n.compareTo(s.max) > 0) s.max = n;
                        s.sum = s.sum.add(n);
                        s.numericCount++;
                    }
                }
            }
        }
        for (ColumnStats s : stats.values()) {
            s.missing = rows.size() - s.nonBlank;
            s.distinct = s.distinctValues.size();
            if (s.nonBlank > 0 && s.numericCount * 5 >= s.nonBlank * 4) {
                s.numeric = true;
                s.average = s.sum.divide(BigDecimal.valueOf(s.numericCount), 4, RoundingMode.HALF_UP);
            }
        }
        return stats;
    }

    private static SalesMetrics computeSales(List<String> headers, List<List<String>> rows,
                                             String amountCol, String quantityCol, boolean hasQuantity) {
        int amountIdx = indexOfHeader(headers, amountCol);
        int qtyIdx = hasQuantity ? indexOfHeader(headers, quantityCol) : -1;
        BigDecimal totalSales = BigDecimal.ZERO;
        BigDecimal totalQuantity = BigDecimal.ZERO;
        int salesCount = 0;
        int qtyCount = 0;
        for (List<String> row : rows) {
            BigDecimal amt = amountIdx >= 0 && amountIdx < row.size() ? toBigDecimal(row.get(amountIdx)) : null;
            if (amt != null) { totalSales = totalSales.add(amt); salesCount++; }
            if (qtyIdx >= 0 && qtyIdx < row.size()) {
                BigDecimal q = toBigDecimal(row.get(qtyIdx));
                if (q != null) { totalQuantity = totalQuantity.add(q); qtyCount++; }
            }
        }
        BigDecimal avgTxn = salesCount > 0
                ? totalSales.divide(BigDecimal.valueOf(salesCount), 4, RoundingMode.HALF_UP) : null;
        return new SalesMetrics(amountCol, quantityCol, totalSales, totalQuantity, avgTxn, salesCount, qtyCount);
    }

    private static GroupBySummary computeGroupBy(List<String> headers, List<List<String>> rows,
                                                 String groupCol, String amountCol) {
        int groupIdx = indexOfHeader(headers, groupCol);
        int amountIdx = indexOfHeader(headers, amountCol);
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        Map<String, int[]> counts = new LinkedHashMap<>();
        for (List<String> row : rows) {
            String key = groupIdx >= 0 && groupIdx < row.size() ? row.get(groupIdx) : "";
            if (key == null || key.isBlank()) key = "(blank)";
            BigDecimal amt = amountIdx >= 0 && amountIdx < row.size() ? toBigDecimal(row.get(amountIdx)) : null;
            sums.merge(key, amt == null ? BigDecimal.ZERO : amt, BigDecimal::add);
            counts.computeIfAbsent(key, k -> new int[1])[0]++;
        }
        List<GroupRow> groups = new ArrayList<>();
        // Highest sales amount first, so the first group is the top performer
        // (ties broken alphabetically for a stable order).
        counts.entrySet().stream()
                .sorted((a, b) -> {
                    int bySum = sums.getOrDefault(b.getKey(), BigDecimal.ZERO)
                            .compareTo(sums.getOrDefault(a.getKey(), BigDecimal.ZERO));
                    return bySum != 0 ? bySum : a.getKey().compareTo(b.getKey());
                })
                .forEach(e -> {
                    String key = e.getKey();
                    int count = e.getValue()[0];
                    BigDecimal sum = sums.getOrDefault(key, BigDecimal.ZERO);
                    BigDecimal avg = count > 0 ? sum.divide(BigDecimal.valueOf(count), 4, RoundingMode.HALF_UP) : BigDecimal.ZERO;
                    groups.add(new GroupRow(key, sum, count, avg));
                });
        return new GroupBySummary(groupCol, amountCol, groups);
    }

    // ---- JSON builder ----

    private static String buildJson(String platform, String inputFilename, List<String> headers,
                                    int recordsAnalyzed, int valid,
                                    int totalRecords, int validRecords, int invalidRecords,
                                    List<ColumnStats> numericCols, List<ColumnStats> categoricalCols,
                                    SalesMetrics sales, List<GroupBySummary> groupBys) {
        Json b = new Json();
        b.startObject();
        b.field("platform", platform);
        b.field("mock", true);
        b.field("generatedAt", Instant.now().toString());
        // overview
        b.startObjectField("overview");
        b.field("inputFile", inputFilename == null ? "" : inputFilename);
        b.field("recordsAnalyzed", recordsAnalyzed);
        b.field("columnCount", headers.size());
        b.startArrayField("columnNames");
        for (String h : headers) b.arrayString(h);
        b.endArray();
        b.endObject();
        // recordCounts
        b.startObjectField("recordCounts");
        b.field("total", totalRecords >= 0 ? totalRecords : recordsAnalyzed);
        b.field("valid", validRecords >= 0 ? validRecords : recordsAnalyzed);
        b.field("invalid", invalidRecords >= 0 ? invalidRecords : 0);
        b.field("analyzed", recordsAnalyzed);
        b.endObject();
        // numericColumns
        b.startArrayField("numericColumns");
        for (ColumnStats s : numericCols) {
            b.startArrayObject();
            b.field("name", s.name);
            b.field("min", s.min == null ? "" : s.min.toPlainString());
            b.field("max", s.max == null ? "" : s.max.toPlainString());
            b.field("average", s.average == null ? "" : s.average.toPlainString());
            b.field("sum", s.sum.toPlainString());
            b.field("missing", s.missing);
            b.field("distinct", s.distinct);
            b.endObject();
        }
        b.endArray();
        // categoricalColumns
        b.startArrayField("categoricalColumns");
        for (ColumnStats s : categoricalCols) {
            b.startArrayObject();
            b.field("name", s.name);
            b.field("distinct", s.distinct);
            b.field("missing", s.missing);
            b.startArrayField("topValues");
            s.valueCounts.entrySet().stream()
                    .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed())
                    .limit(5)
                    .forEach(e -> {
                        b.startArrayObject();
                        b.field("value", e.getKey());
                        b.field("count", e.getValue());
                        b.endObject();
                    });
            b.endArray();
            b.endObject();
        }
        b.endArray();
        // salesMetrics (only if detected)
        if (sales != null) {
            b.startObjectField("salesMetrics");
            b.field("amountColumn", sales.amountColumn);
            b.field("quantityColumn", sales.quantityColumn == null ? "" : sales.quantityColumn);
            b.field("totalSales", sales.totalSales.toPlainString());
            b.field("totalQuantity", sales.totalQuantity.toPlainString());
            b.field("averageTransactionValue", sales.avgTxn == null ? "" : sales.avgTxn.toPlainString());
            b.field("transactionsCounted", sales.salesCount);
            b.endObject();
        }
        // groupBySummaries (only if any)
        if (!groupBys.isEmpty()) {
            b.startArrayField("groupBySummaries");
            for (GroupBySummary g : groupBys) {
                b.startArrayObject();
                b.field("groupBy", g.groupColumn);
                b.field("amountColumn", g.amountColumn);
                b.startArrayField("groups");
                for (GroupRow r : g.groups) {
                    b.startArrayObject();
                    b.field("key", r.key);
                    b.field("sum", r.sum.toPlainString());
                    b.field("count", r.count);
                    b.field("average", r.average.toPlainString());
                    b.endObject();
                }
                b.endArray();
                b.endObject();
            }
            b.endArray();
        }
        b.endObject();
        return b.toString();
    }

    // ---- CSV builder (sectioned) ----

    private static byte[] buildCsv(String platform, String inputFilename, List<String> headers,
                                   int recordsAnalyzed, int totalRecords, int validRecords, int invalidRecords,
                                   List<ColumnStats> numericCols, List<ColumnStats> categoricalCols,
                                   SalesMetrics sales, List<GroupBySummary> groupBys) {
        List<List<String>> out = new ArrayList<>();
        out.add(List.of("section", "metric", "column", "value"));
        out.add(List.of("overview", "input_file", "", safe(inputFilename)));
        out.add(List.of("overview", "records_analyzed", "", String.valueOf(recordsAnalyzed)));
        out.add(List.of("overview", "column_count", "", String.valueOf(headers.size())));
        out.add(List.of("record_counts", "total", "", String.valueOf(totalRecords >= 0 ? totalRecords : recordsAnalyzed)));
        out.add(List.of("record_counts", "valid", "", String.valueOf(validRecords >= 0 ? validRecords : recordsAnalyzed)));
        out.add(List.of("record_counts", "invalid", "", String.valueOf(invalidRecords >= 0 ? invalidRecords : 0)));
        for (ColumnStats s : numericCols) {
            out.add(List.of("numeric_column", "min", s.name, s.min == null ? "" : s.min.toPlainString()));
            out.add(List.of("numeric_column", "max", s.name, s.max == null ? "" : s.max.toPlainString()));
            out.add(List.of("numeric_column", "average", s.name, s.average == null ? "" : s.average.toPlainString()));
            out.add(List.of("numeric_column", "sum", s.name, s.sum.toPlainString()));
            out.add(List.of("numeric_column", "missing", s.name, String.valueOf(s.missing)));
            out.add(List.of("numeric_column", "distinct", s.name, String.valueOf(s.distinct)));
        }
        for (ColumnStats s : categoricalCols) {
            out.add(List.of("categorical_column", "distinct", s.name, String.valueOf(s.distinct)));
            out.add(List.of("categorical_column", "missing", s.name, String.valueOf(s.missing)));
            s.valueCounts.entrySet().stream()
                    .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed())
                    .limit(5)
                    .forEach(e -> out.add(List.of("categorical_column", "top_value:" + e.getKey(), s.name, String.valueOf(e.getValue()))));
        }
        if (sales != null) {
            out.add(List.of("sales_metrics", "total_sales", sales.amountColumn, sales.totalSales.toPlainString()));
            if (sales.quantityColumn != null) {
                out.add(List.of("sales_metrics", "total_quantity", sales.quantityColumn, sales.totalQuantity.toPlainString()));
            }
            out.add(List.of("sales_metrics", "average_transaction_value", sales.amountColumn,
                    sales.avgTxn == null ? "" : sales.avgTxn.toPlainString()));
            out.add(List.of("sales_metrics", "transactions_counted", sales.amountColumn, String.valueOf(sales.salesCount)));
        }
        for (GroupBySummary g : groupBys) {
            for (GroupRow r : g.groups) {
                out.add(List.of("group_by:" + g.groupColumn, "sum", r.key, r.sum.toPlainString()));
                out.add(List.of("group_by:" + g.groupColumn, "count", r.key, String.valueOf(r.count)));
                out.add(List.of("group_by:" + g.groupColumn, "average", r.key, r.average.toPlainString()));
            }
        }
        return writeCsv(out);
    }

    // ---- helpers ----

    private static String findColumn(List<String> headers, List<String> candidates) {
        for (String h : headers) {
            String norm = h == null ? "" : h.trim().toLowerCase().replace(" ", "_");
            if (candidates.contains(norm)) return h;
        }
        return null;
    }

    private static int indexOfHeader(List<String> headers, String name) {
        if (name == null) return -1;
        for (int i = 0; i < headers.size(); i++) {
            if (name.equals(headers.get(i))) return i;
        }
        return -1;
    }

    private static byte[] writeCsv(List<List<String>> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             PrintWriter w = new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            for (List<String> row : rows) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < row.size(); i++) {
                    if (i > 0) sb.append(',');
                    sb.append(escape(row.get(i)));
                }
                sb.append("\r\n");
                w.print(sb.toString());
            }
            w.flush();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Could not write mock output CSV: " + e.getMessage(), e);
        }
    }

    private static String escape(String v) {
        if (v == null) return "";
        boolean quote = v.indexOf(',') >= 0 || v.indexOf('"') >= 0
                || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0;
        return quote ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
    }

    private static BigDecimal toBigDecimal(String v) {
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    // ---- minimal RFC-4180 CSV parser ----

    private static void parseCsv(byte[] bytes, List<String> headers, List<List<String>> rows) {
        String text = new String(bytes == null ? new byte[0] : bytes, StandardCharsets.UTF_8);
        List<List<String>> all = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"'); i++;
                    } else inQuotes = false;
                } else field.append(ch);
            } else if (ch == '"') inQuotes = true;
            else if (ch == ',') { current.add(field.toString()); field.setLength(0); }
            else if (ch == '\r') { /* ignore */ }
            else if (ch == '\n') { current.add(field.toString()); field.setLength(0); addRow(all, current); current = new ArrayList<>(); }
            else field.append(ch);
        }
        if (field.length() > 0 || !current.isEmpty()) {
            current.add(field.toString());
            addRow(all, current);
        }
        if (all.isEmpty()) return;
        headers.addAll(all.get(0));
        for (int r = 1; r < all.size(); r++) rows.add(all.get(r));
    }

    private static void addRow(List<List<String>> all, List<String> row) {
        boolean any = false;
        for (String v : row) if (v != null && !v.isBlank()) { any = true; break; }
        if (any) all.add(new ArrayList<>(row));
    }

    // ---- value types ----

    private static final class ColumnStats {
        final String name;
        int nonBlank;
        int missing;
        int numericCount;
        boolean numeric;
        BigDecimal min;
        BigDecimal max;
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal average;
        int distinct;
        final Set<String> distinctValues = new LinkedHashSet<>();
        final Map<String, Integer> valueCounts = new LinkedHashMap<>();
        ColumnStats(String name) { this.name = name; }
    }

    private record SalesMetrics(String amountColumn, String quantityColumn,
                                BigDecimal totalSales, BigDecimal totalQuantity,
                                BigDecimal avgTxn, int salesCount, int qtyCount) {
    }

    private record GroupBySummary(String groupColumn, String amountColumn, List<GroupRow> groups) {
    }

    private record GroupRow(String key, BigDecimal sum, int count, BigDecimal average) {
    }

    // ---- tiny JSON builder ----

    private static final class Json {
        private final StringBuilder sb = new StringBuilder();
        private boolean firstField = true;

        void startObject() { sb.append('{'); firstField = true; }
        void endObject() { sb.append('}'); }
        void startObjectField(String name) { comma(); sb.append(quote(name)).append(':'); sb.append('{'); firstField = true; }
        void startArrayField(String name) { comma(); sb.append(quote(name)).append(':'); sb.append('['); firstField = true; }
        void startArrayObject() { comma(); sb.append('{'); firstField = true; }
        void endArray() { sb.append(']'); }

        void field(String name, String v) { comma(); sb.append(quote(name)).append(':').append(quote(v == null ? "" : v)); }
        void field(String name, Number v) { comma(); sb.append(quote(name)).append(':').append(v == null ? "null" : v.toString()); }
        void field(String name, boolean v) { comma(); sb.append(quote(name)).append(':').append(v); }
        void arrayString(String v) { comma(); sb.append(quote(v == null ? "" : v)); }

        private void comma() { if (firstField) firstField = false; else sb.append(','); }

        private String quote(String s) {
            StringBuilder q = new StringBuilder("\"");
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '"' || c == '\\') q.append('\\').append(c);
                else if (c == '\n') q.append("\\n");
                else if (c == '\r') q.append("\\r");
                else if (c == '\t') q.append("\\t");
                else q.append(c);
            }
            return q.append('"').toString();
        }

        @Override public String toString() { return sb.toString(); }
    }
}
