package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.InvalidRecord;
import com.datatool.dataservice.domain.ProcessedRecord;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates an XLSX workbook (Apache POI) from a job's processed and invalid
 * records. Three sheets:
 * <ul>
 *   <li><b>Summary</b> — job id, filename and record counts.</li>
 *   <li><b>Valid Records</b> — one row per successfully processed record, using
 *       the configuration's output columns as the header.</li>
 *   <li><b>Invalid Records</b> — row number, joined error messages and the raw
 *       values for each row that failed validation.</li>
 * </ul>
 */
@Service
public class ExcelReportService {

    public byte[] generate(DataProcessingJob job,
                           List<ProcessedRecord> validRecords,
                           List<InvalidRecord> invalidRecords) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            writeSummary(workbook, job);
            writeValidRecords(workbook, job, validRecords);
            writeInvalidRecords(workbook, invalidRecords);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not generate XLSX report: " + e.getMessage(), e);
        }
    }

    private void writeSummary(XSSFWorkbook workbook, DataProcessingJob job) {
        Sheet sheet = workbook.createSheet("Summary");
        row(sheet, 0, "Job ID", job.getJobId());
        row(sheet, 1, "Original filename", job.getOriginalFilename() == null ? "" : job.getOriginalFilename());
        row(sheet, 2, "Status", job.getStatus().name());
        row(sheet, 3, "Total records", String.valueOf(job.getTotalRecords()));
        row(sheet, 4, "Valid records", String.valueOf(job.getValidRecords()));
        row(sheet, 5, "Invalid records", String.valueOf(job.getInvalidRecords()));
    }

    private void writeValidRecords(XSSFWorkbook workbook, DataProcessingJob job, List<ProcessedRecord> records) {
        Sheet sheet = workbook.createSheet("Valid Records");
        List<String> columns = outputColumns(job, records);
        Row header = sheet.createRow(0);
        for (int i = 0; i < columns.size(); i++) {
            header.createCell(i).setCellValue(columns.get(i));
        }
        int rowIndex = 1;
        for (ProcessedRecord record : records) {
            Row row = sheet.createRow(rowIndex++);
            for (int i = 0; i < columns.size(); i++) {
                row.createCell(i).setCellValue(record.getData().getOrDefault(columns.get(i), ""));
            }
        }
    }

    private void writeInvalidRecords(XSSFWorkbook workbook, List<InvalidRecord> records) {
        Sheet sheet = workbook.createSheet("Invalid Records");
        List<String> rawKeys = records.isEmpty()
                ? List.of()
                : new ArrayList<>(records.get(0).getRawData().keySet());
        Row header = sheet.createRow(0);
        header.createCell(0).setCellValue("row_number");
        header.createCell(1).setCellValue("errors");
        for (int i = 0; i < rawKeys.size(); i++) {
            header.createCell(i + 2).setCellValue(rawKeys.get(i));
        }
        int rowIndex = 1;
        for (InvalidRecord record : records) {
            Row row = sheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(record.getRowNumber());
            row.createCell(1).setCellValue(String.join("; ", record.getErrors()));
            for (int i = 0; i < rawKeys.size(); i++) {
                row.createCell(i + 2).setCellValue(record.getRawData().getOrDefault(rawKeys.get(i), ""));
            }
        }
    }

    private List<String> outputColumns(DataProcessingJob job, List<ProcessedRecord> records) {
        if (job.getConfigSnapshot() != null && !job.getConfigSnapshot().outputColumns().isEmpty()) {
            return job.getConfigSnapshot().outputColumns();
        }
        if (!records.isEmpty()) {
            return new ArrayList<>(records.get(0).getData().keySet());
        }
        return List.of();
    }

    private void row(Sheet sheet, int rowIndex, String label, String value) {
        Row row = sheet.createRow(rowIndex);
        row.createCell(0).setCellValue(label);
        row.createCell(1).setCellValue(value == null ? "" : value);
    }
}
