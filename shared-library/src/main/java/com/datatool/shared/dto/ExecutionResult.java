package com.datatool.shared.dto;

/**
 * Outcome of executing a dataset through a platform adapter's
 * {@code /api/{platform}/executions} endpoint. Carries the output file bytes
 * (when the platform produced a downloadable result) plus the metadata the
 * Analytics Consumer needs to record + serve the result.
 *
 * <p>{@code mock} is {@code true} when the output was generated locally by
 * {@link com.datatool.shared.analytics.MockAnalyticsOutputGenerator} (no real
 * platform call) — the default when the platform is not configured. A mock
 * output is a REAL file (a genuine analysis of the input), never a fake
 * "success" descriptor.
 *
 * <p>When {@code output} is null/empty the platform returned a resource URL
 * instead of a file (e.g. a real Power BI report URL); {@code resourceUrl}
 * carries it and the consumer exposes the link rather than a download.
 */
public record ExecutionResult(
        byte[] output,
        String outputFilename,
        String resourceId,
        String resourceUrl,
        boolean mock,
        String summary) {
}
