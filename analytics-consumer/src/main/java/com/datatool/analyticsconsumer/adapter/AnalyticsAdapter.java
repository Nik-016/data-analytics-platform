package com.datatool.analyticsconsumer.adapter;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Optional;

/**
 * Contract each analytics platform implements. The analytics-consumer
 * orchestrator is platform-agnostic: it resolves the adapter by platform and
 * drives {@code submit -> poll -> retrieveOutput}. Each platform encapsulates
 * its own submission mechanism, status model and output retrieval, so no
 * platform-specific logic leaks into a generic implementation.
 *
 * <p>Implementations live behind a REST call to the matching platform
 * microservice (knime-service / powerbi-service / tableau-service); the caller's
 * JWT is forwarded so owner isolation is preserved end-to-end.
 */
public interface AnalyticsAdapter {

    /** Lower-cased platform name matching the {@code PUSH_TO_*} integration type. */
    String platform();

    /** Whether this platform produces a downloadable file output. When true, the
     *  orchestrator treats a missing output as a failure (not COMPLETED). */
    boolean expectsFileOutput();

    /** Submit the processed Excel input to the platform. */
    AdapterSubmission submit(AdapterRequest request, String authHeader);

    /** Poll the platform for the status of an external execution. */
    AdapterPhase poll(String externalExecutionId, String authHeader);

    /** Retrieve the platform's file output for a completed execution, if any.
     *  Empty means the platform produces no downloadable file output (e.g. a
     *  push platform) or the output is not ready yet. */
    Optional<AdapterOutput> retrieveOutput(String externalExecutionId, String authHeader);

    /** Platform-side execution phase reported by {@link #poll}. */
    enum AdapterPhase { SUBMITTED, RUNNING, COMPLETED, FAILED }

    /** Input handed to {@link #submit}: the analytics job id, owner, the data
     *  job the Excel came from, and the Excel bytes + filename. */
    record AdapterRequest(String analyticsJobId, String owner, String targetDataJobId,
                          byte[] excelBytes, String excelFilename) {
    }

    /** Result of {@link #submit}: the platform's external execution id, the
     *  immediate phase, and a free-form detail (e.g. the raw platform response). */
    record AdapterSubmission(String externalExecutionId, AdapterPhase phase, String detail) {
    }

    /** A retrieved file output: bytes, filename, content type and metadata. */
    record AdapterOutput(byte[] bytes, String filename, String contentType, JsonNode metadata) {
    }
}
