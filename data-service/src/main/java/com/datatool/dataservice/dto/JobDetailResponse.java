package com.datatool.dataservice.dto;

import com.datatool.dataservice.domain.ProcessingConfigDefinition;
import java.time.Instant;
import java.util.List;

/** Full detail of one job, including invalid rows and a sample of valid ones. */
public record JobDetailResponse(
        String jobId,
        String originalFilename,
        String status,
        String ownerUsername,
        int totalRecords,
        int validRecords,
        int invalidRecords,
        Instant createdAt,
        Instant completedAt,
        String errorMessage,
        ProcessingConfigDefinition configSnapshot,
        List<InvalidRecordResponse> invalidRows,
        List<ProcessedRecordResponse> sampleValidRecords) {
}
