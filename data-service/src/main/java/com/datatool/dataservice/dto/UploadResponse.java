package com.datatool.dataservice.dto;

import java.time.Instant;
import java.util.List;

/**
 * Summary returned immediately after an upload. The job is processed
 * synchronously in Phase 2, so the stats and the invalid rows are available
 * right away.
 */
public record UploadResponse(
        String jobId,
        String originalFilename,
        String status,
        int totalRecords,
        int validRecords,
        int invalidRecords,
        Instant createdAt,
        Instant completedAt,
        List<InvalidRecordResponse> invalidRows) {
}
