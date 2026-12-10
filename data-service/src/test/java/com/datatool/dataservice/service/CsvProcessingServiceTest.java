package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.ProcessingConfigDefinition;
import com.datatool.dataservice.domain.ValidationRule;
import com.datatool.dataservice.domain.ValidationType;
import com.datatool.dataservice.service.CsvProcessingService.InvalidRow;
import com.datatool.dataservice.service.CsvProcessingService.ProcessedRow;
import com.datatool.dataservice.service.CsvProcessingService.ProcessingResult;
import com.datatool.shared.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link CsvProcessingService}. No Spring context or database:
 * the service is pure logic, so we exercise it directly.
 */
class CsvProcessingServiceTest {

    private final CsvProcessingService service = new CsvProcessingService();

    private static final String CSV = "order_id,amount,customer\n"
            + "1,100.50,Alice\n"
            + "2,,Bob\n"
            + "3,notanumber,Carol\n";

    private ProcessingConfigDefinition sampleConfig() {
        return new ProcessingConfigDefinition(
                List.of("order_id", "amount", "customer"),
                Map.of("order_id", "orderId", "amount", "amount", "customer", "customerName"),
                List.of(
                        new ValidationRule("orderId", ValidationType.NOT_BLANK, null, null, null, null, null),
                        new ValidationRule("amount", ValidationType.DECIMAL, BigDecimal.ZERO, null, null, null, null),
                        new ValidationRule("customerName", ValidationType.NOT_BLANK, null, null, null, null, null)),
                List.of("orderId", "amount", "customerName"));
    }

    @Test
    void processesValidAndInvalidRowsAccordingToConfig() {
        ProcessingResult result = service.process(CSV.getBytes(StandardCharsets.UTF_8), sampleConfig());

        assertThat(result.totalRows()).isEqualTo(3);
        assertThat(result.valid()).hasSize(1);
        assertThat(result.invalid()).hasSize(2);

        ProcessedRow valid = result.valid().get(0);
        assertThat(valid.rowNumber()).isEqualTo(1);
        assertThat(valid.data()).containsEntry("orderId", "1")
                .containsEntry("amount", "100.50")
                .containsEntry("customerName", "Alice");

        InvalidRow firstInvalid = result.invalid().get(0);
        assertThat(firstInvalid.rowNumber()).isEqualTo(2);
        assertThat(firstInvalid.errors()).anyMatch(e -> e.contains("amount"));
        assertThat(firstInvalid.rawData()).containsEntry("amount", "");
    }

    @Test
    void missingRequiredColumnRejectsWholeFile() {
        ProcessingConfigDefinition bad = new ProcessingConfigDefinition(
                List.of("nonexistent_column"),
                Map.of(),
                List.of(),
                List.of());
        assertThatThrownBy(() -> service.process(CSV.getBytes(StandardCharsets.UTF_8), bad))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Missing required CSV columns");
    }

