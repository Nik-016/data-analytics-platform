package com.datatool.dataservice.service;

import com.datatool.shared.exception.BadRequestException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads an uploaded XLSX file into the same header/row shape the CSV processor
 * uses, so {@link CsvProcessingService#processRecords} can validate and
 * transform Excel data with no duplicated logic.
 *
 * <p>The first sheet is used; the first row is the header. Numeric cells that
 * are whole numbers are rendered without a trailing {@code .0} so they pass
 * INTEGER/DECIMAL validation the same way CSV values do. Fully-blank rows are
 * skipped (mirroring the CSV empty-line behaviour).
 */
@Service
public class ExcelFileReader {

    /** Parsed sheet: the header names (in order) and the raw data rows. */
    public record SheetData(List<String> headers, List<Map<String, String>> rows) {
    }

    public SheetData read(byte[] xlsxBytes) {
        if (xlsxBytes == null || xlsxBytes.length == 0) {
            throw new BadRequestException("Excel file is empty");
        }
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getPhysicalNumberOfRows() == 0) {
                throw new BadRequestException("Excel file has no header row");
            }
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new BadRequestException("Excel file has no header row");
            }
            int lastCol = headerRow.getLastCellNum(); // exclusive
            List<String> headers = new ArrayList<>();
            for (int c = 0; c < lastCol; c++) {
                Cell cell = headerRow.getCell(c);
                String name = cell == null ? "" : stringValue(cell);
                headers.add(name == null ? "" : name.trim());
            }

            List<Map<String, String>> rows = new ArrayList<>();
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, String> raw = new LinkedHashMap<>();
                boolean anyValue = false;
                for (int c = 0; c < headers.size(); c++) {
                    Cell cell = c < row.getLastCellNum() ? row.getCell(c) : null;
                    String value = cell == null ? "" : stringValue(cell);
                    if (value != null && !value.isBlank()) {
                        anyValue = true;
                    }
                    raw.put(headers.get(c), value == null ? "" : value);
                }
                if (anyValue) {
                    rows.add(raw);
                }
            }
            return new SheetData(headers, rows);
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Could not parse Excel file: " + e.getMessage());
        }
    }

    private String stringValue(Cell cell) {
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                double d = cell.getNumericCellValue();
                if (Double.isFinite(d) && d == Math.floor(d)) {
                    yield String.valueOf((long) d);
                }
                yield String.valueOf(d);
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> {
                try {
                    yield cell.getStringCellValue();
                } catch (Exception ignored) {
                    try {
                        yield String.valueOf(cell.getNumericCellValue());
                    } catch (Exception ignored2) {
                        yield "";
                    }
                }
            }
            default -> "";
        };
    }
}
