package com.datatool.shared.analytics;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test for {@link MockAnalyticsOutputGenerator}. Proves the mock output is
 * a REAL analysis of the input (not a fake success descriptor): a structured
 * JSON summary + a sectioned CSV with overview, record counts, per-column
 * numeric stats (min/max/average/missing/distinct), categorical summaries, and
 * sales metrics (total sales, average transaction value) when the data has an
 * amount column. Always flagged {@code mock=true}.
 */
class MockAnalyticsOutputGeneratorTest {

    @Test
    void generatesRichJsonSummaryAndCsvFromSalesLikeInput() {
        byte[] input = ("order_id,amount,customer\n"
                + "1,10.5,Acme\n"
                + "2,20,Globex\n"
                + "3,30,Acme\n").getBytes(StandardCharsets.UTF_8);

        MockAnalyticsOutputGenerator.Output out =
                MockAnalyticsOutputGenerator.generate("knime", input, "export.csv",
                        3, 3, 0);

        assertThat(out.content()).isNotEmpty();
        assertThat(out.filename()).startsWith("knime-output-").endsWith(".csv");

        String json = out.summary();
        assertThat(json).contains("\"platform\":\"knime\"").contains("\"mock\":true");
        // overview derived from the real input
        assertThat(json).contains("\"recordsAnalyzed\":3").contains("\"columnCount\":3");
        assertThat(json).contains("\"inputFile\":\"export.csv\"");
        // record counts threaded from the caller
        assertThat(json).contains("\"total\":3").contains("\"valid\":3").contains("\"invalid\":0");
        // numeric column stats (amount)
        assertThat(json).contains("\"name\":\"amount\"").contains("\"min\":\"10.5\"")
                .contains("\"max\":\"30\"").contains("\"average\":\"20.1667\"").contains("\"sum\":\"60.5\"");
        // numeric column stats (order_id)
        assertThat(json).contains("\"name\":\"order_id\"").contains("\"min\":\"1\"")
                .contains("\"max\":\"3\"").contains("\"average\":\"2.0000\"");
        // categorical column (customer) with top values
        assertThat(json).contains("\"name\":\"customer\"").contains("\"distinct\":2")
                .contains("\"value\":\"Acme\"").contains("\"count\":2");
        // sales metrics — detected because an amount column is present
        assertThat(json).contains("\"salesMetrics\"").contains("\"totalSales\":\"60.5\"")
                .contains("\"amountColumn\":\"amount\"")
                .contains("\"averageTransactionValue\":\"20.1667\"");

        String csv = new String(out.content(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("section,metric,column,value\r\n");
        assertThat(csv).contains("overview,input_file,,export.csv");
        assertThat(csv).contains("overview,records_analyzed,,3");
        assertThat(csv).contains("record_counts,total,,3");
        assertThat(csv).contains("numeric_column,min,amount,10.5");
        assertThat(csv).contains("numeric_column,max,amount,30");
        assertThat(csv).contains("numeric_column,average,amount,20.1667");
        assertThat(csv).contains("categorical_column,distinct,customer,2");
        assertThat(csv).contains("sales_metrics,total_sales,amount,60.5");
    }

    @Test
    void nonSalesInputHasNoSalesMetrics() {
        byte[] input = ("id,label\nA,foo\nB,bar\nA,baz\n").getBytes(StandardCharsets.UTF_8);

        String json = MockAnalyticsOutputGenerator.generate("ace", input, "export.csv").summary();

        assertThat(json).contains("\"platform\":\"ace\"").contains("\"mock\":true");
        assertThat(json).contains("\"recordsAnalyzed\":3");
        // no amount/quantity columns -> no salesMetrics section
        assertThat(json).doesNotContain("\"salesMetrics\"");
        assertThat(json).doesNotContain("\"groupBySummaries\"");
        // label is categorical
        assertThat(json).contains("\"name\":\"label\"").contains("\"distinct\":3");
    }

    @Test
    void handlesEmptyInputWithoutFakingRows() {
        MockAnalyticsOutputGenerator.Output out =
                MockAnalyticsOutputGenerator.generate("ace", new byte[0], "empty.csv");

        String csv = new String(out.content(), StandardCharsets.UTF_8);
        assertThat(csv).contains("overview,input_file,,empty.csv");
        assertThat(csv).contains("overview,records_analyzed,,0");
        assertThat(csv).contains("overview,column_count,,0");
        assertThat(csv).contains("record_counts,total,,0");
        assertThat(out.summary()).contains("\"mock\":true").contains("\"recordsAnalyzed\":0");
        // never fabricates sales metrics for empty input
        assertThat(out.summary()).doesNotContain("\"salesMetrics\"");
    }

    @Test
    void salesByRegionGroupByComputedWhenColumnsPresent() {
        byte[] input = ("region,amount\nNorth,100\nSouth,200\nNorth,50\n").getBytes(StandardCharsets.UTF_8);

        String json = MockAnalyticsOutputGenerator.generate("tableau", input, "sales.csv").summary();

        // amount + region detected -> sales metrics + group-by region
        assertThat(json).contains("\"totalSales\":\"350");
        assertThat(json).contains("\"groupBySummaries\"");
        assertThat(json).contains("\"groupBy\":\"region\"");
        // North = 100 + 50 = 150, South = 200
        assertThat(json).contains("\"key\":\"North\"").contains("\"sum\":\"150");
        assertThat(json).contains("\"key\":\"South\"").contains("\"sum\":\"200");
    }

    @Test
    void salesGroupsAreOrderedByTotalSalesSoTheFirstProductIsTheTopPerformer() {
        byte[] input = ("region,product,quantity,total_amount\n"
                + "North,Widget,1,10\n"
                + "North,Widget,1,10\n"
                + "South,Gadget,1,500\n"
                + "South,Gizmo,9,30\n").getBytes(StandardCharsets.UTF_8);

        MockAnalyticsOutputGenerator.Output out =
                MockAnalyticsOutputGenerator.generate("knime", input, "export.csv", 4, 4, 0);

        String json = out.summary();
        assertThat(json).contains("\"totalSales\":\"550\"").contains("\"totalQuantity\":\"12\"");
        int gadget = json.indexOf("\"key\":\"Gadget\"");
        int gizmo = json.indexOf("\"key\":\"Gizmo\"");
        int widget = json.indexOf("\"key\":\"Widget\"");
        assertThat(gadget).isPositive();
        assertThat(gadget).isLessThan(gizmo);
        assertThat(gizmo).isLessThan(widget);
    }
}
