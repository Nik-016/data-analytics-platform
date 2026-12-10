package com.datatool.shared.enums;

/**
 * Lifecycle of an analytics job. Richer than {@link JobStatus} because an
 * analytics execution is an asynchronous, multi-stage external operation
 * (validate -> upload -> submit -> run -> retrieve output).
 *
 * <p>Transitions driven by the analytics-consumer orchestrator:
 * <pre>
 *   QUEUED -> VALIDATING -> UPLOADING -> SUBMITTED -> RUNNING
 *          -> RETRIEVING_OUTPUT -> COMPLETED
 *   (any active stage) -> FAILED | TIMED_OUT
 * </pre>
 * A job reaches COMPLETED only when the configured platform operation has
 * succeeded and its available output has been retrieved and saved. Accepting a
 * request never marks the job COMPLETED.
 */
public enum AnalyticsJobStatus {
    QUEUED,
    VALIDATING,
    UPLOADING,
    SUBMITTED,
    RUNNING,
    RETRIEVING_OUTPUT,
    COMPLETED,
    FAILED,
    TIMED_OUT
}
