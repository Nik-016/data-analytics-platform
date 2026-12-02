package com.datatool.shared.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Request to push a dataset (a data-processing job, and optionally a specific
 * generated report) into an integration platform. Used by the four Phase 4
 * integration services (KNIME / Power BI / Tableau / ACE) and forwarded by the
 * analytics-consumer when it dispatches a {@code PUSH_TO_*} analytics job.
 */
public record CreateIntegrationJobRequest(
        @NotBlank @Size(max = 36) String targetDataJobId,
        @Size(max = 36) String reportId,
        Map<String, String> options) {
}
