package com.datatool.aceservice.dto;

/**
 * Result of an ACE calculation-pipeline operation. {@code status} is one of
 * {@code RUNNING/COMPLETED/FAILED}. {@code runId} is the ACE backend run id
 * (null in mock mode). {@code resultsUrl} is the calculation results URL
 * (null until available). {@code mock=true} means the ACE backend was not
 * called.
 */
public record AceResult(String executionId, String status, boolean mock,
                        String runId, String resultsUrl, String outputFormat,
                        String rawResponse, String detail) {
}
