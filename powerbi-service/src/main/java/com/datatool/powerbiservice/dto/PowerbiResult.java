package com.datatool.powerbiservice.dto;

/**
 * Result of a Power BI publish/status operation. {@code status} is one of
 * {@code COMPLETED/RUNNING/FAILED}. {@code reportUrl} is the actual Power BI
 * report URL retrieved from the Power BI REST API (null in mock mode or until
 * available). {@code mock=true} means Power BI was not called.
 */
public record PowerbiResult(String executionId, String status, boolean mock,
                            String reportUrl, String datasetId, String rawResponse, String detail) {
}
