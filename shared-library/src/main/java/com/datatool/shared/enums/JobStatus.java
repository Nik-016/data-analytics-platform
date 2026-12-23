package com.datatool.shared.enums;

/**
 * Lifecycle of an analytics (or data-processing) job. The frontend polls the
 * status endpoint and displays the matching state.
 *
 * <p>Analytics jobs progress through the finer-grained states (VALIDATING →
 * UPLOADING → SUBMITTED → RUNNING → RETRIEVING_OUTPUT → COMPLETED); data-processing
 * jobs still use QUEUED → PROCESSING → COMPLETED/FAILED. FAILED is terminal and
 * may be reached from any state. PROCESSING is retained for data-processing jobs.
 */
public enum JobStatus {
    QUEUED,
    VALIDATING,
    UPLOADING,
    SUBMITTED,
    RUNNING,
    RETRIEVING_OUTPUT,
    PROCESSING,
    COMPLETED,
    FAILED
}
