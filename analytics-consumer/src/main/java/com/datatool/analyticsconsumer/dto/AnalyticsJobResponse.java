package com.datatool.analyticsconsumer.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/**
 * Public representation of an analytics job. {@code status} is an
 * {@code AnalyticsJobStatus} name. {@code result} is generic JSON (a
 * {@link com.datatool.shared.dto.ReportResponse} for {@code GENERATE_REPORT}, an
 * {@link com.datatool.shared.dto.IntegrationResult} plus output metadata for
 * {@code PUSH_TO_*}). The {@code output*} fields describe the stored output file
 * (if any); they are absent for push platforms that produce no file output.
 */
public record AnalyticsJobResponse(
        String jobId,
        String type,
        String targetDataJobId,
        String platform,
        String status,
        String externalExecutionId,
        String outputLocation,
        String outputFilename,
        Long outputSize,
        String ownerUsername,
        JsonNode result,
        String errorMessage,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt) {
}
