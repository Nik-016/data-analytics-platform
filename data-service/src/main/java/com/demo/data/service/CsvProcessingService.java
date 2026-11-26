package com.demo.data.service;

import com.demo.data.dto.ProcessingConfig;
import com.demo.data.dto.ProcessingConfig.ColumnConfig;
import com.demo.data.entity.DataRecord;
import com.demo.data.exception.ApiException;
import com.demo.data.repository.DataRecordRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Parses an uploaded CSV with Apache Commons CSV and turns each row into a
 * DataRecord, applying the ProcessingConfig:
 *   - keep only the configured source columns (rename to target)
 *   - parse values to the configured type
 *   - enforce required fields
 * Records are persisted and returned so JobService can compute totals / Excel.
 */
@Service
public class CsvProcessingService {

    private final DataRecordRepository recordRepo;

    public CsvProcessingService(DataRecordRepository recordRepo) {
        this.recordRepo = recordRepo;
    }

    /**
     * @return the persisted DataRecords for this job
     */
    public List<DataRecord> process(InputStream csv, ProcessingConfig config, Long jobId) {
        List<DataRecord> records = new ArrayList<>();
        try (Reader reader = new InputStreamReader(csv, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .build()
                     .parse(reader)) {

            Map<String, Integer> headerMap = parser.getHeaderMap();

            for (CSVRecord row : parser) {
                DataRecord rec = new DataRecord();
                rec.setJobId(jobId);

                for (ColumnConfig col : config.columns()) {
                    if (!headerMap.containsKey(col.source())) {
                        if (col.required()) {
                            throw new ApiException("CSV is missing required column: " + col.source());
                        }
                        continue;            // optional column absent in this file
                    }
                    String raw = row.get(col.source());
                    if (raw == null || raw.isBlank()) {
                        if (col.required()) {
                            throw new ApiException("Row " + (row.getRecordNumber())
                                    + ": missing required value for " + col.source());
                        }
                        continue;
                    }
                    apply(rec, col, raw.trim());
                }
                records.add(rec);
            }
        } catch (IOException e) {
            throw new ApiException("Failed to read CSV: " + e.getMessage());
        }
        recordRepo.saveAll(records);
        return records;
    }

    /** Map a typed value onto the matching entity field by target name. */
    private void apply(DataRecord rec, ColumnConfig col, String raw) {
        try {
            switch (col.target()) {
                case "region"      -> rec.setRegion(raw);
                case "product"     -> rec.setProduct(raw);
                case "category"    -> rec.setCategory(raw);
                case "customer"    -> rec.setCustomer(raw);
                case "saleDate"    -> rec.setSaleDate(raw);
                case "quantity"    -> rec.setQuantity(Integer.parseInt(raw));
                case "unitPrice"   -> rec.setUnitPrice(Double.parseDouble(raw));
                case "totalAmount" -> rec.setTotalAmount(Double.parseDouble(raw));
                default -> { /* unknown target column -> ignore */ }
            }
        } catch (NumberFormatException e) {
            throw new ApiException("Row has a non-numeric value for " + col.source()
                    + " (expected " + col.type() + "): " + raw);
        }
    }
}
