package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.InvalidRecord;
import com.datatool.dataservice.domain.ProcessedRecord;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates an XLSX workbook (Apache POI) from a job's processed and invalid
 * records. Three sheets:
 * <ul>
 *   <li><b>Summary</b> — job id, filename, status, owner, timestamps and record
 *       counts (and the error message if the job failed).</li>
 *   <li><b>Valid Records</b> — one row per successfully processed record, using
 *       the configuration's output columns as a bold, white-on-navy header.</li>
 *   <li><b>Invalid Records</b> — row number, joined error messages and the raw
 *       values for each row that failed validation.</li>
 * </ul>
 *
 * <p>Header rows are bold, filled, frozen and the columns auto-sized so the
 * report reads cleanly when opened in Excel / LibreOffice.
 */
@Service
public class ExcelReportService {

    public byte[] generate(DataProcessingJob job,
                           List<ProcessedRecord> validRecords,
                           List<InvalidRecord> invalidRecords) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Styles styles = new Styles(workbook);
            writeSummary(workbook, job, styles);
            writeValidRecords(workbook, job, validRecords, styles);
            writeInvalidRecords(workbook, invalidRecords, styles);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not generate XLSX report: " + e.getMessage(), e);
        }
    }

    private void writeSummary(XSSFWorkbook workbook, DataProcessingJob job, Styles styles) {
        Sheet sheet = workbook.createSheet("Summary");
        int r = 0;
        r = summaryRow(sheet, r++, "Job ID", job.getJobId(), styles);
        r = summaryRow(sheet, r++, "Original filename", job.getOriginalFilename(), styles);
        r = summaryRow(sheet, r++, "Status", job.getStatus() == null ? "" : job.getStatus().name(), styles);
        r = summaryRow(sheet, r++, "Owner", job.getOwnerUsername(), styles);
        r = summaryRow(sheet, r++, "Total records", String.valueOf(job.getTotalRecords()), styles);
        r = summaryRow(sheet, r++, "Valid records", String.valueOf(job.getValidRecords()), styles);
        r = summaryRow(sheet, r++, "Invalid records", String.valueOf(job.getInvalidRecords()), styles);
        r = summaryRow(sheet, r++, "Created at", formatInstant(job.getCreatedAt()), styles);
        r = summaryRow(sheet, r++, "Completed at", formatInstant(job.getCompletedAt()), styles);
        if (job.getErrorMessage() != null && !job.getErrorMessage().isBlank()) {
            summaryRow(sheet, r, "Error", job.getErrorMessage(), styles);
        }
        sheet.setColumnWidth(0, 22 * 256);
        sheet.setColumnWidth(1, 60 * 256);
    }

    private int summaryRow(Sheet sheet, int rowIndex, String label, String value, Styles styles) {
        Row row = sheet.createRow(rowIndex);
        org.apache.poi.ss.usermodel.Cell labelCell = row.createCell(0);
        labelCell.setCellValue(label);
        labelCell.setCellStyle(styles.labelStyle);
        org.apache.poi.ss.usermodel.Cell valueCell = row.createCell(1);
        valueCell.setCellValue(value == null ? "" : value);
        return rowIndex + 1;
    }

    private void writeValidRecords(XSSFWorkbook workbook, DataProcessingJob job,
                                   List<ProcessedRecord> records, Styles styles) {
        Sheet sheet = workbook.createSheet("Valid Records");
        List<String> columns = outputColumns(job, records);
        Row header = sheet.createRow(0);
        for (int i = 0; i < columns.size(); i++) {
            org.apache.poi.ss.usermodel.Cell cell = header.createCell(i);
            cell.setCellValue(columns.get(i));
            cell.setCellStyle(styles.headerStyle);
        }
        int rowIndex = 1;
        for (ProcessedRecord record : records) {
            Row row = sheet.createRow(rowIndex++);
            for (int i = 0; i < columns.size(); i++) {
                row.createCell(i).setCellValue(record.getData().getOrDefault(columns.get(i), ""));
            }
        }
        autoSize(sheet, columns.size());
        sheet.createFreezePane(0, 1);
    }

    private void writeInvalidRecords(XSSFWorkbook workbook, List<InvalidRecord> records, Styles styles) {
        Sheet sheet = workbook.createSheet("Invalid Records");
        List<String> rawKeys = records.isEmpty()
                ? List.of()
                : new ArrayList<>(records.get(0).getRawData().keySet());
        Row header = sheet.createRow(0);
        applyHeader(header.createCell(0), "row_number", styles);
        applyHeader(header.createCell(1), "errors", styles);
        for (int i = 0; i < rawKeys.size(); i++) {
            applyHeader(header.createCell(i + 2), rawKeys.get(i), styles);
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
        autoSize(sheet, rawKeys.size() + 2);
        sheet.createFreezePane(0, 1);
    }

    private void applyHeader(org.apache.poi.ss.usermodel.Cell cell, String text, Styles styles) {
        cell.setCellValue(text);
        cell.setCellStyle(styles.headerStyle);
    }

    private void autoSize(Sheet sheet, int columns) {
        for (int i = 0; i < columns; i++) {
            sheet.autoSizeColumn(i);
            // autoSize can under-size wide text and over-size noisy data; clamp.
            int w = sheet.getColumnWidth(i);
            sheet.setColumnWidth(i, Math.min(Math.max(w, 12 * 256), 60 * 256));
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

    private String formatInstant(Instant instant) {
        return instant == null ? "" : instant.toString();
    }

    /** Cell styles created once per workbook. */
    private static class Styles {
        final XSSFCellStyle headerStyle;
        final XSSFCellStyle labelStyle;

        Styles(XSSFWorkbook workbook) {
            XSSFFont headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(new XSSFColor(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF}, null));

            headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(
                    new XSSFColor(new byte[]{(byte) 0x1E, (byte) 0x29, (byte) 0x3B}, null));
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            XSSFFont labelFont = workbook.createFont();
            labelFont.setBold(true);
            labelStyle = workbook.createCellStyle();
            labelStyle.setFont(labelFont);
        }
    }
}
