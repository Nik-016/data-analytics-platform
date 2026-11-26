package com.demo.analytics.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Reads a .xlsx produced by data-service and computes a simple summary:
 *   - number of data rows (excludes the header)
 *   - sum of the "totalAmount" column
 * Returns a one-line string the consumer sends back as the job summary.
 */
@Service
public class AnalyticsService {

    private static final String TOTAL_COLUMN = "totalAmount";

    public String summarize(Path excelFile) {
        try (Workbook wb = WorkbookFactory.create(excelFile.toFile())) {
            Sheet sheet = wb.getSheetAt(0);
            int totalCol = findColumn(sheet.getRow(0), TOTAL_COLUMN);

            int rowCount = sheet.getLastRowNum();          // row 0 is the header
            double total = 0.0;
            if (totalCol >= 0) {
                for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                    Row row = sheet.getRow(r);
                    if (row == null) continue;
                    Cell cell = row.getCell(totalCol);
                    if (cell != null && cell.getCellType() == CellType.NUMERIC) {
                        total += cell.getNumericCellValue();
                    }
                }
            }
            return rowCount + " rows, total " + String.format("%.2f", total);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read Excel: " + e.getMessage(), e);
        }
    }

    private int findColumn(Row header, String name) {
        if (header == null) return -1;
        for (Cell c : header) {
            if (c.getCellType() == CellType.STRING
                    && name.equalsIgnoreCase(c.getStringCellValue())) {
                return c.getColumnIndex();
            }
        }
        return -1;
    }
}
