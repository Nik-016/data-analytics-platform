package com.datatool.aceservice.service;

import com.datatool.aceservice.config.AceProperties;
import com.datatool.aceservice.dto.AceResult;
import com.datatool.shared.dto.IntegrationResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Submits a dataset to the ACE Analytics Calculation Engine and exposes the
 * calculation results.
 *
 * <p>ACE is a **custom internal** calculation-pipeline engine (ingest a dataset,
 * run a calculation model, expose results) — distinct from KNIME (workflow
 * execution), Tableau (interactive dashboards) and Power BI (semantic BI). Its
 * responsibility is preserved here: it only runs calculation models on the
 * submitted dataset.
 *
 * <p>Two contracts:
 * <ul>
 *   <li>{@link #push(String, String)} — the legacy synchronous push-by-id used by
 *       the analytics-consumer's Phase 4 contract. Mock by default.</li>
 *   <li>{@link #submitCalculation(byte[], String, String, String)} /
 *       {@link #poll(String)} / {@link #retrieveCalculationOutput(String)} — the
 *       Phase 8 real flow. Submits the Excel to the ACE backend
 *       ({@code POST {baseUrl}/api/{apiVersion}/pipeline/runs}, multipart),
 *       polls the run status ({@code GET .../runs/{runId}}), and retrieves the
 *       calculation output ({@code GET .../runs/{runId}/results}).</li>
 * </ul>
 *
 * <p>No actual ACE backend is deployed in this environment, so real mode is
 * **not configured** — it fails cleanly with an "ACE backend unreachable" error
 * (no fabricated analytics output). The REST contract is unit-tested with a
 * mocked RestTemplate.
 */
@Service
public class AceAdapter {

    private static final Logger log = LoggerFactory.getLogger(AceAdapter.class);

    private final AceProperties properties;
    private final RestTemplate restTemplate;
    private final Map<String, AceJobRecord> calculations = new ConcurrentHashMap<>();

    public AceAdapter(AceProperties properties, RestTemplate restTemplate) {
        this.properties = properties;
        this.restTemplate = restTemplate;
    }

    // ---------- Legacy push (Phase 4 contract) ----------

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        if (properties.isMock()) {
            return mockRun(targetDataJobId);
        }
        return realRun(targetDataJobId);
    }

    private IntegrationResult mockRun(String targetDataJobId) {
        String runId = UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/runs/" + runId;
        String raw = "{\"simulated\":true,\"model\":\"" + properties.getModel()
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"status\":\"RUNNING\",\"note\":\"ACE backend not called (mock mode)\"}";
        log.info("ACE mock run: model {} for targetDataJobId={}", properties.getModel(), targetDataJobId);
        return new IntegrationResult("ace", runId, resourceUrl, true, raw, Instant.now());
    }

    private IntegrationResult realRun(String targetDataJobId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (isNotBlank(properties.getToken())) {
            headers.setBearerAuth(properties.getToken());
        }
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion() + "/pipeline/runs";
        Map<String, Object> body = Map.of("model", properties.getModel(), "targetDataJobId", targetDataJobId);
        ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), JsonNode.class);
        JsonNode node = response.getBody();
        String runId = node != null && node.has("runId") ? node.get("runId").asText() : UUID.randomUUID().toString();
        return new IntegrationResult("ace", runId, properties.getBaseUrl() + "/runs/" + runId,
                false, node != null ? node.toString() : "{}", Instant.now());
    }

    // ---------- Phase 8 real calculation flow ----------

    /** Submit the dataset to the ACE calculation pipeline. */
    public AceResult submitCalculation(byte[] excel, String filename,
                                       String targetDataJobId, String ownerUsername) {
        String executionId = UUID.randomUUID().toString();
        if (properties.isMock()) {
            String raw = "{\"simulated\":true,\"model\":\"" + properties.getModel()
                    + "\",\"targetDataJobId\":\"" + targetDataJobId
                    + "\",\"note\":\"ACE backend not called (mock mode)\"}";
            log.info("ACE mock submit {} for targetDataJobId={}", executionId, targetDataJobId);
            calculations.put(executionId, new AceJobRecord(executionId, ownerUsername, null, null, null));
            return new AceResult(executionId, "RUNNING", true, null, null, null, raw,
                    "mock mode - ACE backend not configured, no calculation output");
        }
        try {
            String name = isBlank(filename) ? "input.xlsx" : filename;
            String runId = postRun(excel, name, targetDataJobId);
            calculations.put(executionId, new AceJobRecord(executionId, ownerUsername, runId, null, null));
            String raw = "{\"runId\":\"" + runId + "\",\"model\":\"" + properties.getModel() + "\"}";
            return new AceResult(executionId, "RUNNING", false, runId, null, null, raw,
                    "calculation submitted to ACE backend");
        } catch (RestClientException e) {
            return failed(executionId, "ACE backend unreachable / not configured: " + e.getMessage());
        } catch (Exception e) {
            return failed(executionId, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    public AceResult poll(String executionId) {
        AceJobRecord rec = calculations.get(executionId);
        if (rec == null) {
            return new AceResult(executionId, "FAILED", properties.isMock(), null, null, null, "{}",
                    "unknown execution id");
        }
        if (properties.isMock()) {
            // Mock completes but never produces real calculation output.
            return new AceResult(executionId, "COMPLETED", true, null, null, null, "{}",
                    "mock mode - no calculation output");
        }
        if (rec.runId() == null) {
            return new AceResult(executionId, "FAILED", false, null, null, null, "{}",
                    "no ACE run id (submission failed)");
        }
        try {
            String status = getRunStatus(rec.runId());
            if ("COMPLETED".equalsIgnoreCase(status)) {
                if (rec.output() == null) {
                    byte[] output = downloadResults(rec.runId());
                    // store retrieved output (immutable record -> replace)
                    calculations.put(executionId, new AceJobRecord(rec.executionId(), rec.owner(),
                            rec.runId(), output, "application/octet-stream"));
                }
                String resultsUrl = properties.getBaseUrl() + "/api/" + properties.getApiVersion()
                        + "/pipeline/runs/" + rec.runId() + "/results";
                return new AceResult(executionId, "COMPLETED", false, rec.runId(), resultsUrl,
                        "application/octet-stream", "{}", "calculation completed; output available");
            }
            if ("FAILED".equalsIgnoreCase(status)) {
                return new AceResult(executionId, "FAILED", false, rec.runId(), null, null, "{}",
                        "ACE calculation failed");
            }
            return new AceResult(executionId, "RUNNING", false, rec.runId(), null, null, "{}",
                    "calculation in progress");
        } catch (RestClientException e) {
            return new AceResult(executionId, "FAILED", false, rec.runId(), null, null, "{}",
                    "ACE backend unreachable / not configured: " + e.getMessage());
        } catch (Exception e) {
            return new AceResult(executionId, "FAILED", false, rec.runId(), null, null, "{}",
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** The calculation output bytes, or null if not yet available / mock mode. */
    public byte[] retrieveCalculationOutput(String executionId) {
        AceJobRecord rec = calculations.get(executionId);
        return rec == null ? null : rec.output();
    }

    // ---------- ACE backend REST API ----------

    private String postRun(byte[] excel, String filename, String targetDataJobId) {
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion() + "/pipeline/runs";
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.MULTIPART_FORM_DATA);
        if (isNotBlank(properties.getToken())) {
            h.setBearerAuth(properties.getToken());
        }
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new ByteArrayResource(excel) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        parts.add("model", properties.getModel());
        parts.add("targetDataJobId", targetDataJobId);
        ResponseEntity<JsonNode> resp = restTemplate.postForEntity(
                uri, new HttpEntity<>(parts, h), JsonNode.class);
        JsonNode node = resp.getBody();
        String runId = node != null && node.has("runId") ? node.get("runId").asText() : null;
        if (isBlank(runId)) {
            throw new IllegalStateException("ACE backend returned no runId");
        }
        return runId;
    }

    private String getRunStatus(String runId) {
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion()
                + "/pipeline/runs/" + runId;
        HttpHeaders h = new HttpHeaders();
        if (isNotBlank(properties.getToken())) {
            h.setBearerAuth(properties.getToken());
        }
        ResponseEntity<JsonNode> resp = restTemplate.exchange(
                uri, HttpMethod.GET, new HttpEntity<>(h), JsonNode.class);
        JsonNode node = resp.getBody();
        return node != null && node.has("status") ? node.get("status").asText() : "UNKNOWN";
    }

    private byte[] downloadResults(String runId) {
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion()
                + "/pipeline/runs/" + runId + "/results";
        HttpHeaders h = new HttpHeaders();
        if (isNotBlank(properties.getToken())) {
            h.setBearerAuth(properties.getToken());
        }
        ResponseEntity<byte[]> resp = restTemplate.exchange(
                uri, HttpMethod.GET, new HttpEntity<>(h), byte[].class);
        return resp.getBody();
    }

    // ---------- helpers ----------

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static boolean isNotBlank(String s) {
        return !isBlank(s);
    }

    private AceResult failed(String executionId, String reason) {
        return new AceResult(executionId, "FAILED", properties.isMock(), null, null, null, "{}", reason);
    }

    private record AceJobRecord(String executionId, String owner, String runId,
                                byte[] output, String outputFormat) {
    }
}
