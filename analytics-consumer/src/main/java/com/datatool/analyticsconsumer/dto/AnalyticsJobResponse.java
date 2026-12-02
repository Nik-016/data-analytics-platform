package com.datatool.analyticsconsumer.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/**
 * Public representation of an analytics job. {@code result} is generic JSON
 * (a {@link JsonNode}) because its shape depends on the job type: a
 * {@code ReportResponse} for {@code GENERATE_REPORT} jobs, or an
 * {@code IntegrationResult} for {@code PUSH_TO_*} jobs.
 */
public record AnalyticsJobResponse(
        String jobId,
        String type,
        String targetDataJobId,
        String status,
        String ownerUsername,
        JsonNode result,
        String errorMessage,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt) {
}
