package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.ProcessingConfigDefinition;
import com.datatool.dataservice.domain.ValidationRule;
import com.datatool.dataservice.domain.ValidationType;
import com.datatool.shared.exception.BadRequestException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure CSV processing logic: parse, transform and validate. Has no database
 * dependency, which keeps it easy to unit-test.
 *
 * <p>Processing steps for a {@link ProcessingConfigDefinition}:
 * <ol>
 *   <li>Parse the CSV (RFC 4180); the first record is the header.</li>
 *   <li>Reject the file (400) if any {@code requiredColumns} name is absent
 *       from the header, or if the file is empty/unparseable.</li>
 *   <li>For each data row, build the output record via {@code columnMappings}
 *       (csvColumn -> outputColumn) and run each {@code validations} rule.</li>
 *   <li>Rows with no errors become {@link ProcessedRow}; rows with errors
 *       become {@link InvalidRow} carrying the raw values and the messages.</li>
 * </ol>
 */
@Service
public class CsvProcessingService {

    /** Outcome of processing one CSV against one configuration. */
    public record ProcessingResult(int totalRows, List<ProcessedRow> valid, List<InvalidRow> invalid) {
    }

    /** A successfully transformed row. */
    public record ProcessedRow(int rowNumber, Map<String, String> data) {
    }

    /** A row that failed validation, with the original values and the errors. */
    public record InvalidRow(int rowNumber, Map<String, String> rawData, List<String> errors) {
    }

    private static final CSVFormat CSV_FORMAT = CSVFormat.RFC4180.builder()
            .setIgnoreEmptyLines(true)
            .setTrim(false) // we trim explicitly so raw data keeps original spacing
            .build();

    /**
     * Validate the structure of a configuration (not the data). Called when a
     * config is saved and when an inline config is supplied with an upload.
     */
    public void validateDefinition(ProcessingConfigDefinition def) {
        if (def == null) {
            throw new BadRequestException("Processing configuration is required");
        }
        Set<String> outputCols = def.outputColumns().isEmpty()
                ? new HashSet<>(def.columnMappings().values())
                : new HashSet<>(def.outputColumns());
        if (outputCols.isEmpty()) {
            throw new BadRequestException(
                    "Configuration must define at least one column mapping or output column");
        }
        for (ValidationRule rule : def.validations()) {
            if (rule.column() == null || rule.column().isBlank()) {
                throw new BadRequestException("Each validation rule must specify a column");
            }
            if (!outputCols.contains(rule.column())) {
                throw new BadRequestException(
                        "Validation rule references unknown output column: " + rule.column());
            }
            if (rule.type() == null) {
                throw new BadRequestException("Validation rule for '" + rule.column() + "' has no type");
            }
            if (rule.type() == ValidationType.REGEX) {
                if (rule.pattern() == null || rule.pattern().isBlank()) {
                    throw new BadRequestException(
                            "REGEX rule for '" + rule.column() + "' needs a pattern");
                }
                try {
                    Pattern.compile(rule.pattern());
                } catch (Exception e) {
                    throw new BadRequestException(
                            "Invalid regex for '" + rule.column() + "': " + e.getMessage());
                }
            }
            if (rule.type() == ValidationType.DATE) {
                String fmt = (rule.pattern() == null || rule.pattern().isBlank())
                        ? "yyyy-MM-dd" : rule.pattern();
                try {
                    DateTimeFormatter.ofPattern(fmt);
                } catch (Exception e) {
                    throw new BadRequestException(
                            "Invalid date format for '" + rule.column() + "': " + e.getMessage());
                }
            }
        }
    }

    /**
     * Parse and process the CSV bytes against the configuration. Throws
     * {@link BadRequestException} for empty files, unparseable CSV or missing
     * required columns (these are client errors, not job failures).
     */
    public ProcessingResult process(byte[] csvBytes, ProcessingConfigDefinition config) {
        if (csvBytes == null || csvBytes.length == 0) {
            throw new BadRequestException("CSV file is empty");
        }
        List<CSVRecord> records;
        try (Reader reader = new InputStreamReader(new ByteArrayInputStream(csvBytes), StandardCharsets.UTF_8);
             CSVParser parser = new CSVParser(reader, CSV_FORMAT)) {
            records = parser.getRecords();
        } catch (Exception e) {
            throw new BadRequestException("Could not parse CSV: " + e.getMessage());
        }
        if (records.isEmpty()) {
            throw new BadRequestException("CSV file has no header row");
        }

        CSVRecord headerRecord = records.get(0);
        List<String> headers = new ArrayList<>();
        for (int i = 0; i < headerRecord.size(); i++) {
            String h = headerRecord.get(i);
            // Strip a leading UTF-8 BOM (U+FEFF) that some editors prepend; without
            // this the first required column never matches and the upload is rejected.
            if (i == 0 && h != null && !h.isEmpty() && h.charAt(0) == '\uFEFF') {
                h = h.substring(1);
            }
            headers.add(h);
        }

        List<String> missing = new ArrayList<>();
        for (String required : config.requiredColumns()) {
            if (!headers.contains(required)) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            throw new BadRequestException("Missing required CSV columns: " + missing);
        }

        List<ProcessedRow> valid = new ArrayList<>();
        List<InvalidRow> invalid = new ArrayList<>();
        int rowNumber = 0;
        for (int r = 1; r < records.size(); r++) {
            CSVRecord rec = records.get(r);
            rowNumber++;
            // Skip truly empty lines (Commons CSV may emit 1-column empty records).
            if (rec.size() == 1 && rec.get(0).isBlank()) {
                continue;
            }
            Map<String, String> raw = toRawMap(rec, headers);
            Map<String, String> output = transform(raw, config);
            List<String> errors = validateRow(output, config.validations());
            if (errors.isEmpty()) {
                valid.add(new ProcessedRow(rowNumber, output));
            } else {
                invalid.add(new InvalidRow(rowNumber, raw, errors));
            }
        }
        return new ProcessingResult(rowNumber, valid, invalid);
    }

