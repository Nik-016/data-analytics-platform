package com.datatool.analyticsconsumer.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/**
 * Public representation of an analytics job. {@code result} is generic JSON
 * (a {@link JsonNode}) because its shape depends on the job type: a
 * {@code ReportResponse} for {@code GENERATE_REPORT} jobs, or an
 * {@code IntegrationResult} for {@code PUSH_TO_*} jobs.
 *
 * <p>The {@code outputFilename}/{@code outputLocation}/{@code hasOutput} fields
 * say whether a downloadable output file was produced and stored on the
 * consumer; {@code resourceUrl} carries a platform dashboard link when the
 * platform returned a URL instead of a file; {@code mockResult} is true when
 * the result was generated in mock mode (no real platform call).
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
        Instant completedAt,
        String outputFilename,
        String outputLocation,
        String exportLocation,
        String exportPath,
        String exportFilename,
        String resourceUrl,
        Boolean mockResult,
        boolean hasOutput) {
}