    @Test
    void emptyFileIsRejected() {
        assertThatThrownBy(() -> service.process(new byte[0], sampleConfig()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void headerOnlyFileProducesZeroRows() {
        String headerOnly = "order_id,amount,customer\n";
        ProcessingResult result = service.process(headerOnly.getBytes(StandardCharsets.UTF_8), sampleConfig());
        assertThat(result.totalRows()).isZero();
        assertThat(result.valid()).isEmpty();
        assertThat(result.invalid()).isEmpty();
    }

    @Test
    void validateDefinitionAcceptsValidConfig() {
        service.validateDefinition(sampleConfig()); // no exception expected
    }

    @Test
    void validateDefinitionRejectsValidationOnUnknownOutputColumn() {
        ProcessingConfigDefinition def = new ProcessingConfigDefinition(
                List.of("a"),
                Map.of("a", "out"),
                List.of(new ValidationRule("does_not_exist", ValidationType.NOT_BLANK, null, null, null, null, null)),
                List.of("out"));
        assertThatThrownBy(() -> service.validateDefinition(def))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("unknown output column");
    }

    @Test
    void validateDefinitionRejectsInvalidRegex() {
        ProcessingConfigDefinition def = new ProcessingConfigDefinition(
                List.of("a"),
                Map.of("a", "out"),
                List.of(new ValidationRule("out", ValidationType.REGEX, null, null, null, null, "([a-z")),
                List.of("out"));
        assertThatThrownBy(() -> service.validateDefinition(def))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid regex");
    }

    @Test
    void lengthAndRegexRulesAreApplied() {
        ProcessingConfigDefinition config = new ProcessingConfigDefinition(
                List.of("code"),
                Map.of("code", "code"),
                List.of(new ValidationRule("code", ValidationType.LENGTH, null, null, 3, 5, null),
                        new ValidationRule("code", ValidationType.REGEX, null, null, null, null, "[A-Z]+")),
                List.of("code"));
        String csv = "code\nAB\nABCDEF\nabc\nABC\n";
        ProcessingResult result = service.process(csv.getBytes(StandardCharsets.UTF_8), config);

        // AB -> length < 3 and regex ok => invalid (length)
        // ABCDEF -> length > 5 and regex ok => invalid (length)
        // abc -> length ok but regex fails => invalid (regex)
        // ABC -> length 3 and [A-Z]+ ok => valid
        assertThat(result.valid()).hasSize(1);
        assertThat(result.valid().get(0).data()).containsEntry("code", "ABC");
        assertThat(result.invalid()).hasSize(3);
    }

    @Test
    void dateValidationAcceptsValidDatesAndRejectsInvalidOnes() {
        ProcessingConfigDefinition config = new ProcessingConfigDefinition(
                List.of("sale_date"),
                Map.of("sale_date", "saleDate"),
                List.of(new ValidationRule("saleDate", ValidationType.DATE,
                        null, null, null, null, "yyyy-MM-dd")),
                List.of("saleDate"));
        String csv = "sale_date\n"
                + "2024-01-15\n"   // valid
                + "not-a-date\n"   // invalid (not a date)
                + "2024/02/30\n"   // invalid (wrong separator + impossible day)
                + "2024-13-99\n";  // invalid (impossible month/day)
        ProcessingResult result = service.process(csv.getBytes(StandardCharsets.UTF_8), config);

        assertThat(result.valid()).hasSize(1);
        assertThat(result.valid().get(0).data()).containsEntry("saleDate", "2024-01-15");
        assertThat(result.invalid()).hasSize(3);
        assertThat(result.invalid().get(0).errors())
                .anyMatch(e -> e.contains("date"));
    }

    @Test
    void dateValidationDefaultsToIsoLocalDateWhenPatternBlank() {
        ProcessingConfigDefinition config = new ProcessingConfigDefinition(
                List.of("sale_date"),
                Map.of("sale_date", "saleDate"),
                List.of(new ValidationRule("saleDate", ValidationType.DATE,
                        null, null, null, null, null)),
                List.of("saleDate"));
        String csv = "sale_date\n2024-01-15\n15/01/2024\n";
        ProcessingResult result = service.process(csv.getBytes(StandardCharsets.UTF_8), config);

        assertThat(result.valid()).hasSize(1);
        assertThat(result.invalid()).hasSize(1);
    }

    @Test
    void bomPrefixedCsvHeaderIsHandled() {
        // A UTF-8 BOM (EF BB BF) before the header would, without stripping,
        // make the first required column unreadable and reject the whole file.
        String csv = "order_id,amount,customer\n1,10,Alice\n";
        byte[] body = csv.getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);

        ProcessingResult result = service.process(withBom, sampleConfig());
        assertThat(result.totalRows()).isEqualTo(1);
        assertThat(result.valid()).hasSize(1);
        assertThat(result.valid().get(0).data()).containsEntry("orderId", "1");
    }
}
