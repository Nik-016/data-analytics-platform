package com.demo.data.service;

import com.demo.data.dto.ProcessingConfig;
import com.demo.data.dto.ProcessingConfig.ColumnConfig;
import com.demo.data.entity.DataRecord;
import com.demo.data.exception.ApiException;
import com.demo.data.repository.DataRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CsvProcessingService (no Spring context, no DB).
 * The DataRecordRepository is mocked: saveAll returns whatever it was given.
 */
@ExtendWith(MockitoExtension.class)
class CsvProcessingServiceTest {

    @Mock
    private DataRecordRepository recordRepo;

    @InjectMocks
    private CsvProcessingService service;

    private ProcessingConfig config(boolean requireTotal) {
        return new ProcessingConfig(
                "test",
                List.of(
                        new ColumnConfig("region", "region", "string", true),
                        new ColumnConfig("product", "product", "string", true),
                        new ColumnConfig("quantity", "quantity", "integer", true),
                        new ColumnConfig("total_amount", "totalAmount", "double", requireTotal)),
                "totalAmount");
    }

    @Test
    void process_parsesRowsAndAppliesRenamesAndTypes() {
        when(recordRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        String csv = "region,product,quantity,total_amount\n"
                + "North,Laptop,2,1999.98\n"
                + "South,Desk,1,250.00\n";

        List<DataRecord> result = service.process(
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)),
                config(true), 1L);

        assertEquals(2, result.size());
        DataRecord first = result.get(0);
        assertEquals(1L, first.getJobId());
        assertEquals("North", first.getRegion());
        assertEquals("Laptop", first.getProduct());
        assertEquals(2, first.getQuantity());
        assertEquals(1999.98, first.getTotalAmount());
    }

    @Test
    void process_missingRequiredColumnInCsv_throws() {
        // config requires "total_amount" but the CSV has no such header
        String csv = "region,product,quantity\nNorth,Laptop,2\n";

        ApiException ex = assertThrows(ApiException.class, () ->
                service.process(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)),
                        config(true), 1L));
        assertEquals("CSV is missing required column: total_amount", ex.getMessage());
    }
}
