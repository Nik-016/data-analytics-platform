package com.demo.data.service;

import com.demo.data.config.StorageProps;
import com.demo.data.entity.DataRecord;
import com.demo.data.exception.ApiException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Writes the processed DataRecords to a .xlsx file using Apache POI, into the
 * local storage folder. Returns the file name (e.g. "job-1.xlsx"); SftpService
 * then uploads it to the SFTP container.
 */
@Service
public class ExcelService {

    private static final String[] COLUMNS =
            {"region", "product", "category", "quantity", "unitPrice", "totalAmount", "saleDate", "customer"};

    private final StorageProps storage;

    public ExcelService(StorageProps storage) {
        this.storage = storage;
    }

    /** @return the generated .xlsx file name */
    public String generate(Long jobId, List<DataRecord> records) {
        Path dir = Paths.get(storage.localDir());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new ApiException("Cannot create storage dir: " + e.getMessage());
        }

        String fileName = "job-" + jobId + ".xlsx";
        Path target = dir.resolve(fileName);

        try (Workbook wb = new XSSFWorkbook();
             FileOutputStream out = new FileOutputStream(target.toFile())) {

            Sheet sheet = wb.createSheet("Data");
            Row header = sheet.createRow(0);
            for (int i = 0; i < COLUMNS.length; i++) {
                header.createCell(i).setCellValue(COLUMNS[i]);
            }

            int rowIdx = 1;
            for (DataRecord r : records) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(s(r.getRegion()));
                row.createCell(1).setCellValue(s(r.getProduct()));
                row.createCell(2).setCellValue(s(r.getCategory()));
                row.createCell(3).setCellValue(r.getQuantity() != null ? r.getQuantity() : 0);
                row.createCell(4).setCellValue(r.getUnitPrice() != null ? r.getUnitPrice() : 0.0);
                row.createCell(5).setCellValue(r.getTotalAmount() != null ? r.getTotalAmount() : 0.0);
                row.createCell(6).setCellValue(s(r.getSaleDate()));
                row.createCell(7).setCellValue(s(r.getCustomer()));
            }
            wb.write(out);
        } catch (IOException e) {
            throw new ApiException("Failed to write Excel: " + e.getMessage());
        }
        return fileName;
    }

    private String s(String v) {
        return v == null ? "" : v;
    }
}
