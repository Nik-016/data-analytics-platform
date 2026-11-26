package com.demo.data.dto;

import java.util.List;

/**
 * In-memory model of one entry in processing-config.json.
 *
 *   columns          -> which source CSV columns to keep, how to rename them,
 *                       their type, and whether they're required
 *   numericTotalColumn -> the target column the analytics consumer should sum
 *                         for its summary (e.g. "totalAmount")
 *
 * ColumnConfig is a nested record: source name in the CSV, target name in the
 * entity/Excel, type for parsing/validation, required flag.
 */
public record ProcessingConfig(
        String description,
        List<ColumnConfig> columns,
        String numericTotalColumn) {

    public record ColumnConfig(String source, String target, String type, boolean required) {
    }
}
