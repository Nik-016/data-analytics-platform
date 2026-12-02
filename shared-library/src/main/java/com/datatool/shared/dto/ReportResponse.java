package com.datatool.shared.dto;

import java.time.Instant;

/**
 * Inter-service contract describing a generated XLSX report. Produced by
 * data-service ({@code POST /api/data/jobs/{jobId}/reports}) and consumed by
 * analytics-consumer, which stores it as the result of an analytics job.
 *
 * <p>{@code location} is {@code "SFTP"} when the report was uploaded to the
 * SFTP server, or {@code "LOCAL"} when written to the local fallback directory
 * (used in development and tests when SFTP is disabled).
 */
public record ReportResponse(
        Long id,
        String jobId,
        String filename,
        String location,
        String path,
        int validRecordCount,
        int invalidRecordCount,
        long fileSize,
        String ownerUsername,
        Instant createdAt) {
}
