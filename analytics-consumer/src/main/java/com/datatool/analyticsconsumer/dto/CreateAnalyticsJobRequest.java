package com.datatool.analyticsconsumer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload to create an analytics job. {@code type} defaults to
 * {@code GENERATE_REPORT} when omitted. {@code targetDataJobId} is the
 * data-service job whose records are turned into a report.
 */
public record CreateAnalyticsJobRequest(
        @NotBlank @Size(max = 36) String targetDataJobId,
        @Size(max = 30) String type) {
}
