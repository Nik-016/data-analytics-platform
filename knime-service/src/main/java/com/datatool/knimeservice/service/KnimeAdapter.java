package com.datatool.knimeservice.service;

import com.datatool.knimeservice.config.KnimeProperties;
import com.datatool.knimeservice.dto.KnimeExecution;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Executes KNIME Server workflows against a processed Excel input.
 *
 * <p>Two contracts:
 * <ul>
 *   <li>{@link #push(String, String)} — the legacy synchronous push-by-id used by
 *       the analytics-consumer's Phase 4 adapter (returns an
 *       {@link IntegrationResult}). Mock by default.</li>
 *   <li>{@link #submitExecution(byte[], String, String, String)} /
 *       {@link #poll(String)} / {@link #retrieveOutput(String)} — the Phase 5
 *       real execution flow. The input Excel is stored on shared storage; the
 *       workflow is triggered via the KNIME Server REST API v4
 *       ({@code POST /rest/v4/repository/{workflow}:execution}); its job state is
 *       polled ({@code GET /rest/v4/jobs/{id}}); its output file is retrieved from
 *       shared storage. Mock mode stores the input but produces no real output.</li>
 * </ul>
 *
 * <p>The real-mode REST calls are written against the documented KNIME Server
 * REST API v4; they are unit-tested with a mocked RestTemplate. Live execution
 * against a real KNIME Server is NOT verified (no server in this environment).
 */
@Service
public class KnimeAdapter {

    private static final Logger log = LoggerFactory.getLogger(KnimeAdapter.class);

    private final KnimeProperties properties;
    private final RestTemplate restTemplate;
    private final StorageService storageService;
    /** In-memory record of submitted executions (input/output storage handles). */
    private final Map<String, KnimeJobRecord> executions = new ConcurrentHashMap<>();

    public KnimeAdapter(KnimeProperties properties, RestTemplate restTemplate, StorageService storageService) {
        this.properties = properties;
        this.restTemplate = restTemplate;
        this.storageService = storageService;
    }

    // ---------- Legacy push (Phase 4 contract) ----------

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        if (properties.isMock()) {
            return mockPush(targetDataJobId);
        }
        return realPush(targetDataJobId);
    }

    private IntegrationResult mockPush(String targetDataJobId) {
        String executionId = UUID.randomUUID().toString();
        String raw = "{\"simulated\":true,\"workflow\":\"" + properties.getWorkflowPath()
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"status\":\"EXECUTED\",\"note\":\"KNIME Server not called (mock mode)\"}";
        log.info("KNIME mock push: workflow {} for targetDataJobId={}", properties.getWorkflowPath(), targetDataJobId);
        return new IntegrationResult("knime", executionId,
                properties.getBaseUrl() + "/rest/v4/jobs/" + executionId, true, raw, Instant.now());
    }

    private IntegrationResult realPush(String targetDataJobId) {
        HttpHeaders headers = basicAuth();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String uri = properties.getBaseUrl() + "/rest/v4/repository" + properties.getWorkflowPath() + ":execution";
        Map<String, Object> body = Map.of("inputParameters", Map.of("targetDataJobId", targetDataJobId));
        ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), JsonNode.class);
        JsonNode node = response.getBody();
        String jobId = (node != null && node.has("id")) ? node.get("id").asText() : UUID.randomUUID().toString();
        return new IntegrationResult("knime", jobId,
                properties.getBaseUrl() + "/rest/v4/jobs/" + jobId, false,
                node != null ? node.toString() : "{}", Instant.now());
    }

    // ---------- Phase 5 real execution flow ----------

    /**
     * Store the input Excel on shared storage and trigger the configured KNIME
     * workflow. Returns the execution id + immediate state.
     */
    public KnimeExecution submitExecution(byte[] excel, String filename,
                                          String targetDataJobId, String ownerUsername) {
        String executionId = UUID.randomUUID().toString();
        String inputName = (filename == null || filename.isBlank())
                ? properties.getInputFileName() : filename;

        StorageService.UploadResult input;
        try {
            input = storageService.upload(excel, inputName,
                    StorageContext.analyticsInput(ownerUsername, executionId));
        } catch (Exception e) {
            return new KnimeExecution(executionId, "FAILED", properties.isMock(), "{}",
                    "Could not store input Excel: " + e.getMessage());
        }

        if (properties.isMock()) {
            String raw = "{\"simulated\":true,\"workflow\":\"" + properties.getWorkflowPath()
                    + "\",\"targetDataJobId\":\"" + targetDataJobId
                    + "\",\"note\":\"KNIME Server not called (mock mode)\"}";
            log.info("KNIME mock execution {} for targetDataJobId={}", executionId, targetDataJobId);
            executions.put(executionId, new KnimeJobRecord(executionId, ownerUsername, input, null, targetDataJobId));
            return new KnimeExecution(executionId, "COMPLETED", true, raw,
                    "mock mode - KNIME Server not called");
        }

        // Real mode: create the output file placeholder so we know the exact path the
        // workflow must write its output to (shared storage both sides read/write).
        StorageService.UploadResult output;
        try {
            output = storageService.upload(new byte[]{0}, properties.getOutputFileName(),
                    StorageContext.analyticsOutput(ownerUsername, "knime", executionId));
        } catch (Exception e) {
            return new KnimeExecution(executionId, "FAILED", false, "{}",
                    "Could not create output placeholder: " + e.getMessage());
        }

        try {
            HttpHeaders headers = basicAuth();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String uri = properties.getBaseUrl() + "/rest/v4/repository"
                    + properties.getWorkflowPath() + ":execution";
            Map<String, Object> body = Map.of("inputParameters", Map.of(
                    "input-path", input.path(),
                    "input-file", inputName,
                    "output-path", output.path(),
                    "output-file", properties.getOutputFileName(),
                    "targetDataJobId", targetDataJobId));
            ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                    uri, new HttpEntity<>(body, headers), JsonNode.class);
            JsonNode node = response.getBody();
            String jobId = (node != null && node.has("id")) ? node.get("id").asText() : executionId;
            String state = mapState(node != null && node.has("state") ? node.get("state").asText() : "EXECUTING");
            // Key the record by the RETURNED id (the KNIME job id) so callers can
            // round-trip it back into poll()/retrieveOutput().
            executions.put(jobId, new KnimeJobRecord(jobId, ownerUsername, input, output, targetDataJobId));
            return new KnimeExecution(jobId, state, false,
                    node != null ? node.toString() : "{}", "submitted to KNIME Server");
        } catch (RestClientException e) {
            return new KnimeExecution(executionId, "FAILED", false, "{}",
                    "KNIME Server submission failed: " + e.getMessage());
        }
    }

    /** Poll the KNIME Server job state for an execution. */
    public KnimeExecution poll(String executionId) {
        KnimeJobRecord rec = executions.get(executionId);
        if (rec == null) {
            return new KnimeExecution(executionId, "FAILED", properties.isMock(), "{}",
                    "unknown execution id");
        }
        if (properties.isMock()) {
            return new KnimeExecution(executionId, "COMPLETED", true, "{}", "mock mode");
        }
        try {
            String uri = properties.getBaseUrl() + "/rest/v4/jobs/" + rec.executionId();
            ResponseEntity<JsonNode> response = restTemplate.exchange(
                    uri, HttpMethod.GET, new HttpEntity<>(basicAuth()), JsonNode.class);
            JsonNode node = response.getBody();
            String state = mapState(node != null && node.has("state") ? node.get("state").asText() : "EXECUTING");
            return new KnimeExecution(rec.executionId(), state, false,
                    node != null ? node.toString() : "{}", "polled");
        } catch (RestClientException e) {
            return new KnimeExecution(rec.executionId(), "FAILED", false, "{}",
                    "KNIME Server poll failed: " + e.getMessage());
        }
    }

    /**
     * Retrieve the workflow's output file from shared storage. Returns null in
     * mock mode (no real output) or when the execution is unknown.
     */
    public byte[] retrieveOutput(String executionId) {
        KnimeJobRecord rec = executions.get(executionId);
        if (rec == null || rec.output() == null) {
            return null;
        }
        try {
            return storageService.download(rec.output().location(), rec.output().path(),
                    properties.getOutputFileName());
        } catch (Exception e) {
            log.warn("Could not retrieve KNIME output for {}: {}", executionId, e.getMessage());
            return null;
        }
    }

    // ---------- helpers ----------

    private HttpHeaders basicAuth() {
        HttpHeaders headers = new HttpHeaders();
        String basic = Base64.getEncoder().encodeToString(
                (properties.getUser() + ":" + properties.getPassword()).getBytes());
        headers.set("Authorization", "Basic " + basic);
        return headers;
    }

    /** Map KNIME Server job states to the adapter state model. */
    String mapState(String knimeState) {
        String s = knimeState == null ? "" : knimeState.toUpperCase();
        if (s.contains("EXECUTION_FAILED") || s.contains("FAILED")) {
            return "FAILED";
        }
        if (s.contains("EXECUTED") && !s.contains("EXECUTING")) {
            return "COMPLETED";
        }
        return "RUNNING";
    }

    private record KnimeJobRecord(String executionId, String owner,
                                  StorageService.UploadResult input,
                                  StorageService.UploadResult output,
                                  String targetDataJobId) {
    }
}
