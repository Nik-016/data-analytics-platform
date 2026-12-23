package com.datatool.knimeservice.service;

import com.datatool.knimeservice.config.KnimeProperties;
import com.datatool.shared.analytics.MockAnalyticsOutputGenerator;
import com.datatool.shared.dto.ExecutionResult;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.exception.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * Executes a KNIME Server workflow against a dataset. In mock mode (default) the
 * execution is simulated and the result is flagged {@code mock=true}; in real
 * mode it calls the KNIME Server REST API
 * ({@code POST {baseUrl}/rest/v4/repository/{workflow}:execution} with HTTP basic
 * auth). The real-mode call is structurally complete but not runtime-tested.
 */
@Service
public class KnimeAdapter {

    private static final Logger log = LoggerFactory.getLogger(KnimeAdapter.class);

    private final KnimeProperties properties;
    private final RestTemplate restTemplate;

    public KnimeAdapter(KnimeProperties properties, RestTemplate restTemplate) {
        this.properties = properties;
        this.restTemplate = restTemplate;
    }

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        if (properties.isMock()) {
            return mockExecute(targetDataJobId);
        }
        return realExecute(targetDataJobId);
    }

    private IntegrationResult mockExecute(String targetDataJobId) {
        String executionId = UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/rest/v4/jobs/" + executionId;
        String raw = "{\"simulated\":true,\"workflow\":\"" + properties.getWorkflowPath()
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"status\":\"EXECUTED\",\"note\":\"KNIME Server not called (mock mode)\"}";
        log.info("KNIME mock execution: workflow {} for targetDataJobId={}",
                properties.getWorkflowPath(), targetDataJobId);
        return new IntegrationResult("knime", executionId, resourceUrl, true, raw, Instant.now());
    }

    private IntegrationResult realExecute(String targetDataJobId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String basic = Base64.getEncoder().encodeToString(
                (properties.getUser() + ":" + properties.getPassword()).getBytes());
        headers.set("Authorization", "Basic " + basic);
        String uri = properties.getBaseUrl() + "/rest/v4/repository"
                + properties.getWorkflowPath() + ":execution";
        Map<String, Object> body = Map.of("inputParameters",
                Map.of("targetDataJobId", targetDataJobId));
        ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), JsonNode.class);
        JsonNode node = response.getBody();
        String jobId = (node != null && node.has("id")) ? node.get("id").asText() : UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/rest/v4/jobs/" + jobId;
        return new IntegrationResult("knime", jobId, resourceUrl, false,
                node != null ? node.toString() : "{}", Instant.now());
    }

    /**
     * Execute the workflow against an actual dataset file (the export CSV
     * produced by data-service). In mock mode (default) this produces a REAL
     * analysis output CSV via {@link MockAnalyticsOutputGenerator} — a genuine
     * per-column summary of the input, flagged {@code mock=true}. Real-mode
     * file execution requires platform-specific multipart upload + output
     * retrieval that is not wired in this build, so it fails honestly rather
     * than fake a result.
     */
    public ExecutionResult execute(byte[] fileBytes, String filename,
                                   String targetDataJobId, String ownerUsername,
                                   int totalRecords, int validRecords, int invalidRecords) {
        if (properties.isMock()) {
            return mockExecuteWithFile(fileBytes, filename, targetDataJobId,
                    totalRecords, validRecords, invalidRecords);
        }
        throw new BadRequestException(
                "Real KNIME file-execution is not configured in this build: set KNIME_MOCK=true "
                        + "(default) for a real mock analysis output, or configure KNIME Server "
                        + "credentials plus file-execution/output-retrieval support.");
    }

    private ExecutionResult mockExecuteWithFile(byte[] fileBytes, String filename, String targetDataJobId,
                                                int totalRecords, int validRecords, int invalidRecords) {
        MockAnalyticsOutputGenerator.Output out =
                MockAnalyticsOutputGenerator.generate("knime", fileBytes, filename,
                        totalRecords, validRecords, invalidRecords);
        String executionId = UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/rest/v4/jobs/" + executionId;
        log.info("KNIME mock execution with file: workflow {} for targetDataJobId={}, output={} ({} bytes)",
                properties.getWorkflowPath(), targetDataJobId, out.filename(), out.content().length);
        return new ExecutionResult(out.content(), out.filename(), executionId,
                resourceUrl, true, out.summary());
    }
}
