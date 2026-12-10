package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.InvalidRecord;
import com.datatool.dataservice.domain.ProcessingConfigDefinition;
import com.datatool.dataservice.domain.ProcessedRecord;
import com.datatool.shared.enums.JobStatus;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test for {@link ExcelReportService}: generates a workbook and reads it
 * back with POI to verify the sheet names, headers and row contents.
 */
class ExcelReportServiceTest {

    private final ExcelReportService service = new ExcelReportService();

    @Test
    void generatesXlsxWithSummaryValidAndInvalidSheets() throws Exception {
        ProcessingConfigDefinition config = new ProcessingConfigDefinition(
                List.of("order_id", "amount", "customer"),
                Map.of("order_id", "orderId", "amount", "amount", "customer", "customerName"),
                List.of(),
                List.of("orderId", "amount", "customerName"));
        DataProcessingJob job = new DataProcessingJob("job-123", "sample.csv", null, config, "alice");
        job.setStatus(JobStatus.COMPLETED);
        job.setTotalRecords(3);
        job.setValidRecords(1);
        job.setInvalidRecords(2);

        List<ProcessedRecord> valid = List.of(
                new ProcessedRecord(job, 1,
                        Map.of("orderId", "1", "amount", "100.50", "customerName", "Alice")));
        List<InvalidRecord> invalid = List.of(
                new InvalidRecord(job, 2,
                        Map.of("order_id", "2", "amount", "", "customer", "Bob"),
                        List.of("amount must be a decimal number")),
                new InvalidRecord(job, 3,
                        Map.of("order_id", "3", "amount", "notanumber", "customer", "Carol"),
                        List.of("amount must be a decimal number")));

        byte[] xlsx = service.generate(job, valid, invalid);
        assertThat(xlsx).isNotEmpty();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(3);
            assertThat(wb.getSheetName(0)).isEqualTo("Summary");

            Sheet validSheet = wb.getSheet("Valid Records");
            assertThat(validSheet).isNotNull();
            Row header = validSheet.getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("orderId");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("amount");
            assertThat(header.getCell(2).getStringCellValue()).isEqualTo("customerName");
            Row dataRow = validSheet.getRow(1);
            assertThat(dataRow.getCell(0).getStringCellValue()).isEqualTo("1");
            assertThat(dataRow.getCell(2).getStringCellValue()).isEqualTo("Alice");

            Sheet invalidSheet = wb.getSheet("Invalid Records");
            assertThat(invalidSheet).isNotNull();
            Row invalidHeader = invalidSheet.getRow(0);
            assertThat(invalidHeader.getCell(0).getStringCellValue()).isEqualTo("row_number");
            assertThat(invalidHeader.getCell(1).getStringCellValue()).isEqualTo("errors");
            Row firstInvalid = invalidSheet.getRow(1);
            assertThat(firstInvalid.getCell(0).getNumericCellValue()).isEqualTo(2.0);
            assertThat(firstInvalid.getCell(1).getStringCellValue()).contains("amount");
        }
    }

    @Test
    void emptyJobProducesValidWorkbookWithEmptySheets() throws Exception {
        ProcessingConfigDefinition config = new ProcessingConfigDefinition(
                List.of(), Map.of(), List.of(), List.of());
        DataProcessingJob job = new DataProcessingJob("job-empty", "empty.csv", null, config, "alice");
        job.setStatus(JobStatus.COMPLETED);

        byte[] xlsx = service.generate(job, List.of(), List.of());
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(3);
        }
    }

    @Test
    void headerRowIsStyledBoldAndFrozen() throws Exception {
        ProcessingConfigDefinition config = new ProcessingConfigDefinition(
                List.of("code"), Map.of("code", "code"), List.of(), List.of("code"));
        DataProcessingJob job = new DataProcessingJob("job-fmt", "sample.csv", null, config, "alice");
        job.setStatus(JobStatus.COMPLETED);
        job.setTotalRecords(1);
        job.setValidRecords(1);
        job.setInvalidRecords(0);

        List<ProcessedRecord> valid = List.of(
                new ProcessedRecord(job, 1, Map.of("code", "ABC")));

        byte[] xlsx = service.generate(job, valid, List.of());
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            org.apache.poi.ss.usermodel.Cell headerCell =
                    wb.getSheet("Valid Records").getRow(0).getCell(0);
            assertThat(headerCell.getStringCellValue()).isEqualTo("code");
            // Header is bold ...
            org.apache.poi.ss.usermodel.Font font =
                    wb.getFontAt(headerCell.getCellStyle().getFontIndex());
            assertThat(font.getBold()).isTrue();
            // ... filled ...
            assertThat(headerCell.getCellStyle().getFillPattern())
                    .isEqualTo(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);
            // ... and the header row is frozen.
            assertThat(wb.getSheet("Valid Records").getPaneInformation()).isNotNull();
        }
    }
}
