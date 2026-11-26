package com.demo.data.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Body for the internal PUT /api/data/jobs/{id}/status endpoint, called by the
 * analytics-consumer-service after it has downloaded + analyzed the Excel file.
 *
 *   status  = "COMPLETED" or "FAILED"
 *   summary = free text, e.g. "100 rows, total 5400.00"
 */
public record StatusUpdateRequest(
        @NotBlank(message = "status is required") String status,
        String summary) {
}
