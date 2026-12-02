package com.datatool.dataservice.domain;

import java.util.List;
import java.util.Map;

/**
 * A complete JSON processing configuration. This is the document the user
 * provides (inline) or saves (named) and selects when uploading a CSV.
 *
 * <p>Processing flow:
 * <ol>
 *   <li>Every name in {@code requiredColumns} must be present in the CSV header
 *       or the upload is rejected with a 400 (the file cannot be processed).</li>
 *   <li>For each row, {@code columnMappings} (csvColumn -> outputColumn) builds
 *       the output record.</li>
 *   <li>Each {@code validations} rule is checked against the output value;
 *       failing rows become invalid records (not a job failure).</li>
 *   <li>{@code outputColumns} defines the ordered output column names; if empty,
 *       the mapping values are used in iteration order.</li>
 * </ol>
 */
public record ProcessingConfigDefinition(
        List<String> requiredColumns,
        Map<String, String> columnMappings,
        List<ValidationRule> validations,
        List<String> outputColumns) {

    /** Defensive defaults so a partially-specified config still works. */
    public ProcessingConfigDefinition {
        requiredColumns = requiredColumns == null ? List.of() : requiredColumns;
        columnMappings = columnMappings == null ? Map.of() : columnMappings;
        validations = validations == null ? List.of() : validations;
        outputColumns = outputColumns == null ? List.of() : outputColumns;
    }
}
