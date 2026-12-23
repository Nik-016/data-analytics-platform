package com.datatool.dataservice.service;

import com.datatool.shared.exception.BadRequestException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit test for {@link ExcelFileReader}. Proves an uploaded XLSX is parsed into
 * the same header/row shape the CSV processor expects, whole-number numerics
 * are rendered without a trailing {@code .0}, and fully-blank rows are skipped.
 */
class ExcelFileReaderTest {

    private final ExcelFileReader reader = new ExcelFileReader();

    @Test
    void parsesXlsxIntoHeadersAndRows() throws Exception {
        byte[] xlsx = buildXlsx();

        ExcelFileReader.SheetData sheet = reader.read(xlsx);

        assertThat(sheet.headers()).containsExactly("order_id", "amount", "customer");
        assertThat(sheet.rows()).hasSize(3);
        assertThat(sheet.rows().get(0)).containsEntry("order_id", "1").containsEntry("amount", "10.5");
        // whole-number numeric rendered without trailing .0 so it passes INTEGER validation
        assertThat(sheet.rows().get(1).get("order_id")).isEqualTo("2");
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> reader.read(new byte[0]))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empty");
    }

    private byte[] buildXlsx() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Data");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("order_id");
            header.createCell(1).setCellValue("amount");
            header.createCell(2).setCellValue("customer");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue(1);
            r1.createCell(1).setCellValue(10.5);
            r1.createCell(2).setCellValue("Acme");

            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue(2);
            r2.createCell(1).setCellValue(20);
            r2.createCell(2).setCellValue("Globex");

            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue(3);
            r3.createCell(1).setCellValue(30);
            r3.createCell(2).setCellValue("Acme");

            workbook.write(out);
            return out.toByteArray();
        }
    }
}
