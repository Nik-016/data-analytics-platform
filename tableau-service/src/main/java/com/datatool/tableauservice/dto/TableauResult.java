package com.datatool.tableauservice.dto;

/**
 * Result of a Tableau dashboard publish/status operation. {@code status} is one
 * of {@code COMPLETED/RUNNING/FAILED}. {@code viewUrl} is the actual dashboard
 * view URL retrieved from the Tableau REST API (null in mock mode or until
 * available). {@code mock=true} means Tableau was not called.
 */
public record TableauResult(String executionId, String status, boolean mock,
                            String viewUrl, String datasourceId, String rawResponse, String detail) {
}
