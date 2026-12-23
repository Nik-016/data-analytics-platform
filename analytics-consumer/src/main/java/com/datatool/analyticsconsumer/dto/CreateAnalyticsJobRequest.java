package com.datatool.analyticsconsumer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload to create an analytics job. {@code type} defaults to
 * {@code GENERATE_REPORT} when omitted. {@code targetDataJobId} is the
 * data-service job whose records are turned into a report.
 *
 * <p>{@code analysisObjective} and {@code instructions} are optional free-text
 * fields from the Analysis Configuration page; they are forwarded to the
 * platform adapter as execution options and are never required.
 */
public record CreateAnalyticsJobRequest(
        @NotBlank @Size(max = 36) String targetDataJobId,
        @Size(max = 30) String type,
        @Size(max = 200) String analysisObjective,
        @Size(max = 1000) String instructions) {
}
