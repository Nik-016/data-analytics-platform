package com.datatool.knimeservice.dto;

/**
 * Result of a KNIME workflow execution (submission or status poll). {@code state}
 * is one of {@code SUBMITTED/RUNNING/COMPLETED/FAILED} (mapped from the KNIME
 * Server job state). {@code mock=true} means the KNIME Server was not called.
 */
public record KnimeExecution(String executionId, String state, boolean mock, String rawResponse, String detail) {
}
