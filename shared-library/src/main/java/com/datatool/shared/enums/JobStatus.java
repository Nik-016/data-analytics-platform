package com.datatool.shared.enums;

/**
 * Lifecycle of an analytics (or data-processing) job. The frontend polls the
 * status endpoint and displays the matching state.
 */
public enum JobStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED
}