    private Map<String, String> toRawMap(CSVRecord rec, List<String> headers) {
        Map<String, String> raw = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String value = i < rec.size() ? rec.get(i) : "";
            raw.put(headers.get(i), value == null ? "" : value);
        }
        return raw;
    }

    private Map<String, String> transform(Map<String, String> raw, ProcessingConfigDefinition config) {
        Map<String, String> output = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : config.columnMappings().entrySet()) {
            String csvCol = entry.getKey();
            String outCol = entry.getValue();
            String value = raw.containsKey(csvCol) ? raw.get(csvCol) : "";
            output.put(outCol, value == null ? "" : value.trim());
        }
        return output;
    }

    private List<String> validateRow(Map<String, String> output, List<ValidationRule> rules) {
        List<String> errors = new ArrayList<>();
        for (ValidationRule rule : rules) {
            String col = rule.column();
            String value = output.getOrDefault(col, "");
            switch (rule.type()) {
                case NOT_BLANK -> {
                    if (value.isBlank()) {
                        errors.add(col + " must not be blank");
                    }
                }
                case DECIMAL -> {
                    BigDecimal n = parseDecimal(value);
                    if (n == null) {
                        errors.add(col + " must be a decimal number");
                    } else {
                        if (rule.min() != null && n.compareTo(rule.min()) < 0) {
                            errors.add(col + " must be >= " + rule.min());
                        }
                        if (rule.max() != null && n.compareTo(rule.max()) > 0) {
                            errors.add(col + " must be <= " + rule.max());
                        }
                    }
                }
                case INTEGER -> {
                    if (!isInteger(value)) {
                        errors.add(col + " must be an integer");
                    } else {
                        BigDecimal n = new BigDecimal(value.trim());
                        if (rule.min() != null && n.compareTo(rule.min()) < 0) {
                            errors.add(col + " must be >= " + rule.min());
                        }
                        if (rule.max() != null && n.compareTo(rule.max()) > 0) {
                            errors.add(col + " must be <= " + rule.max());
                        }
                    }
                }
                case MIN -> {
                    BigDecimal n = parseDecimal(value);
                    if (n == null) {
                        errors.add(col + " must be a number");
                    } else if (rule.min() != null && n.compareTo(rule.min()) < 0) {
                        errors.add(col + " must be >= " + rule.min());
                    }
                }
                case MAX -> {
                    BigDecimal n = parseDecimal(value);
                    if (n == null) {
                        errors.add(col + " must be a number");
                    } else if (rule.max() != null && n.compareTo(rule.max()) > 0) {
                        errors.add(col + " must be <= " + rule.max());
                    }
                }
                case LENGTH -> {
                    int len = value.length();
                    if (rule.minLength() != null && len < rule.minLength()) {
                        errors.add(col + " length must be >= " + rule.minLength());
                    }
                    if (rule.maxLength() != null && len > rule.maxLength()) {
                        errors.add(col + " length must be <= " + rule.maxLength());
                    }
                }
                case REGEX -> {
                    if (!Pattern.matches(rule.pattern(), value)) {
                        errors.add(col + " does not match the required pattern");
                    }
                }
                case DATE -> {
                    String fmt = (rule.pattern() == null || rule.pattern().isBlank())
                            ? "yyyy-MM-dd" : rule.pattern();
                    if (!isDate(value, fmt)) {
                        errors.add(col + " must be a date matching " + fmt);
                    }
                }
            }
        }
        return errors;
    }

    private BigDecimal parseDecimal(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isInteger(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            Integer.parseInt(value.trim());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean isDate(String value, String pattern) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            LocalDate.parse(value.trim(), DateTimeFormatter.ofPattern(pattern));
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
